package talkingpotatoes.pickplaceapi.place.dto;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import talkingpotatoes.pickplaceapi.global.exception.ExceptionCode;
import talkingpotatoes.pickplaceapi.global.exception.PlaceException;
import talkingpotatoes.pickplaceapi.place.domain.ReportStatus;

/**
 * 관리자 신고 목록 조회 조건 (GET /api/admin/reports 의 status, page, size). 값은 of()에서 검증한다.
 *
 * @param status 조회할 처리 상태 (기본 PENDING)
 * @param page   페이지 번호 (기본 0, 0 이상)
 * @param size   페이지 크기 (기본 20, 1~50)
 */
public record AdminReportSearchCondition(
        ReportStatus status,
        int page,
        int size
) {
    public static final int DEFAULT_SIZE = 20;
    public static final int MAX_SIZE = 50;

    /** 쿼리 파라미터를 검증해 조건을 만든다. 상태는 대소문자·앞뒤 공백을 무시하고, 잘못된 값은 고정 메시지 400이다. */
    public static AdminReportSearchCondition of(String status, Integer page, Integer size) {
        int validPage = page == null ? 0 : page;
        int validSize = size == null ? DEFAULT_SIZE : size;
        if (validPage < 0 || validSize < 1 || validSize > MAX_SIZE) {
            throw new PlaceException(ExceptionCode.ERR_PLACE_INVALID_PAGE);
        }
        // Spring Data JPA는 int 범위를 넘는 오프셋에 InvalidDataAccessApiUsageException(500)을 던지므로 미리 400으로 막는다.
        // 같은 값(page=Integer.MAX_VALUE, size=1)도 Page.hasNext()의 page + 1 이 음수로 넘쳐 빈 목록에 true가 되므로 막는다.
        if ((long)validPage * validSize >= Integer.MAX_VALUE) {
            throw new PlaceException(ExceptionCode.ERR_PLACE_INVALID_PAGE);
        }
        return new AdminReportSearchCondition(parseStatus(status), validPage, validSize);
    }

    /** 목록 쿼리용 페이지 요청. 정렬은 쿼리의 ORDER BY(pl_report_srl 내림차순)가 맡는다. */
    public Pageable pageable() {
        return PageRequest.of(page, size);
    }

    private static ReportStatus parseStatus(String raw) {
        if (raw == null || raw.isBlank()) {
            return ReportStatus.PENDING;
        }
        String value = raw.strip();
        for (ReportStatus candidate : ReportStatus.values()) {
            if (candidate.name().equalsIgnoreCase(value)) {
                return candidate;
            }
        }
        throw new PlaceException(ExceptionCode.ERR_PLACE_INVALID_REPORT_STATUS);
    }
}
