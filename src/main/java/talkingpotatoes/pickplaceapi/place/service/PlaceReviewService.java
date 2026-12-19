package talkingpotatoes.pickplaceapi.place.service;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import talkingpotatoes.pickplaceapi.global.exception.ExceptionCode;
import talkingpotatoes.pickplaceapi.global.exception.PlaceException;
import talkingpotatoes.pickplaceapi.place.dto.PlaceReviewPageResponse;
import talkingpotatoes.pickplaceapi.place.repository.PlaceRepository;
import talkingpotatoes.pickplaceapi.place.repository.PlaceReviewRepository;

/** 장소 후기 목록 조회. */
@Service
@RequiredArgsConstructor
public class PlaceReviewService {

    private static final int MAX_PAGE_SIZE = 100;

    private final PlaceRepository placeRepository;
    private final PlaceReviewRepository placeReviewRepository;

    @Transactional(readOnly = true)
    public PlaceReviewPageResponse findReviews(Long plSrl, int page, int size) {
        if (page < 0 || size < 1 || size > MAX_PAGE_SIZE || (long) page * size >= Integer.MAX_VALUE) {
            throw new IllegalArgumentException("page는 0 이상, size는 1 이상 100 이하로 입력해 주세요.");
        }
        if (!placeRepository.existsById(plSrl)) {
            throw new PlaceException(ExceptionCode.ERR_PLACE_NOT_FOUND);
        }

        return new PlaceReviewPageResponse(
                placeReviewRepository.findVisibleByPlaceSrl(plSrl, PageRequest.of(page, size))
        );
    }
}
