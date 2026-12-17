package talkingpotatoes.pickplaceapi.place.domain.entity;

import static org.junit.jupiter.api.Assertions.*;
import static talkingpotatoes.pickplaceapi.global.exception.ExceptionCode.*;

import java.time.LocalDateTime;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import talkingpotatoes.pickplaceapi.global.exception.PlaceException;
import talkingpotatoes.pickplaceapi.place.domain.ReportReason;
import talkingpotatoes.pickplaceapi.place.domain.ReportStatus;
import talkingpotatoes.pickplaceapi.place.dto.PlaceRequest;
import talkingpotatoes.pickplaceapi.user.domain.entity.User;

/**
 * 장소 신고 처리 상태 전이 단위 테스트
 */
@DisplayName("장소 신고 처리 상태 전이 단위 테스트")
class PlaceReportTest {

    @Test
    void PENDING_신고는_RESOLVED나_REJECTED로_처리된다() {
        PlaceReport resolved = newReport();
        PlaceReport rejected = newReport();

        resolved.process(ReportStatus.RESOLVED);
        rejected.process(ReportStatus.REJECTED);

        assertEquals(ReportStatus.RESOLVED, resolved.getReportStatus());
        assertEquals(ReportStatus.REJECTED, rejected.getReportStatus());
    }

    @Test
    void 이미_처리된_신고를_다시_처리하면_409_ERR_PLACE_REPORT_ALREADY_PROCESSED이고_상태가_그대로다() {
        PlaceReport report = newReport();
        report.process(ReportStatus.REJECTED);

        PlaceException same = assertThrows(PlaceException.class, () -> report.process(ReportStatus.REJECTED));
        PlaceException other = assertThrows(PlaceException.class, () -> report.process(ReportStatus.RESOLVED));

        assertEquals(ERR_PLACE_REPORT_ALREADY_PROCESSED.name(), same.getCode());
        assertEquals(ERR_PLACE_REPORT_ALREADY_PROCESSED.name(), other.getCode());
        assertEquals(409, ERR_PLACE_REPORT_ALREADY_PROCESSED.getStatus().value());
        assertEquals(ReportStatus.REJECTED, report.getReportStatus());
    }

    @Test
    void 처리결과로_PENDING이나_null은_받지않는다() {
        PlaceReport report = newReport();

        assertThrows(IllegalArgumentException.class, () -> report.process(ReportStatus.PENDING));
        assertThrows(IllegalArgumentException.class, () -> report.process(null));
        assertEquals(ReportStatus.PENDING, report.getReportStatus());
    }

    private PlaceReport newReport() {
        User reporter = User.createLocalUser("member", "member@example.com", "dummy-hash", "회원", LocalDateTime.now());
        Place place = new Place(new PlaceRequest("경복궁", null, null, null, null, 37.5786111111, 126.9772222222));
        return new PlaceReport(reporter, place, ReportReason.SPAM, null);
    }
}
