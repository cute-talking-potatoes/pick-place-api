package talkingpotatoes.pickplaceapi.place.service.recommendation;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.BDDMockito.*;
import static talkingpotatoes.pickplaceapi.global.exception.ExceptionCode.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import talkingpotatoes.pickplaceapi.global.exception.PlaceException;
import talkingpotatoes.pickplaceapi.global.security.UserInfoProvider;
import talkingpotatoes.pickplaceapi.place.domain.GeoPoint;
import talkingpotatoes.pickplaceapi.place.domain.RecommendationType;
import talkingpotatoes.pickplaceapi.place.dto.PlaceRecommendationRequest;
import talkingpotatoes.pickplaceapi.user.domain.PreferenceCategory;
import talkingpotatoes.pickplaceapi.user.domain.entity.Preference;
import talkingpotatoes.pickplaceapi.user.domain.entity.User;
import talkingpotatoes.pickplaceapi.user.domain.entity.UserDetails;
import talkingpotatoes.pickplaceapi.user.domain.repository.UserDetailsRepository;

/**
 * 추천 기준(좌표·태그) 결정 단위 테스트
 * <pre>
 *  - 요청 값 → 로그인 회원 프로필 → (TAGS만) POPULAR 대체 순서를 검증한다.
 * </pre>
 */
@DisplayName("추천 기준 결정 단위 테스트")
@ExtendWith(MockitoExtension.class)
class RecommendationContextResolverTest {

    private static final long USER_SRL = 42L;

    @Mock
    private UserInfoProvider userInfoProvider;
    @Mock
    private UserDetailsRepository userDetailsRepository;

    private RecommendationContextResolver resolver;

    @BeforeEach
    void setUp() {
        resolver = new RecommendationContextResolver(userInfoProvider, userDetailsRepository);
    }

    @Test
    void 최신순과_인기순은_프로필을_읽지않는다() {
        // When
        RecommendationContext latest = resolver.resolve(PlaceRecommendationRequest.of(null, 5, null, null, null));
        RecommendationContext popular = resolver.resolve(PlaceRecommendationRequest.of("popular", 5, null, null, null));

        // Then
        assertEquals(new RecommendationContext(RecommendationType.LATEST, 5, null, List.of()), latest);
        assertEquals(RecommendationType.POPULAR, popular.type());
        then(userDetailsRepository).shouldHaveNoInteractions();
    }

    @Test
    void 거리순은_요청좌표가_있으면_그좌표를_쓰고_프로필을_읽지않는다() {
        // When
        RecommendationContext context = resolver.resolve(
                PlaceRecommendationRequest.of("distance", 20, 37.5, 127.0, null));

        // Then
        assertEquals(new GeoPoint(37.5, 127.0), context.origin());
        then(userDetailsRepository).shouldHaveNoInteractions();
    }

    @Test
    void 거리순은_요청좌표가_없으면_프로필_출발좌표를_쓴다() {
        // Given
        UserDetails details = details(new BigDecimal("35.1795543"), new BigDecimal("129.0756416"), Set.of());
        given(userInfoProvider.getUserSrl()).willReturn(USER_SRL);
        given(userDetailsRepository.findByUser_UserSrl(USER_SRL)).willReturn(Optional.of(details));

        // When
        RecommendationContext context = resolver.resolve(
                PlaceRecommendationRequest.of("distance", 20, null, null, null));

        // Then
        assertEquals(RecommendationType.DISTANCE, context.type());
        assertEquals(new GeoPoint(35.1795543, 129.0756416), context.origin());
    }

    @Test
    void 거리순인데_요청좌표도_프로필좌표도_없으면_400_ERR_PLACE_RECOMMENDATION_ORIGIN_REQUIRED다() {
        // Given - 프로필 없음, 프로필은 있지만 좌표 하나만 있음
        given(userInfoProvider.getUserSrl()).willReturn(USER_SRL);
        given(userDetailsRepository.findByUser_UserSrl(USER_SRL))
                .willReturn(Optional.empty())
                .willReturn(Optional.of(details(new BigDecimal("37.0"), null, Set.of())));
        PlaceRecommendationRequest request = PlaceRecommendationRequest.of("distance", 20, null, null, null);

        // When & Then
        for (int i = 0; i < 2; i++) {
            PlaceException exception = assertThrows(PlaceException.class, () -> resolver.resolve(request));
            assertEquals(ERR_PLACE_RECOMMENDATION_ORIGIN_REQUIRED.name(), exception.getCode());
            assertEquals(ERR_PLACE_RECOMMENDATION_ORIGIN_REQUIRED.getStatus(), exception.getStatus());
        }
    }

    @Test
    void 태그순은_요청태그가_있으면_그태그를_쓰고_프로필을_읽지않는다() {
        // When
        RecommendationContext context = resolver.resolve(
                PlaceRecommendationRequest.of("tags", 20, null, null, List.of("Night")));

        // Then
        assertEquals(new RecommendationContext(RecommendationType.TAGS, 20, null, List.of("night")), context);
        then(userDetailsRepository).shouldHaveNoInteractions();
    }

    @Test
    void 태그순은_요청태그가_없으면_온보딩취향값을_정규화해_쓰고_규칙위반값은_건너뛴다() {
        // Given - 21자 값, 쉼표 포함 값은 태그 규칙 위반이다. "Night"와 "night"는 같은 태그로 합친다.
        Set<Preference> preferences = new LinkedHashSet<>(List.of(
                new Preference(PreferenceCategory.TIME_SLOT, "Night"),
                new Preference(PreferenceCategory.MOOD, "night"),
                new Preference(PreferenceCategory.BACKGROUND, "바다"),
                new Preference(PreferenceCategory.STYLE, "a".repeat(21)),
                new Preference(PreferenceCategory.STYLE, "film,grain")
        ));
        given(userInfoProvider.getUserSrl()).willReturn(USER_SRL);
        given(userDetailsRepository.findByUser_UserSrl(USER_SRL))
                .willReturn(Optional.of(details(null, null, preferences)));

        // When
        RecommendationContext context = resolver.resolve(PlaceRecommendationRequest.of("tags", 20, null, null, null));

        // Then - 정렬된 순서로 담아 쿼리 파라미터가 매번 같게 한다
        assertEquals(RecommendationType.TAGS, context.type());
        assertEquals(List.of("night", "바다"), context.tags());
    }

    @Test
    void 태그순인데_요청태그도_쓸수있는_취향도_없으면_인기순으로_대체한다() {
        // Given
        given(userInfoProvider.getUserSrl()).willReturn(USER_SRL);
        given(userDetailsRepository.findByUser_UserSrl(USER_SRL))
                .willReturn(Optional.empty())
                .willReturn(Optional.of(details(null, null,
                        Set.of(new Preference(PreferenceCategory.STYLE, "a".repeat(21))))));
        PlaceRecommendationRequest request = PlaceRecommendationRequest.of("tags", 7, null, null, List.of(" "));

        // When & Then
        for (int i = 0; i < 2; i++) {
            assertEquals(new RecommendationContext(RecommendationType.POPULAR, 7, null, List.of()),
                    resolver.resolve(request));
        }
    }

    private static UserDetails details(BigDecimal latitude, BigDecimal longitude, Set<Preference> preferences) {
        User user = User.createLocalUser("member", "member@example.com", "dummy-hash", "회원", LocalDateTime.now());
        UserDetails details = UserDetails.create(user);
        details.update(null, null, null, latitude, longitude);
        details.replacePreferences(preferences);
        return details;
    }
}
