package talkingpotatoes.pickplaceapi.place.dto;

import java.util.List;

import talkingpotatoes.pickplaceapi.place.domain.RecommendationType;

/**
 * 추천 장소 목록 응답
 *
 * @param appliedSort 실제 적용된 추천 방식 (TAGS 기준 태그가 없어 POPULAR로 대체되면 POPULAR)
 * @param places      추천 순서대로 정렬된 장소
 */
public record PlaceRecommendationResponse(
        RecommendationType appliedSort,
        List<RecommendedPlaceResponse> places
) {
}
