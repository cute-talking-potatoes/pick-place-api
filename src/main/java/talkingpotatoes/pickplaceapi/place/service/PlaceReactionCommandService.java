package talkingpotatoes.pickplaceapi.place.service;

import static talkingpotatoes.pickplaceapi.global.exception.ExceptionCode.*;

import java.util.Optional;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import talkingpotatoes.pickplaceapi.global.exception.PlaceException;
import talkingpotatoes.pickplaceapi.global.security.UserInfoProvider;
import talkingpotatoes.pickplaceapi.place.domain.entity.Place;
import talkingpotatoes.pickplaceapi.place.domain.entity.PlaceLike;
import talkingpotatoes.pickplaceapi.place.domain.entity.PlaceReport;
import talkingpotatoes.pickplaceapi.place.dto.PlaceBookmarkResponse;
import talkingpotatoes.pickplaceapi.place.dto.PlaceLikeResponse;
import talkingpotatoes.pickplaceapi.place.dto.PlaceReportCreateResponse;
import talkingpotatoes.pickplaceapi.place.dto.PlaceReportRequest;
import talkingpotatoes.pickplaceapi.place.repository.BookmarkRepository;
import talkingpotatoes.pickplaceapi.place.repository.PlaceLikeRepository;
import talkingpotatoes.pickplaceapi.place.repository.PlaceReportRepository;
import talkingpotatoes.pickplaceapi.place.repository.PlaceRepository;
import talkingpotatoes.pickplaceapi.user.domain.entity.Bookmark;
import talkingpotatoes.pickplaceapi.user.domain.entity.User;

/**
 * 좋아요·북마크·신고의 트랜잭션 단위 작업.
 * PlaceReactionService가 부르며, 저장 중 제약 위반(DataIntegrityViolationException)이 나면 이 트랜잭션은 롤백되고
 * PlaceReactionService가 새 트랜잭션의 *AfterConflict / resolveReportConflict로 결과를 다시 판단한다
 * (좋아요·북마크는 그 사이 내 반응이 지워졌으면 PUT을 한 번 다시 적용한다).
 * 반응 추가는 장소 행을 공유 락으로 조회해 장소 삭제(쓰기 락)와 직렬화한다.
 */
@Service
@RequiredArgsConstructor
public class PlaceReactionCommandService {

    private final UserInfoProvider userInfoProvider;
    private final PlaceRepository placeRepository;
    private final PlaceLikeRepository placeLikeRepository;
    private final BookmarkRepository bookmarkRepository;
    private final PlaceReportRepository placeReportRepository;

    /** 좋아요를 추가한다. 이미 있으면 그대로 두고 현재 상태를 돌려준다. */
    @Transactional
    public PlaceLikeResponse addLike(Long plSrl) {
        Place place = getPlaceForShare(plSrl);
        User user = userInfoProvider.getUser();
        if (!placeLikeRepository.existsByPlaceAndUser(place, user)) {
            placeLikeRepository.saveAndFlush(new PlaceLike(user, place)); // 제약 위반이 이 메서드 안에서 드러나게 즉시 flush
        }
        return new PlaceLikeResponse(true, placeLikeRepository.countByPlace(place));
    }

    /** 좋아요를 지우고 남은 좋아요 수를 돌려준다. 없어도 성공이다. */
    @Transactional
    public PlaceLikeResponse removeLike(Long plSrl) {
        // MySQL REPEATABLE READ의 스냅샷은 첫 일반 SELECT에서 만들어진다. 집계 전 쿼리를 잠금 읽기·DELETE로만 두어
        // 같은 회원의 동시 취소가 먼저 커밋해도 집계(countByPlace)가 그 삭제를 보게 한다.
        Place place = getPlaceForShare(plSrl);
        placeLikeRepository.deleteByPlaceAndUserId(place, userInfoProvider.getUserId());
        return new PlaceLikeResponse(false, placeLikeRepository.countByPlace(place));
    }

    /** 좋아요 저장의 제약 위반 뒤 상태를 확인한다. 장소가 없으면 404, 내 좋아요가 있으면 그 상태, 없으면 빈 값. */
    @Transactional(readOnly = true)
    public Optional<PlaceLikeResponse> findLikeStateAfterConflict(Long plSrl) {
        Place place = getPlace(plSrl);
        if (!placeLikeRepository.existsByPlaceAndUser(place, userInfoProvider.getUser())) {
            return Optional.empty();
        }
        return Optional.of(new PlaceLikeResponse(true, placeLikeRepository.countByPlace(place)));
    }

    /** 북마크를 추가한다(메모·평가 없음). 이미 있으면 그대로 둔다. */
    @Transactional
    public PlaceBookmarkResponse addBookmark(Long plSrl) {
        Place place = getPlaceForShare(plSrl);
        User user = userInfoProvider.getUser();
        if (!bookmarkRepository.existsByPlaceAndUser(place, user)) {
            bookmarkRepository.saveAndFlush(new Bookmark(user, place));
        }
        return new PlaceBookmarkResponse(true);
    }

    /** 북마크를 지운다. 없어도 성공이다. */
    @Transactional
    public PlaceBookmarkResponse removeBookmark(Long plSrl) {
        Place place = getPlace(plSrl);
        bookmarkRepository.deleteByPlaceAndUser(place, userInfoProvider.getUser());
        return new PlaceBookmarkResponse(false);
    }

    /** 북마크 저장의 제약 위반 뒤 상태를 확인한다. 규칙은 findLikeStateAfterConflict와 같다. */
    @Transactional(readOnly = true)
    public Optional<PlaceBookmarkResponse> findBookmarkStateAfterConflict(Long plSrl) {
        Place place = getPlace(plSrl);
        if (!bookmarkRepository.existsByPlaceAndUser(place, userInfoProvider.getUser())) {
            return Optional.empty();
        }
        return Optional.of(new PlaceBookmarkResponse(true));
    }

    /**
     * 신고를 PENDING으로 저장한다.
     * 순서: 장소 없음 404 → 본인 장소 403(작성자 판단은 checkUserAuthorization과 같은 createdBy 기준) → 중복 409.
     */
    @Transactional
    public PlaceReportCreateResponse createReport(Long plSrl, PlaceReportRequest request) {
        Place place = getPlaceForShare(plSrl);
        if (userInfoProvider.getUserId().equals(place.getCreatedBy())) {
            throw new PlaceException(ERR_PLACE_REPORT_OWN_PLACE);
        }
        User reporter = userInfoProvider.getUser();
        if (placeReportRepository.existsByPlaceAndReporter(place, reporter)) {
            throw new PlaceException(ERR_PLACE_ALREADY_REPORTED);
        }
        PlaceReport report = placeReportRepository.saveAndFlush(
                new PlaceReport(reporter, place, request.reason(), request.detail()));
        return new PlaceReportCreateResponse(report.getPlReportSrl());
    }

    /** 신고 저장의 제약 위반을 해석한다. 장소가 없으면 404, 이미 신고했으면 409, 그 밖은 원래 예외를 던진다. */
    @Transactional(readOnly = true)
    public void resolveReportConflict(Long plSrl, DataIntegrityViolationException cause) {
        Place place = getPlace(plSrl);
        if (placeReportRepository.existsByPlaceAndReporter(place, userInfoProvider.getUser())) {
            throw new PlaceException(ERR_PLACE_ALREADY_REPORTED);
        }
        throw cause;
    }

    /** 노출 중(ACTIVE)인 장소를 읽는다. 숨김·삭제된 장소는 없는 장소와 같이 404다(반응 취소 포함). */
    private Place getPlace(Long plSrl) {
        return placeRepository.findById(plSrl)
                .filter(Place::isActive)
                .orElseThrow(() -> new PlaceException(ERR_PLACE_NOT_FOUND));
    }

    /** 노출 중(ACTIVE)인 장소를 공유 락으로 읽는다. 관리자 숨김(쓰기 락)이 먼저 커밋됐으면 락을 얻은 뒤 404다. */
    private Place getPlaceForShare(Long plSrl) {
        return placeRepository.findByIdForShare(plSrl)
                .filter(Place::isActive)
                .orElseThrow(() -> new PlaceException(ERR_PLACE_NOT_FOUND));
    }
}
