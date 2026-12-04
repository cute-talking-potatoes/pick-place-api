package talkingpotatoes.pickplaceapi.user.dto;

import talkingpotatoes.pickplaceapi.user.domain.PreferredTransport;
import java.math.BigDecimal;
import java.util.List;

public record ProfileResponse(Long userSrl, String userId, String nickname, String email,
        boolean onboardingCompleted, PreferredTransport preferredTransport, String startPoint,
        String startCode, BigDecimal latitude, BigDecimal longitude, List<PreferenceRequest> preferences,
        ProfileImageResponse profileImage) {}
