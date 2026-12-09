package talkingpotatoes.pickplaceapi.user.dto;

import java.util.List;

public record OnboardingResponse(boolean onboardingCompleted, List<PreferenceRequest> preferences) {
}
