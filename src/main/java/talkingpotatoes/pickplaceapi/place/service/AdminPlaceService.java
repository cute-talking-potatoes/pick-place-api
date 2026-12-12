package talkingpotatoes.pickplaceapi.place.service;

import static talkingpotatoes.pickplaceapi.global.exception.ExceptionCode.*;

import java.time.LocalDateTime;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import talkingpotatoes.pickplaceapi.global.domain.ActiveStatus;
import talkingpotatoes.pickplaceapi.global.exception.PlaceException;
import talkingpotatoes.pickplaceapi.global.security.UserInfoProvider;
import talkingpotatoes.pickplaceapi.place.domain.entity.Place;
import talkingpotatoes.pickplaceapi.place.dto.AdminPlaceStatusResponse;
import talkingpotatoes.pickplaceapi.place.repository.PlaceReportRepository;
import talkingpotatoes.pickplaceapi.place.repository.PlaceRepository;

/**
 * 관리자 장소 숨김·복구·정책 위반 삭제(논리 삭제) 서비스.
 * 장소 행 쓰기 락 안에서 상태를 바꿔 작성자 수정·삭제, 반응·신고 추가(공유 락)와 직렬화한다.
 */
@Service
@RequiredArgsConstructor
public class AdminPlaceService {

    private final PlaceRepository placeRepository;
    private final PlaceReportRepository placeReportRepository;
    private final UserInfoProvider userInfoProvider;

    /**
     * 장소를 숨기거나(HIDDEN) 복구한다(ACTIVE). 숨기면 그 장소의 PENDING 신고를 RESOLVED로 일괄 처리한다.
     * 없으면 404, 정책 위반 삭제된 장소면 409. 같은 상태로 다시 요청해도 성공이다.
     */
    @Transactional
    public AdminPlaceStatusResponse changeStatus(Long plSrl, ActiveStatus target) {
        Place place = getPlaceForUpdate(plSrl);
        if (target == ActiveStatus.HIDDEN) {
            place.hide();
            return new AdminPlaceStatusResponse(plSrl, place.getPlSts(), resolvePendingReports(place));
        }
        if (target == ActiveStatus.ACTIVE) {
            place.restore();
            return new AdminPlaceStatusResponse(plSrl, place.getPlSts(), 0);
        }
        // 요청 DTO가 HIDDEN·ACTIVE만 넘기므로 여기 오면 호출부 오류다.
        throw new IllegalArgumentException("장소 상태는 HIDDEN 또는 ACTIVE로만 바꿀 수 있습니다.");
    }

    /** 장소를 정책 위반으로 논리 삭제(DELETED)하고 PENDING 신고를 RESOLVED로 처리한다. 이미 DELETED여도 성공이다. */
    @Transactional
    public AdminPlaceStatusResponse deleteByPolicy(Long plSrl) {
        Place place = getPlaceForUpdate(plSrl);
        place.deleteByPolicy();
        return new AdminPlaceStatusResponse(plSrl, place.getPlSts(), resolvePendingReports(place));
    }

    private int resolvePendingReports(Place place) {
        return placeReportRepository.resolveAllPendingByPlace(place, userInfoProvider.getUserId(), LocalDateTime.now());
    }

    // 관리자는 숨김·삭제 장소도 다뤄야 하므로 상태로 거르지 않는다.
    private Place getPlaceForUpdate(Long plSrl) {
        return placeRepository.findByIdForUpdate(plSrl).orElseThrow(() -> new PlaceException(ERR_PLACE_NOT_FOUND));
    }
}
