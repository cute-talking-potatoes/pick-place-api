package talkingpotatoes.pickplaceapi.place.repository;

/**
 * 장소별 좋아요 수 집계 결과 (PlaceLikeRepository.countByPlaces)
 */
public record PlaceLikeCount(
        Long plSrl, // 장소 NO
        long likeCount // 좋아요 수
) {
}
