package talkingpotatoes.pickplaceapi.user.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.List;

public record OnboardingRequest(@NotNull @Size(min = 3, max = 40) List<@NotNull @Valid PreferenceRequest> preferences) {}
