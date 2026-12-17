package talkingpotatoes.pickplaceapi.place.repository;

/**
 * 태그 기반 추천 순위 결과 (PlaceRecommendationRepository.findTagRanks)
 */
public record PlaceTagRank(
        Long plSrl, // 장소 NO
        long matchedTagCount, // 기준 태그와 겹친 태그 수
        long likeCount // 좋아요 수 (동점 정렬용)
) {
}
