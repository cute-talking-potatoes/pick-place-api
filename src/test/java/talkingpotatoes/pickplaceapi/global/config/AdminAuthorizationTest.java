package talkingpotatoes.pickplaceapi.global.config;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.util.List;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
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
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import talkingpotatoes.pickplaceapi.global.security.SessionUserPrincipal;
import talkingpotatoes.pickplaceapi.global.security.SpringSecurityAuditorAware;
import talkingpotatoes.pickplaceapi.user.domain.UserRole;
import talkingpotatoes.pickplaceapi.user.domain.repository.UserRepository;

/**
 * 관리자 API 인가 테스트 (MockMvc)
 * <pre>
 *  - 실제 SecurityConfig를 적용해 /api/admin/** 는 ADMIN만, 권한 부족·CSRF 실패 403은 공통 형식으로 내려오는지 검증한다.
 *  - 관리자 컨트롤러가 아직 없으므로 테스트 소스 안의 더미 핸들러를 대상으로 한다.
 * </pre>
 *
 * @author : 박지혁
 * @since : 2026/12/11
 */
@DisplayName("관리자 API 인가 테스트")
@WebMvcTest(controllers = AdminAuthorizationTest.DummyController.class)
@Import({
    SecurityConfig.class,
    AdminAuthorizationTest.DummyController.class,
    AdminAuthorizationTest.AuditingConfig.class
})
class AdminAuthorizationTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private UserRepository userRepository; // SessionAuthenticationFilter 의존성
    @MockitoBean
    private JpaMetamodelMappingContext jpaMetamodelMappingContext; // @EnableJpaAuditing 의존성

    @Test
    void 비로그인_사용자가_관리자_API를_호출하면_401이다() throws Exception {
        mockMvc.perform(get("/api/admin/dummy"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void 일반_사용자가_관리자_API를_호출하면_공통형식의_403이다() throws Exception {
        mockMvc.perform(get("/api/admin/dummy").with(loginAs(UserRole.USER)))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("ERR_AUTH_ACCESS_DENIED"))
                .andExpect(jsonPath("$.message").value("해당 작업에 대한 권한이 없습니다."))
                .andExpect(jsonPath("$.data").doesNotExist())
                // 내부 예외 정보(클래스명, 스택트레이스)를 응답에 노출하지 않는다.
                .andExpect(content().string(Matchers.not(Matchers.containsString("Exception"))));
    }

    @Test
    void 일반_사용자는_관리자_경로_루트도_403이다() throws Exception {
        mockMvc.perform(get("/api/admin").with(loginAs(UserRole.USER)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ERR_AUTH_ACCESS_DENIED"));
    }

    @Test
    void 일반_사용자가_CSRF토큰과_함께_관리자_변경API를_호출해도_403이다() throws Exception {
        mockMvc.perform(post("/api/admin/dummy").with(loginAs(UserRole.USER)).with(csrf()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ERR_AUTH_ACCESS_DENIED"));
    }

    @Test
    void 관리자가_관리자_API를_호출하면_200이다() throws Exception {
        mockMvc.perform(get("/api/admin/dummy").with(loginAs(UserRole.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(content().string("admin-ok"));
        mockMvc.perform(post("/api/admin/dummy").with(loginAs(UserRole.ADMIN)).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(content().string("admin-ok"));
    }

    @Test
    void 관리자라도_CSRF토큰이_없으면_CSRF전용_코드의_공통형식_403이다() throws Exception {
        mockMvc.perform(post("/api/admin/dummy").with(loginAs(UserRole.ADMIN)))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("ERR_AUTH_INVALID_CSRF"))
                .andExpect(content().string(Matchers.not(Matchers.containsString("Exception"))));
    }

    @Test
    void 잘못된_CSRF토큰도_CSRF전용_코드의_403이다() throws Exception {
        mockMvc.perform(post("/api/user/dummy").with(loginAs(UserRole.USER)).with(csrf().useInvalidToken()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ERR_AUTH_INVALID_CSRF"));
    }

    @Test
    void 일반_API는_기존대로_로그인한_일반_사용자와_관리자_모두_200이다() throws Exception {
        mockMvc.perform(get("/api/user/dummy").with(loginAs(UserRole.USER)))
                .andExpect(status().isOk())
                .andExpect(content().string("user-ok"));
        mockMvc.perform(get("/api/user/dummy").with(loginAs(UserRole.ADMIN)))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/user/dummy").with(loginAs(UserRole.USER)).with(csrf()))
                .andExpect(status().isOk());
    }

    @Test
    void 일반_API는_기존대로_비로그인이면_401이다() throws Exception {
        mockMvc.perform(get("/api/user/dummy"))
                .andExpect(status().isUnauthorized());
    }

    private RequestPostProcessor loginAs(UserRole role) {
        SessionUserPrincipal principal = new SessionUserPrincipal(1L, "tester1", role);
        // SessionAuthenticationFilter와 같은 방식으로 ROLE_<UserRole> 권한을 부여한다.
        return authentication(new UsernamePasswordAuthenticationToken(
                principal, null, List.of(new SimpleGrantedAuthority("ROLE_" + role.name()))
        ));
    }

    /** 관리자 경로와 일반 경로의 인가 규칙만 확인하기 위한 테스트 전용 핸들러다. */
    @RestController
    static class DummyController {

        @GetMapping({"/api/admin", "/api/admin/dummy"})
        String adminGet() {
            return "admin-ok";
        }

        @PostMapping("/api/admin/dummy")
        String adminPost() {
            return "admin-ok";
        }

        @GetMapping("/api/user/dummy")
        String userGet() {
            return "user-ok";
        }

        @PostMapping("/api/user/dummy")
        String userPost() {
            return "user-ok";
        }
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
