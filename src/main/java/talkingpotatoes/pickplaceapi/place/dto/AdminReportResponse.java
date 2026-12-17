package talkingpotatoes.pickplaceapi.place.dto;

import java.time.LocalDateTime;

import talkingpotatoes.pickplaceapi.global.domain.ActiveStatus;
import talkingpotatoes.pickplaceapi.place.domain.ReportReason;
import talkingpotatoes.pickplaceapi.place.domain.ReportStatus;
import talkingpotatoes.pickplaceapi.place.domain.entity.PlaceReport;

/**
 * 관리자 신고 목록·상세 항목 응답
 */
public record AdminReportResponse(
        Long plReportSrl, // 신고 NO
        Long plSrl, // 신고 대상 장소 NO
        String plNm, // 장소 이름
        ActiveStatus plSts, // 장소 노출 상태
        String reporterUserId, // 신고한 회원 아이디
        ReportReason reason, // 신고 사유
        String detail, // 신고 상세
        ReportStatus status, // 처리 상태
        LocalDateTime createdAt // 신고 일시
) {
    /** 신고 엔티티에서 응답을 만든다. 장소·신고자는 호출하는 쪽에서 함께 읽어 둔다(fetch join 또는 같은 트랜잭션). */
    public static AdminReportResponse from(PlaceReport report) {
        return new AdminReportResponse(
                report.getPlReportSrl(),
                report.getPlace().getPlSrl(),
                report.getPlace().getPlNm(),
                report.getPlace().getPlSts(),
                report.getReporter().getUserId(),
                report.getReportReason(),
                report.getReportDetail(),
                report.getReportStatus(),
                report.getCreatedAt()
        );
    }
}
