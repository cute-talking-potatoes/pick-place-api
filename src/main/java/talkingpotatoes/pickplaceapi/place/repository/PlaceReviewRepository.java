package talkingpotatoes.pickplaceapi.place.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import talkingpotatoes.pickplaceapi.place.domain.entity.PlaceReview;
import talkingpotatoes.pickplaceapi.place.dto.PlaceReviewResponse;

/** 장소 후기 읽기 전용 조회. */
public interface PlaceReviewRepository extends JpaRepository<PlaceReview, Long> {

    /**
     * ACTIVE만 공개한다. HIDDEN·DELETED와 공개 여부가 불분명한 기존 NULL 상태는 모두 제외한다.
     * 동일 작성 시각에는 후기 번호 역순으로 정렬해 페이지 경계를 안정적으로 유지한다.
     */
    @Query(value = """
            SELECT new talkingpotatoes.pickplaceapi.place.dto.PlaceReviewResponse(
                r.plReviewSrl, u.nickname, r.plReviewCont, r.plReviewRating, r.plVisitedAt, r.createdAt
            )
            FROM PlaceReview r
            LEFT JOIN r.user u
            WHERE r.place.plSrl = :plSrl
              AND r.plReviewSts = 'ACTIVE'
            ORDER BY r.createdAt DESC, r.plReviewSrl DESC
            """,
            countQuery = """
            SELECT COUNT(r)
            FROM PlaceReview r
            WHERE r.place.plSrl = :plSrl
              AND r.plReviewSts = 'ACTIVE'
            """)
    Page<PlaceReviewResponse> findVisibleByPlaceSrl(@Param("plSrl") Long plSrl, Pageable pageable);
}
