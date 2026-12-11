package talkingpotatoes.pickplaceapi.place.controller;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static talkingpotatoes.pickplaceapi.global.exception.ExceptionCode.*;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.data.jpa.mapping.JpaMetamodelMappingContext;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import talkingpotatoes.pickplaceapi.global.config.SecurityConfig;
import talkingpotatoes.pickplaceapi.global.exception.PlaceException;
import talkingpotatoes.pickplaceapi.global.security.SessionUserPrincipal;
import talkingpotatoes.pickplaceapi.global.security.SpringSecurityAuditorAware;
import talkingpotatoes.pickplaceapi.place.domain.ReportReason;
import talkingpotatoes.pickplaceapi.place.dto.PlaceBookmarkResponse;
import talkingpotatoes.pickplaceapi.place.dto.PlaceLikeResponse;
import talkingpotatoes.pickplaceapi.place.dto.PlaceMarkerResponse;
import talkingpotatoes.pickplaceapi.place.dto.PlaceReportCreateResponse;
import talkingpotatoes.pickplaceapi.place.dto.PlaceReportRequest;
import talkingpotatoes.pickplaceapi.place.service.PlaceReactionService;
import talkingpotatoes.pickplaceapi.user.domain.UserRole;
import talkingpotatoes.pickplaceapi.user.domain.repository.UserRepository;

/**
 * 장소 좋아요·북마크·신고 API 계약 테스트 (MockMvc)
 * <pre>
 *  - 실제 SecurityConfig를 적용해 인증·CSRF에 따른 응답을 검증한다.
 *  - 서비스는 Mock으로 대체하고 경로·HTTP 상태·공통 응답 형식·JSON 필드를 검증한다.
 * </pre>
 */
@DisplayName("장소 좋아요·북마크·신고 API 계약 테스트")
@WebMvcTest({PlaceReactionController.class, MyBookmarkController.class})
@Import({SecurityConfig.class, PlaceReactionControllerTest.AuditingConfig.class})
class PlaceReactionControllerTest {

    private static final String MEMBER_ID = "member";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private PlaceReactionService placeReactionService;
    @MockitoBean
    private UserRepository userRepository; // SessionAuthenticationFilter 의존성
    @MockitoBean
    private JpaMetamodelMappingContext jpaMetamodelMappingContext; // @EnableJpaAuditing 의존성

    @Test
    void PUT_like는_200과_liked_likeCount를_반환한다() throws Exception {
        // Given
        given(placeReactionService.like(1L)).willReturn(new PlaceLikeResponse(true, 3));

        // When & Then
        mockMvc.perform(put("/api/places/{plSrl}/like", 1L).with(loginAs(MEMBER_ID)).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("장소 좋아요 성공"))
                .andExpect(jsonPath("$.data.liked").value(true))
                .andExpect(jsonPath("$.data.likeCount").value(3));
    }

    @Test
    void DELETE_like는_200과_liked_false를_반환한다() throws Exception {
        // Given
        given(placeReactionService.unlike(1L)).willReturn(new PlaceLikeResponse(false, 0));

        // When & Then
        mockMvc.perform(delete("/api/places/{plSrl}/like", 1L).with(loginAs(MEMBER_ID)).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("장소 좋아요 취소 성공"))
                .andExpect(jsonPath("$.data.liked").value(false))
                .andExpect(jsonPath("$.data.likeCount").value(0));
    }

    @Test
    void PUT_DELETE_bookmark는_200과_bookmarked를_반환한다() throws Exception {
        // Given
        given(placeReactionService.bookmark(1L)).willReturn(new PlaceBookmarkResponse(true));
        given(placeReactionService.unbookmark(1L)).willReturn(new PlaceBookmarkResponse(false));

        // When & Then
        mockMvc.perform(put("/api/places/{plSrl}/bookmark", 1L).with(loginAs(MEMBER_ID)).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("장소 북마크 성공"))
                .andExpect(jsonPath("$.data.bookmarked").value(true));
        mockMvc.perform(delete("/api/places/{plSrl}/bookmark", 1L).with(loginAs(MEMBER_ID)).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("장소 북마크 취소 성공"))
                .andExpect(jsonPath("$.data.bookmarked").value(false));
    }

    @Test
    void 신고하면_201과_Location_그리고_plReportSrl을_반환한다() throws Exception {
        // Given
        given(placeReactionService.report(eq(1L), any(PlaceReportRequest.class)))
                .willReturn(new PlaceReportCreateResponse(7L));

        // When & Then
        mockMvc.perform(post("/api/places/{plSrl}/reports", 1L)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"WRONG_LOCATION\",\"detail\":\"  위치가 달라요  \"}")
                        .with(loginAs(MEMBER_ID))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andExpect(header().string(HttpHeaders.LOCATION, "/api/places/1/reports/7"))
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("장소 신고 접수 성공"))
                .andExpect(jsonPath("$.data.plReportSrl").value(7));
        then(placeReactionService).should()
                .report(1L, new PlaceReportRequest(ReportReason.WRONG_LOCATION, "위치가 달라요"));
    }

    @Test
    void 신고사유가_없으면_400_공통에러응답이다() throws Exception {
        // When & Then
        mockMvc.perform(post("/api/places/{plSrl}/reports", 1L)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"detail\":\"내용\"}")
                        .with(loginAs(MEMBER_ID))
                        .with(csrf()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("신고 사유를 선택해 주세요."));
        then(placeReactionService).should(never()).report(anyLong(), any());
    }

    @Test
    void 신고사유가_정해진값이_아니면_400이고_입력값을_반사하지않는다() throws Exception {
        // When & Then
        mockMvc.perform(post("/api/places/{plSrl}/reports", 1L)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"<script>evil</script>\"}")
                        .with(loginAs(MEMBER_ID))
                        .with(csrf()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(content().string(not(containsString("evil"))));
        then(placeReactionService).should(never()).report(anyLong(), any());
    }

    @Test
    void 신고상세가_trim후_500자를_넘으면_400이고_500자는_허용된다() throws Exception {
        // Given
        given(placeReactionService.report(eq(1L), any(PlaceReportRequest.class)))
                .willReturn(new PlaceReportCreateResponse(7L));
        String tooLong = "가".repeat(501);
        String max = "  " + "가".repeat(500) + "  ";

        // When & Then
        mockMvc.perform(post("/api/places/{plSrl}/reports", 1L)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"SPAM\",\"detail\":\"" + tooLong + "\"}")
                        .with(loginAs(MEMBER_ID))
                        .with(csrf()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("신고 상세 내용은 500자 이하로 입력해 주세요."))
                .andExpect(content().string(not(containsString(tooLong))));
        mockMvc.perform(post("/api/places/{plSrl}/reports", 1L)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"SPAM\",\"detail\":\"" + max + "\"}")
                        .with(loginAs(MEMBER_ID))
                        .with(csrf()))
                .andExpect(status().isCreated());
    }

    @Test
    void 신고사유가_숫자나_숫자문자열이면_400이고_입력값을_반사하지않는다() throws Exception {
        // When & Then - enum 순번(2 = SPAM)으로 바인딩되지 않아야 한다
        for (String body : List.of("{\"reason\":2}", "{\"reason\":\"2\"}", "{\"reason\":true}")) {
            mockMvc.perform(post("/api/places/{plSrl}/reports", 1L)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body)
                            .with(loginAs(MEMBER_ID))
                            .with(csrf()))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.success").value(false))
                    .andExpect(jsonPath("$.message").value("요청 본문 또는 입력값 형식이 올바르지 않습니다."));
        }
        then(placeReactionService).should(never()).report(anyLong(), any());
    }

    @Test
    void 신고상세는_코드포인트로_세어_이모지포함_500자는_허용하고_501자는_400이다() throws Exception {
        // Given - "가"×499 + 이모지 1개는 500 코드 포인트(UTF-16으로는 501)
        given(placeReactionService.report(eq(1L), any(PlaceReportRequest.class)))
                .willReturn(new PlaceReportCreateResponse(7L));
        String max = "가".repeat(499) + "\uD83D\uDE00";
        String tooLong = "가".repeat(500) + "\uD83D\uDE00";

        // When & Then
        mockMvc.perform(post("/api/places/{plSrl}/reports", 1L)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"SPAM\",\"detail\":\"" + max + "\"}")
                        .with(loginAs(MEMBER_ID))
                        .with(csrf()))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/places/{plSrl}/reports", 1L)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"SPAM\",\"detail\":\"" + tooLong + "\"}")
                        .with(loginAs(MEMBER_ID))
                        .with(csrf()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("신고 상세 내용은 500자 이하로 입력해 주세요."))
                .andExpect(content().string(not(containsString(tooLong))));
        then(placeReactionService).should(times(1)).report(eq(1L), any(PlaceReportRequest.class));
    }

    @Test
    void 같은장소를_다시신고하면_409_ERR_PLACE_ALREADY_REPORTED다() throws Exception {
        // Given
        given(placeReactionService.report(eq(1L), any(PlaceReportRequest.class)))
                .willThrow(new PlaceException(ERR_PLACE_ALREADY_REPORTED));

        // When & Then
        mockMvc.perform(post("/api/places/{plSrl}/reports", 1L)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"SPAM\"}")
                        .with(loginAs(MEMBER_ID))
                        .with(csrf()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("ERR_PLACE_ALREADY_REPORTED"));
    }

    @Test
    void 본인장소를_신고하면_403_ERR_PLACE_REPORT_OWN_PLACE다() throws Exception {
        // Given
        given(placeReactionService.report(eq(1L), any(PlaceReportRequest.class)))
                .willThrow(new PlaceException(ERR_PLACE_REPORT_OWN_PLACE));

        // When & Then
        mockMvc.perform(post("/api/places/{plSrl}/reports", 1L)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"SPAM\"}")
                        .with(loginAs(MEMBER_ID))
                        .with(csrf()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ERR_PLACE_REPORT_OWN_PLACE"));
    }

    @Test
    void 없는장소에_반응하면_404_ERR_PLACE_NOT_FOUND다() throws Exception {
        // Given
        given(placeReactionService.like(999L)).willThrow(new PlaceException(ERR_PLACE_NOT_FOUND));
        given(placeReactionService.unbookmark(999L)).willThrow(new PlaceException(ERR_PLACE_NOT_FOUND));
        given(placeReactionService.report(eq(999L), any(PlaceReportRequest.class)))
                .willThrow(new PlaceException(ERR_PLACE_NOT_FOUND));

        // When & Then
        mockMvc.perform(put("/api/places/{plSrl}/like", 999L).with(loginAs(MEMBER_ID)).with(csrf()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ERR_PLACE_NOT_FOUND"));
        mockMvc.perform(delete("/api/places/{plSrl}/bookmark", 999L).with(loginAs(MEMBER_ID)).with(csrf()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ERR_PLACE_NOT_FOUND"));
        mockMvc.perform(post("/api/places/{plSrl}/reports", 999L)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"SPAM\"}")
                        .with(loginAs(MEMBER_ID))
                        .with(csrf()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ERR_PLACE_NOT_FOUND"));
    }

    @Test
    void 장소번호가_숫자가_아니면_400_ERR_REQUEST_TYPE_MISMATCH다() throws Exception {
        // When & Then
        mockMvc.perform(put("/api/places/{plSrl}/like", "abc").with(loginAs(MEMBER_ID)).with(csrf()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(ERR_REQUEST_TYPE_MISMATCH.name()));
    }

    @Test
    void 로그인하지않으면_모든_반응API가_401이다() throws Exception {
        // When & Then
        mockMvc.perform(put("/api/places/{plSrl}/like", 1L).with(csrf())).andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/places/{plSrl}/like", 1L).with(csrf())).andExpect(status().isUnauthorized());
        mockMvc.perform(put("/api/places/{plSrl}/bookmark", 1L).with(csrf())).andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/places/{plSrl}/bookmark", 1L).with(csrf()))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/places/{plSrl}/reports", 1L)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"SPAM\"}")
                        .with(csrf()))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/users/me/bookmarks")).andExpect(status().isUnauthorized());
        then(placeReactionService).shouldHaveNoInteractions();
    }

    @Test
    void CSRF토큰없이_좋아요하면_403이다() throws Exception {
        // When & Then
        mockMvc.perform(put("/api/places/{plSrl}/like", 1L).with(loginAs(MEMBER_ID)))
                .andExpect(status().isForbidden());
        then(placeReactionService).shouldHaveNoInteractions();
    }

    @Test
    void 내북마크목록은_장소마커형식으로_반환한다() throws Exception {
        // Given
        given(placeReactionService.findMyBookmarks()).willReturn(List.of(new PlaceMarkerResponse(
                1L, "경복궁", "조선 법궁", "서울 종로구 사직로 161", "광화문", "03045",
                37.5786111111, 126.9772222222, List.of(), List.of("palace"), 5L
        )));

        // When & Then
        mockMvc.perform(get("/api/users/me/bookmarks").with(loginAs(MEMBER_ID)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("내 북마크 목록 조회 성공"))
                .andExpect(jsonPath("$.data", hasSize(1)))
                .andExpect(jsonPath("$.data[0].plSrl").value(1))
                .andExpect(jsonPath("$.data[0].plNm").value("경복궁"))
                .andExpect(jsonPath("$.data[0].tags[0]").value("palace"))
                .andExpect(jsonPath("$.data[0].likeCount").value(5));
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
