package talkingpotatoes.pickplaceapi.place.service;

import static talkingpotatoes.pickplaceapi.global.exception.ExceptionCode.*;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import talkingpotatoes.pickplaceapi.global.exception.PlaceException;
import talkingpotatoes.pickplaceapi.place.domain.ReportStatus;
import talkingpotatoes.pickplaceapi.place.domain.entity.PlaceReport;
import talkingpotatoes.pickplaceapi.place.dto.AdminReportPageResponse;
import talkingpotatoes.pickplaceapi.place.dto.AdminReportResponse;
import talkingpotatoes.pickplaceapi.place.dto.AdminReportSearchCondition;
import talkingpotatoes.pickplaceapi.place.repository.PlaceReportRepository;
import talkingpotatoes.pickplaceapi.place.repository.PlaceRepository;

/**
 * 관리자 신고 검토 서비스 (목록·상세·처리). 관리자 권한은 SecurityConfig의 /api/admin/** 규칙이 보장한다.
 */
@Service
@RequiredArgsConstructor
public class AdminReportService {

    private final PlaceReportRepository placeReportRepository;
    private final PlaceRepository placeRepository;

    /** 상태별 신고 목록을 최신 신고순 페이지로 조회한다. */
    @Transactional(readOnly = true)
    public AdminReportPageResponse findReports(AdminReportSearchCondition condition) {
        return AdminReportPageResponse.from(
                placeReportRepository.findPageByStatus(condition.status(), condition.pageable()));
    }

    /** 신고 상세를 조회한다. 숨김·삭제된 장소의 신고도 보인다. 없으면 404. */
    @Transactional(readOnly = true)
    public AdminReportResponse findReport(Long plReportSrl) {
        return placeReportRepository.findDetailById(plReportSrl)
                .map(AdminReportResponse::from)
                .orElseThrow(() -> new PlaceException(ERR_PLACE_REPORT_NOT_FOUND));
    }

    /**
     * PENDING 신고를 RESOLVED·REJECTED로 처리한다. 없으면 404, 이미 처리됐으면 409.
     * 숨김·삭제(AdminPlaceService)와 같은 '장소 → 신고' 순서로 락을 잡아 교착을 피하고,
     * 신고 행 쓰기 락 안에서 PENDING을 다시 확인해 다른 관리자·숨김의 일괄 처리와 결과가 섞이지 않게 한다.
     * 장소 상태는 거르지 않으므로 숨김·삭제된 장소에 남은 신고도 처리할 수 있다.
     */
    @Transactional
    public AdminReportResponse processReport(Long plReportSrl, ReportStatus result) {
        Long plSrl = placeReportRepository.findPlSrlById(plReportSrl)
                .orElseThrow(() -> new PlaceException(ERR_PLACE_REPORT_NOT_FOUND));
        // 공유 락: 숨김·삭제(쓰기 락)와는 직렬화되고, 같은 장소의 다른 신고 처리·신고 접수끼리는 서로 막지 않는다.
        // 신고 처리는 장소 행을 바꾸지 않으므로 쓰기 락이 필요 없다. 장소 행이 없어도 신고 처리는 계속한다.
        placeRepository.findByIdForShare(plSrl);
        PlaceReport report = placeReportRepository.findByIdForUpdate(plReportSrl)
                .orElseThrow(() -> new PlaceException(ERR_PLACE_REPORT_NOT_FOUND));
        report.process(result);
        return AdminReportResponse.from(report);
    }
}
