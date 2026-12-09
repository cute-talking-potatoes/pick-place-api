package talkingpotatoes.pickplaceapi.place.dto;

import java.util.List;

import org.springframework.data.domain.Page;

/** 장소 후기 목록과 페이지 정보. */
public record PlaceReviewPageResponse(
        List<PlaceReviewResponse> content,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean hasNext
) {
    public PlaceReviewPageResponse(Page<PlaceReviewResponse> reviews) {
        this(
                reviews.getContent(),
                reviews.getNumber(),
                reviews.getSize(),
                reviews.getTotalElements(),
                reviews.getTotalPages(),
                reviews.hasNext()
        );
    }
}
