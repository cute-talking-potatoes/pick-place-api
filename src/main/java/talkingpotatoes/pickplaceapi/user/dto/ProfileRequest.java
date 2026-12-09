package talkingpotatoes.pickplaceapi.user.dto;

import java.math.BigDecimal;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import talkingpotatoes.pickplaceapi.user.domain.PreferredTransport;

public record ProfileRequest(
        @NotBlank @Size(max = 50) String nickname,
        PreferredTransport preferredTransport,
        @Size(max = 255) String startPoint,
        @Size(max = 10) String startCode,
        @DecimalMin("-90") @DecimalMax("90") @Digits(integer = 3, fraction = 7) BigDecimal latitude,
        @DecimalMin("-180") @DecimalMax("180") @Digits(integer = 3, fraction = 7) BigDecimal longitude,
        @NotNull @Size(max = 40) List<@NotNull @Valid PreferenceRequest> preferences) {
    public ProfileRequest {
        nickname = nickname == null ? null : nickname.trim();
        startPoint = startPoint == null ? null : startPoint.trim();
        startCode = startCode == null ? null : startCode.trim();
    }

    @AssertTrue(message = "위도와 경도는 함께 입력해 주세요.")
    public boolean isCoordinatePairValid() {
        return (latitude == null) == (longitude == null);
    }
}
