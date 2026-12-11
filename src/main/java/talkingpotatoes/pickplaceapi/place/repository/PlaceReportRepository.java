package talkingpotatoes.pickplaceapi.place.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import talkingpotatoes.pickplaceapi.place.domain.ReportStatus;
import talkingpotatoes.pickplaceapi.place.domain.entity.Place;
import talkingpotatoes.pickplaceapi.place.domain.entity.PlaceReport;
import talkingpotatoes.pickplaceapi.user.domain.entity.User;

/**
 * 장소 신고 Repository
 */
public interface PlaceReportRepository extends JpaRepository<PlaceReport, Long> {

    /** 회원이 이미 장소를 신고했는지 확인한다. */
    boolean existsByPlaceAndReporter(Place place, User reporter);

    /** 장소에 해당 상태의 신고가 있는지 확인한다. (삭제 전 PENDING 확인) */
    boolean existsByPlaceAndReportStatus(Place place, ReportStatus reportStatus);

    /** 장소 삭제 전에 지정한 상태가 아닌 신고(처리·반려)를 지운다. */
    @Modifying
    @Query("DELETE FROM PlaceReport r WHERE r.place = :place AND r.reportStatus <> :keepStatus")
    int deleteAllByPlaceAndReportStatusNot(@Param("place") Place place, @Param("keepStatus") ReportStatus keepStatus);
}
