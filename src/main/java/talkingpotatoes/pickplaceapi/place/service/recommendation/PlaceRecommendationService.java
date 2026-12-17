package talkingpotatoes.pickplaceapi.place.service.recommendation;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import talkingpotatoes.pickplaceapi.place.domain.RecommendationType;
import talkingpotatoes.pickplaceapi.place.dto.PlaceMarkerResponse;
import talkingpotatoes.pickplaceapi.place.dto.PlaceRecommendationRequest;
import talkingpotatoes.pickplaceapi.place.dto.PlaceRecommendationResponse;
import talkingpotatoes.pickplaceapi.place.dto.RecommendedPlaceResponse;
import talkingpotatoes.pickplaceapi.place.service.PlaceMarkerAssembler;

/**
 * 추천 장소 목록 서비스. 기준값 결정(Resolver) → 방식별 전략 선택 → 마커 조립(PlaceMarkerAssembler)을 잇는다.
 * 지도·등록 흐름(PlaceService)과 분리해 추천 방식이 바뀌어도 그쪽 코드에 닿지 않게 한다.
 */
@Service
public class PlaceRecommendationService {

    private final RecommendationContextResolver contextResolver;
    private final PlaceMarkerAssembler placeMarkerAssembler;
    private final Map<RecommendationType, PlaceRecommendationStrategy> strategies;

    /** 등록된 전략 빈을 방식별 맵으로 만든다. 방식이 겹치거나 빠지면 애플리케이션 시작 시 실패한다. */
    public PlaceRecommendationService(
            RecommendationContextResolver contextResolver,
            PlaceMarkerAssembler placeMarkerAssembler,
            List<PlaceRecommendationStrategy> strategyBeans
    ) {
        this.contextResolver = contextResolver;
        this.placeMarkerAssembler = placeMarkerAssembler;
        Map<RecommendationType, PlaceRecommendationStrategy> map = new EnumMap<>(RecommendationType.class);
        for (PlaceRecommendationStrategy strategy : strategyBeans) {
            if (map.putIfAbsent(strategy.type(), strategy) != null) {
                throw new IllegalStateException("추천 방식 " + strategy.type() + "의 전략이 둘 이상입니다.");
            }
        }
        for (RecommendationType type : RecommendationType.values()) {
            if (!map.containsKey(type)) {
                throw new IllegalStateException("추천 방식 " + type + "의 전략이 없습니다.");
            }
        }
        this.strategies = map;
    }

    /**
     * 추천 장소를 순서대로 조회한다. 읽기 전용 트랜잭션 하나에서 순위·장소·사진·좋아요 수를 읽어
     * (MySQL REPEATABLE READ의 같은 스냅샷) 순위와 응답의 likeCount가 어긋나지 않게 한다.
     */
    @Transactional(readOnly = true)
    public PlaceRecommendationResponse recommend(PlaceRecommendationRequest request) {
        RecommendationContext context = contextResolver.resolve(request);
        List<RecommendedPlace> recommended = strategies.get(context.type()).recommend(context);
        List<PlaceMarkerResponse> markers = placeMarkerAssembler.toMarkers(
                recommended.stream().map(RecommendedPlace::place).toList());

        List<RecommendedPlaceResponse> places = new ArrayList<>(recommended.size());
        for (int i = 0; i < recommended.size(); i++) {
            RecommendedPlace item = recommended.get(i);
            places.add(new RecommendedPlaceResponse(markers.get(i), item.distanceKm(), item.matchedTagCount()));
        }
        return new PlaceRecommendationResponse(context.type(), places);
    }
}
