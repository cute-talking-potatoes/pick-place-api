package talkingpotatoes.pickplaceapi.place.domain;

import talkingpotatoes.pickplaceapi.global.exception.ExceptionCode;
import talkingpotatoes.pickplaceapi.global.exception.PlaceException;

/**
 * 추천 방식. 값마다 PlaceRecommendationStrategy 빈이 하나씩 있어야 한다(새 방식은 값 + 빈 하나로 추가).
 */
public enum RecommendationType {
    LATEST, // 등록 최신순
    POPULAR, // 좋아요 수 내림차순
    DISTANCE, // 기준 좌표에서 가까운 순
    TAGS; // 기준 태그와 겹치는 개수 내림차순

    public static final RecommendationType DEFAULT = LATEST;

    /** 요청 문자열을 대소문자·앞뒤 공백 무시로 바꾼다. 없거나 빈 값이면 기본값, 모르는 값이면 ERR_PLACE_INVALID_RECOMMENDATION_SORT. */
    public static RecommendationType from(String raw) {
        if (raw == null || raw.isBlank()) {
            return DEFAULT;
        }
        String value = raw.strip();
        for (RecommendationType type : values()) {
            if (type.name().equalsIgnoreCase(value)) {
                return type;
            }
        }
        throw new PlaceException(ExceptionCode.ERR_PLACE_INVALID_RECOMMENDATION_SORT);
    }
}
