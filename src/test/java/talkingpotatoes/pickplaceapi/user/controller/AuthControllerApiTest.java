package talkingpotatoes.pickplaceapi.user.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.BDDMockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.data.jpa.mapping.JpaMetamodelMappingContext;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import talkingpotatoes.pickplaceapi.global.config.SecurityConfig;
import talkingpotatoes.pickplaceapi.global.security.SessionUserPrincipal;
import talkingpotatoes.pickplaceapi.global.security.SpringSecurityAuditorAware;
import talkingpotatoes.pickplaceapi.user.domain.UserRole;
import talkingpotatoes.pickplaceapi.user.domain.repository.UserRepository;
import talkingpotatoes.pickplaceapi.user.dto.AuthResponse;
import talkingpotatoes.pickplaceapi.user.dto.SignUpRequest;
import talkingpotatoes.pickplaceapi.user.service.AuthService;

/**
 * 인증 컨트롤러 API 계약 테스트 (MockMvc)
 * <pre>
 *  - 실제 SecurityConfig를 적용해 공개 경로(sign-up, login)와 JSON camelCase 필드명을 검증한다.
 * </pre>
 *
 * @author : 박지혁
 * @since : 2026/12/01
 */
@DisplayName("인증 컨트롤러 API 계약 테스트")
@WebMvcTest(AuthController.class)
@Import({SecurityConfig.class, AuthControllerApiTest.AuditingConfig.class})
class AuthControllerApiTest {

    private static final String SIGN_UP_JSON = """
            {"userId":"tester1","email":"tester@example.com","nickname":"테스터",\
            "password":"password1","passwordConfirm":"password1"}
            """;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuthService authService;
    @MockitoBean
    private UserRepository userRepository; // SessionAuthenticationFilter 의존성
    @MockitoBean
    private JpaMetamodelMappingContext jpaMetamodelMappingContext; // @EnableJpaAuditing 의존성

    @Test
    void 비로그인_사용자가_camelCase_JSON으로_sign_up하면_요청필드가_바인딩되고_응답도_camelCase다() throws Exception {
        // Given
        given(authService.register(any(), any())).willReturn(testerResponse());

        // When & Then
        mockMvc.perform(post("/api/auth/sign-up")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(SIGN_UP_JSON)
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("회원가입이 완료되었습니다."))
                .andExpect(jsonPath("$.data.userId").value("tester1"))
                .andExpect(jsonPath("$.data.nickname").value("테스터"))
                .andExpect(jsonPath("$.data.email").value("tester@example.com"))
                .andExpect(jsonPath("$.data.user_id").doesNotExist());

        ArgumentCaptor<SignUpRequest> captor = ArgumentCaptor.forClass(SignUpRequest.class);
        then(authService).should().register(captor.capture(), any());
        SignUpRequest request = captor.getValue();
        assertAll(
                () -> assertEquals("tester1", request.getUserId()),
                () -> assertEquals("tester@example.com", request.getEmail()),
                () -> assertEquals("테스터", request.getNickname()),
                () -> assertEquals("password1", request.getPassword()),
                () -> assertEquals("password1", request.getPasswordConfirm())
        );
    }

    @Test
    void 예전_snake_case_필드로_sign_up하면_검증실패_400을_반환하고_가입하지않는다() throws Exception {
        // Given
        String snakeCaseJson = """
                {"user_id":"tester1","email":"tester@example.com","nickname":"테스터",\
                "password":"password1","password_confirm":"password1"}
                """;

        // When & Then
        mockMvc.perform(post("/api/auth/sign-up")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(snakeCaseJson)
                        .with(csrf()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));
        then(authService).should(never()).register(any(), any());
    }

    @Test
    void 예전_signup_경로는_더이상_공개되지않아_비로그인시_401이다() throws Exception {
        // When & Then
        mockMvc.perform(post("/api/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(SIGN_UP_JSON)
                        .with(csrf()))
                .andExpect(status().isUnauthorized());
        then(authService).should(never()).register(any(), any());
    }

    @Test
    void 비로그인_사용자가_camelCase_JSON으로_로그인하면_userId가_바인딩되고_응답도_camelCase다() throws Exception {
        // Given
        given(authService.login(eq("tester1"), eq("password1"), any())).willReturn(testerResponse());

        // When & Then
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":\"tester1\",\"password\":\"password1\"}")
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.userId").value("tester1"))
                .andExpect(jsonPath("$.data.user_id").doesNotExist());
        then(authService).should().login(eq("tester1"), eq("password1"), any());
    }

    @Test
    void 예전_user_id_필드로_로그인하면_검증실패_400을_반환한다() throws Exception {
        // When & Then
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"user_id\":\"tester1\",\"password\":\"password1\"}")
                        .with(csrf()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("아이디를 입력해 주세요."));
        then(authService).should(never()).login(any(), any(), any());
    }

    @Test
    void 로그인사용자의_me_응답은_camelCase다() throws Exception {
        // Given
        given(authService.me(any())).willReturn(testerResponse());

        // When & Then
        mockMvc.perform(get("/api/auth/me").with(loginAs("tester1")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.userId").value("tester1"))
                .andExpect(jsonPath("$.data.user_id").doesNotExist());
    }

    @Test
    void CSRF토큰_발급과_로그아웃_경로는_유지된다() throws Exception {
        // When & Then
        mockMvc.perform(get("/api/auth/csrf"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.token").exists());
        mockMvc.perform(post("/api/auth/logout").with(loginAs("tester1")).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("로그아웃 성공"));
        then(authService).should().logout(any(), any());
    }

    private AuthResponse testerResponse() {
        return AuthResponse.builder()
                .userId("tester1")
                .nickname("테스터")
                .email("tester@example.com")
                .build();
    }

    private RequestPostProcessor loginAs(String userId) {
        SessionUserPrincipal principal = new SessionUserPrincipal(1L, userId, UserRole.USER);
        return authentication(new UsernamePasswordAuthenticationToken(
                principal, null, List.of(new SimpleGrantedAuthority("ROLE_USER"))
        ));
    }

    /**
     * 애플리케이션의 @EnableJpaAuditing(auditorAwareRef = "springSecurityAuditorAware")가 찾는 이름으로 등록한다.
     */
    @TestConfiguration
    static class AuditingConfig {

        @Bean(name = "springSecurityAuditorAware")
        SpringSecurityAuditorAware springSecurityAuditorAware() {
            return new SpringSecurityAuditorAware();
        }
    }
}
