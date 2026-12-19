package talkingpotatoes.pickplaceapi.place.dto;

import java.time.LocalDateTime;

/**
 * 장소 후기 목록의 공개 필드.
 * 로그인 아이디·감사 주체(createdBy/updatedBy)는 반환하지 않는다.
 */
public record PlaceReviewResponse(
        Long plReviewSrl,
        String nickname,
        String plReviewCont,
        Double plReviewRating,
        LocalDateTime plVisitedAt,
        LocalDateTime createdAt
) {
}
