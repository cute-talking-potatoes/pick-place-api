package talkingpotatoes.pickplaceapi.place.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.BDDMockito.*;
import static talkingpotatoes.pickplaceapi.global.exception.ExceptionCode.*;

import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import talkingpotatoes.pickplaceapi.global.exception.PlaceException;
import talkingpotatoes.pickplaceapi.global.security.UserInfoProvider;
import talkingpotatoes.pickplaceapi.place.domain.entity.Place;
import talkingpotatoes.pickplaceapi.place.dto.PlaceLikeResponse;
import talkingpotatoes.pickplaceapi.place.dto.PlaceRequest;
import talkingpotatoes.pickplaceapi.place.repository.BookmarkRepository;
import talkingpotatoes.pickplaceapi.place.repository.PlaceLikeRepository;
import talkingpotatoes.pickplaceapi.place.repository.PlaceReportRepository;
import talkingpotatoes.pickplaceapi.place.repository.PlaceRepository;

/**
 * 좋아요 취소의 조회 순서 단위 테스트
 * <pre>
 *  - MySQL REPEATABLE READ에서는 첫 일반(비잠금) SELECT가 일관성 읽기 스냅샷을 만든다.
 *  - 취소 뒤 집계가 앞선 커밋을 보려면 집계 전 쿼리가 모두 잠금 읽기·DML이어야 하므로 그 순서를 검증한다.
 * </pre>
 */
@DisplayName("좋아요 취소 조회 순서 테스트")
@ExtendWith(MockitoExtension.class)
class PlaceReactionCommandServiceTest {

    @Mock
    private UserInfoProvider userInfoProvider;
    @Mock
    private PlaceRepository placeRepository;
    @Mock
    private PlaceLikeRepository placeLikeRepository;
    @Mock
    private BookmarkRepository bookmarkRepository;
    @Mock
    private PlaceReportRepository placeReportRepository;

    @InjectMocks
    private PlaceReactionCommandService commandService;

    @Test
    void 좋아요취소는_잠금읽기와_DELETE_뒤에_처음으로_일반조회인_집계를_한다() {
        // Given
        Place place = new Place(new PlaceRequest(
                "경복궁", "설명", "서울 종로구 사직로 161", "", "03045", 37.5786111111, 126.9772222222));
        given(placeRepository.findByIdForShare(1L)).willReturn(Optional.of(place));
        given(userInfoProvider.getUserId()).willReturn("member");
        given(placeLikeRepository.countByPlace(place)).willReturn(0L);

        // When
        PlaceLikeResponse response = commandService.removeLike(1L);

        // Then - 일반 SELECT(findById, 회원 조회)가 집계보다 먼저 실행되면 스냅샷이 DELETE 대기 전에 고정된다
        assertEquals(new PlaceLikeResponse(false, 0), response);
        InOrder inOrder = inOrder(placeRepository, placeLikeRepository);
        inOrder.verify(placeRepository).findByIdForShare(1L);
        inOrder.verify(placeLikeRepository).deleteByPlaceAndUserId(place, "member");
        inOrder.verify(placeLikeRepository).countByPlace(place);
        then(placeRepository).should(never()).findById(any());
        then(userInfoProvider).should(never()).getUser();
    }

    @Test
    void 좋아요취소할_장소가_없으면_404다() {
        // Given
        given(placeRepository.findByIdForShare(1L)).willReturn(Optional.empty());

        // When & Then
        PlaceException exception = assertThrows(PlaceException.class, () -> commandService.removeLike(1L));
        assertEquals(ERR_PLACE_NOT_FOUND.name(), exception.getCode());
        then(placeLikeRepository).shouldHaveNoInteractions();
    }
}
