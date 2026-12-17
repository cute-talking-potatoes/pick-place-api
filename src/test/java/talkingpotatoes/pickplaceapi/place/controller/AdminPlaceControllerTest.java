package talkingpotatoes.pickplaceapi.place.controller;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static talkingpotatoes.pickplaceapi.global.exception.ExceptionCode.*;

import java.time.LocalDateTime;
import java.util.List;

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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import talkingpotatoes.pickplaceapi.global.config.SecurityConfig;
import talkingpotatoes.pickplaceapi.global.domain.ActiveStatus;
import talkingpotatoes.pickplaceapi.global.exception.PlaceException;
import talkingpotatoes.pickplaceapi.global.security.SessionUserPrincipal;
import talkingpotatoes.pickplaceapi.global.security.SpringSecurityAuditorAware;
import talkingpotatoes.pickplaceapi.place.domain.ReportReason;
import talkingpotatoes.pickplaceapi.place.domain.ReportStatus;
import talkingpotatoes.pickplaceapi.place.dto.AdminPlaceStatusResponse;
import talkingpotatoes.pickplaceapi.place.dto.AdminReportPageResponse;
import talkingpotatoes.pickplaceapi.place.dto.AdminReportResponse;
import talkingpotatoes.pickplaceapi.place.dto.AdminReportSearchCondition;
import talkingpotatoes.pickplaceapi.place.service.AdminPlaceService;
import talkingpotatoes.pickplaceapi.place.service.AdminReportService;
import talkingpotatoes.pickplaceapi.user.domain.UserRole;
import talkingpotatoes.pickplaceapi.user.domain.repository.UserRepository;

/**
 * 관리자 신고·장소 API 계약 테스트 (MockMvc + 실제 SecurityConfig)
 */
@DisplayName("관리자 신고·장소 API 계약 테스트")
@WebMvcTest({AdminReportController.class, AdminPlaceController.class})
@Import({SecurityConfig.class, AdminPlaceControllerTest.AuditingConfig.class})
class AdminPlaceControllerTest {

    private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 11, 10, 30);
    private static final AdminReportResponse REPORT = new AdminReportResponse(
            7L, 1L, "경복궁", ActiveStatus.ACTIVE, "member", ReportReason.SPAM, "광고", ReportStatus.PENDING,
            CREATED_AT);

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AdminReportService adminReportService;
    @MockitoBean
    private AdminPlaceService adminPlaceService;
    @MockitoBean
    private UserRepository userRepository; // SessionAuthenticationFilter 의존성
    @MockitoBean
    private JpaMetamodelMappingContext jpaMetamodelMappingContext; // @EnableJpaAuditing 의존성

    @Test
    void 관리자는_신고목록을_기본값_PENDING_0페이지_20개로_조회한다() throws Exception {
        // Given
        given(adminReportService.findReports(any(AdminReportSearchCondition.class)))
                .willReturn(new AdminReportPageResponse(List.of(REPORT), 0, 20, 1, 1, false));

        // When & Then
        mockMvc.perform(get("/api/admin/reports").with(loginAs(UserRole.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("신고 목록 조회 성공"))
                .andExpect(jsonPath("$.data.reports[0].plReportSrl").value(7))
                .andExpect(jsonPath("$.data.reports[0].plSrl").value(1))
                .andExpect(jsonPath("$.data.reports[0].plNm").value("경복궁"))
                .andExpect(jsonPath("$.data.reports[0].plSts").value("ACTIVE"))
                .andExpect(jsonPath("$.data.reports[0].reporterUserId").value("member"))
                .andExpect(jsonPath("$.data.reports[0].reason").value("SPAM"))
                .andExpect(jsonPath("$.data.reports[0].detail").value("광고"))
                .andExpect(jsonPath("$.data.reports[0].status").value("PENDING"))
                .andExpect(jsonPath("$.data.reports[0].createdAt").exists())
                .andExpect(jsonPath("$.data.page").value(0))
                .andExpect(jsonPath("$.data.size").value(20))
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.totalPages").value(1))
                .andExpect(jsonPath("$.data.hasNext").value(false));
        then(adminReportService).should()
                .findReports(new AdminReportSearchCondition(ReportStatus.PENDING, 0, 20));
    }

    @Test
    void 신고목록의_상태_페이지_크기_파라미터가_그대로_전달된다() throws Exception {
        // Given
        given(adminReportService.findReports(any(AdminReportSearchCondition.class)))
                .willReturn(new AdminReportPageResponse(List.of(), 2, 50, 0, 0, false));

        // When & Then - 상태는 대소문자를 무시한다
        mockMvc.perform(get("/api/admin/reports")
                        .param("status", "rejected").param("page", "2").param("size", "50")
                        .with(loginAs(UserRole.ADMIN)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/admin/reports")
                        .param("status", "RESOLVED").param("size", "1")
                        .with(loginAs(UserRole.ADMIN)))
                .andExpect(status().isOk());
        then(adminReportService).should().findReports(new AdminReportSearchCondition(ReportStatus.REJECTED, 2, 50));
        then(adminReportService).should().findReports(new AdminReportSearchCondition(ReportStatus.RESOLVED, 0, 1));
    }

    @Test
    void 신고목록_파라미터가_잘못되면_400이고_입력값을_돌려주지_않는다() throws Exception {
        // When & Then
        mockMvc.perform(get("/api/admin/reports").param("status", "HACKED<script>")
                        .with(loginAs(UserRole.ADMIN)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(ERR_PLACE_INVALID_REPORT_STATUS.name()))
                .andExpect(content().string(not(containsString("HACKED"))));
        for (String[] param : new String[][] {{"size", "0"}, {"size", "51"}, {"page", "-1"}}) {
            mockMvc.perform(get("/api/admin/reports").param(param[0], param[1]).with(loginAs(UserRole.ADMIN)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value(ERR_PLACE_INVALID_PAGE.name()));
        }
        mockMvc.perform(get("/api/admin/reports").param("page", "abc").with(loginAs(UserRole.ADMIN)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(ERR_REQUEST_TYPE_MISMATCH.name()));
        then(adminReportService).should(never()).findReports(any());
    }

    @Test
    void 신고목록_오프셋이_int_최대값을_넘으면_400이고_경계값까지는_조회한다() throws Exception {
        // Given
        given(adminReportService.findReports(any(AdminReportSearchCondition.class)))
                .willReturn(new AdminReportPageResponse(List.of(), 0, 50, 0, 0, false));

        // When & Then - 42949672 * 50 = 2147483600, 2147483646 * 1 = Integer.MAX_VALUE - 1 은 허용
        mockMvc.perform(get("/api/admin/reports").param("page", "42949672").param("size", "50")
                        .with(loginAs(UserRole.ADMIN)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/admin/reports").param("page", String.valueOf(Integer.MAX_VALUE - 1))
                        .param("size", "1").with(loginAs(UserRole.ADMIN)))
                .andExpect(status().isOk());
        // 42949673 * 50 = 2147483650, 1073741824 * 2 = 2147483648 은 오프셋 초과라 400
        // 2147483647 * 1 = Integer.MAX_VALUE 도 page + 1 이 넘쳐 hasNext가 틀어지므로 400
        String maxPage = String.valueOf(Integer.MAX_VALUE);
        String[][] overflowParams = {{"42949673", "50"}, {"1073741824", "2"}, {maxPage, "50"}, {maxPage, "1"}};
        for (String[] param : overflowParams) {
            mockMvc.perform(get("/api/admin/reports").param("page", param[0]).param("size", param[1])
                            .with(loginAs(UserRole.ADMIN)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value(ERR_PLACE_INVALID_PAGE.name()));
        }
        then(adminReportService).should(times(2)).findReports(any());
    }

    @Test
    void 관리자는_신고상세를_조회하고_없으면_404_ERR_PLACE_REPORT_NOT_FOUND다() throws Exception {
        // Given
        given(adminReportService.findReport(7L)).willReturn(REPORT);
        given(adminReportService.findReport(999L)).willThrow(new PlaceException(ERR_PLACE_REPORT_NOT_FOUND));

        // When & Then
        mockMvc.perform(get("/api/admin/reports/{plReportSrl}", 7L).with(loginAs(UserRole.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("신고 상세 조회 성공"))
                .andExpect(jsonPath("$.data.plReportSrl").value(7))
                .andExpect(jsonPath("$.data.status").value("PENDING"));
        mockMvc.perform(get("/api/admin/reports/{plReportSrl}", 999L).with(loginAs(UserRole.ADMIN)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value(ERR_PLACE_REPORT_NOT_FOUND.name()));
    }

    @Test
    void 관리자는_신고를_RESOLVED나_REJECTED로_처리한다() throws Exception {
        // Given
        given(adminReportService.processReport(eq(7L), any(ReportStatus.class))).willReturn(REPORT);

        // When & Then
        mockMvc.perform(patchJson("/api/admin/reports/7", "{\"status\":\"RESOLVED\"}").with(loginAs(UserRole.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("신고 처리 성공"))
                .andExpect(jsonPath("$.data.plReportSrl").value(7));
        mockMvc.perform(patchJson("/api/admin/reports/7", "{\"status\":\"REJECTED\"}").with(loginAs(UserRole.ADMIN)))
                .andExpect(status().isOk());
        then(adminReportService).should().processReport(7L, ReportStatus.RESOLVED);
        then(adminReportService).should().processReport(7L, ReportStatus.REJECTED);
    }

    @Test
    void 신고처리_상태값이_잘못되면_400이고_입력값을_돌려주지_않는다() throws Exception {
        // When & Then - PENDING·소문자·숫자·없는 값·null·본문 형식 오류
        for (String body : List.of("{\"status\":\"PENDING\"}", "{\"status\":\"resolved\"}", "{\"status\":1}",
                "{\"status\":\"EVIL_VALUE\"}", "{\"status\":null}", "{}")) {
            mockMvc.perform(patchJson("/api/admin/reports/7", body).with(loginAs(UserRole.ADMIN)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value(ERR_PLACE_INVALID_REPORT_PROCESS_STATUS.name()))
                    .andExpect(content().string(not(containsString("EVIL_VALUE"))));
        }
        mockMvc.perform(patchJson("/api/admin/reports/7", "not-json").with(loginAs(UserRole.ADMIN)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));
        then(adminReportService).should(never()).processReport(anyLong(), any());
    }

    @Test
    void 이미_처리된_신고면_409_ERR_PLACE_REPORT_ALREADY_PROCESSED다() throws Exception {
        // Given
        given(adminReportService.processReport(7L, ReportStatus.REJECTED))
                .willThrow(new PlaceException(ERR_PLACE_REPORT_ALREADY_PROCESSED));

        // When & Then
        mockMvc.perform(patchJson("/api/admin/reports/7", "{\"status\":\"REJECTED\"}").with(loginAs(UserRole.ADMIN)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(ERR_PLACE_REPORT_ALREADY_PROCESSED.name()));
    }

    @Test
    void 관리자는_장소를_숨기고_복구한다() throws Exception {
        // Given
        given(adminPlaceService.changeStatus(1L, ActiveStatus.HIDDEN))
                .willReturn(new AdminPlaceStatusResponse(1L, ActiveStatus.HIDDEN, 2));
        given(adminPlaceService.changeStatus(1L, ActiveStatus.ACTIVE))
                .willReturn(new AdminPlaceStatusResponse(1L, ActiveStatus.ACTIVE, 0));

        // When & Then
        mockMvc.perform(patchJson("/api/admin/places/1/status", "{\"status\":\"HIDDEN\"}")
                        .with(loginAs(UserRole.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("장소 상태 변경 성공"))
                .andExpect(jsonPath("$.data.plSrl").value(1))
                .andExpect(jsonPath("$.data.plSts").value("HIDDEN"))
                .andExpect(jsonPath("$.data.resolvedReportCount").value(2));
        mockMvc.perform(patchJson("/api/admin/places/1/status", "{\"status\":\"ACTIVE\"}")
                        .with(loginAs(UserRole.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.plSts").value("ACTIVE"));
    }

    @Test
    void 장소상태_변경값은_HIDDEN_ACTIVE만_받고_나머지는_400이다() throws Exception {
        // When & Then - DELETED는 DELETE API로만, DEACTIVATE는 장소에 쓰지 않는다
        for (String body : List.of("{\"status\":\"DELETED\"}", "{\"status\":\"DEACTIVATE\"}",
                "{\"status\":\"hidden\"}", "{\"status\":\"EVIL_VALUE\"}", "{}")) {
            mockMvc.perform(patchJson("/api/admin/places/1/status", body).with(loginAs(UserRole.ADMIN)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value(ERR_PLACE_INVALID_STATUS_CHANGE.name()))
                    .andExpect(content().string(not(containsString("EVIL_VALUE"))));
        }
        then(adminPlaceService).should(never()).changeStatus(anyLong(), any());
    }

    @Test
    void 삭제된장소의_복구는_409_없는장소는_404다() throws Exception {
        // Given
        given(adminPlaceService.changeStatus(1L, ActiveStatus.ACTIVE))
                .willThrow(new PlaceException(ERR_PLACE_DELETED_STATUS_LOCKED));
        given(adminPlaceService.changeStatus(999L, ActiveStatus.HIDDEN))
                .willThrow(new PlaceException(ERR_PLACE_NOT_FOUND));

        // When & Then
        mockMvc.perform(patchJson("/api/admin/places/1/status", "{\"status\":\"ACTIVE\"}")
                        .with(loginAs(UserRole.ADMIN)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(ERR_PLACE_DELETED_STATUS_LOCKED.name()));
        mockMvc.perform(patchJson("/api/admin/places/999/status", "{\"status\":\"HIDDEN\"}")
                        .with(loginAs(UserRole.ADMIN)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(ERR_PLACE_NOT_FOUND.name()));
    }

    @Test
    void 관리자는_장소를_정책위반으로_삭제한다() throws Exception {
        // Given
        given(adminPlaceService.deleteByPolicy(1L))
                .willReturn(new AdminPlaceStatusResponse(1L, ActiveStatus.DELETED, 1));

        // When & Then
        mockMvc.perform(delete("/api/admin/places/{plSrl}", 1L).with(loginAs(UserRole.ADMIN)).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("장소 정책 위반 삭제 성공"))
                .andExpect(jsonPath("$.data.plSts").value("DELETED"))
                .andExpect(jsonPath("$.data.resolvedReportCount").value(1));
    }

    @Test
    void 일반사용자는_모든_관리자API가_공통형식_403이고_서비스를_부르지_않는다() throws Exception {
        // When & Then
        for (MockHttpServletRequestBuilder request : adminRequests()) {
            mockMvc.perform(request.with(loginAs(UserRole.USER)))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.success").value(false))
                    .andExpect(jsonPath("$.code").value(ERR_AUTH_ACCESS_DENIED.name()));
        }
        then(adminReportService).shouldHaveNoInteractions();
        then(adminPlaceService).shouldHaveNoInteractions();
    }

    @Test
    void 비로그인은_모든_관리자API가_401이다() throws Exception {
        // When & Then
        for (MockHttpServletRequestBuilder request : adminRequests()) {
            mockMvc.perform(request).andExpect(status().isUnauthorized());
        }
        then(adminReportService).shouldHaveNoInteractions();
        then(adminPlaceService).shouldHaveNoInteractions();
    }

    @Test
    void 관리자라도_CSRF토큰이_없으면_변경API는_403이다() throws Exception {
        // When & Then
        mockMvc.perform(patch("/api/admin/reports/7").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"RESOLVED\"}").with(loginAs(UserRole.ADMIN)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(ERR_AUTH_INVALID_CSRF.name()));
        then(adminReportService).shouldHaveNoInteractions();
    }

    private List<MockHttpServletRequestBuilder> adminRequests() {
        return List.of(
                get("/api/admin/reports"),
                get("/api/admin/reports/7"),
                patchJson("/api/admin/reports/7", "{\"status\":\"RESOLVED\"}"),
                patchJson("/api/admin/places/1/status", "{\"status\":\"HIDDEN\"}"),
                delete("/api/admin/places/1").with(csrf())
        );
    }

    private MockHttpServletRequestBuilder patchJson(String url, String body) {
        return patch(url).contentType(MediaType.APPLICATION_JSON).content(body).with(csrf());
    }

    private RequestPostProcessor loginAs(UserRole role) {
        SessionUserPrincipal principal = new SessionUserPrincipal(1L, "tester1", role);
        return authentication(new UsernamePasswordAuthenticationToken(
                principal, null, List.of(new SimpleGrantedAuthority("ROLE_" + role.name()))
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
