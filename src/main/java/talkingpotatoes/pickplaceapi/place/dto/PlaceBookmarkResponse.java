package talkingpotatoes.pickplaceapi.place.dto;

/**
 * 장소 북마크·북마크 취소 응답
 */
public record PlaceBookmarkResponse(
        boolean bookmarked // 현재 사용자가 북마크한 상태인지
) {
}
