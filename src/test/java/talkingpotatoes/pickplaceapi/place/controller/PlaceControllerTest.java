package talkingpotatoes.pickplaceapi.place.controller;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.BDDMockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static talkingpotatoes.pickplaceapi.global.exception.ExceptionCode.ERR_AUTH_ACCESS_DENIED;
import static talkingpotatoes.pickplaceapi.global.exception.ExceptionCode.ERR_PLACE_INVALID_KEYWORD;
import static talkingpotatoes.pickplaceapi.global.exception.ExceptionCode.ERR_PLACE_INVALID_TAG;
import static talkingpotatoes.pickplaceapi.global.exception.ExceptionCode.ERR_PLACE_NOT_FOUND;
import static talkingpotatoes.pickplaceapi.global.exception.ExceptionCode.ERR_PLACE_PHOTO_NOT_FOUND;
import static talkingpotatoes.pickplaceapi.global.exception.ExceptionCode.ERR_REQUEST_MISSING_PARAMETER;
import static talkingpotatoes.pickplaceapi.global.exception.ExceptionCode.ERR_REQUEST_TYPE_MISMATCH;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.IntStream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.data.jpa.mapping.JpaMetamodelMappingContext;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import talkingpotatoes.pickplaceapi.global.config.SecurityConfig;
import talkingpotatoes.pickplaceapi.global.exception.AuthException;
import talkingpotatoes.pickplaceapi.global.exception.PlaceException;
import talkingpotatoes.pickplaceapi.global.security.SessionUserPrincipal;
import talkingpotatoes.pickplaceapi.global.security.SpringSecurityAuditorAware;
import talkingpotatoes.pickplaceapi.place.domain.entity.Place;
import talkingpotatoes.pickplaceapi.place.dto.MapBound;
import talkingpotatoes.pickplaceapi.place.dto.PlaceCreateResponse;
import talkingpotatoes.pickplaceapi.place.dto.PlaceDetailResponse;
import talkingpotatoes.pickplaceapi.place.dto.PlaceMarkerResponse;
import talkingpotatoes.pickplaceapi.place.dto.PlaceMarkerResponse.PlacePhotoResponse;
import talkingpotatoes.pickplaceapi.place.dto.PlaceRequest;
import talkingpotatoes.pickplaceapi.place.dto.PlaceSearchCondition;
import talkingpotatoes.pickplaceapi.place.service.PlaceService;
import talkingpotatoes.pickplaceapi.user.domain.UserRole;
import talkingpotatoes.pickplaceapi.user.domain.repository.UserRepository;

/**
 * 장소 컨트롤러 API 계약 테스트 (MockMvc)
 * <pre>
 *  - 실제 SecurityConfig를 적용해 인증 여부에 따른 응답을 검증한다.
 *  - 서비스는 Mock으로 대체하고 HTTP 상태·공통 응답 형식·JSON 필드를 검증한다.
 * </pre>
 *
 * @author : 박지혁
 * @since : 2026/11/03
 */
@DisplayName("장소 컨트롤러 API 계약 테스트")
@WebMvcTest(PlaceController.class)
@Import({SecurityConfig.class, PlaceControllerTest.AuditingConfig.class})
class PlaceControllerTest {

    private static final String WRITER_ID = "writer-login-id";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private PlaceService placeService;
    @MockitoBean
    private UserRepository userRepository; // SessionAuthenticationFilter 의존성
    @MockitoBean
    private JpaMetamodelMappingContext jpaMetamodelMappingContext; // @EnableJpaAuditing 의존성

    @Test
    void 로그인사용자가_장소상세를_조회하면_공통성공응답과_camelCase_필드를_반환한다() throws Exception {
        // Given
        PlaceDetailResponse response = new PlaceDetailResponse(
                1L, "경복궁", "조선 법궁", "서울 종로구 사직로 161", "광화문", "03045",
                37.5786111111, 126.9772222222,
                List.of(
                        new PlacePhotoResponse(11L, 101L, "gyeongbokgung-1.jpg", ".jpg", "/api/places/1/photos/11"),
                        new PlacePhotoResponse(12L, 102L, "gyeongbokgung-2.png", ".png", "/api/places/1/photos/12")
                ),
                List.of("night", "palace"),
                LocalDateTime.of(2026, 11, 1, 10, 0, 0),
                LocalDateTime.of(2026, 11, 2, 11, 30, 0),
                true,
                12L,
                true,
                false
        );
        given(placeService.findPlaceDetail(1L)).willReturn(response);

        // When & Then
        mockMvc.perform(get("/api/places/{plSrl}", 1L).with(loginAs(WRITER_ID)))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("장소 조회 성공"))
                .andExpect(jsonPath("$.code").doesNotExist())
                .andExpect(jsonPath("$.data.plSrl").value(1))
                .andExpect(jsonPath("$.data.plNm").value("경복궁"))
                .andExpect(jsonPath("$.data.plDesc").value("조선 법궁"))
                .andExpect(jsonPath("$.data.plAddr1").value("서울 종로구 사직로 161"))
                .andExpect(jsonPath("$.data.plAddr2").value("광화문"))
                .andExpect(jsonPath("$.data.plCd").value("03045"))
                .andExpect(jsonPath("$.data.plLat").value(37.5786111111))
                .andExpect(jsonPath("$.data.plLng").value(126.9772222222))
                .andExpect(jsonPath("$.data.isOwner").value(true))
                .andExpect(jsonPath("$.data.likeCount").value(12))
                .andExpect(jsonPath("$.data.liked").value(true))
                .andExpect(jsonPath("$.data.bookmarked").value(false))
                .andExpect(jsonPath("$.data.owner").doesNotExist())
                .andExpect(jsonPath("$.data.createdAt").value(org.hamcrest.Matchers.startsWith("2026-11-01T10:00")))
                .andExpect(jsonPath("$.data.updatedAt").value(org.hamcrest.Matchers.startsWith("2026-11-02T11:30")))
                .andExpect(jsonPath("$.data.photos", hasSize(2)))
                .andExpect(jsonPath("$.data.photos[0].photoFileSrl").value(11))
                .andExpect(jsonPath("$.data.photos[0].fileSrl").value(101))
                .andExpect(jsonPath("$.data.photos[0].fileName").value("gyeongbokgung-1.jpg"))
                .andExpect(jsonPath("$.data.photos[0].fileExtension").value(".jpg"))
                .andExpect(jsonPath("$.data.photos[0].imageUrl").value("/api/places/1/photos/11"))
                .andExpect(jsonPath("$.data.photos[1].photoFileSrl").value(12))
                .andExpect(jsonPath("$.data.photos[1].imageUrl").value("/api/places/1/photos/12"))
                .andExpect(jsonPath("$.data.tags", hasSize(2)))
                .andExpect(jsonPath("$.data.tags[0]").value("night"))
                .andExpect(jsonPath("$.data.tags[1]").value("palace"))
                .andExpect(jsonPath("$.data.createdBy").doesNotExist())
                .andExpect(jsonPath("$.data.updatedBy").doesNotExist())
                .andExpect(content().string(not(containsString(WRITER_ID))));
    }

    @Test
    void 존재하지않는_장소상세를_조회하면_공통에러응답을_반환한다() throws Exception {
        // Given
        given(placeService.findPlaceDetail(999L)).willThrow(new PlaceException(ERR_PLACE_NOT_FOUND));

        // When & Then
        mockMvc.perform(get("/api/places/{plSrl}", 999L).with(loginAs(WRITER_ID)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("ERR_PLACE_NOT_FOUND"))
                .andExpect(jsonPath("$.message").value("요청한 장소를 찾을 수 없습니다."))
                .andExpect(jsonPath("$.data").doesNotExist());
    }

    @Test
    void 로그인하지않은_사용자가_장소상세를_조회하면_401을_반환한다() throws Exception {
        // When & Then
        mockMvc.perform(get("/api/places/{plSrl}", 1L))
                .andExpect(status().isUnauthorized());
        then(placeService).should(never()).findPlaceDetail(any());
    }

    @Test
    void 장소를_등록하면_201과_Location_그리고_data에_생성된_plSrl을_반환한다() throws Exception {
        // Given
        given(placeService.createPlace(any(), any())).willReturn(new PlaceCreateResponse(10L));

        // When & Then
        mockMvc.perform(multipart("/api/places")
                        .file(placeRequestPart())
                        .with(loginAs(WRITER_ID))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andExpect(header().string(HttpHeaders.LOCATION, "/api/places/10"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("장소 등록 성공"))
                .andExpect(jsonPath("$.code").doesNotExist())
                .andExpect(jsonPath("$.data.plSrl").value(10))
                .andExpect(jsonPath("$.data.pl_srl").doesNotExist());
    }

    @Test
    void 작성자가_장소사진을_삭제하면_data없는_공통성공응답을_반환한다() throws Exception {
        // When & Then
        mockMvc.perform(delete("/api/places/{plSrl}/photos/{photoFileSrl}", 1L, 11L)
                        .with(loginAs(WRITER_ID))
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("장소 사진 삭제 성공"))
                .andExpect(jsonPath("$.code").doesNotExist())
                .andExpect(jsonPath("$.data").doesNotExist());
        then(placeService).should().deletePlacePhoto(1L, 11L);
    }

    @Test
    void 다른장소의_사진번호로_삭제하면_공통에러응답을_반환한다() throws Exception {
        // Given - 21번 사진은 2번 장소의 사진이다
        willThrow(new PlaceException(ERR_PLACE_PHOTO_NOT_FOUND)).given(placeService).deletePlacePhoto(1L, 21L);

        // When & Then
        mockMvc.perform(delete("/api/places/{plSrl}/photos/{photoFileSrl}", 1L, 21L)
                        .with(loginAs(WRITER_ID))
                        .with(csrf()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("ERR_PLACE_PHOTO_NOT_FOUND"))
                .andExpect(jsonPath("$.message").value("요청한 장소 사진을 찾을 수 없습니다."))
                .andExpect(jsonPath("$.data").doesNotExist());
    }

    @Test
    void 존재하지않는_사진을_삭제하면_공통에러응답을_반환하고_서버경로를_노출하지않는다() throws Exception {
        // Given
        willThrow(new PlaceException(ERR_PLACE_PHOTO_NOT_FOUND)).given(placeService).deletePlacePhoto(1L, 999L);

        // When & Then
        mockMvc.perform(delete("/api/places/{plSrl}/photos/{photoFileSrl}", 1L, 999L)
                        .with(loginAs(WRITER_ID))
                        .with(csrf()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("ERR_PLACE_PHOTO_NOT_FOUND"))
                .andExpect(jsonPath("$.message").value("요청한 장소 사진을 찾을 수 없습니다."))
                .andExpect(content().string(not(containsString("/"))));
    }

    @Test
    void 작성자가_아닌_사용자가_장소사진을_삭제하면_403을_반환한다() throws Exception {
        // Given
        willThrow(new AuthException(ERR_AUTH_ACCESS_DENIED)).given(placeService).deletePlacePhoto(1L, 11L);

        // When & Then
        mockMvc.perform(delete("/api/places/{plSrl}/photos/{photoFileSrl}", 1L, 11L)
                        .with(loginAs("other"))
                        .with(csrf()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("ERR_AUTH_ACCESS_DENIED"));
    }

    @Test
    void 로그인하지않은_사용자가_장소사진을_삭제하면_401을_반환한다() throws Exception {
        // When & Then
        mockMvc.perform(delete("/api/places/{plSrl}/photos/{photoFileSrl}", 1L, 11L).with(csrf()))
                .andExpect(status().isUnauthorized());
        then(placeService).should(never()).deletePlacePhoto(any(), any());
    }

    @Test
    void CSRF토큰없이_장소사진을_삭제하면_403을_반환한다() throws Exception {
        // When & Then
        mockMvc.perform(delete("/api/places/{plSrl}/photos/{photoFileSrl}", 1L, 11L).with(loginAs(WRITER_ID)))
                .andExpect(status().isForbidden());
        then(placeService).should(never()).deletePlacePhoto(any(), any());
    }

    @Test
    void 작성자가_장소를_수정하면_PATCH_places_plSrl로_200과_data없는_공통성공응답을_반환한다() throws Exception {
        // When & Then
        mockMvc.perform(multipart(HttpMethod.PATCH, "/api/places/{plSrl}", 1L)
                        .file(placeRequestPart())
                        .with(loginAs(WRITER_ID))
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("장소 수정 성공"))
                .andExpect(jsonPath("$.data").doesNotExist());
        then(placeService).should().updatePlace(eq(1L), any(), any());
    }

    @Test
    void 작성자가_장소를_삭제하면_DELETE_places_plSrl로_200과_data없는_공통성공응답을_반환한다() throws Exception {
        // When & Then
        mockMvc.perform(delete("/api/places/{plSrl}", 1L)
                        .with(loginAs(WRITER_ID))
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("장소 삭제 성공"))
                .andExpect(jsonPath("$.data").doesNotExist());
        then(placeService).should().deletePlace(1L);
    }

    @Test
    void 존재하지않는_장소를_삭제하면_404_공통에러응답을_반환한다() throws Exception {
        // Given
        willThrow(new PlaceException(ERR_PLACE_NOT_FOUND)).given(placeService).deletePlace(999L);

        // When & Then
        mockMvc.perform(delete("/api/places/{plSrl}", 999L)
                        .with(loginAs(WRITER_ID))
                        .with(csrf()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("ERR_PLACE_NOT_FOUND"));
    }

    @Test
    void 지도영역을_쿼리파라미터로_GET_조회하면_마커목록을_camelCase로_반환한다() throws Exception {
        // Given
        MapBound expectedBound = new MapBound(37.0, 126.0, 38.0, 127.0);
        given(placeService.findPlacesInMap(expectedBound, PlaceSearchCondition.empty()))
                .willReturn(List.of(new PlaceMarkerResponse(
                        1L, "경복궁", "조선 법궁", "서울 종로구 사직로 161", "광화문", "03045",
                        37.5786111111, 126.9772222222,
                        List.of(new PlacePhotoResponse(
                                11L, 101L, "gyeongbokgung-1.jpg", ".jpg", "/api/places/1/photos/11")),
                        List.of("night", "palace"),
                        4L
                )));

        // When & Then
        mockMvc.perform(get("/api/places")
                        .param("swLat", "37.0")
                        .param("swLng", "126.0")
                        .param("neLat", "38.0")
                        .param("neLng", "127.0")
                        .with(loginAs(WRITER_ID)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("장소 조회 성공"))
                .andExpect(jsonPath("$.data", hasSize(1)))
                .andExpect(jsonPath("$.data[0].plSrl").value(1))
                .andExpect(jsonPath("$.data[0].plNm").value("경복궁"))
                .andExpect(jsonPath("$.data[0].plLat").value(37.5786111111))
                .andExpect(jsonPath("$.data[0].plLng").value(126.9772222222))
                .andExpect(jsonPath("$.data[0].photos[0].photoFileSrl").value(11))
                .andExpect(jsonPath("$.data[0].photos[0].imageUrl").value("/api/places/1/photos/11"))
                .andExpect(jsonPath("$.data[0].tags[0]").value("night"))
                .andExpect(jsonPath("$.data[0].tags[1]").value("palace"))
                .andExpect(jsonPath("$.data[0].likeCount").value(4))
                .andExpect(jsonPath("$.data[0].pl_srl").doesNotExist());
        then(placeService).should().findPlacesInMap(expectedBound, PlaceSearchCondition.empty());
    }

    @Test
    void 지도조회에서_필수_쿼리파라미터가_빠지면_400_공통에러응답을_반환한다() throws Exception {
        // When & Then - neLng 누락
        mockMvc.perform(get("/api/places")
                        .param("swLat", "37.0")
                        .param("swLng", "126.0")
                        .param("neLat", "38.0")
                        .with(loginAs(WRITER_ID)))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("ERR_REQUEST_MISSING_PARAMETER"))
                .andExpect(jsonPath("$.message").value(ERR_REQUEST_MISSING_PARAMETER.getKorErrorMessage()))
                .andExpect(jsonPath("$.data").doesNotExist());
        then(placeService).should(never()).findPlacesInMap(any(), any());
    }

    @Test
    void 장소등록에서_request파트가_빠지면_400_공통에러응답을_반환한다() throws Exception {
        // When & Then - files 파트만 보내고 필수 request 파트는 누락
        mockMvc.perform(multipart("/api/places")
                        .file(new MockMultipartFile("files", "<photo>.jpg", MediaType.IMAGE_JPEG_VALUE, new byte[] {1}))
                        .with(loginAs(WRITER_ID))
                        .with(csrf()))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("ERR_REQUEST_MISSING_PARAMETER"))
                .andExpect(jsonPath("$.message").value(ERR_REQUEST_MISSING_PARAMETER.getKorErrorMessage()))
                .andExpect(jsonPath("$.data").doesNotExist())
                .andExpect(content().string(not(containsString("<photo>"))))
                .andExpect(content().string(not(containsString("request"))));
        then(placeService).should(never()).createPlace(any(), any());
    }

    @Test
    void 장소수정에서_request파트가_빠지면_400_공통에러응답을_반환한다() throws Exception {
        // When & Then
        mockMvc.perform(multipart(HttpMethod.PATCH, "/api/places/{plSrl}", 1L)
                        .file(new MockMultipartFile("files", "<photo>.jpg", MediaType.IMAGE_JPEG_VALUE, new byte[] {1}))
                        .with(loginAs(WRITER_ID))
                        .with(csrf()))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("ERR_REQUEST_MISSING_PARAMETER"))
                .andExpect(jsonPath("$.message").value(ERR_REQUEST_MISSING_PARAMETER.getKorErrorMessage()))
                .andExpect(jsonPath("$.data").doesNotExist())
                .andExpect(content().string(not(containsString("<photo>"))))
                .andExpect(content().string(not(containsString("request"))));
        then(placeService).should(never()).updatePlace(any(), any(), any());
    }

    @Test
    void 지도조회에서_숫자가_아닌_좌표를_보내면_400_공통에러응답을_반환하고_입력값을_반사하지않는다() throws Exception {
        // When & Then
        mockMvc.perform(get("/api/places")
                        .param("swLat", "<script>")
                        .param("swLng", "126.0")
                        .param("neLat", "38.0")
                        .param("neLng", "127.0")
                        .with(loginAs(WRITER_ID)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("ERR_REQUEST_TYPE_MISMATCH"))
                .andExpect(content().string(not(containsString("<script>"))));
        then(placeService).should(never()).findPlacesInMap(any(), any());
    }

    @Test
    void 지도조회에서_위도가_범위를_벗어나면_400_ERR_PLACE_INVALID_LATITUDE를_반환한다() throws Exception {
        // When & Then
        mockMvc.perform(get("/api/places")
                        .param("swLat", "-91")
                        .param("swLng", "126.0")
                        .param("neLat", "38.0")
                        .param("neLng", "127.0")
                        .with(loginAs(WRITER_ID)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("ERR_PLACE_INVALID_LATITUDE"));
        then(placeService).should(never()).findPlacesInMap(any(), any());
    }

    @Test
    void 지도조회에서_경도_남서가_북동보다_크면_400_ERR_PLACE_INVALID_LONGITUDE를_반환한다() throws Exception {
        // When & Then
        mockMvc.perform(get("/api/places")
                        .param("swLat", "37.0")
                        .param("swLng", "128.0")
                        .param("neLat", "38.0")
                        .param("neLng", "127.0")
                        .with(loginAs(WRITER_ID)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ERR_PLACE_INVALID_LONGITUDE"));
        then(placeService).should(never()).findPlacesInMap(any(), any());
    }

    @Test
    void 지도조회에서_좌표가_NaN이면_400_ERR_PLACE_INVALID_MAP을_반환한다() throws Exception {
        // When & Then
        mockMvc.perform(get("/api/places")
                        .param("swLat", "NaN")
                        .param("swLng", "126.0")
                        .param("neLat", "38.0")
                        .param("neLng", "127.0")
                        .with(loginAs(WRITER_ID)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ERR_PLACE_INVALID_MAP"));
        then(placeService).should(never()).findPlacesInMap(any(), any());
    }

    @Test
    void 로그인하지않은_사용자가_지도를_조회하면_401을_반환한다() throws Exception {
        // When & Then
        mockMvc.perform(get("/api/places")
                        .param("swLat", "37.0")
                        .param("swLng", "126.0")
                        .param("neLat", "38.0")
                        .param("neLng", "127.0"))
                .andExpect(status().isUnauthorized());
        then(placeService).should(never()).findPlacesInMap(any(), any());
    }

    @Test
    void 장소번호가_숫자가_아니면_400_공통에러응답을_반환한다() throws Exception {
        // When & Then
        mockMvc.perform(get("/api/places/{plSrl}", "abc").with(loginAs(WRITER_ID)))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("ERR_REQUEST_TYPE_MISMATCH"))
                .andExpect(jsonPath("$.message").value(ERR_REQUEST_TYPE_MISMATCH.getKorErrorMessage()))
                .andExpect(content().string(not(containsString("abc"))));
        then(placeService).should(never()).findPlaceDetail(any());
    }

    @Test
    void 장소사진을_장소범위_경로로_조회하면_이미지를_반환한다() throws Exception {
        // Given
        byte[] imageBytes = {(byte)0xFF, (byte)0xD8, (byte)0xFF};
        given(placeService.displayPhoto(eq(1L), eq(11L), any(HttpHeaders.class))).willAnswer(invocation -> {
            HttpHeaders headers = invocation.getArgument(2);
            headers.add(HttpHeaders.CONTENT_TYPE, MediaType.IMAGE_JPEG_VALUE);
            return new ByteArrayResource(imageBytes);
        });

        // When & Then
        mockMvc.perform(get("/api/places/{plSrl}/photos/{photoFileSrl}", 1L, 11L).with(loginAs(WRITER_ID)))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.IMAGE_JPEG))
                .andExpect(content().bytes(imageBytes));
        then(placeService).should().displayPhoto(eq(1L), eq(11L), any(HttpHeaders.class));
    }

    @Test
    void 다른장소의_사진번호로_사진을_조회하면_404_공통에러응답을_반환한다() throws Exception {
        // Given - 21번 사진은 2번 장소의 사진이다
        given(placeService.displayPhoto(eq(1L), eq(21L), any(HttpHeaders.class)))
                .willThrow(new PlaceException(ERR_PLACE_PHOTO_NOT_FOUND));

        // When & Then
        mockMvc.perform(get("/api/places/{plSrl}/photos/{photoFileSrl}", 1L, 21L).with(loginAs(WRITER_ID)))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("ERR_PLACE_PHOTO_NOT_FOUND"));
    }

    @Test
    void 로그인하지않은_사용자가_장소사진을_조회하면_401을_반환한다() throws Exception {
        // When & Then
        mockMvc.perform(get("/api/places/{plSrl}/photos/{photoFileSrl}", 1L, 11L))
                .andExpect(status().isUnauthorized());
        then(placeService).should(never()).displayPhoto(any(), any(), any());
    }

    @Test
    void 예전_단수형_경로는_더이상_매핑되지않는다() throws Exception {
        // When & Then
        mockMvc.perform(post("/api/place/map")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"swLat\":37.0,\"swLng\":126.0,\"neLat\":38.0,\"neLng\":127.0}")
                        .with(loginAs(WRITER_ID))
                        .with(csrf()))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/place/photos/{photoFileSrl}", 11L).with(loginAs(WRITER_ID)))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/place/{plSrl}", 1L).with(loginAs(WRITER_ID)))
                .andExpect(status().isNotFound());
        then(placeService).shouldHaveNoInteractions();
    }

    @Test
    void 지도조회에서_keyword와_반복_tags를_정규화해_서비스에_넘긴다() throws Exception {
        // Given
        MapBound expectedBound = new MapBound(37.0, 126.0, 38.0, 127.0);
        PlaceSearchCondition expected = new PlaceSearchCondition("야경", List.of("night", "palace"));
        given(placeService.findPlacesInMap(expectedBound, expected)).willReturn(List.of());

        // When & Then
        mockMvc.perform(mapRequest()
                        .param("keyword", "  야경 ")
                        .param("tags", " Night ")
                        .param("tags", "palace")
                        .param("tags", "NIGHT")
                        .with(loginAs(WRITER_ID)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data", hasSize(0)));
        then(placeService).should().findPlacesInMap(expectedBound, expected);
    }

    @Test
    void 지도조회에서_쉼표로_구분한_단일_tags와_반복_tags는_같은_두태그로_검색한다() throws Exception {
        // Given
        MapBound expectedBound = new MapBound(37.0, 126.0, 38.0, 127.0);
        PlaceSearchCondition expected = new PlaceSearchCondition(null, List.of("a", "b"));

        // When
        mockMvc.perform(mapRequest().param("tags", "a,b").with(loginAs(WRITER_ID)))
                .andExpect(status().isOk());
        mockMvc.perform(mapRequest().param("tags", "a").param("tags", "b").with(loginAs(WRITER_ID)))
                .andExpect(status().isOk());

        // Then
        ArgumentCaptor<PlaceSearchCondition> captor = ArgumentCaptor.forClass(PlaceSearchCondition.class);
        then(placeService).should(times(2)).findPlacesInMap(eq(expectedBound), captor.capture());
        assertEquals(List.of(expected, expected), captor.getAllValues());
        assertEquals(List.of("a", "b"), captor.getValue().tags());
    }

    @Test
    void 지도조회에서_반복_tags_값에_쉼표가_있으면_400_ERR_PLACE_INVALID_TAG를_반환한다() throws Exception {
        // When & Then - 값이 여러 개면 Spring이 쉼표로 나누지 않으므로 정규화 규칙이 거부한다
        mockMvc.perform(mapRequest().param("tags", "서울,야경").param("tags", "night").with(loginAs(WRITER_ID)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ERR_PLACE_INVALID_TAG"))
                .andExpect(jsonPath("$.message").value(ERR_PLACE_INVALID_TAG.getKorErrorMessage()));
        then(placeService).should(never()).findPlacesInMap(any(), any());
    }

    @Test
    void 지도조회에서_빈_keyword와_빈_tags는_필터없이_조회한다() throws Exception {
        // When & Then
        mockMvc.perform(mapRequest()
                        .param("keyword", "   ")
                        .param("tags", "")
                        .with(loginAs(WRITER_ID)))
                .andExpect(status().isOk());
        then(placeService).should()
                .findPlacesInMap(new MapBound(37.0, 126.0, 38.0, 127.0), PlaceSearchCondition.empty());
    }

    @Test
    void 지도조회에서_keyword가_50자를_넘으면_400_ERR_PLACE_INVALID_KEYWORD를_반환하고_입력값을_반사하지않는다()
            throws Exception {
        // Given
        String keyword = "<b>" + "a".repeat(48);

        // When & Then
        mockMvc.perform(mapRequest().param("keyword", keyword).with(loginAs(WRITER_ID)))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("ERR_PLACE_INVALID_KEYWORD"))
                .andExpect(jsonPath("$.message").value(ERR_PLACE_INVALID_KEYWORD.getKorErrorMessage()))
                .andExpect(content().string(not(containsString("<b>"))));
        then(placeService).should(never()).findPlacesInMap(any(), any());
    }

    @Test
    void 지도조회에서_keyword가_정확히_50자면_조회한다() throws Exception {
        // When & Then
        mockMvc.perform(mapRequest().param("keyword", "가".repeat(50)).with(loginAs(WRITER_ID)))
                .andExpect(status().isOk());
        then(placeService).should().findPlacesInMap(any(), any());
    }

    @Test
    void 지도조회에서_tags가_11개면_400_ERR_PLACE_INVALID_TAG를_반환한다() throws Exception {
        // Given
        String[] tags = IntStream.rangeClosed(1, 11).mapToObj(i -> "tag" + i).toArray(String[]::new);

        // When & Then
        mockMvc.perform(mapRequest().param("tags", tags).with(loginAs(WRITER_ID)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("ERR_PLACE_INVALID_TAG"))
                .andExpect(jsonPath("$.message").value(ERR_PLACE_INVALID_TAG.getKorErrorMessage()));
        then(placeService).should(never()).findPlacesInMap(any(), any());
    }

    @Test
    void 지도조회에서_tag가_20자를_넘으면_400_ERR_PLACE_INVALID_TAG를_반환한다() throws Exception {
        // When & Then
        mockMvc.perform(mapRequest().param("tags", "<i>" + "a".repeat(18)).with(loginAs(WRITER_ID)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ERR_PLACE_INVALID_TAG"))
                .andExpect(content().string(not(containsString("<i>"))));
        then(placeService).should(never()).findPlacesInMap(any(), any());
    }

    @Test
    void 로그인하지않은_사용자가_검색조건으로_지도를_조회하면_401을_반환한다() throws Exception {
        // When & Then
        mockMvc.perform(mapRequest().param("keyword", "야경").param("tags", "night"))
                .andExpect(status().isUnauthorized());
        then(placeService).should(never()).findPlacesInMap(any(), any());
    }

    @Test
    void 장소등록_request파트의_tags가_서비스에_전달된다() throws Exception {
        // Given
        given(placeService.createPlace(any(), any())).willReturn(new PlaceCreateResponse(10L));

        // When
        mockMvc.perform(multipart("/api/places")
                        .file(placeRequestPart("\"tags\":[\" Night \",\"야경\"]"))
                        .with(loginAs(WRITER_ID))
                        .with(csrf()))
                .andExpect(status().isCreated());

        // Then
        ArgumentCaptor<PlaceRequest> captor = ArgumentCaptor.forClass(PlaceRequest.class);
        then(placeService).should().createPlace(captor.capture(), any());
        assertEquals(List.of(" Night ", "야경"), captor.getValue().getTags());
    }

    @Test
    void 장소수정_request파트의_빈_tags는_빈목록으로_tags가없으면_null로_전달된다() throws Exception {
        // When
        mockMvc.perform(multipart(HttpMethod.PATCH, "/api/places/{plSrl}", 1L)
                        .file(placeRequestPart("\"tags\":[]"))
                        .with(loginAs(WRITER_ID))
                        .with(csrf()))
                .andExpect(status().isOk());
        mockMvc.perform(multipart(HttpMethod.PATCH, "/api/places/{plSrl}", 2L)
                        .file(placeRequestPart())
                        .with(loginAs(WRITER_ID))
                        .with(csrf()))
                .andExpect(status().isOk());

        // Then
        ArgumentCaptor<PlaceRequest> emptyCaptor = ArgumentCaptor.forClass(PlaceRequest.class);
        ArgumentCaptor<PlaceRequest> nullCaptor = ArgumentCaptor.forClass(PlaceRequest.class);
        then(placeService).should().updatePlace(eq(1L), emptyCaptor.capture(), any());
        then(placeService).should().updatePlace(eq(2L), nullCaptor.capture(), any());
        assertEquals(List.of(), emptyCaptor.getValue().getTags());
        assertNull(nullCaptor.getValue().getTags());
    }

    @Test
    void 장소등록에서_태그규칙을_어기면_400_ERR_PLACE_INVALID_TAG_공통에러응답을_반환한다() throws Exception {
        // Given - 태그 검증은 엔티티(서비스 아래)에서 하므로 서비스 예외로 계약만 확인한다
        given(placeService.createPlace(any(), any())).willThrow(new PlaceException(ERR_PLACE_INVALID_TAG));

        // When & Then
        mockMvc.perform(multipart("/api/places")
                        .file(placeRequestPart("\"tags\":[\"aaaaaaaaaaaaaaaaaaaaa\"]"))
                        .with(loginAs(WRITER_ID))
                        .with(csrf()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("ERR_PLACE_INVALID_TAG"))
                .andExpect(jsonPath("$.message").value(ERR_PLACE_INVALID_TAG.getKorErrorMessage()))
                .andExpect(jsonPath("$.data").doesNotExist());
    }

    @Test
    void 장소등록_request의_tags에_쉼표가_든_태그가_있으면_400_ERR_PLACE_INVALID_TAG를_반환한다() throws Exception {
        // Given - 서비스가 엔티티를 만들 때처럼 실제 Place 생성자로 태그 규칙을 적용한다
        given(placeService.createPlace(any(), any())).willAnswer(invocation -> {
            new Place(invocation.getArgument(0, PlaceRequest.class));
            return new PlaceCreateResponse(10L);
        });

        // When & Then
        mockMvc.perform(multipart("/api/places")
                        .file(placeRequestPart("\"tags\":[\"서울,야경\"]"))
                        .with(loginAs(WRITER_ID))
                        .with(csrf()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("ERR_PLACE_INVALID_TAG"))
                .andExpect(jsonPath("$.message").value(ERR_PLACE_INVALID_TAG.getKorErrorMessage()))
                .andExpect(content().string(not(containsString("서울,야경"))));
    }

    private MockHttpServletRequestBuilder mapRequest() {
        return get("/api/places")
                .param("swLat", "37.0")
                .param("swLng", "126.0")
                .param("neLat", "38.0")
                .param("neLng", "127.0");
    }

    private MockMultipartFile placeRequestPart(String extraField) {
        String json = """
                {"plNm":"경복궁","plLat":37.5786111111,"plLng":126.9772222222,%s}
                """.formatted(extraField);
        return new MockMultipartFile("request", "", MediaType.APPLICATION_JSON_VALUE,
                json.getBytes(StandardCharsets.UTF_8));
    }

    private MockMultipartFile placeRequestPart() {
        String json = """
                {"plNm":"경복궁","plDesc":"설명","plAddr1":"서울 종로구 사직로 161","plAddr2":"",\
                "plCd":"03045","plLat":37.5786111111,"plLng":126.9772222222}
                """;
        return new MockMultipartFile("request", "", MediaType.APPLICATION_JSON_VALUE,
                json.getBytes(StandardCharsets.UTF_8));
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
