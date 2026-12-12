package talkingpotatoes.pickplaceapi.place.service;

import static org.junit.jupiter.api.Assertions.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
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
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import jakarta.persistence.EntityManager;
import talkingpotatoes.pickplaceapi.file.domain.entity.File;
import talkingpotatoes.pickplaceapi.file.domain.entity.PhotoFile;
import talkingpotatoes.pickplaceapi.file.domain.prop.FileProp;
import talkingpotatoes.pickplaceapi.file.repository.FileRepository;
import talkingpotatoes.pickplaceapi.file.repository.PhotoFileRepository;
import talkingpotatoes.pickplaceapi.file.repository.UserFileRepository;
import talkingpotatoes.pickplaceapi.file.service.FileDownloadService;
import talkingpotatoes.pickplaceapi.file.service.FileMetadataService;
import talkingpotatoes.pickplaceapi.file.service.FileService;
import talkingpotatoes.pickplaceapi.file.service.LocalFileStorageService;
import talkingpotatoes.pickplaceapi.global.exception.PlaceException;
import talkingpotatoes.pickplaceapi.global.security.SessionUserPrincipal;
import talkingpotatoes.pickplaceapi.global.security.SpringSecurityAuditorAware;
import talkingpotatoes.pickplaceapi.global.security.UserInfoProvider;
import talkingpotatoes.pickplaceapi.place.domain.entity.Place;
import talkingpotatoes.pickplaceapi.place.dto.MapBound;
import talkingpotatoes.pickplaceapi.place.dto.PlaceDetailResponse;
import talkingpotatoes.pickplaceapi.place.dto.PlaceMarkerResponse;
import talkingpotatoes.pickplaceapi.place.dto.PlaceRequest;
import talkingpotatoes.pickplaceapi.place.dto.PlaceSearchCondition;
import talkingpotatoes.pickplaceapi.place.repository.PlaceRepository;
import talkingpotatoes.pickplaceapi.user.domain.UserRole;
import talkingpotatoes.pickplaceapi.user.domain.entity.User;
import talkingpotatoes.pickplaceapi.user.domain.repository.UserRepository;

/**
 * 장소 태그 저장·지도 검색 실DB 통합 테스트 (H2, MySQL 호환 모드)
 * <pre>
 *  - 실제 PlaceService와 JPA 리포지토리로 태그 저장·교체·삭제, 장소 삭제 시 태그 정리, keyword/tags 필터를 검증한다.
 *  - 커밋 결과를 확인하기 위해 테스트 메서드 트랜잭션을 끈다. (NOT_SUPPORTED)
 * </pre>
 */
@DisplayName("장소 태그·지도 검색 실DB 통합 테스트")
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@TestPropertySource(
        locations = "classpath:place-delete-h2.properties",
        properties = "spring.datasource.url=jdbc:h2:mem:place-tag-it;MODE=MySQL;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=500"
)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@Import({
    PlaceService.class,
    PlaceMarkerAssembler.class,
    FileService.class,
    FileMetadataService.class,
    LocalFileStorageService.class,
    FileDownloadService.class,
    UserInfoProvider.class,
    FileProp.class,
    PlaceTagSearchIntegrationTest.AuditingConfig.class
})
class PlaceTagSearchIntegrationTest {

    private static final String WRITER_ID = "writer";
    private static final MapBound SEOUL = new MapBound(37.0, 126.0, 38.0, 127.0);

    @Autowired
    private PlaceService placeService;
    @Autowired
    private PlaceRepository placeRepository;
    @Autowired
    private FileRepository fileRepository;
    @Autowired
    private PhotoFileRepository photoFileRepository;
    @Autowired
    private UserFileRepository userFileRepository;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private EntityManager entityManager;
    @Autowired
    private PlatformTransactionManager transactionManager;

    private TransactionTemplate transactionTemplate;

    @BeforeEach
    void setUp() {
        transactionTemplate = new TransactionTemplate(transactionManager);
        loginAs(WRITER_ID);
    }

    @AfterEach
    void tearDown() {
        transactionTemplate.executeWithoutResult(status -> {
            entityManager.createNativeQuery("DELETE FROM tb_place_tag").executeUpdate();
            photoFileRepository.deleteAllInBatch();
            userFileRepository.deleteAllInBatch();
            fileRepository.deleteAllInBatch();
            placeRepository.deleteAllInBatch();
            userRepository.deleteAllInBatch();
        });
        SecurityContextHolder.clearContext();
    }

    @Test
    void 장소를_태그와_함께_등록하면_정규화된_태그행이_저장된다() {
        // When
        Long plSrl = createPlace("경복궁", "설명", List.of(" Night ", "NIGHT", "야경", ""));

        // Then
        assertEquals(List.of("night", "야경"), tagRowsOf(plSrl));
    }

    @Test
    void 태그없이_등록하면_태그행이_없다() {
        // When
        Long plSrl = createPlace("경복궁", "설명", null);

        // Then
        assertTrue(tagRowsOf(plSrl).isEmpty());
    }

    @Test
    void 장소수정에서_태그를_교체_유지_전부삭제할수있다() {
        // Given
        Long plSrl = createPlace("경복궁", "설명", List.of("night", "palace"));

        // When & Then - 목록이 있으면 교체 (유지되는 palace와 새 sunset, 빠진 night 삭제)
        placeService.updatePlace(plSrl, tagUpdate(List.of("Palace", "sunset")), List.of());
        assertEquals(List.of("palace", "sunset"), tagRowsOf(plSrl));

        // When & Then - null이면 변경 없음
        placeService.updatePlace(plSrl, tagUpdate(null), List.of());
        assertEquals(List.of("palace", "sunset"), tagRowsOf(plSrl));

        // When & Then - 빈 목록이면 전부 삭제
        placeService.updatePlace(plSrl, tagUpdate(List.of()), List.of());
        assertTrue(tagRowsOf(plSrl).isEmpty());
    }

    @Test
    void 장소수정에서_태그가_잘못되면_롤백되어_다른값과_태그가_그대로다() {
        // Given
        Long plSrl = createPlace("경복궁", "설명", List.of("night"));
        PlaceRequest invalid = new PlaceRequest("창덕궁", null, null, null, null, null, null, List.of("a".repeat(21)));

        // When & Then
        assertThrows(PlaceException.class, () -> placeService.updatePlace(plSrl, invalid, List.of()));
        assertEquals("경복궁", placeRepository.findById(plSrl).orElseThrow().getPlNm());
        assertEquals(List.of("night"), tagRowsOf(plSrl));
    }

    @Test
    void 쉼표가_든_태그로_등록하면_장소와_태그가_저장되지않는다() {
        // When & Then
        assertThrows(PlaceException.class, () -> createPlace("경복궁", "설명", List.of("서울,야경")));
        assertEquals(0, placeRepository.count());
    }

    @Test
    void 영문외_대소문자_태그는_서로다른_태그행으로_저장된다() {
        // When
        Long plSrl = createPlace("경복궁", "설명", List.of("Σ", "σ", "Seoul"));

        // Then
        assertEquals(List.of("seoul", "Σ", "σ"), tagRowsOf(plSrl));
    }

    @Test
    void 태그가_있는_장소를_삭제하면_FK위반없이_태그행도_함께_삭제된다() {
        // Given
        Long plSrl = createPlace("경복궁", "설명", List.of("night", "palace"));
        Long otherPlSrl = createPlace("창덕궁", "설명", List.of("night"));

        // When
        placeService.deletePlace(plSrl);

        // Then
        assertAll(
                () -> assertTrue(placeRepository.findById(plSrl).isEmpty()),
                () -> assertTrue(tagRowsOf(plSrl).isEmpty()),
                () -> assertEquals(List.of("night"), tagRowsOf(otherPlSrl), "다른 장소의 태그는 남는다")
        );
    }

    @Test
    void 상세조회는_태그를_정렬된_목록으로_반환한다() {
        // Given
        Long plSrl = createPlace("경복궁", "설명", List.of("야경", "palace", "night"));

        // When
        PlaceDetailResponse result = placeService.findPlaceDetail(plSrl);

        // Then
        assertEquals(List.of("night", "palace", "야경"), result.tags());
    }

    @Test
    void 검색조건이_없으면_영역안의_장소를_태그와_함께_모두_반환한다() {
        // Given
        Long gyeongbok = createPlace("경복궁", "궁궐", List.of("palace", "night"));
        Long cheonggye = createPlace("청계천", "하천", null);
        createPlaceAt("해운대", 35.1587, 129.1604, List.of("palace")); // 영역 밖

        // When
        List<PlaceMarkerResponse> result = placeService.findPlacesInMap(SEOUL, PlaceSearchCondition.empty());

        // Then
        assertEquals(List.of(cheonggye, gyeongbok), plSrlsOf(result));
        assertEquals(List.of("night", "palace"), result.get(1).tags());
        assertEquals(List.of(), result.get(0).tags());
    }

    @Test
    void 검색어는_장소명_또는_설명에_포함된_장소만_찾는다() {
        // Given
        Long byName = createPlace("서울숲 야경", "공원", null);
        Long byDesc = createPlace("남산타워", "서울 야경 명소", null);
        createPlace("경복궁", "궁궐", null);
        createPlaceAt("광안리 야경", 35.1532, 129.1186, null); // 영역 밖

        // When
        List<PlaceMarkerResponse> result = placeService.findPlacesInMap(SEOUL, condition("야경", null));

        // Then
        assertEquals(List.of(byDesc, byName), plSrlsOf(result));
    }

    @Test
    void 검색어의_LIKE_와일드카드와_역슬래시_느낌표는_문자그대로_검색된다() {
        // Given
        Long percent = createPlace("할인 100% 카페", "설명", null);
        createPlace("할인 1000 카페", "설명", null);
        Long underscore = createPlace("a_b 스튜디오", "설명", null);
        createPlace("axb 스튜디오", "설명", null);
        Long backslash = createPlace("c\\d 갤러리", "설명", null);
        createPlace("cd 갤러리", "설명", null);
        Long bang = createPlace("wow! 전망대", "설명", null);
        createPlace("wow 전망대", "설명", null);

        // When & Then
        assertEquals(List.of(percent), plSrlsOf(placeService.findPlacesInMap(SEOUL, condition("100%", null))));
        assertEquals(List.of(underscore), plSrlsOf(placeService.findPlacesInMap(SEOUL, condition("a_b", null))));
        assertEquals(List.of(backslash), plSrlsOf(placeService.findPlacesInMap(SEOUL, condition("c\\d", null))));
        assertEquals(List.of(bang), plSrlsOf(placeService.findPlacesInMap(SEOUL, condition("wow!", null))));
        assertEquals(List.of(percent), plSrlsOf(placeService.findPlacesInMap(SEOUL, condition("%", null))),
                "% 하나만 검색해도 % 문자가 든 장소만 찾는다");
    }

    @Test
    void 태그는_하나라도_가진_장소를_찾고_응답에는_그장소의_전체태그가_담긴다() {
        // Given
        Long nightPalace = createPlace("경복궁", "설명", List.of("night", "palace"));
        Long sunset = createPlace("노을공원", "설명", List.of("sunset"));
        createPlace("청계천", "설명", List.of("river"));
        createPlace("남산", "설명", null);

        // When
        List<PlaceMarkerResponse> result =
                placeService.findPlacesInMap(SEOUL, condition(null, List.of("NIGHT", "sunset")));

        // Then
        assertEquals(List.of(sunset, nightPalace), plSrlsOf(result));
        assertEquals(List.of("night", "palace"), result.get(1).tags(), "필터에 쓰지 않은 태그도 응답에 포함된다");
    }

    @Test
    void 검색어와_태그는_AND로_결합된다() {
        // Given
        Long match = createPlace("경복궁 야경", "설명", List.of("night"));
        createPlace("경복궁 낮", "설명", List.of("day"));
        createPlace("남산 야경", "설명", List.of("tower"));

        // When
        List<PlaceMarkerResponse> result = placeService.findPlacesInMap(SEOUL, condition("야경", List.of("night")));

        // Then
        assertEquals(List.of(match), plSrlsOf(result));
    }

    @Test
    void 지도조회는_태그와_사진을_N플러스1없이_조회한다() {
        // Given - 태그·사진이 있는 장소 3개
        createPlaceWithPhoto("경복궁", List.of("palace", "night"));
        createPlaceWithPhoto("창덕궁", List.of("palace"));
        createPlaceWithPhoto("덕수궁", List.of("night"));
        Statistics statistics = entityManager.getEntityManagerFactory()
                .unwrap(SessionFactory.class)
                .getStatistics();
        statistics.clear();

        // When
        List<PlaceMarkerResponse> result =
                placeService.findPlacesInMap(SEOUL, condition(null, List.of("palace", "night")));

        // Then
        assertAll(
                () -> assertEquals(3, result.size()),
                () -> result.forEach(marker -> assertFalse(marker.tags().isEmpty())),
                () -> result.forEach(marker -> assertEquals(1, marker.photos().size())),
                () -> assertEquals(3, statistics.getPrepareStatementCount(), "장소+태그 1회, 사진 1회, 좋아요 수 1회만 조회한다"),
                () -> assertEquals(0, statistics.getCollectionFetchCount(), "태그 지연 로딩 추가 조회가 없어야 한다"),
                () -> assertEquals(0, statistics.getEntityFetchCount(), "엔티티 지연 로딩 추가 조회가 없어야 한다")
        );
    }

    private Long createPlace(String name, String desc, List<String> tags) {
        return placeService.createPlace(
                new PlaceRequest(name, desc, "서울", null, "03045", 37.5786111111, 126.9772222222, tags), null
        ).plSrl();
    }

    private Long createPlaceAt(String name, double lat, double lng, List<String> tags) {
        return placeService.createPlace(new PlaceRequest(name, "설명", "부산", null, null, lat, lng, tags), null)
                .plSrl();
    }

    private void createPlaceWithPhoto(String name, List<String> tags) {
        Long plSrl = createPlace(name, "설명", tags);
        transactionTemplate.executeWithoutResult(status -> {
            User writer = userRepository.findByUserId(WRITER_ID).orElseGet(() -> userRepository.save(
                    User.createLocalUser(WRITER_ID, "writer@example.com", "dummy-hash", "작성자", LocalDateTime.now())
            ));
            Place place = placeRepository.findById(plSrl).orElseThrow();
            File file = fileRepository.save(File.builder()
                    .user(writer)
                    .fileNm(name + ".jpg")
                    .fileSrc("/not-used/" + name)
                    .fileExtension(".jpg")
                    .uploadedAt(LocalDateTime.now())
                    .fileManageSrl(UUID.randomUUID().toString())
                    .fileSeq(1L)
                    .build());
            photoFileRepository.save(PhotoFile.builder().file(file).user(writer).place(place).build());
        });
    }

    private PlaceRequest tagUpdate(List<String> tags) {
        return new PlaceRequest(null, null, null, null, null, null, null, tags);
    }

    private PlaceSearchCondition condition(String keyword, List<String> tags) {
        return new PlaceSearchCondition(keyword, tags);
    }

    @SuppressWarnings("unchecked")
    private List<String> tagRowsOf(Long plSrl) {
        return transactionTemplate.execute(status -> entityManager
                .createNativeQuery("SELECT tag_nm FROM tb_place_tag WHERE pl_srl = :plSrl ORDER BY tag_nm")
                .setParameter("plSrl", plSrl)
                .getResultList());
    }

    private List<Long> plSrlsOf(List<PlaceMarkerResponse> markers) {
        return markers.stream().map(PlaceMarkerResponse::plSrl).toList();
    }

    private void loginAs(String userId) {
        SessionUserPrincipal principal = new SessionUserPrincipal(1L, userId, UserRole.USER);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                principal, null, List.of(new SimpleGrantedAuthority("ROLE_USER"))
        ));
    }

    /**
     * 애플리케이션의 @EnableJpaAuditing(auditorAwareRef = "springSecurityAuditorAware")가 찾는 이름으로 등록한다.
     */
    @TestConfiguration
    static class AuditingConfig {

        @Bean(name = "springSecurityAuditorAware")
        SpringSecurityAuditorAware springSecurityAuditorAware() {
            return new SpringSecurityAuditorAware();
        }
    }
}
