package talkingpotatoes.pickplaceapi.place.service;

import java.util.List;
import java.util.function.Supplier;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import talkingpotatoes.pickplaceapi.global.security.UserInfoProvider;
import talkingpotatoes.pickplaceapi.place.domain.entity.Place;
import talkingpotatoes.pickplaceapi.place.dto.PlaceBookmarkResponse;
import talkingpotatoes.pickplaceapi.place.dto.PlaceLikeResponse;
import talkingpotatoes.pickplaceapi.place.dto.PlaceMarkerResponse;
import talkingpotatoes.pickplaceapi.place.dto.PlaceReportCreateResponse;
import talkingpotatoes.pickplaceapi.place.dto.PlaceReportRequest;
import talkingpotatoes.pickplaceapi.place.repository.BookmarkRepository;
import talkingpotatoes.pickplaceapi.user.domain.entity.Bookmark;

/**
 * 장소 좋아요·북마크·신고 서비스 (컨트롤러 진입점).
 * 쓰기 메서드는 일부러 트랜잭션 밖에 둔다: 동시 요청의 UNIQUE 위반으로 저장 트랜잭션이 롤백되면
 * 롤백 전용이 된 트랜잭션을 이어 쓰지 않고, 새 트랜잭션에서 상태를 다시 확인해 멱등 성공·409·404로 바꾼다.
 */
@Service
@RequiredArgsConstructor
public class PlaceReactionService {

    private final PlaceReactionCommandService commandService;
    private final PlaceMarkerAssembler placeMarkerAssembler;
    private final BookmarkRepository bookmarkRepository;
    private final UserInfoProvider userInfoProvider;

    /** 좋아요 (멱등). */
    public PlaceLikeResponse like(Long plSrl) {
        try {
            return commandService.addLike(plSrl);
        } catch (DataIntegrityViolationException exception) {
            return commandService.findLikeStateAfterConflict(plSrl)
                    .orElseGet(() -> retryOnce(() -> commandService.addLike(plSrl), exception));
        }
    }

    /** 좋아요 취소 (멱등). */
    public PlaceLikeResponse unlike(Long plSrl) {
        return commandService.removeLike(plSrl);
    }

    /** 북마크 (멱등). */
    public PlaceBookmarkResponse bookmark(Long plSrl) {
        try {
            return commandService.addBookmark(plSrl);
        } catch (DataIntegrityViolationException exception) {
            return commandService.findBookmarkStateAfterConflict(plSrl)
                    .orElseGet(() -> retryOnce(() -> commandService.addBookmark(plSrl), exception));
        }
    }

    /** 북마크 취소 (멱등). */
    public PlaceBookmarkResponse unbookmark(Long plSrl) {
        return commandService.removeBookmark(plSrl);
    }

    /** 신고 접수. 동시 중복 신고의 UNIQUE 위반도 409로 바꾼다. */
    public PlaceReportCreateResponse report(Long plSrl, PlaceReportRequest request) {
        try {
            return commandService.createReport(plSrl, request);
        } catch (DataIntegrityViolationException exception) {
            commandService.resolveReportConflict(plSrl, exception); // 항상 예외를 던진다
            throw exception;
        }
    }

    /**
     * 제약 위반 뒤 내 반응이 없을 때(그 사이 같은 회원의 DELETE가 커밋됨) PUT을 새 트랜잭션에서 한 번 다시 적용한다.
     * 재시도도 제약 위반이면 원래 예외를 던진다. 장소가 없으면 재시도가 404를 그대로 던진다.
     */
    private <T> T retryOnce(Supplier<T> put, DataIntegrityViolationException cause) {
        try {
            return put.get();
        } catch (DataIntegrityViolationException retryFailure) {
            cause.addSuppressed(retryFailure);
            throw cause;
        }
    }

    /** 내 북마크 장소 목록을 최근 북마크순 마커 응답으로 조회한다. */
    @Transactional(readOnly = true)
    public List<PlaceMarkerResponse> findMyBookmarks() {
        List<Place> places = bookmarkRepository.findAllByUserIdWithPlace(userInfoProvider.getUserId()).stream()
                .map(Bookmark::getPlace)
                .toList();
        return placeMarkerAssembler.toMarkers(places);
    }
}
