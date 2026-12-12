package talkingpotatoes.pickplaceapi.place.dto;

import talkingpotatoes.pickplaceapi.global.exception.ExceptionCode;
import talkingpotatoes.pickplaceapi.global.exception.PlaceException;
import talkingpotatoes.pickplaceapi.place.domain.ReportStatus;

/**
 * 관리자 신고 처리 요청 (PATCH /api/admin/reports/{plReportSrl}). status는 RESOLVED 또는 REJECTED 이름 그대로만 받는다.
 * 문자열로 받아 직접 검증해 enum 순번·소문자·PENDING을 모두 같은 고정 메시지 400으로 막는다.
 */
public record AdminReportProcessRequest(
        String status // 처리 결과 (RESOLVED | REJECTED)
) {
    /** 처리 결과 상태로 바꾼다. 허용되지 않은 값이면 ERR_PLACE_INVALID_REPORT_PROCESS_STATUS. */
    public ReportStatus targetStatus() {
        if (ReportStatus.RESOLVED.name().equals(status)) {
            return ReportStatus.RESOLVED;
        }
        if (ReportStatus.REJECTED.name().equals(status)) {
            return ReportStatus.REJECTED;
        }
        throw new PlaceException(ExceptionCode.ERR_PLACE_INVALID_REPORT_PROCESS_STATUS);
    }
}
