package talkingpotatoes.pickplaceapi.global.security;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.csrf.CsrfException;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import talkingpotatoes.pickplaceapi.global.api.ApiResponse;
import talkingpotatoes.pickplaceapi.global.exception.ExceptionCode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 인가 실패(403)를 공통 ApiResponse 형식으로 내려주는 핸들러
 * <pre>
 *  - 로그인했지만 권한이 부족한 요청(예: USER의 /api/admin/** 호출)은 ERR_AUTH_ACCESS_DENIED.
 *  - CSRF 토큰 누락·불일치는 ERR_AUTH_INVALID_CSRF로 구분해 프론트가 토큰 재발급 후 재시도할 수 있게 한다.
 *  - 예외 메시지·클래스명은 응답에 넣지 않고 예외 코드의 고정 메시지만 쓴다.
 * </pre>
 * @author : 박지혁
 * @since : 2026/12/11
 */
public class JsonAccessDeniedHandler implements AccessDeniedHandler {

    private final JsonMapper jsonMapper;

    public JsonAccessDeniedHandler(JsonMapper jsonMapper) {
        this.jsonMapper = jsonMapper;
    }

    /** 403 응답 본문을 실패 원인(CSRF/권한 부족)에 맞는 고정 코드로 쓴다. */
    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response,
            AccessDeniedException accessDeniedException) throws IOException {
        if (response.isCommitted()) {
            return;
        }
        ExceptionCode code = accessDeniedException instanceof CsrfException
                ? ExceptionCode.ERR_AUTH_INVALID_CSRF
                : ExceptionCode.ERR_AUTH_ACCESS_DENIED;

        response.setStatus(code.getStatus().value());
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        jsonMapper.writeValue(response.getOutputStream(),
                ApiResponse.error(code.name(), code.getKorErrorMessage(), null));
    }
}
