package talkingpotatoes.pickplaceapi.global.api;

import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.server.ResponseStatusException;

import talkingpotatoes.pickplaceapi.global.exception.ExceptionCode;
import talkingpotatoes.pickplaceapi.global.exception.PickPlaceException;

/**
 * 인증 중심 전역 예외 처리
 * @author : 이나영
 * @since : 2026/05/19
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiResponse<Void>> handleValidation(MethodArgumentNotValidException exception) {
        // DTO 검증 실패는 필드 메시지를 그대로 내려 프론트가 즉시 표시할 수 있게 한다.
        FieldError fieldError = exception.getBindingResult().getFieldError();
        String message = fieldError != null ? fieldError.getDefaultMessage() : "잘못된 요청입니다.";
        return ResponseEntity.badRequest().body(ApiResponse.error(message, null));
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<ApiResponse<Void>> handleResponseStatus(ResponseStatusException exception) {
        // 서비스에서 의도적으로 지정한 HTTP 상태/메시지를 유지한다.
        String message = exception.getReason() != null ? exception.getReason() : "요청 처리 중 오류가 발생했습니다.";
        return ResponseEntity.status(exception.getStatusCode())
                .body(ApiResponse.error(message, null));
    }

    @ExceptionHandler(PickPlaceException.class)
    public ResponseEntity<ApiResponse<Void>> handlePickPlace(PickPlaceException exception) {
        // 도메인에서 의도적으로 던진 공통 예외는 예외 코드에 지정된 HTTP 상태를 유지한다.
        return ResponseEntity.status(exception.getStatus())
                .body(ApiResponse.error(exception.getCode(), exception.getMessage(), null));
    }

    @ExceptionHandler(org.springframework.http.converter.HttpMessageNotReadableException.class)
    public ResponseEntity<ApiResponse<Void>> handleUnreadableBody(
            org.springframework.http.converter.HttpMessageNotReadableException exception) {
        return ResponseEntity.badRequest().body(ApiResponse.error("요청 본문 또는 입력값 형식이 올바르지 않습니다.", null));
    }

    /** 필수 쿼리 파라미터 누락을 공통 에러 형식의 400으로 바꾼다. */
    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ApiResponse<Void>> handleMissingParameter(MissingServletRequestParameterException exception) {
        return badRequest(ExceptionCode.ERR_REQUEST_MISSING_PARAMETER);
    }

    /** 필수 multipart 파트(@RequestPart) 누락을 공통 에러 형식의 400으로 바꾼다. */
    @ExceptionHandler(MissingServletRequestPartException.class)
    public ResponseEntity<ApiResponse<Void>> handleMissingPart(MissingServletRequestPartException exception) {
        return badRequest(ExceptionCode.ERR_REQUEST_MISSING_PARAMETER);
    }

    /** 경로 변수·쿼리 파라미터 타입 불일치(/api/places/abc 등)를 공통 에러 형식의 400으로 바꾼다. */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiResponse<Void>> handleTypeMismatch(MethodArgumentTypeMismatchException exception) {
        return badRequest(ExceptionCode.ERR_REQUEST_TYPE_MISMATCH);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ApiResponse<Void>> handleIllegalArgument(IllegalArgumentException exception) {
        // 엔티티 생성 규칙 위반 같은 잘못된 입력 계열 예외는 400 으로 처리한다.
        return ResponseEntity.badRequest()
                .body(ApiResponse.error(exception.getMessage(), null));
    }

    /** 사용자 입력값을 메시지에 넣지 않고 예외 코드의 고정 메시지만 내려준다. */
    private ResponseEntity<ApiResponse<Void>> badRequest(ExceptionCode code) {
        return ResponseEntity.status(code.getStatus())
                .body(ApiResponse.error(code.name(), code.getKorErrorMessage(), null));
    }
}
