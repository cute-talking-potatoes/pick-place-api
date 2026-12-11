package talkingpotatoes.pickplaceapi.place.service.recommendation;

import java.util.List;

import talkingpotatoes.pickplaceapi.place.domain.GeoPoint;
import talkingpotatoes.pickplaceapi.place.domain.RecommendationType;

/**
 * 기준값(좌표·태그)까지 결정된 추천 조건. RecommendationContextResolver가 만들고 전략이 받는다.
 *
 * @param type   실제 적용할 추천 방식
 * @param size   최대 개수
 * @param origin 기준 좌표 (DISTANCE일 때만 값이 있다)
 * @param tags   기준 태그 (TAGS일 때만 값이 있다)
 */
public record RecommendationContext(
        RecommendationType type,
        int size,
        GeoPoint origin,
        List<String> tags
) {
}
