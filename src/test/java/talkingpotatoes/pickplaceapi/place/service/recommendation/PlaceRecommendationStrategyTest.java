package talkingpotatoes.pickplaceapi.place.service.recommendation;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.*;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.test.util.ReflectionTestUtils;

import talkingpotatoes.pickplaceapi.place.domain.GeoPoint;
import talkingpotatoes.pickplaceapi.place.domain.RecommendationType;
import talkingpotatoes.pickplaceapi.place.domain.entity.Place;
import talkingpotatoes.pickplaceapi.place.dto.PlaceRequest;
import talkingpotatoes.pickplaceapi.place.repository.PlaceDistanceRank;
import talkingpotatoes.pickplaceapi.place.repository.PlaceRecommendationRepository;
import talkingpotatoes.pickplaceapi.place.repository.PlaceTagRank;

/**
 * 추천 전략별 단위 테스트
 * <pre>
 *  - 각 전략이 순위 쿼리 결과의 순서를 지키고, 근거 필드(distanceKm·matchedTagCount)를 자기 방식에서만 채우는지 검증한다.
 *  - 정렬 자체(DB ORDER BY)는 PlaceRecommendationIntegrationTest가 H2로 검증한다.
 * </pre>
 */
@DisplayName("추천 전략 단위 테스트")
@ExtendWith(MockitoExtension.class)
class PlaceRecommendationStrategyTest {

    @Mock
    private PlaceRecommendationRepository repository;

    @Test
    void 최신순은_순위쿼리의_장소번호순서대로_근거없이_돌려주고_개수를_넘긴다() {
        // Given
        Place newer = place(3L);
        Place older = place(1L);
        given(repository.findLatestPlSrls(PageRequest.of(0, 2))).willReturn(List.of(3L, 1L));
        given(repository.findAllWithTagsByPlSrlIn(List.of(3L, 1L))).willReturn(List.of(older, newer)); // DB 순서 무관

        // When
        List<RecommendedPlace> result = new LatestRecommendationStrategy(repository)
                .recommend(context(RecommendationType.LATEST, 2, null, List.of()));

        // Then
        assertEquals(List.of(newer, older), result.stream().map(RecommendedPlace::place).toList());
        assertTrue(result.stream().allMatch(r -> r.distanceKm() == null && r.matchedTagCount() == null));
    }

    @Test
    void 인기순은_좋아요순위쿼리의_순서를_지킨다() {
        // Given
        Place popular = place(1L);
        Place lessPopular = place(2L);
        given(repository.findPopularPlSrls(PageRequest.of(0, 20))).willReturn(List.of(1L, 2L));
        given(repository.findAllWithTagsByPlSrlIn(List.of(1L, 2L))).willReturn(List.of(lessPopular, popular));

        // When
        List<RecommendedPlace> result = new PopularRecommendationStrategy(repository)
                .recommend(context(RecommendationType.POPULAR, 20, null, List.of()));

        // Then
        assertEquals(List.of(popular, lessPopular), result.stream().map(RecommendedPlace::place).toList());
        assertNull(result.get(0).distanceKm());
        assertNull(result.get(0).matchedTagCount());
    }

    @Test
    void 거리순은_하버사인값을_km로_바꿔_distanceKm에_담는다() {
        // Given - 위도 1도 차이의 하버사인 a = sin²(0.5°). 지구 반지름 6371km면 약 111.195km다.
        double oneDegreeA = Math.pow(Math.sin(Math.toRadians(0.5)), 2);
        Place near = place(5L);
        Place far = place(4L);
        given(repository.findNearestRanks(eq(37.0), eq(127.0), anyDouble(), eq(PageRequest.of(0, 10))))
                .willReturn(List.of(new PlaceDistanceRank(5L, 0.0), new PlaceDistanceRank(4L, oneDegreeA)));
        given(repository.findAllWithTagsByPlSrlIn(List.of(5L, 4L))).willReturn(List.of(far, near));

        // When
        List<RecommendedPlace> result = new DistanceRecommendationStrategy(repository)
                .recommend(context(RecommendationType.DISTANCE, 10, new GeoPoint(37.0, 127.0), List.of()));

        // Then
        assertEquals(List.of(near, far), result.stream().map(RecommendedPlace::place).toList());
        assertEquals(0.0, result.get(0).distanceKm());
        assertEquals(111.195, result.get(1).distanceKm(), 0.001);
        assertNull(result.get(1).matchedTagCount());
    }

    @Test
    void 거리순은_기준위도의_cos값을_쿼리에_넘긴다() {
        // Given
        ArgumentCaptor<Double> cosLat = ArgumentCaptor.forClass(Double.class);
        given(repository.findNearestRanks(eq(60.0), eq(10.0), cosLat.capture(), eq(PageRequest.of(0, 1))))
                .willReturn(List.of());

        // When
        List<RecommendedPlace> result = new DistanceRecommendationStrategy(repository)
                .recommend(context(RecommendationType.DISTANCE, 1, new GeoPoint(60.0, 10.0), List.of()));

        // Then - cos(60°) = 0.5
        assertEquals(0.5, cosLat.getValue(), 1e-9);
        assertEquals(List.of(), result);
        then(repository).should(never()).findAllWithTagsByPlSrlIn(org.mockito.ArgumentMatchers.anyList());
    }

    @Test
    void 태그순은_겹친태그수를_matchedTagCount에_담고_순서를_지킨다() {
        // Given
        Place two = place(7L);
        Place one = place(8L);
        given(repository.findTagRanks(List.of("night", "sea"), PageRequest.of(0, 5)))
                .willReturn(List.of(new PlaceTagRank(7L, 2L, 0L), new PlaceTagRank(8L, 1L, 9L)));
        given(repository.findAllWithTagsByPlSrlIn(List.of(7L, 8L))).willReturn(List.of(one, two));

        // When
        List<RecommendedPlace> result = new TagRecommendationStrategy(repository)
                .recommend(context(RecommendationType.TAGS, 5, null, List.of("night", "sea")));

        // Then
        assertEquals(List.of(two, one), result.stream().map(RecommendedPlace::place).toList());
        assertEquals(2, result.get(0).matchedTagCount());
        assertEquals(1, result.get(1).matchedTagCount());
        assertNull(result.get(0).distanceKm());
    }

    @Test
    void 순위조회와_장소조회사이에_사라진_장소는_건너뛴다() {
        // Given
        Place remaining = place(2L);
        given(repository.findLatestPlSrls(org.mockito.ArgumentMatchers.any(Pageable.class)))
                .willReturn(List.of(3L, 2L));
        given(repository.findAllWithTagsByPlSrlIn(List.of(3L, 2L))).willReturn(List.of(remaining));

        // When
        List<RecommendedPlace> result = new LatestRecommendationStrategy(repository)
                .recommend(context(RecommendationType.LATEST, 20, null, List.of()));

        // Then
        assertEquals(List.of(remaining), result.stream().map(RecommendedPlace::place).toList());
    }

    @Test
    void 각_전략은_자기_추천방식을_type으로_알린다() {
        assertEquals(RecommendationType.LATEST, new LatestRecommendationStrategy(repository).type());
        assertEquals(RecommendationType.POPULAR, new PopularRecommendationStrategy(repository).type());
        assertEquals(RecommendationType.DISTANCE, new DistanceRecommendationStrategy(repository).type());
        assertEquals(RecommendationType.TAGS, new TagRecommendationStrategy(repository).type());
    }

    private static RecommendationContext context(RecommendationType type, int size, GeoPoint origin,
            List<String> tags) {
        return new RecommendationContext(type, size, origin, tags);
    }

    private static Place place(Long plSrl) {
        Place place = new Place(new PlaceRequest("장소" + plSrl, null, null, null, null, 37.0, 127.0));
        ReflectionTestUtils.setField(place, "plSrl", plSrl);
        return place;
    }
}
