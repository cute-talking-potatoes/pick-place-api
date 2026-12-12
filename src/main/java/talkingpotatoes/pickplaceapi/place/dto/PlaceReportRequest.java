package talkingpotatoes.pickplaceapi.place.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import talkingpotatoes.pickplaceapi.place.domain.ReportReason;
import talkingpotatoes.pickplaceapi.place.domain.entity.PlaceReport;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.annotation.JsonDeserialize;

/**
 * 장소 신고 요청
 * <pre>
 *  - reason은 enum 이름 문자열만 받는다. 숫자·숫자 문자열(enum 순번)은 400이다.
 *  - detail은 앞뒤 공백을 제거한 뒤 코드 포인트 수로 길이를 검증한다. 공백만 있으면 null로 본다.
 *  - 검증 메시지는 입력값을 담지 않는 고정 문구다.
 * </pre>
 */
public record PlaceReportRequest(
        @NotNull(message = "신고 사유를 선택해 주세요.")
        @JsonDeserialize(using = ReasonNameDeserializer.class)
        ReportReason reason, // 신고 사유 (필수)

        String detail // 신고 상세 (선택)
) {
    /** detail을 trim해 저장·검증 기준을 맞춘다. */
    public PlaceReportRequest {
        detail = (detail == null || detail.isBlank()) ? null : detail.strip();
    }

    /** detail 길이를 MySQL VARCHAR와 같은 문자(코드 포인트) 수로 검증한다. @Size는 UTF-16 길이라 이모지를 2자로 센다. */
    @AssertTrue(message = "신고 상세 내용은 500자 이하로 입력해 주세요.")
    public boolean isDetailLengthValid() {
        return detail == null || detail.codePointCount(0, detail.length()) <= PlaceReport.MAX_DETAIL_LENGTH;
    }

    /** 신고 사유를 enum 이름 문자열로만 읽는다. Jackson 기본값은 순번(2, "2")도 받으므로 이 필드에서만 막는다. */
    static final class ReasonNameDeserializer extends ValueDeserializer<ReportReason> {

        @Override
        public ReportReason deserialize(JsonParser parser, DeserializationContext context) {
            if (parser.currentToken() == JsonToken.VALUE_STRING) {
                String name = parser.getString();
                for (ReportReason reason : ReportReason.values()) {
                    if (reason.name().equals(name)) {
                        return reason;
                    }
                }
            }
            // 입력값을 메시지에 넣지 않는다. 전역 핸들러가 공통 400 문구로 바꾼다.
            return context.reportInputMismatch(ReportReason.class, "허용되지 않은 신고 사유입니다.");
        }
    }
}
