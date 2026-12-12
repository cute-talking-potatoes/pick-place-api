package talkingpotatoes.pickplaceapi.place.service.recommendation;

import static org.junit.jupiter.api.Assertions.*;
import static talkingpotatoes.pickplaceapi.global.exception.ExceptionCode.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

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
import talkingpotatoes.pickplaceapi.file.repository.PhotoFileRepository;
import talkingpotatoes.pickplaceapi.global.exception.PlaceException;
import talkingpotatoes.pickplaceapi.global.security.SessionUserPrincipal;
import talkingpotatoes.pickplaceapi.global.security.SpringSecurityAuditorAware;
import talkingpotatoes.pickplaceapi.global.security.UserInfoProvider;
import talkingpotatoes.pickplaceapi.place.domain.RecommendationType;
import talkingpotatoes.pickplaceapi.place.domain.entity.Place;
import talkingpotatoes.pickplaceapi.place.domain.entity.PlaceLike;
import talkingpotatoes.pickplaceapi.place.dto.PlaceRecommendationRequest;
import talkingpotatoes.pickplaceapi.place.dto.PlaceRecommendationResponse;
import talkingpotatoes.pickplaceapi.place.dto.PlaceRequest;
import talkingpotatoes.pickplaceapi.place.dto.RecommendedPlaceResponse;
import talkingpotatoes.pickplaceapi.place.repository.PlaceLikeRepository;
import talkingpotatoes.pickplaceapi.place.repository.PlaceRepository;
import talkingpotatoes.pickplaceapi.place.service.PlaceMarkerAssembler;
import talkingpotatoes.pickplaceapi.user.domain.PreferenceCategory;
import talkingpotatoes.pickplaceapi.user.domain.UserRole;
import talkingpotatoes.pickplaceapi.user.domain.entity.Preference;
import talkingpotatoes.pickplaceapi.user.domain.entity.User;
import talkingpotatoes.pickplaceapi.user.domain.entity.UserDetails;
import talkingpotatoes.pickplaceapi.user.domain.repository.UserDetailsRepository;
import talkingpotatoes.pickplaceapi.user.domain.repository.UserRepository;

/**
 * 추천 장소 목록 실DB 통합 테스트 (H2, MySQL 호환 모드)
 * <pre>
 *  - 실제 전략 빈과 JPQL 순위 쿼리로 정렬 순서, 프로필 대체, POPULAR 대체, 쿼리 수(N+1 없음)를 검증한다.
 * </pre>
 */
@DisplayName("추천 장소 목록 실DB 통합 테스트")
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@TestPropertySource(
        locations = "classpath:place-delete-h2.properties",
        properties = "spring.datasource.url=jdbc:h2:mem:place-recommendation-it;MODE=MySQL;DB_CLOSE_DELAY=-1"
)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@Import({
    PlaceRecommendationService.class,
    RecommendationContextResolver.class,
    LatestRecommendationStrategy.class,
    PopularRecommendationStrategy.class,
    DistanceRecommendationStrategy.class,
    TagRecommendationStrategy.class,
    PlaceMarkerAssembler.class,
    UserInfoProvider.class,
    PlaceRecommendationIntegrationTest.AuditingConfig.class
})
class PlaceRecommendationIntegrationTest {

    @Autowired
    private PlaceRecommendationService recommendationService;
    @Autowired
    private PlaceRepository placeRepository;
    @Autowired
    private PlaceLikeRepository placeLikeRepository;
    @Autowired
    private PhotoFileRepository photoFileRepository;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private UserDetailsRepository userDetailsRepository;
    @Autowired
    private EntityManager entityManager;
    @Autowired
    private PlatformTransactionManager transactionManager;

    private TransactionTemplate transactionTemplate;
    private User member;
    private User other;
    private User third;

    @BeforeEach
    void setUp() {
        transactionTemplate = new TransactionTemplate(transactionManager);
        transactionTemplate.executeWithoutResult(status -> {
            member = userRepository.save(User.createLocalUser("member", "member@example.com", "dummy-hash", "회원",
                    LocalDateTime.now()));
            other = userRepository.save(User.createLocalUser("other", "other@example.com", "dummy-hash", "다른회원",
                    LocalDateTime.now()));
            third = userRepository.save(User.createLocalUser("third", "third@example.com", "dummy-hash", "세번째",
                    LocalDateTime.now()));
        });
        SessionUserPrincipal principal = new SessionUserPrincipal(member.getUserSrl(), "member", UserRole.USER);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                principal, null, List.of(new SimpleGrantedAuthority("ROLE_USER"))
        ));
    }

    @AfterEach
    void tearDown() {
        transactionTemplate.executeWithoutResult(status -> {
            placeLikeRepository.deleteAllInBatch();
            entityManager.createNativeQuery("DELETE FROM tb_place_tag").executeUpdate();
            entityManager.createNativeQuery("DELETE FROM tb_preference").executeUpdate();
            photoFileRepository.deleteAllInBatch();
            placeRepository.deleteAllInBatch();
            userDetailsRepository.deleteAllInBatch();
            userRepository.deleteAllInBatch();
        });
        SecurityContextHolder.clearContext();
    }

    @Test
    void 최신순은_등록이_늦은_장소부터_size개만_돌려주고_근거필드는_비어있다() {
        // Given
        Long first = createPlace("첫번째", 37.0, 127.0);
        Long second = createPlace("두번째", 37.0, 127.0);
        Long third = createPlace("세번째", 37.0, 127.0);

        // When
        PlaceRecommendationResponse response = recommend("latest", 2, null, null, null);

        // Then
        assertEquals(RecommendationType.LATEST, response.appliedSort());
        assertEquals(List.of(third, second), plSrls(response));
        assertTrue(response.places().stream().allMatch(p -> p.distanceKm() == null && p.matchedTagCount() == null));
        assertFalse(plSrls(response).contains(first));
    }

    @Test
    void 인기순은_좋아요수_내림차순이고_같으면_최신순이며_likeCount를_함께준다() {
        // Given
        Long none = createPlace("좋아요없음", 37.0, 127.0);
        Long oneOld = createPlace("좋아요1_오래됨", 37.0, 127.0);
        Long three = createPlace("좋아요3", 37.0, 127.0);
        Long oneNew = createPlace("좋아요1_최신", 37.0, 127.0);
        like(three, member, other, third);
        like(oneOld, member);
        like(oneNew, other);

        // When
        PlaceRecommendationResponse response = recommend("POPULAR", 20, null, null, null);

        // Then
        assertEquals(List.of(three, oneNew, oneOld, none), plSrls(response));
        assertEquals(List.of(3L, 1L, 1L, 0L), response.places().stream().map(p -> p.place().likeCount()).toList());
    }

    @Test
    void 인기순은_상위_size개만_돌려준다() {
        // Given
        Long placeA = createPlace("A", 37.0, 127.0);
        Long placeB = createPlace("B", 37.0, 127.0);
        createPlace("C", 37.0, 127.0);
        like(placeA, member, other);
        like(placeB, member);

        // When
        PlaceRecommendationResponse response = recommend("popular", 2, null, null, null);

        // Then
        assertEquals(List.of(placeA, placeB), plSrls(response));
    }

    @Test
    void 거리순은_요청좌표에서_가까운순이고_distanceKm를_준다() {
        // Given - 서울시청 기준. 위도 0.1도 ≈ 11.1km, 1도 ≈ 111.2km
        Long far = createPlace("1도북쪽", 38.5665, 126.9780);
        Long here = createPlace("시청", 37.5665, 126.9780);
        Long near = createPlace("0.1도북쪽", 37.6665, 126.9780);
        Long busan = createPlace("부산", 35.1796, 129.0756);

        // When
        PlaceRecommendationResponse response = recommend("distance", 3, 37.5665, 126.9780, null);

        // Then
        assertEquals(RecommendationType.DISTANCE, response.appliedSort());
        assertEquals(List.of(here, near, far), plSrls(response));
        assertEquals(0.0, response.places().get(0).distanceKm(), 0.001);
        assertEquals(11.12, response.places().get(1).distanceKm(), 0.01);
        assertEquals(111.19, response.places().get(2).distanceKm(), 0.01);
        assertNull(response.places().get(0).matchedTagCount());
        assertFalse(plSrls(response).contains(busan));
    }

    @Test
    void 거리순은_경도차이도_반영하고_날짜변경선을_넘는_거리도_가깝게_계산한다() {
        // Given - 적도에서 경도 179.9와 -179.9는 0.2도(약 22km) 차이다
        Long acrossDateLine = createPlace("변경선너머", 0.0, -179.9);
        Long sameSide = createPlace("같은쪽_1도", 0.0, 178.9);

        // When
        PlaceRecommendationResponse response = recommend("distance", 20, 0.0, 179.9, null);

        // Then
        assertEquals(List.of(acrossDateLine, sameSide), plSrls(response));
        assertEquals(22.24, response.places().get(0).distanceKm(), 0.01);
    }

    @Test
    void 거리순에_요청좌표가_없으면_프로필_출발좌표를_기준으로_쓴다() {
        // Given
        saveDetails(new BigDecimal("35.1796000"), new BigDecimal("129.0756000"), Set.of());
        Long seoul = createPlace("서울", 37.5665, 126.9780);
        Long busan = createPlace("부산", 35.1796, 129.0756);

        // When
        PlaceRecommendationResponse response = recommend("distance", 20, null, null, null);

        // Then
        assertEquals(List.of(busan, seoul), plSrls(response));
        assertEquals(0.0, response.places().get(0).distanceKm(), 0.001);
    }

    @Test
    void 거리순에_요청좌표도_프로필좌표도_없으면_400_ERR_PLACE_RECOMMENDATION_ORIGIN_REQUIRED다() {
        // Given
        createPlace("서울", 37.5665, 126.9780);

        // When & Then
        PlaceException exception = assertThrows(PlaceException.class,
                () -> recommend("distance", 20, null, null, null));
        assertEquals(ERR_PLACE_RECOMMENDATION_ORIGIN_REQUIRED.name(), exception.getCode());
    }

    @Test
    void 태그순은_겹친태그수_내림차순_같으면_좋아요수_같으면_최신순이고_겹침0은_제외한다() {
        // Given
        Long twoMatched = createPlace("둘다", 37.0, 127.0, "night", "sea", "city");
        Long oneMatchedLiked = createPlace("하나_좋아요2", 37.0, 127.0, "night");
        Long oneMatchedOld = createPlace("하나_오래됨", 37.0, 127.0, "sea");
        Long oneMatchedNew = createPlace("하나_최신", 37.0, 127.0, "sea", "forest");
        Long noMatch = createPlace("없음", 37.0, 127.0, "forest");
        Long noTags = createPlace("태그없음", 37.0, 127.0);
        like(oneMatchedLiked, member, other);
        like(twoMatched, member);
        like(noMatch, member, other, third);

        // When
        PlaceRecommendationResponse response = recommend("tags", 20, null, null, List.of("NIGHT", "sea"));

        // Then
        assertEquals(RecommendationType.TAGS, response.appliedSort());
        assertEquals(List.of(twoMatched, oneMatchedLiked, oneMatchedNew, oneMatchedOld), plSrls(response));
        assertEquals(List.of(2, 1, 1, 1), response.places().stream().map(RecommendedPlaceResponse::matchedTagCount)
                .toList());
        assertEquals(List.of(1L, 2L, 0L, 0L), response.places().stream().map(p -> p.place().likeCount()).toList());
        // 응답 태그는 겹친 태그만이 아니라 장소의 전체 태그(정렬)다
        assertEquals(List.of("city", "night", "sea"), response.places().get(0).place().tags());
        assertFalse(plSrls(response).contains(noMatch));
        assertFalse(plSrls(response).contains(noTags));
        assertNull(response.places().get(0).distanceKm());
    }

    @Test
    void 태그순에_요청태그가_없으면_온보딩취향을_태그로_정규화해_쓴다() {
        // Given
        saveDetails(null, null, Set.of(
                new Preference(PreferenceCategory.TIME_SLOT, "Night"),
                new Preference(PreferenceCategory.STYLE, "a".repeat(25))
        ));
        Long matched = createPlace("야경", 37.0, 127.0, "night");
        createPlace("숲", 37.0, 127.0, "forest");

        // When
        PlaceRecommendationResponse response = recommend("tags", 20, null, null, null);

        // Then
        assertEquals(RecommendationType.TAGS, response.appliedSort());
        assertEquals(List.of(matched), plSrls(response));
        assertEquals(1, response.places().get(0).matchedTagCount());
    }

    @Test
    void 태그순에_요청태그도_취향도_없으면_인기순으로_대체하고_appliedSort가_POPULAR다() {
        // Given
        Long placeA = createPlace("A", 37.0, 127.0, "forest");
        Long placeB = createPlace("B", 37.0, 127.0);
        like(placeA, member);

        // When
        PlaceRecommendationResponse response = recommend("tags", 20, null, null, null);

        // Then
        assertEquals(RecommendationType.POPULAR, response.appliedSort());
        assertEquals(List.of(placeA, placeB), plSrls(response));
        assertTrue(response.places().stream().allMatch(p -> p.matchedTagCount() == null));
    }

    @Test
    void 장소수와_관계없이_쿼리수가_고정된다() {
        // Given - 장소 5곳, 각각 태그 2개·좋아요
        for (int i = 0; i < 5; i++) {
            Long plSrl = createPlace("장소" + i, 37.0 + i * 0.01, 127.0, "night", "sea");
            like(plSrl, member);
        }
        saveDetails(new BigDecimal("37.0000000"), new BigDecimal("127.0000000"),
                Set.of(new Preference(PreferenceCategory.TIME_SLOT, "night")));
        Statistics statistics = statistics();

        // When & Then - 순위, 장소+태그, 사진, 좋아요 수 = 4회
        for (String sort : List.of("latest", "popular", "tags")) {
            statistics.clear();
            List<String> tags = "tags".equals(sort) ? List.of("night") : null;
            assertEquals(5, recommend(sort, 20, null, null, tags).places().size());
            assertEquals(4, statistics.getPrepareStatementCount(), sort + ": 순위·장소·사진·좋아요 4회");
        }
        statistics.clear();
        assertEquals(5, recommend("distance", 20, 37.0, 127.0, null).places().size());
        assertEquals(4, statistics.getPrepareStatementCount(), "distance: 4회");

        // When & Then - 프로필 대체: 거리순은 프로필 1회, 태그순은 프로필+취향 2회가 더해진다
        statistics.clear();
        assertEquals(5, recommend("distance", 20, null, null, null).places().size());
        assertEquals(5, statistics.getPrepareStatementCount(), "distance(프로필 좌표): 5회");
        statistics.clear();
        assertEquals(5, recommend("tags", 20, null, null, null).places().size());
        assertEquals(6, statistics.getPrepareStatementCount(), "tags(온보딩 취향): 6회");
    }

    @Test
    void 장소가_없으면_순위쿼리만_실행하고_빈목록이다() {
        // Given
        Statistics statistics = statistics();
        statistics.clear();

        // When
        PlaceRecommendationResponse response = recommend(null, null, null, null, null);

        // Then
        assertEquals(List.of(), response.places());
        assertEquals(1, statistics.getPrepareStatementCount());
    }

    private PlaceRecommendationResponse recommend(String sort, Integer size, Double lat, Double lng,
            List<String> tags) {
        return recommendationService.recommend(PlaceRecommendationRequest.of(sort, size, lat, lng, tags));
    }

    private static List<Long> plSrls(PlaceRecommendationResponse response) {
        return response.places().stream().map(p -> p.place().plSrl()).toList();
    }

    private Long createPlace(String name, double lat, double lng, String... tags) {
        List<String> tagList = tags.length == 0 ? null : Arrays.asList(tags);
        return transactionTemplate.execute(status -> placeRepository.save(new Place(new PlaceRequest(
                name, "설명", "주소", "", "00000", lat, lng, tagList
        ))).getPlSrl());
    }

    private void like(Long plSrl, User... users) {
        transactionTemplate.executeWithoutResult(status -> {
            Place place = placeRepository.getReferenceById(plSrl);
            for (User user : users) {
                placeLikeRepository.save(new PlaceLike(userRepository.getReferenceById(user.getUserSrl()), place));
            }
        });
    }

    private void saveDetails(BigDecimal latitude, BigDecimal longitude, Set<Preference> preferences) {
        transactionTemplate.executeWithoutResult(status -> {
            UserDetails details = UserDetails.create(userRepository.getReferenceById(member.getUserSrl()));
            details.update(null, null, null, latitude, longitude);
            details.replacePreferences(preferences);
            userDetailsRepository.save(details);
        });
    }

    private Statistics statistics() {
        return entityManager.getEntityManagerFactory().unwrap(SessionFactory.class).getStatistics();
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
