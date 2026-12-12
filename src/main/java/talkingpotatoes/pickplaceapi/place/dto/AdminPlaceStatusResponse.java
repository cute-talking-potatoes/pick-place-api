package talkingpotatoes.pickplaceapi.place.dto;

import talkingpotatoes.pickplaceapi.global.domain.ActiveStatus;

/**
 * 관리자 장소 상태 변경(숨김·복구·정책 위반 삭제) 응답
 */
public record AdminPlaceStatusResponse(
        Long plSrl, // 장소 NO
        ActiveStatus plSts, // 변경 후 노출 상태
        int resolvedReportCount // 이번 요청으로 자동 RESOLVED된 PENDING 신고 수
) {
}
