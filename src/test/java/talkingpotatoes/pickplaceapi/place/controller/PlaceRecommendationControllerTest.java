package talkingpotatoes.pickplaceapi.place.controller;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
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
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import talkingpotatoes.pickplaceapi.global.config.SecurityConfig;
import talkingpotatoes.pickplaceapi.global.exception.PlaceException;
import talkingpotatoes.pickplaceapi.global.security.SessionUserPrincipal;
import talkingpotatoes.pickplaceapi.global.security.SpringSecurityAuditorAware;
import talkingpotatoes.pickplaceapi.place.domain.GeoPoint;
import talkingpotatoes.pickplaceapi.place.domain.RecommendationType;
import talkingpotatoes.pickplaceapi.place.dto.PlaceMarkerResponse;
import talkingpotatoes.pickplaceapi.place.dto.PlaceRecommendationRequest;
import talkingpotatoes.pickplaceapi.place.dto.PlaceRecommendationResponse;
import talkingpotatoes.pickplaceapi.place.dto.RecommendedPlaceResponse;
import talkingpotatoes.pickplaceapi.place.service.recommendation.PlaceRecommendationService;
import talkingpotatoes.pickplaceapi.user.domain.UserRole;
import talkingpotatoes.pickplaceapi.user.domain.repository.UserRepository;

/**
 * 추천 장소 목록 API 계약 테스트 (MockMvc)
 * <pre>
 *  - 실제 SecurityConfig를 적용해 401을 검증하고, 서비스는 Mock으로 대체해 파라미터 검증과 응답 필드를 검증한다.
 * </pre>
 */
@DisplayName("추천 장소 목록 API 계약 테스트")
@WebMvcTest(PlaceRecommendationController.class)
@Import({SecurityConfig.class, PlaceRecommendationControllerTest.AuditingConfig.class})
class PlaceRecommendationControllerTest {

    private static final String URL = "/api/places/recommendations";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private PlaceRecommendationService recommendationService;
    @MockitoBean
    private UserRepository userRepository; // SessionAuthenticationFilter 의존성
    @MockitoBean
    private JpaMetamodelMappingContext jpaMetamodelMappingContext; // @EnableJpaAuditing 의존성

    @Test
    void 파라미터없이_요청하면_LATEST_20개로_서비스를_부르고_마커형식과_근거필드를_돌려준다() throws Exception {
        // Given
        given(recommendationService.recommend(PlaceRecommendationRequest.of(null, null, null, null, null)))
                .willReturn(new PlaceRecommendationResponse(RecommendationType.LATEST, List.of(
                        new RecommendedPlaceResponse(marker(1L), null, null))));

        // When & Then
        mockMvc.perform(get(URL).with(loginAs()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("추천 장소 조회 성공"))
                .andExpect(jsonPath("$.data.appliedSort").value("LATEST"))
                .andExpect(jsonPath("$.data.places", hasSize(1)))
                .andExpect(jsonPath("$.data.places[0].plSrl").value(1))
                .andExpect(jsonPath("$.data.places[0].plNm").value("경복궁"))
                .andExpect(jsonPath("$.data.places[0].plLat").value(37.5786111111))
                .andExpect(jsonPath("$.data.places[0].photos").isArray())
                .andExpect(jsonPath("$.data.places[0].tags[0]").value("palace"))
                .andExpect(jsonPath("$.data.places[0].likeCount").value(5))
                // 근거 필드는 해당 방식이 아니면 null로 항상 내려간다
                .andExpect(jsonPath("$.data.places[0].distanceKm").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.data.places[0].distanceKm").hasJsonPath())
                .andExpect(jsonPath("$.data.places[0].matchedTagCount").hasJsonPath())
                .andExpect(jsonPath("$.data.places[0].matchedTagCount").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.data.places[0].place").doesNotExist());
    }

    @Test
    void 정렬_개수_좌표_태그를_정규화해_서비스에_넘기고_근거필드를_싣는다() throws Exception {
        // Given
        PlaceRecommendationRequest expected = new PlaceRecommendationRequest(
                RecommendationType.DISTANCE, 5, new GeoPoint(37.5, 127.0), List.of("night", "sea"));
        given(recommendationService.recommend(expected))
                .willReturn(new PlaceRecommendationResponse(RecommendationType.DISTANCE, List.of(
                        new RecommendedPlaceResponse(marker(2L), 1.234, null))));

        // When & Then
        mockMvc.perform(get(URL).with(loginAs())
                        .param("sort", "DiStAnCe")
                        .param("size", "5")
                        .param("lat", "37.5")
                        .param("lng", "127.0")
                        .param("tags", "Night,sea"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.appliedSort").value("DISTANCE"))
                .andExpect(jsonPath("$.data.places[0].distanceKm").value(1.234))
                .andExpect(jsonPath("$.data.places[0].matchedTagCount").value(org.hamcrest.Matchers.nullValue()));
    }

    @Test
    void 태그순_응답은_matchedTagCount를_싣고_대체되면_appliedSort가_POPULAR다() throws Exception {
        // Given
        given(recommendationService.recommend(any(PlaceRecommendationRequest.class)))
                .willReturn(new PlaceRecommendationResponse(RecommendationType.TAGS, List.of(
                        new RecommendedPlaceResponse(marker(3L), null, 2))))
                .willReturn(new PlaceRecommendationResponse(RecommendationType.POPULAR, List.of()));

        // When & Then
        mockMvc.perform(get(URL).with(loginAs()).param("sort", "tags").param("tags", "night"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.appliedSort").value("TAGS"))
                .andExpect(jsonPath("$.data.places[0].matchedTagCount").value(2));
        mockMvc.perform(get(URL).with(loginAs()).param("sort", "tags"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.appliedSort").value("POPULAR"))
                .andExpect(jsonPath("$.data.places", hasSize(0)));
    }

    @Test
    void 로그인하지않으면_401이다() throws Exception {
        // When & Then
        mockMvc.perform(get(URL)).andExpect(status().isUnauthorized());
        then(recommendationService).shouldHaveNoInteractions();
    }

    @Test
    void 잘못된_정렬이면_400_고정메시지이고_입력값을_반사하지않는다() throws Exception {
        // When & Then
        mockMvc.perform(get(URL).with(loginAs()).param("sort", "<script>evil"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value(ERR_PLACE_INVALID_RECOMMENDATION_SORT.name()))
                .andExpect(content().string(not(containsString("evil"))));
        then(recommendationService).shouldHaveNoInteractions();
    }

    @Test
    void 개수가_범위밖이거나_숫자가아니면_400이다() throws Exception {
        // When & Then
        for (String size : List.of("0", "51", "-3")) {
            mockMvc.perform(get(URL).with(loginAs()).param("size", size))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value(ERR_PLACE_INVALID_RECOMMENDATION_SIZE.name()));
        }
        mockMvc.perform(get(URL).with(loginAs()).param("size", "evil99"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(ERR_REQUEST_TYPE_MISMATCH.name()))
                .andExpect(content().string(not(containsString("evil99"))));
        then(recommendationService).shouldHaveNoInteractions();
    }

    @Test
    void 좌표가_하나만있거나_범위밖이거나_NaN이거나_숫자가아니면_400이다() throws Exception {
        // When & Then
        mockMvc.perform(get(URL).with(loginAs()).param("sort", "distance").param("lat", "37.5"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(ERR_PLACE_INVALID_RECOMMENDATION_ORIGIN.name()));
        mockMvc.perform(get(URL).with(loginAs()).param("sort", "distance").param("lng", "127.0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(ERR_PLACE_INVALID_RECOMMENDATION_ORIGIN.name()));
        mockMvc.perform(get(URL).with(loginAs()).param("lat", "91").param("lng", "127.0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(ERR_PLACE_INVALID_LATITUDE.name()));
        mockMvc.perform(get(URL).with(loginAs()).param("lat", "NaN").param("lng", "127.0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(ERR_PLACE_INVALID_LATITUDE.name()));
        mockMvc.perform(get(URL).with(loginAs()).param("lat", "37.5").param("lng", "181"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(ERR_PLACE_INVALID_LONGITUDE.name()));
        mockMvc.perform(get(URL).with(loginAs()).param("lat", "evilLat").param("lng", "127.0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(ERR_REQUEST_TYPE_MISMATCH.name()))
                .andExpect(content().string(not(containsString("evilLat"))));
        then(recommendationService).shouldHaveNoInteractions();
    }

    @Test
    void 태그가_규칙위반이면_400_ERR_PLACE_INVALID_TAG다() throws Exception {
        // When & Then
        mockMvc.perform(get(URL).with(loginAs()).param("sort", "tags").param("tags", "x".repeat(21)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(ERR_PLACE_INVALID_TAG.name()))
                .andExpect(content().string(not(containsString("x".repeat(21)))));
        then(recommendationService).shouldHaveNoInteractions();
    }

    @Test
    void 거리순_기준위치가_없으면_400_ERR_PLACE_RECOMMENDATION_ORIGIN_REQUIRED다() throws Exception {
        // Given
        given(recommendationService.recommend(any(PlaceRecommendationRequest.class)))
                .willThrow(new PlaceException(ERR_PLACE_RECOMMENDATION_ORIGIN_REQUIRED));

        // When & Then
        mockMvc.perform(get(URL).with(loginAs()).param("sort", "distance"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value(ERR_PLACE_RECOMMENDATION_ORIGIN_REQUIRED.name()));
    }

    private static PlaceMarkerResponse marker(Long plSrl) {
        return new PlaceMarkerResponse(plSrl, "경복궁", "조선 법궁", "서울 종로구 사직로 161", "광화문", "03045",
                37.5786111111, 126.9772222222, List.of(), List.of("palace"), 5L);
    }

    private RequestPostProcessor loginAs() {
        SessionUserPrincipal principal = new SessionUserPrincipal(1L, "member", UserRole.USER);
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
