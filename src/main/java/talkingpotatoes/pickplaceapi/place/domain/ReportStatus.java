package talkingpotatoes.pickplaceapi.place.domain;

/**
 * 장소 신고 처리 상태 (tb_place_report.report_sts, enum 이름 문자열로 저장)
 */
public enum ReportStatus {
    PENDING, // 접수 (처리 대기)
    RESOLVED, // 처리
    REJECTED // 반려
}
