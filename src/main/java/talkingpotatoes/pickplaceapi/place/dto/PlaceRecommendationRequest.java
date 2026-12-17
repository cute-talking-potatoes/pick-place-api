package talkingpotatoes.pickplaceapi.place.dto;

import java.util.List;

import talkingpotatoes.pickplaceapi.global.exception.ExceptionCode;
import talkingpotatoes.pickplaceapi.global.exception.PlaceException;
import talkingpotatoes.pickplaceapi.place.domain.GeoPoint;
import talkingpotatoes.pickplaceapi.place.domain.PlaceTags;
import talkingpotatoes.pickplaceapi.place.domain.RecommendationType;

/**
 * 추천 장소 목록 요청 (GET /api/places/recommendations 의 sort, size, lat, lng, tags). 값은 of()에서 검증·정규화한다.
 *
 * @param sort   요청한 추천 방식 (기본 LATEST)
 * @param size   돌려줄 최대 개수 (기본 20, 1~50)
 * @param origin 요청 기준 좌표 (없으면 null)
 * @param tags   정규화된 요청 태그 (없으면 빈 목록)
 */
public record PlaceRecommendationRequest(
        RecommendationType sort,
        int size,
        GeoPoint origin,
        List<String> tags
) {
    public static final int DEFAULT_SIZE = 20;
    public static final int MIN_SIZE = 1;
    public static final int MAX_SIZE = 50;

    /** 쿼리 파라미터를 검증해 요청을 만든다. 정렬과 관계없이 들어온 값은 모두 검증한다. */
    public static PlaceRecommendationRequest of(String sort, Integer size, Double lat, Double lng, List<String> tags) {
        RecommendationType type = RecommendationType.from(sort);
        int validSize = size == null ? DEFAULT_SIZE : size;
        if (validSize < MIN_SIZE || validSize > MAX_SIZE) {
            throw new PlaceException(ExceptionCode.ERR_PLACE_INVALID_RECOMMENDATION_SIZE);
        }
        GeoPoint origin = GeoPoint.ofNullable(lat, lng);
        List<String> normalizedTags = PlaceTags.normalize(tags);
        return new PlaceRecommendationRequest(type, validSize, origin,
                normalizedTags == null ? List.of() : normalizedTags);
    }
}
