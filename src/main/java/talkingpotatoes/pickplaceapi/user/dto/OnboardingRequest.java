package talkingpotatoes.pickplaceapi.user.dto;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record OnboardingRequest(
        @NotNull @Size(min = 3, max = 40) List<@NotNull @Valid PreferenceRequest> preferences
) {
}
