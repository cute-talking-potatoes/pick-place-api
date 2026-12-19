package talkingpotatoes.pickplaceapi.place.dto;

import java.util.List;

/** 추천 후보가 없을 때는 원인을 reason으로 구분한다. */
public record PlaceRecommendationResponse(
        List<PlaceRecommendationItemResponse> items,
        PlaceRecommendationReason reason
) {
}
