package talkingpotatoes.pickplaceapi.place.service.recommendation;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import talkingpotatoes.pickplaceapi.place.domain.GeoPoint;
import talkingpotatoes.pickplaceapi.place.domain.RecommendationType;
import talkingpotatoes.pickplaceapi.place.repository.PlaceDistanceRank;
import talkingpotatoes.pickplaceapi.place.repository.PlaceRecommendationRepository;

/**
 * 기준 좌표에서 가까운 순 추천. 하버사인 정렬은 DB(JPQL 수학 함수)가 하고 km 변환은 GeoPoint가 한다.
 * 기준 좌표는 RecommendationContextResolver가 반드시 채워서 넘긴다.
 */
@Component
@RequiredArgsConstructor
public class DistanceRecommendationStrategy implements PlaceRecommendationStrategy {

    private final PlaceRecommendationRepository repository;

    @Override
    public RecommendationType type() {
        return RecommendationType.DISTANCE;
    }

    @Override
    public List<RecommendedPlace> recommend(RecommendationContext context) {
        GeoPoint origin = context.origin();
        double cosLat = Math.cos(Math.toRadians(origin.latitude()));
        List<PlaceDistanceRank> ranks = repository.findNearestRanks(
                origin.latitude(), origin.longitude(), cosLat, RankedPlaces.top(context.size()));
        Map<Long, Double> haversineMap = ranks.stream()
                .collect(Collectors.toMap(PlaceDistanceRank::plSrl, PlaceDistanceRank::haversine));
        List<Long> plSrls = ranks.stream().map(PlaceDistanceRank::plSrl).toList();
        return RankedPlaces.load(repository, plSrls).stream()
                .map(place -> new RecommendedPlace(
                        place, GeoPoint.kmFromHaversine(haversineMap.get(place.getPlSrl())), null))
                .toList();
    }
}
