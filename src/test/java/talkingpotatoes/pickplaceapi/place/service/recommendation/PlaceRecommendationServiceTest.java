package talkingpotatoes.pickplaceapi.place.service.recommendation;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.BDDMockito.*;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import talkingpotatoes.pickplaceapi.place.domain.RecommendationType;
import talkingpotatoes.pickplaceapi.place.domain.entity.Place;
import talkingpotatoes.pickplaceapi.place.dto.PlaceMarkerResponse;
import talkingpotatoes.pickplaceapi.place.dto.PlaceRecommendationRequest;
import talkingpotatoes.pickplaceapi.place.dto.PlaceRecommendationResponse;
import talkingpotatoes.pickplaceapi.place.dto.PlaceRequest;
import talkingpotatoes.pickplaceapi.place.service.PlaceMarkerAssembler;

/**
 * 추천 서비스의 전략 선택·응답 조립 단위 테스트
 */
@DisplayName("추천 서비스 전략 선택 테스트")
@ExtendWith(MockitoExtension.class)
class PlaceRecommendationServiceTest {

    @Mock
    private RecommendationContextResolver resolver;
    @Mock
    private PlaceMarkerAssembler placeMarkerAssembler;

    @Test
    void 결정된_추천방식의_전략을_골라_마커와_근거를_순서대로_합치고_적용된방식을_돌려준다() {
        // Given - TAGS를 요청했지만 기준 태그가 없어 POPULAR로 대체된 상황
        PlaceRecommendationRequest request = PlaceRecommendationRequest.of("tags", 2, null, null, null);
        RecommendationContext context = new RecommendationContext(RecommendationType.POPULAR, 2, null, List.of());
        given(resolver.resolve(request)).willReturn(context);
        Place first = place(9L);
        Place second = place(3L);
        FixedStrategy popular = new FixedStrategy(RecommendationType.POPULAR,
                List.of(new RecommendedPlace(first, null, null), new RecommendedPlace(second, null, null)));
        FixedStrategy tags = new FixedStrategy(RecommendationType.TAGS, List.of());
        given(placeMarkerAssembler.toMarkers(List.of(first, second)))
                .willReturn(List.of(new PlaceMarkerResponse(first), new PlaceMarkerResponse(second)));
        PlaceRecommendationService service = service(List.of(latest(), popular, distance(), tags));

        // When
        PlaceRecommendationResponse response = service.recommend(request);

        // Then
        assertEquals(RecommendationType.POPULAR, response.appliedSort());
        assertEquals(List.of(9L, 3L), response.places().stream().map(p -> p.place().plSrl()).toList());
        assertSame(context, popular.received);
        assertNull(tags.received);
    }

    @Test
    void 근거필드는_전략이_채운값을_그대로_싣는다() {
        // Given
        PlaceRecommendationRequest request = PlaceRecommendationRequest.of("distance", 1, 37.0, 127.0, null);
        RecommendationContext context = new RecommendationContext(RecommendationType.DISTANCE, 1, null, List.of());
        given(resolver.resolve(request)).willReturn(context);
        Place place = place(1L);
        FixedStrategy distance = new FixedStrategy(RecommendationType.DISTANCE,
                List.of(new RecommendedPlace(place, 1.234, null)));
        given(placeMarkerAssembler.toMarkers(List.of(place))).willReturn(List.of(new PlaceMarkerResponse(place)));

        // When
        PlaceRecommendationResponse response = service(
                List.of(latest(), popular(), distance, new FixedStrategy(RecommendationType.TAGS, List.of())))
                .recommend(request);

        // Then
        assertEquals(1.234, response.places().get(0).distanceKm());
        assertNull(response.places().get(0).matchedTagCount());
    }

    @Test
    void 결과가_없으면_빈목록이다() {
        // Given
        PlaceRecommendationRequest request = PlaceRecommendationRequest.of(null, null, null, null, null);
        given(resolver.resolve(request))
                .willReturn(new RecommendationContext(RecommendationType.LATEST, 20, null, List.of()));
        given(placeMarkerAssembler.toMarkers(List.of())).willReturn(List.of());

        // When
        PlaceRecommendationResponse response = service(
                List.of(latest(), popular(), distance(), new FixedStrategy(RecommendationType.TAGS, List.of())))
                .recommend(request);

        // Then
        assertEquals(RecommendationType.LATEST, response.appliedSort());
        assertEquals(List.of(), response.places());
    }

    @Test
    void 같은_추천방식의_전략이_둘이면_시작할때_실패한다() {
        // When & Then
        assertThrows(IllegalStateException.class, () -> service(List.of(latest(), latest(), popular(), distance(),
                new FixedStrategy(RecommendationType.TAGS, List.of()))));
    }

    @Test
    void 전략이_없는_추천방식이_있으면_시작할때_실패한다() {
        // When & Then
        assertThrows(IllegalStateException.class, () -> service(List.of(latest(), popular(), distance())));
    }

    private PlaceRecommendationService service(List<PlaceRecommendationStrategy> strategies) {
        return new PlaceRecommendationService(resolver, placeMarkerAssembler, strategies);
    }

    private static FixedStrategy latest() {
        return new FixedStrategy(RecommendationType.LATEST, List.of());
    }

    private static FixedStrategy popular() {
        return new FixedStrategy(RecommendationType.POPULAR, List.of());
    }

    private static FixedStrategy distance() {
        return new FixedStrategy(RecommendationType.DISTANCE, List.of());
    }

    private static Place place(Long plSrl) {
        Place place = new Place(new PlaceRequest("장소" + plSrl, null, null, null, null, 37.0, 127.0));
        ReflectionTestUtils.setField(place, "plSrl", plSrl);
        return place;
    }

    /** 정해진 결과를 돌려주고 받은 기준을 기록하는 테스트용 전략. */
    private static final class FixedStrategy implements PlaceRecommendationStrategy {

        private final RecommendationType type;
        private final List<RecommendedPlace> result;
        private RecommendationContext received;

        private FixedStrategy(RecommendationType type, List<RecommendedPlace> result) {
            this.type = type;
            this.result = result;
        }

        @Override
        public RecommendationType type() {
            return type;
        }

        @Override
        public List<RecommendedPlace> recommend(RecommendationContext context) {
            this.received = context;
            return result;
        }
    }
}
