package talkingpotatoes.pickplaceapi.place.dto;

import java.util.List;

import org.springframework.data.domain.Page;

import talkingpotatoes.pickplaceapi.place.domain.entity.PlaceReport;

/**
 * 관리자 신고 목록 응답 (항목 + 페이지 정보). Spring Page를 그대로 직렬화하지 않고 필요한 값만 내린다.
 */
public record AdminReportPageResponse(
        List<AdminReportResponse> reports, // 신고 목록 (최신 신고순)
        int page, // 현재 페이지 (0부터)
        int size, // 페이지 크기
        long totalElements, // 전체 신고 수
        int totalPages, // 전체 페이지 수
        boolean hasNext // 다음 페이지 존재 여부
) {
    /** 신고 페이지를 응답으로 바꾼다. */
    public static AdminReportPageResponse from(Page<PlaceReport> page) {
        return new AdminReportPageResponse(
                page.getContent().stream().map(AdminReportResponse::from).toList(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages(),
                page.hasNext()
        );
    }
}
