package talkingpotatoes.pickplaceapi.place.controller;

import static talkingpotatoes.pickplaceapi.global.api.SuccessCode.*;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;
import talkingpotatoes.pickplaceapi.global.api.ApiResponse;
import talkingpotatoes.pickplaceapi.place.dto.AdminReportPageResponse;
import talkingpotatoes.pickplaceapi.place.dto.AdminReportProcessRequest;
import talkingpotatoes.pickplaceapi.place.dto.AdminReportResponse;
import talkingpotatoes.pickplaceapi.place.dto.AdminReportSearchCondition;
import talkingpotatoes.pickplaceapi.place.service.AdminReportService;

/**
 * 관리자 신고 검토 컨트롤러. /api/admin/** 는 SecurityConfig가 ROLE_ADMIN만 허용한다.
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/admin/reports")
public class AdminReportController {

    private final AdminReportService adminReportService;

    /** 신고 목록을 status(기본 PENDING)·page(기본 0)·size(기본 20, 1~50)로 최신 신고순 조회한다. */
    @GetMapping
    public ResponseEntity<ApiResponse<AdminReportPageResponse>> findReports(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size
    ) {
        AdminReportSearchCondition condition = AdminReportSearchCondition.of(status, page, size);
        return ApiResponse.ok(SUC_ADMIN_REPORT_FIND, adminReportService.findReports(condition));
    }

    /** 신고 상세를 조회한다. (신고 접수 201의 Location이 가리키는 경로) */
    @GetMapping("/{plReportSrl}")
    public ResponseEntity<ApiResponse<AdminReportResponse>> findReport(@PathVariable Long plReportSrl) {
        return ApiResponse.ok(SUC_ADMIN_REPORT_DETAIL_FIND, adminReportService.findReport(plReportSrl));
    }

    /** PENDING 신고를 RESOLVED 또는 REJECTED로 처리한다. */
    @PatchMapping("/{plReportSrl}")
    public ResponseEntity<ApiResponse<AdminReportResponse>> processReport(
            @PathVariable Long plReportSrl,
            @RequestBody AdminReportProcessRequest request
    ) {
        return ApiResponse.ok(SUC_ADMIN_REPORT_PROCESS,
                adminReportService.processReport(plReportSrl, request.targetStatus()));
    }
}
