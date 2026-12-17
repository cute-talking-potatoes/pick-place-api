package talkingpotatoes.pickplaceapi.place.service.recommendation;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import talkingpotatoes.pickplaceapi.global.exception.ExceptionCode;
import talkingpotatoes.pickplaceapi.global.exception.PlaceException;
import talkingpotatoes.pickplaceapi.global.security.UserInfoProvider;
import talkingpotatoes.pickplaceapi.place.domain.GeoPoint;
import talkingpotatoes.pickplaceapi.place.domain.PlaceTags;
import talkingpotatoes.pickplaceapi.place.domain.RecommendationType;
import talkingpotatoes.pickplaceapi.place.dto.PlaceRecommendationRequest;
import talkingpotatoes.pickplaceapi.user.domain.entity.Preference;
import talkingpotatoes.pickplaceapi.user.domain.entity.UserDetails;
import talkingpotatoes.pickplaceapi.user.domain.repository.UserDetailsRepository;

/**
 * 요청에서 전략이 쓸 기준값(좌표·태그)을 정한다. 요청 값 → 로그인 회원 프로필 순서로 찾는다.
 * 프로필은 요청 값이 없을 때만 읽는다(LATEST·POPULAR는 읽지 않음). 호출하는 쪽의 트랜잭션 안에서 실행된다.
 */
@Component
@RequiredArgsConstructor
public class RecommendationContextResolver {

    private final UserInfoProvider userInfoProvider;
    private final UserDetailsRepository userDetailsRepository;

    /** 추천 조건을 만든다. DISTANCE 기준 좌표가 없으면 400, TAGS 기준 태그가 없으면 POPULAR로 바꾼다. */
    public RecommendationContext resolve(PlaceRecommendationRequest request) {
        return switch (request.sort()) {
            case DISTANCE -> new RecommendationContext(
                    RecommendationType.DISTANCE, request.size(), resolveOrigin(request), List.of());
            case TAGS -> {
                List<String> tags = request.tags().isEmpty() ? profileTags() : request.tags();
                yield tags.isEmpty()
                        ? new RecommendationContext(RecommendationType.POPULAR, request.size(), null, List.of())
                        : new RecommendationContext(RecommendationType.TAGS, request.size(), null, tags);
            }
            default -> new RecommendationContext(request.sort(), request.size(), null, List.of());
        };
    }

    private GeoPoint resolveOrigin(PlaceRecommendationRequest request) {
        if (request.origin() != null) {
            return request.origin();
        }
        return currentUserDetails()
                .filter(details -> details.getLatitude() != null && details.getLongitude() != null)
                .map(details -> new GeoPoint(
                        details.getLatitude().doubleValue(), details.getLongitude().doubleValue()))
                .orElseThrow(() -> new PlaceException(ExceptionCode.ERR_PLACE_RECOMMENDATION_ORIGIN_REQUIRED));
    }

    /**
     * 온보딩 취향 값을 장소 태그 규칙으로 정규화한다. 규칙 위반 값(21자 이상, 쉼표 포함)은 건너뛴다.
     * 취향은 온보딩 검증으로 최대 40개라 개수는 자르지 않는다. 정렬해 쿼리 파라미터 순서를 고정한다.
     */
    private List<String> profileTags() {
        return currentUserDetails()
                .map(details -> details.getPreferences().stream()
                        .map(Preference::getValue)
                        .map(RecommendationContextResolver::normalizeOrNull)
                        .filter(Objects::nonNull)
                        .distinct()
                        .sorted()
                        .toList())
                .orElse(List.of());
    }

    private static String normalizeOrNull(String value) {
        try {
            List<String> normalized = PlaceTags.normalize(List.of(value));
            return normalized.isEmpty() ? null : normalized.get(0);
        } catch (PlaceException exception) {
            return null;
        }
    }

    private Optional<UserDetails> currentUserDetails() {
        return userDetailsRepository.findByUser_UserSrl(userInfoProvider.getUserSrl());
    }
}
