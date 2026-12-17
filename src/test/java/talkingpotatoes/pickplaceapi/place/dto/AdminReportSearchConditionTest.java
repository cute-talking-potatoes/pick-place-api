package talkingpotatoes.pickplaceapi.place.dto;

import static org.junit.jupiter.api.Assertions.*;
import static talkingpotatoes.pickplaceapi.global.exception.ExceptionCode.ERR_PLACE_INVALID_PAGE;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import talkingpotatoes.pickplaceapi.global.exception.PlaceException;
import talkingpotatoes.pickplaceapi.place.domain.ReportStatus;

@DisplayName("관리자 신고 목록 조회 조건 테스트")
class AdminReportSearchConditionTest {

    @Test
    void 오프셋이_Integer_MAX_VALUE와_같으면_ERR_PLACE_INVALID_PAGE다() {
        // page + 1 이 int 범위를 넘으면 Page.hasNext()가 음수로 넘쳐 빈 목록에도 true가 되므로 막는다
        PlaceException exception = assertThrows(PlaceException.class,
                () -> AdminReportSearchCondition.of(null, Integer.MAX_VALUE, 1));

        assertEquals(ERR_PLACE_INVALID_PAGE.name(), exception.getCode());
        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatus());
    }

    @Test
    void 오프셋이_Integer_MAX_VALUE보다_작으면_허용한다() {
        assertEquals(new AdminReportSearchCondition(ReportStatus.PENDING, Integer.MAX_VALUE - 1, 1),
                AdminReportSearchCondition.of(null, Integer.MAX_VALUE - 1, 1));
        // 42949672 * 50 = 2147483600
        assertEquals(new AdminReportSearchCondition(ReportStatus.PENDING, 42949672, 50),
                AdminReportSearchCondition.of(null, 42949672, 50));
    }

    @Test
    void 오프셋이_Integer_MAX_VALUE를_넘으면_ERR_PLACE_INVALID_PAGE다() {
        PlaceException exception = assertThrows(PlaceException.class,
                () -> AdminReportSearchCondition.of(null, 42949673, 50));

        assertEquals(ERR_PLACE_INVALID_PAGE.name(), exception.getCode());
    }
}
