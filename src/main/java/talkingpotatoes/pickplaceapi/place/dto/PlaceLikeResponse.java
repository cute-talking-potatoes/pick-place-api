package talkingpotatoes.pickplaceapi.place.dto;

/**
 * 장소 좋아요·좋아요 취소 응답
 */
public record PlaceLikeResponse(
        boolean liked, // 현재 사용자가 좋아요한 상태인지
        long likeCount // 장소의 전체 좋아요 수
) {
}
