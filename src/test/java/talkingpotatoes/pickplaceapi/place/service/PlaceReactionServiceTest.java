package talkingpotatoes.pickplaceapi.place.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.BDDMockito.*;
import static talkingpotatoes.pickplaceapi.global.exception.ExceptionCode.*;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

import talkingpotatoes.pickplaceapi.global.exception.PlaceException;
import talkingpotatoes.pickplaceapi.global.security.UserInfoProvider;
import talkingpotatoes.pickplaceapi.place.domain.ReportReason;
import talkingpotatoes.pickplaceapi.place.dto.PlaceBookmarkResponse;
import talkingpotatoes.pickplaceapi.place.dto.PlaceLikeResponse;
import talkingpotatoes.pickplaceapi.place.dto.PlaceReportCreateResponse;
import talkingpotatoes.pickplaceapi.place.dto.PlaceReportRequest;
import talkingpotatoes.pickplaceapi.place.repository.BookmarkRepository;

/**
 * 반응 서비스의 제약 위반 처리 단위 테스트
 * <pre>
 *  - 저장 트랜잭션이 DataIntegrityViolationException으로 끝났을 때 새 트랜잭션의 확인 결과로 응답하는지 검증한다.
 * </pre>
 */
@DisplayName("장소 반응 서비스 제약 위반 처리 테스트")
@ExtendWith(MockitoExtension.class)
class PlaceReactionServiceTest {

    @Mock
    private PlaceReactionCommandService commandService;
    @Mock
    private PlaceMarkerAssembler placeMarkerAssembler;
    @Mock
    private BookmarkRepository bookmarkRepository;
    @Mock
    private UserInfoProvider userInfoProvider;

    private PlaceReactionService placeReactionService;

    @BeforeEach
    void setUp() {
        placeReactionService = new PlaceReactionService(
                commandService, placeMarkerAssembler, bookmarkRepository, userInfoProvider);
    }

    @Test
    void 좋아요_저장이_UNIQUE위반이면_확인결과로_멱등성공한다() {
        // Given
        DataIntegrityViolationException cause = new DataIntegrityViolationException("duplicate");
        given(commandService.addLike(1L)).willThrow(cause);
        given(commandService.findLikeStateAfterConflict(1L))
                .willReturn(Optional.of(new PlaceLikeResponse(true, 2)));

        // When & Then
        assertEquals(new PlaceLikeResponse(true, 2), placeReactionService.like(1L));
        then(commandService).should(times(1)).addLike(1L);
    }

    @Test
    void 좋아요_UNIQUE위반_뒤_내좋아요가_이미_삭제되었으면_PUT을_한번_다시적용해_성공한다() {
        // Given - 충돌 뒤 복구 확인 전에 같은 회원의 DELETE가 커밋된 상황
        DataIntegrityViolationException cause = new DataIntegrityViolationException("duplicate");
        given(commandService.addLike(1L)).willThrow(cause).willReturn(new PlaceLikeResponse(true, 1));
        given(commandService.findLikeStateAfterConflict(1L)).willReturn(Optional.empty());

        // When & Then
        assertEquals(new PlaceLikeResponse(true, 1), placeReactionService.like(1L));
        then(commandService).should(times(2)).addLike(1L);
    }

    @Test
    void 좋아요_재시도도_제약위반이면_원래예외를_던진다() {
        // Given
        DataIntegrityViolationException cause = new DataIntegrityViolationException("duplicate");
        given(commandService.addLike(1L)).willThrow(cause)
                .willThrow(new DataIntegrityViolationException("again"));
        given(commandService.findLikeStateAfterConflict(1L)).willReturn(Optional.empty());

        // When & Then
        assertSame(cause, assertThrows(DataIntegrityViolationException.class, () -> placeReactionService.like(1L)));
        then(commandService).should(times(2)).addLike(1L);
    }

    @Test
    void 좋아요_재시도_때_장소가_없으면_404다() {
        // Given
        DataIntegrityViolationException cause = new DataIntegrityViolationException("duplicate");
        given(commandService.addLike(1L)).willThrow(cause)
                .willThrow(new PlaceException(ERR_PLACE_NOT_FOUND));
        given(commandService.findLikeStateAfterConflict(1L)).willReturn(Optional.empty());

        // When & Then
        PlaceException exception = assertThrows(PlaceException.class, () -> placeReactionService.like(1L));
        assertEquals(ERR_PLACE_NOT_FOUND.name(), exception.getCode());
    }

    @Test
    void 좋아요_UNIQUE위반_확인때_장소가_없으면_재시도없이_404다() {
        // Given
        given(commandService.addLike(1L)).willThrow(new DataIntegrityViolationException("duplicate"));
        given(commandService.findLikeStateAfterConflict(1L)).willThrow(new PlaceException(ERR_PLACE_NOT_FOUND));

        // When & Then
        PlaceException exception = assertThrows(PlaceException.class, () -> placeReactionService.like(1L));
        assertEquals(ERR_PLACE_NOT_FOUND.name(), exception.getCode());
        then(commandService).should(times(1)).addLike(1L);
    }

    @Test
    void 북마크_저장이_UNIQUE위반이면_확인결과로_멱등성공한다() {
        // Given
        DataIntegrityViolationException cause = new DataIntegrityViolationException("duplicate");
        given(commandService.addBookmark(1L)).willThrow(cause);
        given(commandService.findBookmarkStateAfterConflict(1L))
                .willReturn(Optional.of(new PlaceBookmarkResponse(true)));

        // When & Then
        assertEquals(new PlaceBookmarkResponse(true), placeReactionService.bookmark(1L));
        then(commandService).should(times(1)).addBookmark(1L);
    }

    @Test
    void 북마크_UNIQUE위반_뒤_내북마크가_이미_삭제되었으면_PUT을_한번_다시적용해_성공한다() {
        // Given
        DataIntegrityViolationException cause = new DataIntegrityViolationException("duplicate");
        given(commandService.addBookmark(1L)).willThrow(cause).willReturn(new PlaceBookmarkResponse(true));
        given(commandService.findBookmarkStateAfterConflict(1L)).willReturn(Optional.empty());

        // When & Then
        assertEquals(new PlaceBookmarkResponse(true), placeReactionService.bookmark(1L));
        then(commandService).should(times(2)).addBookmark(1L);
    }

    @Test
    void 북마크_재시도도_제약위반이면_원래예외를_던진다() {
        // Given
        DataIntegrityViolationException cause = new DataIntegrityViolationException("duplicate");
        given(commandService.addBookmark(1L)).willThrow(cause)
                .willThrow(new DataIntegrityViolationException("again"));
        given(commandService.findBookmarkStateAfterConflict(1L)).willReturn(Optional.empty());

        // When & Then
        assertSame(cause,
                assertThrows(DataIntegrityViolationException.class, () -> placeReactionService.bookmark(1L)));
    }

    @Test
    void 북마크_재시도_때_장소가_없으면_404다() {
        // Given
        given(commandService.addBookmark(1L)).willThrow(new DataIntegrityViolationException("duplicate"))
                .willThrow(new PlaceException(ERR_PLACE_NOT_FOUND));
        given(commandService.findBookmarkStateAfterConflict(1L)).willReturn(Optional.empty());

        // When & Then
        PlaceException exception = assertThrows(PlaceException.class, () -> placeReactionService.bookmark(1L));
        assertEquals(ERR_PLACE_NOT_FOUND.name(), exception.getCode());
    }

    @Test
    void 신고_저장이_UNIQUE위반이면_409로_바뀐다() {
        // Given
        PlaceReportRequest request = new PlaceReportRequest(ReportReason.SPAM, null);
        DataIntegrityViolationException cause = new DataIntegrityViolationException("duplicate");
        given(commandService.createReport(1L, request)).willThrow(cause);
        willThrow(new PlaceException(ERR_PLACE_ALREADY_REPORTED)).given(commandService)
                .resolveReportConflict(1L, cause);

        // When & Then
        PlaceException exception = assertThrows(PlaceException.class, () -> placeReactionService.report(1L, request));
        assertEquals(ERR_PLACE_ALREADY_REPORTED.name(), exception.getCode());
    }

    @Test
    void 신고_저장이_성공하면_새신고번호를_돌려준다() {
        // Given
        PlaceReportRequest request = new PlaceReportRequest(ReportReason.SPAM, null);
        given(commandService.createReport(1L, request)).willReturn(new PlaceReportCreateResponse(9L));

        // When & Then
        assertEquals(new PlaceReportCreateResponse(9L), placeReactionService.report(1L, request));
        then(commandService).should(never()).resolveReportConflict(any(), any());
    }
}
