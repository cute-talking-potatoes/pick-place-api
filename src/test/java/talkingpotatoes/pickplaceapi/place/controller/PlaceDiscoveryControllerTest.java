package talkingpotatoes.pickplaceapi.place.controller;

import static org.mockito.BDDMockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.data.jpa.mapping.JpaMetamodelMappingContext;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import talkingpotatoes.pickplaceapi.global.config.SecurityConfig;
import talkingpotatoes.pickplaceapi.global.security.SessionUserPrincipal;
import talkingpotatoes.pickplaceapi.global.security.SpringSecurityAuditorAware;
import talkingpotatoes.pickplaceapi.place.dto.PlaceListItemResponse;
import talkingpotatoes.pickplaceapi.place.dto.PlaceListResponse;
import talkingpotatoes.pickplaceapi.place.dto.PlaceRecommendationItemResponse;
import talkingpotatoes.pickplaceapi.place.dto.PlaceRecommendationResponse;
import talkingpotatoes.pickplaceapi.place.dto.PlaceReviewPageResponse;
import talkingpotatoes.pickplaceapi.place.dto.PlaceReviewResponse;
import talkingpotatoes.pickplaceapi.place.dto.PlaceTagResponse;
import talkingpotatoes.pickplaceapi.place.service.PlaceRecommendationService;
import talkingpotatoes.pickplaceapi.place.service.PlaceReviewService;
import talkingpotatoes.pickplaceapi.place.service.PlaceService;
import talkingpotatoes.pickplaceapi.user.domain.PreferenceCategory;
import talkingpotatoes.pickplaceapi.user.domain.UserRole;
import talkingpotatoes.pickplaceapi.user.domain.repository.UserRepository;

/** 장소 탐색 경로의 인증·쿼리 인자·JSON 계약을 검증한다. */
@WebMvcTest({PlaceListController.class, PlaceReviewController.class, PlaceRecommendationController.class})
@Import({SecurityConfig.class, PlaceDiscoveryControllerTest.AuditingConfig.class})
class PlaceDiscoveryControllerTest {

    @Autowired
    private MockMvc mockMvc;
    @MockitoBean
    private PlaceService placeService;
    @MockitoBean
    private PlaceReviewService placeReviewService;
    @MockitoBean
    private PlaceRecommendationService placeRecommendationService;
    @MockitoBean
    private UserRepository userRepository;
    @MockitoBean
    private JpaMetamodelMappingContext jpaMetamodelMappingContext;

    @Test
    void 목록_검색조건을_전달하고_페이지와_표지사진을_반환한다() throws Exception {
        PlaceListItemResponse item = new PlaceListItemResponse(
                7L, "한강", "촬영 장소", "서울 영등포구", null, null, 37.5, 127.0,
                "/api/places/7/photos/11"
        );
        given(placeService.findPlaceList("한강", "서울", null, null, null, "NAME", 1, 10))
                .willReturn(new PlaceListResponse(List.of(item), 1, 10, 12, 2, false));

        mockMvc.perform(get("/api/places/search")
                        .param("keyword", "한강").param("region", "서울").param("sort", "NAME")
                        .param("page", "1").param("size", "10").with(login()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.items[0].plSrl").value(7))
                .andExpect(jsonPath("$.data.items[0].coverImageUrl").value("/api/places/7/photos/11"))
                .andExpect(jsonPath("$.data.totalElements").value(12))
                .andExpect(jsonPath("$.data.hasNext").value(false));
    }

    @Test
    void 태그_필터의_반복값과_쉼표를_원문그대로_전달한다() throws Exception {
        given(placeService.findPlaceList(null, null, List.of("산,바다", "자연"), List.of("노을"), null,
                "NEWEST", 0, 20)).willReturn(new PlaceListResponse(List.of(), 0, 20, 0, 0, false));

        mockMvc.perform(get("/api/places/search")
                        .param("background", "산,바다", "자연")
                        .param("timeSlot", "노을")
                        .with(login()))
                .andExpect(status().isOk());
        then(placeService).should().findPlaceList(null, null, List.of("산,바다", "자연"), List.of("노을"), null,
                "NEWEST", 0, 20);
    }

    @Test
    void 리뷰_조회는_로그인이_필요하고_공개_응답을_반환한다() throws Exception {
        PlaceReviewResponse review = new PlaceReviewResponse(
                3L, "리뷰어", "좋아요", 4.5, null, LocalDateTime.of(2026, 12, 1, 10, 0)
        );
        given(placeReviewService.findReviews(7L, 0, 10))
                .willReturn(new PlaceReviewPageResponse(List.of(review), 0, 10, 1, 1, false));

        mockMvc.perform(get("/api/places/{plSrl}/reviews", 7L).param("size", "10"))
                .andExpect(status().isUnauthorized());
        then(placeReviewService).should(never()).findReviews(any(), anyInt(), anyInt());

        mockMvc.perform(get("/api/places/{plSrl}/reviews", 7L).param("size", "10").with(login()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[0].nickname").value("리뷰어"))
                .andExpect(jsonPath("$.data.content[0].plReviewRating").value(4.5))
                .andExpect(jsonPath("$.data.totalElements").value(1));
    }

    @Test
    void 추천_조회는_로그인이_필요하고_일치_근거를_반환한다() throws Exception {
        PlaceListItemResponse place = new PlaceListItemResponse(
                7L, "한강", "촬영 장소", "서울", null, null, 37.5, 127.0, null);
        PlaceRecommendationItemResponse item = new PlaceRecommendationItemResponse(place, 1,
                List.of(new PlaceTagResponse(PreferenceCategory.BACKGROUND, "자연")));
        given(placeRecommendationService.recommend(12))
                .willReturn(new PlaceRecommendationResponse(List.of(item), null));

        mockMvc.perform(get("/api/places/recommendations"))
                .andExpect(status().isUnauthorized());
        then(placeRecommendationService).should(never()).recommend(anyInt());

        mockMvc.perform(get("/api/places/recommendations").with(login()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].plSrl").value(7))
                .andExpect(jsonPath("$.data.items[0].matchCount").value(1))
                .andExpect(jsonPath("$.data.items[0].matchingTags[0].value").value("자연"))
                .andExpect(jsonPath("$.data.reason").value((Object) null));
    }

    private RequestPostProcessor login() {
        SessionUserPrincipal principal = new SessionUserPrincipal(1L, "reader", UserRole.USER);
        return authentication(new UsernamePasswordAuthenticationToken(
                principal, null, List.of(new SimpleGrantedAuthority("ROLE_USER"))
        ));
    }

    @TestConfiguration
    static class AuditingConfig {
        @Bean(name = "springSecurityAuditorAware")
        SpringSecurityAuditorAware springSecurityAuditorAware() {
            return new SpringSecurityAuditorAware();
        }
    }
}
