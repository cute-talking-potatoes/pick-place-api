package talkingpotatoes.pickplaceapi.global.api;

import lombok.Getter;

/**
 * 성공 응답 코드
 *
 * @author : 이나영
 * @since : 2026/05/27
 */
@Getter
public enum SuccessCode {
    SUC_USER_PROFILE_FOUND("프로필 조회 성공"),
    SUC_USER_PROFILE_UPDATED("프로필 수정 성공"),
    SUC_USER_ONBOARDING_FOUND("온보딩 조회 성공"),
    SUC_USER_ONBOARDING_COMPLETED("온보딩 저장 완료"),
    SUC_USER_IMAGES_FOUND("프로필 이미지 목록 조회 성공"),
    SUC_USER_IMAGE_UPDATED("프로필 이미지 변경 성공"),
    SUC_AUTH_CSRF_TOKEN_ISSUED("CSRF 토큰을 발급했습니다."),
    SUC_AUTH_LOGIN("로그인 성공"),
    SUC_AUTH_SIGNUP("회원가입이 완료되었습니다."),
    SUC_AUTH_CURRENT_USER_FOUND("현재 사용자 조회 성공"),
    SUC_AUTH_LOGOUT("로그아웃 성공"),
    SUC_PLACE_FIND("장소 조회 성공"),
    SUC_PLACE_CREATE("장소 등록 성공"),
    SUC_PLACE_UPDATE("장소 수정 성공"),
    SUC_PLACE_DELETE("장소 삭제 성공"),
    SUC_PLACE_PHOTO_DELETE("장소 사진 삭제 성공"),
    SUC_PLACE_LIKE("장소 좋아요 성공"),
    SUC_PLACE_UNLIKE("장소 좋아요 취소 성공"),
    SUC_PLACE_BOOKMARK("장소 북마크 성공"),
    SUC_PLACE_UNBOOKMARK("장소 북마크 취소 성공"),
    SUC_PLACE_REPORT_CREATE("장소 신고 접수 성공"),
    SUC_PLACE_BOOKMARK_FIND("내 북마크 목록 조회 성공"),
    SUC_PLACE_RECOMMENDATION_FIND("추천 장소 조회 성공"),
    SUC_ADMIN_REPORT_FIND("신고 목록 조회 성공"),
    SUC_ADMIN_REPORT_DETAIL_FIND("신고 상세 조회 성공"),
    SUC_ADMIN_REPORT_PROCESS("신고 처리 성공"),
    SUC_ADMIN_PLACE_STATUS_UPDATE("장소 상태 변경 성공"),
    SUC_ADMIN_PLACE_DELETE("장소 정책 위반 삭제 성공"),
    ;

    private final String message;

    SuccessCode(String message) {
        this.message = message;
    }
}
