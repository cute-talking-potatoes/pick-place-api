package talkingpotatoes.pickplaceapi.user.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import talkingpotatoes.pickplaceapi.file.domain.entity.File;
import talkingpotatoes.pickplaceapi.file.repository.UserFileRepository;
import talkingpotatoes.pickplaceapi.global.exception.AuthException;
import talkingpotatoes.pickplaceapi.global.exception.PickPlaceException;
import talkingpotatoes.pickplaceapi.global.security.UserInfoProvider;
import talkingpotatoes.pickplaceapi.user.domain.PreferenceCategory;
import talkingpotatoes.pickplaceapi.user.domain.entity.Preference;
import talkingpotatoes.pickplaceapi.user.domain.entity.User;
import talkingpotatoes.pickplaceapi.user.domain.entity.UserDetails;
import talkingpotatoes.pickplaceapi.user.domain.repository.UserDetailsRepository;
import talkingpotatoes.pickplaceapi.user.domain.repository.UserRepository;
import talkingpotatoes.pickplaceapi.user.dto.*;
import java.util.*;
import static talkingpotatoes.pickplaceapi.global.exception.ExceptionCode.*;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ProfileService {
    private static final Set<String> IMAGE_EXTENSIONS = Set.of("jpg", "jpeg", "png", "gif", "webp");
    private final jakarta.persistence.EntityManager entityManager;
    private final UserInfoProvider userInfoProvider;
    private final UserRepository userRepository;
    private final UserDetailsRepository detailsRepository;
    private final UserFileRepository userFileRepository;

    public ProfileResponse profile() {
        User user = userInfoProvider.getUser();
        return response(user, details(user));
    }

    public OnboardingResponse onboarding() {
        User user = userInfoProvider.getUser();
        return new OnboardingResponse(user.isOnboardingCompleted(), preferences(details(user)));
    }

    @Transactional
    public OnboardingResponse completeOnboarding(OnboardingRequest request) {
        Set<Preference> preferences = validatePreferences(request.preferences(), true);
        User user = lockedUser();
        UserDetails details = writableDetails(user);
        details.replacePreferences(preferences);
        user.completeOnboarding();
        return new OnboardingResponse(true, preferences(details));
    }

    @Transactional
    public ProfileResponse update(ProfileRequest request) {
        User user = lockedUser();
        Set<Preference> preferences = validatePreferences(request.preferences(), user.isOnboardingCompleted());
        if (!request.isCoordinatePairValid()) {
            throw new IllegalArgumentException("위도와 경도는 함께 입력해 주세요.");
        }
        UserDetails details = writableDetails(user);
        user.changeNickname(request.nickname().trim());
        details.update(request.preferredTransport(), trim(request.startPoint()), trim(request.startCode()),
                request.latitude(), request.longitude());
        details.replacePreferences(preferences);
        return response(user, details);
    }

    public List<ProfileImageResponse> images() {
        User user = userInfoProvider.getUser();
        return userFileRepository.findByUser_UserSrlOrderByUserFileSrlDesc(user.getUserSrl()).stream()
                .map(mapping -> mapping.getFile())
                .filter(file -> ownedImage(file, user))
                .map(ProfileImageResponse::from).toList();
    }

    @Transactional
    public ProfileImageResponse changeImage(Long fileSrl) {
        User user = lockedUser();
        File file = userFileRepository.findByFile_FileSrlAndUser_UserSrl(fileSrl, user.getUserSrl())
                .map(mapping -> mapping.getFile())
                .filter(value -> value.getUser().getUserSrl().equals(user.getUserSrl()))
                .orElseThrow(() -> new PickPlaceException(ERR_USER_IMAGE_NOT_FOUND));
        if (!image(file)) throw new PickPlaceException(ERR_USER_INVALID_IMAGE);
        writableDetails(user).changeProfileImage(fileSrl);
        return ProfileImageResponse.from(file);
    }

    @Transactional
    public void removeImage() {
        User user = lockedUser();
        detailsRepository.findByUser_UserSrl(user.getUserSrl()).ifPresent(details -> details.changeProfileImage(null));
    }

    private User lockedUser() {
        // 상세 행이 없는 최초 요청도 동일한 회원 행을 잠가 중복 생성과 취향 덮어쓰기를 직렬화한다.
        Long id = userInfoProvider.getUser().getUserSrl();
        User user = userRepository.findForUpdateById(id).orElseThrow(() -> new AuthException(ERR_AUTH_USER_NOT_FOUND));
        // 인증 조회로 이미 관리 중인 엔티티도 잠금 대기 후 최신 완료 상태를 읽어야 한다.
        entityManager.refresh(user);
        return user;
    }

    private UserDetails details(User user) {
        // GET은 DB에 기본 행을 만들지 않는다. 기존 회원도 빈 프로필로 조회할 수 있다.
        return detailsRepository.findByUser_UserSrl(user.getUserSrl()).orElseGet(() -> UserDetails.create(user));
    }

    private UserDetails writableDetails(User user) {
        return detailsRepository.findByUser_UserSrl(user.getUserSrl())
                .orElseGet(() -> detailsRepository.save(UserDetails.create(user)));
    }

    private Set<Preference> validatePreferences(List<PreferenceRequest> requests, boolean requireOnboarding) {
        if (requests == null || requests.size() > 40) throw new PickPlaceException(ERR_USER_INVALID_PREFERENCE);
        Set<Preference> values = new LinkedHashSet<>();
        for (PreferenceRequest request : requests) {
            if (request == null || !values.add(new Preference(request.category(), request.value()))) {
                throw new PickPlaceException(ERR_USER_INVALID_PREFERENCE);
            }
        }
        if (requireOnboarding) {
            Set<PreferenceCategory> categories = new HashSet<>();
            values.forEach(value -> categories.add(value.getCategory()));
            if (!categories.containsAll(Set.of(PreferenceCategory.BACKGROUND, PreferenceCategory.TIME_SLOT, PreferenceCategory.STYLE))) {
                throw new PickPlaceException(ERR_USER_INVALID_PREFERENCE);
            }
        }
        return values;
    }

    private ProfileResponse response(User user, UserDetails details) {
        ProfileImageResponse image = details.getProfileFileSrl() == null ? null : userFileRepository
                .findByFile_FileSrlAndUser_UserSrl(details.getProfileFileSrl(), user.getUserSrl())
                .map(mapping -> mapping.getFile()).filter(file -> ownedImage(file, user))
                .map(ProfileImageResponse::from).orElse(null);
        return new ProfileResponse(user.getUserSrl(), user.getUserId(), user.getNickname(), user.getEmail(),
                user.isOnboardingCompleted(), details.getPreferredTransport(), details.getStartPoint(), details.getStartCd(),
                details.getLatitude(), details.getLongitude(), preferences(details), image);
    }

    private List<PreferenceRequest> preferences(UserDetails details) {
        return details.getPreferences().stream()
                .sorted(Comparator.comparing(Preference::getCategory).thenComparing(Preference::getValue))
                .map(value -> new PreferenceRequest(value.getCategory(), value.getValue())).toList();
    }

    private boolean ownedImage(File file, User user) {
        return file.getUser().getUserSrl().equals(user.getUserSrl()) && image(file);
    }

    private boolean image(File file) {
        if (file.getFileExtension() == null) return false;
        String extension = file.getFileExtension().toLowerCase(Locale.ROOT);
        // 공통 FileMetadata는 점을 포함한 확장자를 저장한다.
        if (extension.startsWith(".")) extension = extension.substring(1);
        return IMAGE_EXTENSIONS.contains(extension);
    }

    private String trim(String value) { return value == null || value.isBlank() ? null : value.trim(); }
}
