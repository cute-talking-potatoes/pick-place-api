package talkingpotatoes.pickplaceapi.user.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import talkingpotatoes.pickplaceapi.user.domain.PreferredTransport;
import java.math.BigDecimal;
import java.util.List;

public record ProfileRequest(
        @NotBlank @Size(max = 50) String nickname,
        PreferredTransport preferredTransport,
        @Size(max = 255) String startPoint,
        @Size(max = 10) String startCode,
        @DecimalMin("-90") @DecimalMax("90") @Digits(integer = 3, fraction = 7) BigDecimal latitude,
        @DecimalMin("-180") @DecimalMax("180") @Digits(integer = 3, fraction = 7) BigDecimal longitude,
        @NotNull @Size(max = 40) List<@NotNull @Valid PreferenceRequest> preferences) {
    @AssertTrue(message = "위도와 경도는 함께 입력해 주세요.")
    public boolean isCoordinatePairValid() { return (latitude == null) == (longitude == null); }
}
