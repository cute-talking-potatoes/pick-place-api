package talkingpotatoes.pickplaceapi.place.service.recommendation;

import talkingpotatoes.pickplaceapi.place.domain.entity.Place;

/**
 * 전략이 고른 장소와 추천 근거. 장소는 태그가 이미 로드된 상태여야 한다(마커 조립 시 N+1 방지).
 *
 * @param place           추천 장소
 * @param distanceKm      거리(km, DISTANCE만)
 * @param matchedTagCount 겹친 태그 수 (TAGS만)
 */
public record RecommendedPlace(
        Place place,
        Double distanceKm,
        Integer matchedTagCount
) {
    /** 근거 필드가 없는 추천 장소를 만든다. (LATEST·POPULAR) */
    public static RecommendedPlace of(Place place) {
        return new RecommendedPlace(place, null, null);
    }
}
