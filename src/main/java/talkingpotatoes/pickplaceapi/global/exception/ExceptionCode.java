package talkingpotatoes.pickplaceapi.global.exception;

import org.springframework.http.HttpStatus;

import lombok.Getter;

/**
 * 예외 코드
 * <pre>
 *  - 한글 예외 메시지는 최대한 상세히 작성해주세요.
 *  - ERR_도메인_메시지 형태로 작성해주세요.
 * </pre>
 * @author : 박지혁
 * @since : 2026/04/12
 */
@Getter
public enum ExceptionCode {
    ERR_USER_INVALID_PREFERENCE(HttpStatus.BAD_REQUEST, "취향은 중복 없이 입력하고 온보딩 완료 시 배경·시간대·스타일을 각각 선택해 주세요."),
    ERR_USER_IMAGE_NOT_FOUND(HttpStatus.NOT_FOUND, "본인이 업로드한 프로필 이미지를 찾을 수 없습니다."),
    ERR_USER_INVALID_IMAGE(HttpStatus.BAD_REQUEST, "프로필에 사용할 수 없는 이미지 형식입니다."),
    ERR_FILE_CREATE_DIRECTORY("파일 폴더 생성에 실패했습니다."),
    ERR_FILE_SAVE("파일 저장에 실패했습니다."),
    ERR_FILE_UPDATE("파일 수정에 실패했습니다."),
    ERR_FILE_DELETE("파일 삭제에 실패했습니다."),
    ERR_FILE_EXTENSION_NOT_MATCH("업로드할 수 없는 파일 확장자입니다."),
    ERR_FILE_CANNOT_DOWNLOAD("다운로드 할 수 없는 파일입니다."),
    ERR_FILE_NOT_EXIST("존재하지 않는 파일입니다."),
    ERR_FILE_FAIL_DOWNLOAD("파일 다운로드에 실패했습니다."),
    ERR_FILE_SAVE_INCORRECT_TRANSACTION("파일 저장은 트랜잭션 안에서만 수행되어야 합니다."),
    ERR_FILE_DELETE_INCORRECT_TRANSACTION("파일 삭제는 트랜잭션 안에서만 수행되어야 합니다."),
    ERR_FILE_INVALID_IMAGE("올바른 이미지 파일이 아닙니다. JPEG, PNG, GIF, WEBP 이미지만 업로드할 수 있습니다."),

    // 요청 형식 오류 (경로 변수·쿼리 파라미터 바인딩 실패). 입력값을 응답에 되돌려 주지 않도록 고정 메시지만 쓴다.
    ERR_REQUEST_MISSING_PARAMETER(HttpStatus.BAD_REQUEST, "필수 요청 값이 누락되었습니다."),
    ERR_REQUEST_TYPE_MISMATCH(HttpStatus.BAD_REQUEST, "요청 값의 형식이 올바르지 않습니다."),

    ERR_AUTH_REQUIRED(HttpStatus.UNAUTHORIZED, "로그인이 필요합니다."),
    ERR_AUTH_INVALID_SESSION(HttpStatus.UNAUTHORIZED, "인증 정보가 올바르지 않습니다."),
    ERR_AUTH_USER_NOT_FOUND(HttpStatus.UNAUTHORIZED, "현재 사용자 정보를 찾을 수 없습니다."),
    ERR_AUTH_INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED, "아이디 또는 비밀번호가 올바르지 않습니다."),
    ERR_AUTH_DUPLICATED_USER_ID(HttpStatus.CONFLICT, "이미 사용 중인 아이디입니다."),
    ERR_AUTH_DUPLICATED_EMAIL(HttpStatus.CONFLICT, "이미 가입된 이메일입니다."),
    ERR_AUTH_PASSWORD_CONFIRM_MISMATCH(HttpStatus.BAD_REQUEST, "비밀번호 확인이 일치하지 않습니다."),
    ERR_AUTH_PASSWORD_TOO_SHORT(HttpStatus.BAD_REQUEST, "비밀번호는 8자 이상으로 입력해 주세요."),
    ERR_AUTH_PASSWORD_RULE_NOT_MATCH(HttpStatus.BAD_REQUEST, "비밀번호는 영문과 숫자를 모두 포함해 주세요."),
    ERR_AUTH_USER_ID_REQUIRED(HttpStatus.BAD_REQUEST, "아이디를 입력해 주세요."),
    ERR_AUTH_EMAIL_REQUIRED(HttpStatus.BAD_REQUEST, "이메일을 입력해 주세요."),
    ERR_AUTH_NICKNAME_REQUIRED(HttpStatus.BAD_REQUEST, "닉네임을 입력해 주세요."),
    ERR_AUTH_ACCESS_DENIED(HttpStatus.FORBIDDEN, "해당 작업에 대한 권한이 없습니다."),
    // CSRF 토큰 누락·불일치. 권한 부족(ERR_AUTH_ACCESS_DENIED)과 구분해 프론트가 토큰을 다시 받아 재시도하게 한다.
    ERR_AUTH_INVALID_CSRF(HttpStatus.FORBIDDEN, "보안 토큰이 없거나 만료되었습니다. 페이지를 새로고침한 뒤 다시 시도해 주세요."),

    ERR_PLACE_INVALID_TITLE(HttpStatus.BAD_REQUEST, "장소명이 유효하지 않습니다."),
    ERR_PLACE_INVALID_MAP(HttpStatus.BAD_REQUEST, "장소의 좌표가 유효하지 않습니다."),
    ERR_PLACE_INVALID_LATITUDE(HttpStatus.BAD_REQUEST, "위도가 유효한 범위가 아닙니다."),
    ERR_PLACE_INVALID_LONGITUDE(HttpStatus.BAD_REQUEST, "경도가 유효한 범위가 아닙니다."),
    ERR_PLACE_NOT_FOUND(HttpStatus.NOT_FOUND, "요청한 장소를 찾을 수 없습니다."),
    ERR_PLACE_PHOTO_NOT_FOUND(HttpStatus.NOT_FOUND, "요청한 장소 사진을 찾을 수 없습니다."),
    ERR_PLACE_HAS_REFERENCES(HttpStatus.CONFLICT, "북마크·후기·사진이 등록된 장소는 삭제할 수 없습니다."),
    // 태그·검색어 오류는 입력값을 응답에 되돌려 주지 않도록 고정 메시지만 쓴다.
    ERR_PLACE_INVALID_TAG(HttpStatus.BAD_REQUEST, "태그는 쉼표 없이 1~20자로 최대 10개까지 입력할 수 있습니다."),
    ERR_PLACE_INVALID_KEYWORD(HttpStatus.BAD_REQUEST, "검색어는 50자 이하로 입력해 주세요."),
    ERR_PLACE_HAS_PENDING_REPORTS(HttpStatus.CONFLICT, "처리 대기 중인 신고가 있는 장소는 삭제할 수 없습니다."),
    ERR_PLACE_ALREADY_REPORTED(HttpStatus.CONFLICT, "이미 신고한 장소입니다."),
    ERR_PLACE_REPORT_OWN_PLACE(HttpStatus.FORBIDDEN, "본인이 등록한 장소는 신고할 수 없습니다."),
    // 추천 목록 파라미터 오류도 입력값을 되돌려 주지 않도록 고정 메시지만 쓴다.
    ERR_PLACE_INVALID_RECOMMENDATION_SORT(HttpStatus.BAD_REQUEST,
            "추천 방식은 LATEST, POPULAR, DISTANCE, TAGS 중 하나로 입력해 주세요."),
    ERR_PLACE_INVALID_RECOMMENDATION_SIZE(HttpStatus.BAD_REQUEST, "추천 개수는 1~50 사이로 입력해 주세요."),
    ERR_PLACE_INVALID_RECOMMENDATION_ORIGIN(HttpStatus.BAD_REQUEST, "기준 위치는 위도와 경도를 함께 입력해 주세요."),
    ERR_PLACE_RECOMMENDATION_ORIGIN_REQUIRED(HttpStatus.BAD_REQUEST,
            "거리순 추천에는 기준 위치가 필요합니다. 위도·경도를 입력하거나 프로필에 출발 위치를 등록해 주세요."),
    // 관리자 신고 검토·장소 상태 변경. 잘못된 입력값은 응답에 되돌려 주지 않도록 고정 메시지만 쓴다.
    ERR_PLACE_REPORT_NOT_FOUND(HttpStatus.NOT_FOUND, "요청한 신고를 찾을 수 없습니다."),
    ERR_PLACE_REPORT_ALREADY_PROCESSED(HttpStatus.CONFLICT, "이미 처리된 신고입니다."),
    ERR_PLACE_DELETED_STATUS_LOCKED(HttpStatus.CONFLICT, "정책 위반으로 삭제된 장소는 숨기거나 복구할 수 없습니다."),
    ERR_PLACE_INVALID_REPORT_STATUS(HttpStatus.BAD_REQUEST, "신고 상태는 PENDING, RESOLVED, REJECTED 중 하나로 입력해 주세요."),
    ERR_PLACE_INVALID_REPORT_PROCESS_STATUS(HttpStatus.BAD_REQUEST, "신고 처리 결과는 RESOLVED 또는 REJECTED로 입력해 주세요."),
    ERR_PLACE_INVALID_STATUS_CHANGE(HttpStatus.BAD_REQUEST, "장소 상태는 HIDDEN 또는 ACTIVE로만 바꿀 수 있습니다."),
    ERR_PLACE_INVALID_PAGE(HttpStatus.BAD_REQUEST, "페이지는 0 이상, 페이지 크기는 1~50 사이로 입력해 주세요."),
    ;
    private final HttpStatus status;
    private final String korErrorMessage;

    ExceptionCode(String korErrorMessage) {
        this(HttpStatus.BAD_REQUEST, korErrorMessage);
    }

    ExceptionCode(HttpStatus status, String korErrorMessage) {
        this.status = status;
        this.korErrorMessage = korErrorMessage;
    }
}
