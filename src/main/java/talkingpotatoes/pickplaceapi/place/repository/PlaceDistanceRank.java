package talkingpotatoes.pickplaceapi.place.repository;

/**
 * 거리순 추천 순위 결과 (PlaceRecommendationRepository.findNearestRanks)
 */
public record PlaceDistanceRank(
        Long plSrl, // 장소 NO
        Double haversine // 하버사인 중간값 a (GeoPoint.kmFromHaversine로 km 변환)
) {
}
