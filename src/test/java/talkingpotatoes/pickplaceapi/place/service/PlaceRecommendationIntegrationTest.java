package talkingpotatoes.pickplaceapi.place.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.BDDMockito.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import jakarta.persistence.EntityManager;
import talkingpotatoes.pickplaceapi.file.domain.entity.File;
import talkingpotatoes.pickplaceapi.file.domain.entity.PhotoFile;
import talkingpotatoes.pickplaceapi.file.repository.FileRepository;
import talkingpotatoes.pickplaceapi.file.repository.PhotoFileRepository;
import talkingpotatoes.pickplaceapi.global.security.SpringSecurityAuditorAware;
import talkingpotatoes.pickplaceapi.global.security.UserInfoProvider;
import talkingpotatoes.pickplaceapi.place.domain.entity.Place;
import talkingpotatoes.pickplaceapi.place.dto.PlaceDetailResponse;
import talkingpotatoes.pickplaceapi.place.dto.PlaceRecommendationReason;
import talkingpotatoes.pickplaceapi.place.dto.PlaceRecommendationResponse;
import talkingpotatoes.pickplaceapi.place.dto.PlaceRequest;
import talkingpotatoes.pickplaceapi.place.dto.PlaceTagRequest;
import talkingpotatoes.pickplaceapi.place.repository.PlaceRepository;
import talkingpotatoes.pickplaceapi.user.domain.PreferenceCategory;
import talkingpotatoes.pickplaceapi.user.domain.entity.Preference;
import talkingpotatoes.pickplaceapi.user.domain.entity.User;
import talkingpotatoes.pickplaceapi.user.domain.entity.UserDetails;
import talkingpotatoes.pickplaceapi.user.domain.repository.UserDetailsRepository;
import talkingpotatoes.pickplaceapi.user.domain.repository.UserRepository;

/** 회원 취향과 실제 저장된 장소 태그의 정확한 매칭을 검증한다. */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@TestPropertySource(
        locations = "classpath:place-delete-h2.properties",
        properties = "spring.datasource.url=jdbc:h2:mem:place-recommendation-it;MODE=MySQL;DB_CLOSE_DELAY=-1"
)
@Import({PlaceRecommendationService.class, PlaceRecommendationIntegrationTest.AuditingConfig.class})
class PlaceRecommendationIntegrationTest {
    @Autowired
    private PlaceRecommendationService recommendationService;
    @Autowired
    private PlaceRepository placeRepository;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private UserDetailsRepository userDetailsRepository;
    @Autowired
    private EntityManager entityManager;
    @Autowired
    private FileRepository fileRepository;
    @Autowired
    private PhotoFileRepository photoFileRepository;
    @MockitoBean
    private UserInfoProvider userInfoProvider;

    private User user;

    @BeforeEach
    void createUser() {
        user = userRepository.saveAndFlush(User.createLocalUser(
                "recommendationuser", "recommendation@example.com", "hash", "추천 회원", LocalDateTime.now()));
        given(userInfoProvider.getUserSrl()).willReturn(user.getUserSrl());
    }

    @Test
    void 장소_태그를_저장하고_상세에_표시하며_PATCH에서_유지와_삭제를_구분한다() {
        Place saved = savePlace("한강", tags(tag(PreferenceCategory.BACKGROUND, "자연"),
                tag(PreferenceCategory.TIME_SLOT, "야간")));
        entityManager.clear();
        Place loaded = placeRepository.findById(saved.getPlSrl()).orElseThrow();
        assertEquals(2, new PlaceDetailResponse(loaded, List.of(), false).tags().size());

        loaded.updatePlace(new PlaceRequest(null, null, null, null, null, null, null));
        assertEquals(2, loaded.getTags().size());
        loaded.updatePlace(new PlaceRequest(null, null, null, null, null, null, null, List.of()));
        placeRepository.flush();
        entityManager.clear();
        assertTrue(placeRepository.findById(saved.getPlSrl()).orElseThrow().getTags().isEmpty());
    }

    @Test
    void 일치_태그_개수와_최신순으로_정렬하고_후보가_부족해도_무관한_장소를_섞지_않는다() {
        savePreferences(new Preference(PreferenceCategory.BACKGROUND, "자연"),
                new Preference(PreferenceCategory.TIME_SLOT, "야간"),
                new Preference(PreferenceCategory.STYLE, "감성"));
        Place strongest = savePlace("세 가지", tags(tag(PreferenceCategory.BACKGROUND, "자연"),
                tag(PreferenceCategory.TIME_SLOT, "야간"), tag(PreferenceCategory.STYLE, "감성")));
        savePlace("오래된 한 가지", tags(tag(PreferenceCategory.BACKGROUND, "자연")));
        Place newer = savePlace("새로운 한 가지", tags(tag(PreferenceCategory.STYLE, "감성")));
        savePlace("일치 없음", tags(tag(PreferenceCategory.BACKGROUND, "건물")));

        PlaceRecommendationResponse limited = recommendationService.recommend(2);
        PlaceRecommendationResponse all = recommendationService.recommend(50);

        assertNull(limited.reason());
        assertEquals(List.of(strongest.getPlSrl(), newer.getPlSrl()),
                limited.items().stream().map(item -> item.plSrl()).toList());
        assertEquals(3, limited.items().get(0).matchCount());
        assertEquals(3, limited.items().get(0).matchingTags().size());
        assertEquals(3, all.items().size());
        assertTrue(all.items().stream().noneMatch(item -> item.plNm().equals("일치 없음")));
    }

    @Test
    void 추천도_첫_사진을_표지로_반환한다() {
        savePreferences(new Preference(PreferenceCategory.BACKGROUND, "자연"));
        Place place = savePlace("공원", tags(tag(PreferenceCategory.BACKGROUND, "자연")));
        Long cover = savePhoto(place, "first.jpg");
        savePhoto(place, "second.jpg");

        PlaceRecommendationResponse result = recommendationService.recommend(1);

        assertEquals(1, result.items().size());
        assertEquals("/api/places/" + place.getPlSrl() + "/photos/" + cover,
                result.items().get(0).coverImageUrl());
    }

    private Long savePhoto(Place place, String name) {
        File file = fileRepository.save(File.builder()
                .user(user)
                .fileNm(name)
                .fileSrc("/not-used/" + name)
                .fileExtension(".jpg")
                .uploadedAt(LocalDateTime.now())
                .fileManageSrl(name)
                .fileSeq(1L)
                .build());
        return photoFileRepository.saveAndFlush(PhotoFile.builder()
                .file(file).user(user).place(place).build()).getPhotoFileSrl();
    }

    @Test
    void 취향_미설정과_매칭_없음을_서로_다른_빈_목록_사유로_반환한다() {
        assertEquals(PlaceRecommendationReason.NO_PREFERENCES, recommendationService.recommend(12).reason());
        savePreferences(new Preference(PreferenceCategory.MOOD, "차분"));
        assertEquals(PlaceRecommendationReason.NO_PREFERENCES, recommendationService.recommend(12).reason());

        savePreferences(new Preference(PreferenceCategory.BACKGROUND, "자연"));
        savePlace("건물", tags(tag(PreferenceCategory.BACKGROUND, "건물")));
        PlaceRecommendationResponse response = recommendationService.recommend(12);
        assertEquals(PlaceRecommendationReason.NO_MATCHES, response.reason());
        assertTrue(response.items().isEmpty());
    }

    @Test
    void 지원하지_않는_크기는_거부한다() {
        assertThrows(IllegalArgumentException.class, () -> recommendationService.recommend(0));
        assertThrows(IllegalArgumentException.class, () -> recommendationService.recommend(51));
    }

    private Place savePlace(String name, List<PlaceTagRequest> tags) {
        return placeRepository.saveAndFlush(new Place(new PlaceRequest(
                name, "설명", "서울", null, null, 37.5, 127.0, tags)));
    }

    private void savePreferences(Preference... preferences) {
        UserDetails details = userDetailsRepository.findByUser_UserSrl(user.getUserSrl())
                .orElseGet(() -> UserDetails.create(user));
        details.replacePreferences(Set.of(preferences));
        userDetailsRepository.saveAndFlush(details);
    }

    private PlaceTagRequest tag(PreferenceCategory category, String value) {
        return new PlaceTagRequest(category, value);
    }

    private List<PlaceTagRequest> tags(PlaceTagRequest... tags) {
        return List.of(tags);
    }

    @TestConfiguration
    static class AuditingConfig {
        @Bean(name = "springSecurityAuditorAware")
        SpringSecurityAuditorAware springSecurityAuditorAware() {
            return new SpringSecurityAuditorAware();
        }
    }
}
