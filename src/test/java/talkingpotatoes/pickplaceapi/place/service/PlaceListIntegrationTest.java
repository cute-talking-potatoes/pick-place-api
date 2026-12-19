package talkingpotatoes.pickplaceapi.place.service;

import static org.junit.jupiter.api.Assertions.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import talkingpotatoes.pickplaceapi.file.domain.entity.File;
import talkingpotatoes.pickplaceapi.file.domain.entity.PhotoFile;
import talkingpotatoes.pickplaceapi.file.repository.FileRepository;
import talkingpotatoes.pickplaceapi.file.repository.PhotoFileRepository;
import talkingpotatoes.pickplaceapi.file.service.FileDownloadService;
import talkingpotatoes.pickplaceapi.file.service.FileService;
import talkingpotatoes.pickplaceapi.global.security.SessionUserPrincipal;
import talkingpotatoes.pickplaceapi.global.security.SpringSecurityAuditorAware;
import talkingpotatoes.pickplaceapi.global.security.UserInfoProvider;
import talkingpotatoes.pickplaceapi.place.domain.entity.Place;
import talkingpotatoes.pickplaceapi.place.dto.PlaceListResponse;
import talkingpotatoes.pickplaceapi.place.dto.PlaceRequest;
import talkingpotatoes.pickplaceapi.place.dto.PlaceTagRequest;
import talkingpotatoes.pickplaceapi.place.repository.PlaceRepository;
import talkingpotatoes.pickplaceapi.user.domain.PreferenceCategory;
import talkingpotatoes.pickplaceapi.user.domain.UserRole;
import talkingpotatoes.pickplaceapi.user.domain.entity.User;
import talkingpotatoes.pickplaceapi.user.domain.repository.UserRepository;

/** 실제 JPA 검색과 사진 대표 이미지 선정을 함께 검증한다. */
@DisplayName("장소 목록 통합 테스트")
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@TestPropertySource(
        locations = "classpath:place-delete-h2.properties",
        properties = "spring.datasource.url=jdbc:h2:mem:place-list-it;MODE=MySQL;DB_CLOSE_DELAY=-1"
)
@Import({PlaceService.class, PlaceListIntegrationTest.AuditingConfig.class})
class PlaceListIntegrationTest {

    @Autowired
    private PlaceService placeService;
    @Autowired
    private PlaceRepository placeRepository;
    @Autowired
    private FileRepository fileRepository;
    @Autowired
    private PhotoFileRepository photoFileRepository;
    @Autowired
    private UserRepository userRepository;

    @MockitoBean
    private UserInfoProvider userInfoProvider;
    @MockitoBean
    private FileService fileService;
    @MockitoBean
    private FileDownloadService fileDownloadService;

    @BeforeEach
    void login() {
        SessionUserPrincipal principal = new SessionUserPrincipal(1L, "writer", UserRole.USER);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                principal, null, List.of(new SimpleGrantedAuthority("ROLE_USER"))
        ));
    }

    @AfterEach
    void clearLogin() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void 이름_설명_주소를_대소문자구분없이_검색하고_지역으로_좁힌다() {
        savePlace("Blue Cafe", "야경 명소", "서울 종로구");
        savePlace("한강 공원", "BLUE hour", "서울 영등포구");
        savePlace("Blue Beach", "바다", "부산 해운대구");

        PlaceListResponse byName = placeService.findPlaceList("blue", null, "NEWEST", 0, 20);
        PlaceListResponse byDescription = placeService.findPlaceList("야경", null, "NEWEST", 0, 20);
        PlaceListResponse byRegion = placeService.findPlaceList("blue", "서울", "NEWEST", 0, 20);

        assertEquals(3, byName.totalElements());
        assertEquals(1, byDescription.totalElements());
        assertEquals("Blue Cafe", byDescription.items().get(0).plNm());
        assertEquals(2, byRegion.totalElements());
        assertTrue(byRegion.items().stream().allMatch(item -> item.plAddr1().startsWith("서울")));
    }

    @Test
    void 검색어의_와일드카드는_문자그대로_취급한다() {
        savePlace("100% view", "설명", "서울");
        savePlace("100 steps", "설명", "서울");

        PlaceListResponse result = placeService.findPlaceList("%", null, "NEWEST", 0, 20);

        assertEquals(1, result.totalElements());
        assertEquals("100% view", result.items().get(0).plNm());
    }

    @Test
    void 정렬과_페이지_메타데이터를_반환하고_첫사진만_표지로_선정한다() {
        Place first = savePlace("가 장소", "설명", "서울");
        savePlace("다 장소", "설명", "부산");
        Place last = savePlace("나 장소", "설명", "대전");
        savePhoto(last, "first.jpg");
        savePhoto(last, "second.jpg");

        PlaceListResponse newest = placeService.findPlaceList(null, null, "NEWEST", 0, 1);
        PlaceListResponse oldest = placeService.findPlaceList(null, null, "OLDEST", 0, 1);
        PlaceListResponse namePage = placeService.findPlaceList(null, null, "NAME", 1, 1);

        String expectedCover = "/api/places/" + last.getPlSrl() + "/photos/" + firstPhotoId(last);
        assertAll(
                () -> assertEquals(3, newest.totalElements()),
                () -> assertEquals(3, newest.totalPages()),
                () -> assertTrue(newest.hasNext()),
                () -> assertEquals(last.getPlSrl(), newest.items().get(0).plSrl()),
                () -> assertEquals(first.getPlSrl(), oldest.items().get(0).plSrl()),
                () -> assertNull(oldest.items().get(0).coverImageUrl()),
                () -> assertEquals("나 장소", namePage.items().get(0).plNm()),
                () -> assertEquals(expectedCover, newest.items().get(0).coverImageUrl())
        );
    }

    @Test
    void 표지_쿼리는_요청된_장소별_첫_사진만_반환한다() {
        Place cafe = savePlace("카페", "설명", "서울");
        Place park = savePlace("공원", "설명", "서울");
        Place noPhoto = savePlace("사진 없는 장소", "설명", "서울");
        Place excluded = savePlace("다른 페이지의 장소", "설명", "서울");
        photoFileRepository.saveAndFlush(PhotoFile.builder().place(cafe).build());
        Long cafeCover = savePhoto(cafe, "cafe-first.jpg").getPhotoFileSrl();
        Long parkCover = savePhoto(park, "park-first.jpg").getPhotoFileSrl();
        savePhoto(excluded, "excluded.jpg");
        savePhoto(cafe, "cafe-second.jpg");
        savePhoto(park, "park-second.jpg");

        List<Long> result = photoFileRepository.findCoverPhotosByPlaceIn(List.of(cafe, park, noPhoto))
                .stream()
                .map(PhotoFile::getPhotoFileSrl)
                .sorted()
                .toList();

        assertEquals(List.of(cafeCover, parkCover), result);
    }

    @Test
    void 범위밖_페이지와_지원하지않는_정렬은_거부한다() {
        assertThrows(IllegalArgumentException.class,
                () -> placeService.findPlaceList(null, null, "NEWEST", -1, 20));
        assertThrows(IllegalArgumentException.class,
                () -> placeService.findPlaceList(null, null, "NEWEST", 0, 51));
        assertThrows(IllegalArgumentException.class,
                () -> placeService.findPlaceList(null, null, "NEWEST", Integer.MAX_VALUE, 1));
        assertThrows(IllegalArgumentException.class,
                () -> placeService.findPlaceList(null, null, "POPULAR", 0, 20));
    }

    @Test
    void 검색어와_지역은_공백을_제외하고_50자를_넘으면_거부한다() {
        assertThrows(IllegalArgumentException.class,
                () -> placeService.findPlaceList("a".repeat(51), null, "NEWEST", 0, 20));
        assertThrows(IllegalArgumentException.class,
                () -> placeService.findPlaceList(null, "가".repeat(51), "NEWEST", 0, 20));
        assertEquals(0, placeService.findPlaceList("  " + "a".repeat(50) + "  ", null,
                "NEWEST", 0, 20).totalElements());
    }

    @Test
    void 태그는_같은_분류에서_OR_다른_분류에서_AND로_필터하고_중복없이_페이지를_센다() {
        placeRepository.saveAndFlush(new Place(new PlaceRequest("서울 야경", "설명", "서울", null, null,
                37.5, 127.0, List.of(
                    new PlaceTagRequest(PreferenceCategory.BACKGROUND, "자연"),
                    new PlaceTagRequest(PreferenceCategory.BACKGROUND, "바다"),
                    new PlaceTagRequest(PreferenceCategory.TIME_SLOT, "야간")))));
        placeRepository.saveAndFlush(new Place(new PlaceRequest("부산 주간", "설명", "부산", null, null,
                37.5, 127.0, List.of(
                    new PlaceTagRequest(PreferenceCategory.BACKGROUND, "바다"),
                    new PlaceTagRequest(PreferenceCategory.TIME_SLOT, "주간")))));
        savePlace("태그 없음", "설명", "서울");

        PlaceListResponse result = placeService.findPlaceList(null, null,
                List.of("자연", "바다"), List.of("야간"), List.of(), "NEWEST", 0, 10);

        assertEquals(1, result.totalElements());
        assertEquals(1, result.items().size());
        assertEquals("서울 야경", result.items().get(0).plNm());
        assertEquals(3, result.items().get(0).tags().size());
        assertThrows(IllegalArgumentException.class, () -> placeService.findPlaceList(null, null,
                List.of(" "), null, null, "NEWEST", 0, 10));
    }

    @Test
    void 장소_태그_저장과_검색에서_전각_공백을_같은_기준으로_처리한다() {
        placeRepository.saveAndFlush(new Place(new PlaceRequest("한강", "설명", "서울", null, null,
                37.5, 127.0, List.of(
                    new PlaceTagRequest(PreferenceCategory.BACKGROUND, "\u3000자연\u3000")))));

        PlaceListResponse plain = placeService.findPlaceList(null, null,
                List.of("자연"), null, null, "NEWEST", 0, 10);
        PlaceListResponse padded = placeService.findPlaceList(null, null,
                List.of("\u3000자연\u3000"), null, null, "NEWEST", 0, 10);

        assertEquals(1, plain.totalElements());
        assertEquals("자연", plain.items().get(0).tags().get(0).value());
        assertEquals(plain.items(), padded.items());
    }

    private Place savePlace(String name, String description, String address) {
        return placeRepository.saveAndFlush(new Place(new PlaceRequest(
                name, description, address, null, null, 37.5, 127.0
        )));
    }

    private PhotoFile savePhoto(Place place, String name) {
        User user = userRepository.findByUserId("writer").orElseGet(() -> userRepository.save(
                User.createLocalUser("writer", "writer@example.com", "hash", "작성자", LocalDateTime.now())
        ));
        File file = fileRepository.save(File.builder()
                .user(user)
                .fileNm(name)
                .fileSrc("/not-used/" + name)
                .fileExtension(".jpg")
                .uploadedAt(LocalDateTime.now())
                .fileManageSrl(UUID.randomUUID().toString())
                .fileSeq(1L)
                .build());
        return photoFileRepository.saveAndFlush(PhotoFile.builder()
                .file(file)
                .user(user)
                .place(place)
                .build());
    }

    private Long firstPhotoId(Place place) {
        return photoFileRepository.findByPlaceWithFile(place).get(0).getPhotoFileSrl();
    }

    /** 테스트에서 JPA 감사 필드 작성자를 제공한다. */
    @TestConfiguration
    static class AuditingConfig {
        @Bean(name = "springSecurityAuditorAware")
        SpringSecurityAuditorAware springSecurityAuditorAware() {
            return new SpringSecurityAuditorAware();
        }
    }
}
