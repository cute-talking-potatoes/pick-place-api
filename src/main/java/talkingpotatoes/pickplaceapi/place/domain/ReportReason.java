package talkingpotatoes.pickplaceapi.place.domain;

/**
 * 장소 신고 사유 (tb_place_report.report_reason, enum 이름 문자열로 저장)
 */
public enum ReportReason {
    INAPPROPRIATE, // 부적절한 내용
    WRONG_LOCATION, // 잘못된 위치
    SPAM, // 스팸·광고
    COPYRIGHT, // 저작권 침해
    ETC // 기타
}
