package talkingpotatoes.pickplaceapi.place.service;

import static org.junit.jupiter.api.Assertions.*;
import static talkingpotatoes.pickplaceapi.global.exception.ExceptionCode.*;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.LockSupport;

import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import jakarta.persistence.EntityManager;
import talkingpotatoes.pickplaceapi.file.domain.prop.FileProp;
import talkingpotatoes.pickplaceapi.file.repository.FileRepository;
import talkingpotatoes.pickplaceapi.file.repository.PhotoFileRepository;
import talkingpotatoes.pickplaceapi.file.repository.UserFileRepository;
import talkingpotatoes.pickplaceapi.file.service.FileDownloadService;
import talkingpotatoes.pickplaceapi.file.service.FileMetadataService;
import talkingpotatoes.pickplaceapi.file.service.FileService;
import talkingpotatoes.pickplaceapi.file.service.LocalFileStorageService;
import talkingpotatoes.pickplaceapi.global.domain.ActiveStatus;
import talkingpotatoes.pickplaceapi.global.exception.PlaceException;
import talkingpotatoes.pickplaceapi.global.security.SessionUserPrincipal;
import talkingpotatoes.pickplaceapi.global.security.SpringSecurityAuditorAware;
import talkingpotatoes.pickplaceapi.global.security.UserInfoProvider;
import talkingpotatoes.pickplaceapi.place.domain.ReportReason;
import talkingpotatoes.pickplaceapi.place.domain.ReportStatus;
import talkingpotatoes.pickplaceapi.place.domain.entity.Place;
import talkingpotatoes.pickplaceapi.place.domain.entity.PlaceReport;
import talkingpotatoes.pickplaceapi.place.dto.AdminPlaceStatusResponse;
import talkingpotatoes.pickplaceapi.place.dto.AdminReportPageResponse;
import talkingpotatoes.pickplaceapi.place.dto.AdminReportResponse;
import talkingpotatoes.pickplaceapi.place.dto.AdminReportSearchCondition;
import talkingpotatoes.pickplaceapi.place.dto.MapBound;
import talkingpotatoes.pickplaceapi.place.dto.PlaceMarkerResponse;
import talkingpotatoes.pickplaceapi.place.dto.PlaceRecommendationRequest;
import talkingpotatoes.pickplaceapi.place.dto.PlaceReportRequest;
import talkingpotatoes.pickplaceapi.place.dto.PlaceRequest;
import talkingpotatoes.pickplaceapi.place.dto.PlaceSearchCondition;
import talkingpotatoes.pickplaceapi.place.dto.RecommendedPlaceResponse;
import talkingpotatoes.pickplaceapi.place.repository.BookmarkRepository;
import talkingpotatoes.pickplaceapi.place.repository.PlaceDistanceRank;
import talkingpotatoes.pickplaceapi.place.repository.PlaceLikeRepository;
import talkingpotatoes.pickplaceapi.place.repository.PlaceRecommendationRepository;
import talkingpotatoes.pickplaceapi.place.repository.PlaceReportRepository;
import talkingpotatoes.pickplaceapi.place.repository.PlaceRepository;
import talkingpotatoes.pickplaceapi.place.repository.PlaceTagRank;
import talkingpotatoes.pickplaceapi.place.service.recommendation.DistanceRecommendationStrategy;
import talkingpotatoes.pickplaceapi.place.service.recommendation.LatestRecommendationStrategy;
import talkingpotatoes.pickplaceapi.place.service.recommendation.PlaceRecommendationService;
import talkingpotatoes.pickplaceapi.place.service.recommendation.PopularRecommendationStrategy;
import talkingpotatoes.pickplaceapi.place.service.recommendation.RecommendationContextResolver;
import talkingpotatoes.pickplaceapi.place.service.recommendation.TagRecommendationStrategy;
import talkingpotatoes.pickplaceapi.user.domain.UserRole;
import talkingpotatoes.pickplaceapi.user.domain.entity.User;
import talkingpotatoes.pickplaceapi.user.domain.repository.UserRepository;

/**
 * 관리자 신고 검토·장소 숨김·정책 위반 삭제 실DB 통합 테스트 (H2, MySQL 호환 모드)
 * <pre>
 *  - 숨김·삭제 장소가 일반 사용자 경로 전체에서 빠지는지, 신고 자동 처리, 409, 동시 처리 경합을 검증한다.
 *  - 커밋 결과와 다른 트랜잭션의 락을 확인하기 위해 테스트 메서드 트랜잭션을 끈다. (NOT_SUPPORTED)
 * </pre>
 */
@DisplayName("관리자 신고·장소 상태 실DB 통합 테스트")
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@TestPropertySource(
        locations = "classpath:place-delete-h2.properties",
        properties = "spring.datasource.url="
                + "jdbc:h2:mem:place-admin-it;MODE=MySQL;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=3000"
)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@Import({
    AdminPlaceService.class,
    AdminReportService.class,
    PlaceService.class,
    PlaceMarkerAssembler.class,
    PlaceReactionService.class,
    PlaceReactionCommandService.class,
    PlaceRecommendationService.class,
    RecommendationContextResolver.class,
    LatestRecommendationStrategy.class,
    PopularRecommendationStrategy.class,
    DistanceRecommendationStrategy.class,
    TagRecommendationStrategy.class,
    FileService.class,
    FileMetadataService.class,
    LocalFileStorageService.class,
    FileDownloadService.class,
    UserInfoProvider.class,
    FileProp.class,
    PlaceAdminIntegrationTest.AuditingConfig.class
})
class PlaceAdminIntegrationTest {

    private static final String WRITER_ID = "writer";
    private static final String MEMBER_ID = "member";
    private static final String OTHER_ID = "other";
    private static final String ADMIN_ID = "admin";
    private static final MapBound SEOUL = new MapBound(37.0, 126.0, 38.0, 127.0);
    private static final double LAT = 37.5786111111;
    private static final double LNG = 126.9772222222;

    @Autowired
    private AdminPlaceService adminPlaceService;
    @Autowired
    private AdminReportService adminReportService;
    @Autowired
    private PlaceService placeService;
    @Autowired
    private PlaceReactionService placeReactionService;
    @Autowired
    private PlaceRecommendationService recommendationService;
    @Autowired
    private PlaceRepository placeRepository;
    @Autowired
    private PlaceRecommendationRepository placeRecommendationRepository;
    @Autowired
    private PlaceLikeRepository placeLikeRepository;
    @Autowired
    private PlaceReportRepository placeReportRepository;
    @Autowired
    private BookmarkRepository bookmarkRepository;
    @Autowired
    private FileRepository fileRepository;
    @Autowired
    private PhotoFileRepository photoFileRepository;
    @Autowired
    private UserFileRepository userFileRepository;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private EntityManager entityManager;
    @Autowired
    private PlatformTransactionManager transactionManager;

    private TransactionTemplate transactionTemplate;

    @BeforeEach
    void setUp() {
        transactionTemplate = new TransactionTemplate(transactionManager);
        transactionTemplate.executeWithoutResult(status -> {
            for (String userId : List.of(WRITER_ID, MEMBER_ID, OTHER_ID, ADMIN_ID)) {
                userRepository.save(User.createLocalUser(userId, userId + "@example.com", "dummy-hash", userId,
                        LocalDateTime.now()));
            }
        });
        loginAs(WRITER_ID);
    }

    @AfterEach
    void tearDown() {
        transactionTemplate.executeWithoutResult(status -> {
            placeLikeRepository.deleteAllInBatch();
            placeReportRepository.deleteAllInBatch();
            bookmarkRepository.deleteAllInBatch();
            entityManager.createNativeQuery("DELETE FROM tb_place_tag").executeUpdate();
            photoFileRepository.deleteAllInBatch();
            userFileRepository.deleteAllInBatch();
            fileRepository.deleteAllInBatch();
            placeRepository.deleteAllInBatch();
            userRepository.deleteAllInBatch();
        });
        SecurityContextHolder.clearContext();
    }

    // ===== 노출 차단 =====

    @Test
    void 숨김_삭제된_장소는_지도_추천4종_내북마크에서_빠지고_복구하면_다시_보인다() {
        // Given - 숨길 장소가 좋아요·최신·거리·태그 모두에서 1등이 되게 만든다
        Long active = createPlace("노출", List.of("night"), LAT + 0.01, LNG);
        Long deleted = createPlace("삭제", List.of("night"), LAT, LNG);
        Long hidden = createPlace("숨김", List.of("night", "palace"), LAT, LNG);
        for (String userId : List.of(MEMBER_ID, OTHER_ID)) {
            loginAs(userId);
            placeReactionService.like(hidden);
            placeReactionService.like(deleted);
        }
        loginAs(MEMBER_ID);
        placeReactionService.bookmark(active);
        placeReactionService.bookmark(hidden);
        placeReactionService.bookmark(deleted);

        // When
        loginAsAdmin();
        adminPlaceService.changeStatus(hidden, ActiveStatus.HIDDEN);
        adminPlaceService.deleteByPolicy(deleted);

        // Then - 일반 사용자 목록 경로 모두에서 ACTIVE 장소만 보인다
        loginAs(MEMBER_ID);
        assertEquals(List.of(active), visibleEverywhere());
        // 순위 쿼리 자체도 ACTIVE만 센다 (숨김 장소가 상위 size 자리를 차지하지 않는다)
        PageRequest top = PageRequest.of(0, 50);
        assertEquals(List.of(active), placeRecommendationRepository.findLatestPlSrls(top));
        assertEquals(List.of(active), placeRecommendationRepository.findPopularPlSrls(top));
        assertEquals(List.of(active), placeRecommendationRepository
                .findNearestRanks(LAT, LNG, Math.cos(Math.toRadians(LAT)), top).stream()
                .map(PlaceDistanceRank::plSrl).toList());
        assertEquals(List.of(active), placeRecommendationRepository
                .findTagRanks(List.of("night"), top).stream().map(PlaceTagRank::plSrl).toList());
        // 순위 쿼리 뒤 장소 로딩 단계도 ACTIVE만 읽는다 (순위와 로딩 사이에 숨겨진 경우)
        assertEquals(List.of(active), placeRecommendationRepository
                .findAllWithTagsByPlSrlIn(List.of(active, hidden, deleted)).stream().map(Place::getPlSrl).toList());

        // When & Then - 숨김을 복구하면 다시 보인다 (북마크 행은 남아 있었다)
        loginAsAdmin();
        adminPlaceService.changeStatus(hidden, ActiveStatus.ACTIVE);
        loginAs(MEMBER_ID);
        assertTrue(visibleEverywhere().containsAll(List.of(active, hidden)));
        assertEquals(List.of(hidden, active), placeReactionService.findMyBookmarks().stream()
                .map(PlaceMarkerResponse::plSrl).toList());
    }

    @Test
    void 숨김_삭제된_장소는_상세_사진_반응_신고와_작성자의_수정_사진삭제_삭제가_모두_404다() {
        for (ActiveStatus status : List.of(ActiveStatus.HIDDEN, ActiveStatus.DELETED)) {
            // Given - 작성자가 등록하고 회원이 좋아요·북마크한 장소를 관리자가 숨기거나 삭제했다
            loginAs(WRITER_ID);
            Long plSrl = createPlace("경복궁-" + status, null, LAT, LNG);
            loginAs(MEMBER_ID);
            placeReactionService.like(plSrl);
            placeReactionService.bookmark(plSrl);
            loginAsAdmin();
            if (status == ActiveStatus.HIDDEN) {
                adminPlaceService.changeStatus(plSrl, ActiveStatus.HIDDEN);
            } else {
                adminPlaceService.deleteByPolicy(plSrl);
            }

            // When & Then - 일반 회원
            loginAs(MEMBER_ID);
            assertPlaceNotFound(() -> placeService.findPlaceDetail(plSrl));
            assertPlaceNotFound(() -> placeService.displayPhoto(plSrl, 1L, new HttpHeaders()));
            assertPlaceNotFound(() -> placeReactionService.like(plSrl));
            assertPlaceNotFound(() -> placeReactionService.unlike(plSrl));
            assertPlaceNotFound(() -> placeReactionService.bookmark(plSrl));
            assertPlaceNotFound(() -> placeReactionService.unbookmark(plSrl));
            assertPlaceNotFound(() -> placeReactionService.report(plSrl,
                    new PlaceReportRequest(ReportReason.SPAM, null)));

            // When & Then - 작성자 본인도 같다
            loginAs(WRITER_ID);
            assertPlaceNotFound(() -> placeService.findPlaceDetail(plSrl));
            assertPlaceNotFound(() -> placeService.updatePlace(plSrl,
                    new PlaceRequest("바뀐이름", null, null, null, null, null, null), null));
            assertPlaceNotFound(() -> placeService.deletePlacePhoto(plSrl, 1L));
            assertPlaceNotFound(() -> placeService.deletePlace(plSrl));

            // Then - 아무것도 바뀌지 않았다 (반응 행은 그대로, 이름·상태 유지)
            Place place = placeRepository.findById(plSrl).orElseThrow();
            assertEquals("경복궁-" + status, place.getPlNm());
            assertEquals(status, place.getPlSts());
        }
        assertEquals(2, placeLikeRepository.count());
        assertEquals(2, bookmarkRepository.count());
        assertEquals(0, placeReportRepository.count());
    }

    // ===== 장소 상태 변경과 신고 자동 처리 =====

    @Test
    void 숨기면_그장소의_PENDING신고만_RESOLVED가_되고_처리된신고와_다른장소신고는_그대로다() {
        // Given
        Long target = createPlace("대상", null, LAT, LNG);
        Long another = createPlace("다른장소", null, LAT, LNG);
        Long pending1 = report(MEMBER_ID, target);
        Long pending2 = report(OTHER_ID, target);
        Long rejected = report(ADMIN_ID, target);
        Long anotherPending = report(MEMBER_ID, another);
        loginAsAdmin();
        adminReportService.processReport(rejected, ReportStatus.REJECTED);

        // When
        AdminPlaceStatusResponse response = adminPlaceService.changeStatus(target, ActiveStatus.HIDDEN);

        // Then
        assertEquals(new AdminPlaceStatusResponse(target, ActiveStatus.HIDDEN, 2), response);
        assertEquals(ReportStatus.RESOLVED, reportStatus(pending1));
        assertEquals(ReportStatus.RESOLVED, reportStatus(pending2));
        assertEquals(ReportStatus.REJECTED, reportStatus(rejected));
        assertEquals(ReportStatus.PENDING, reportStatus(anotherPending));
        assertEquals(ActiveStatus.HIDDEN, placeRepository.findById(target).orElseThrow().getPlSts());
        assertEquals(ADMIN_ID, reportUpdatedBy(pending1)); // 일괄 처리에도 처리자가 남는다

        // When & Then - 다시 숨겨도 성공(멱등)이고 처리할 신고가 없다
        assertEquals(new AdminPlaceStatusResponse(target, ActiveStatus.HIDDEN, 0),
                adminPlaceService.changeStatus(target, ActiveStatus.HIDDEN));
        // 복구는 신고 상태를 바꾸지 않는다
        assertEquals(new AdminPlaceStatusResponse(target, ActiveStatus.ACTIVE, 0),
                adminPlaceService.changeStatus(target, ActiveStatus.ACTIVE));
        assertEquals(ReportStatus.RESOLVED, reportStatus(pending1));
    }

    @Test
    void 정책위반삭제는_DELETED로_바꾸고_PENDING신고를_RESOLVED로_처리하며_반복해도_성공한다() {
        // Given
        Long plSrl = createPlace("삭제대상", null, LAT, LNG);
        Long pending = report(MEMBER_ID, plSrl);
        loginAsAdmin();

        // When
        AdminPlaceStatusResponse first = adminPlaceService.deleteByPolicy(plSrl);
        AdminPlaceStatusResponse second = adminPlaceService.deleteByPolicy(plSrl);

        // Then - 행은 남고(논리 삭제) 상태만 DELETED다
        assertEquals(new AdminPlaceStatusResponse(plSrl, ActiveStatus.DELETED, 1), first);
        assertEquals(new AdminPlaceStatusResponse(plSrl, ActiveStatus.DELETED, 0), second);
        assertEquals(ActiveStatus.DELETED, placeRepository.findById(plSrl).orElseThrow().getPlSts());
        assertEquals(ReportStatus.RESOLVED, reportStatus(pending));
    }

    @Test
    void 삭제된장소는_숨김도_복구도_409이고_없는장소는_404다() {
        // Given
        Long plSrl = createPlace("삭제대상", null, LAT, LNG);
        loginAsAdmin();
        adminPlaceService.deleteByPolicy(plSrl);

        // When & Then
        for (ActiveStatus target : List.of(ActiveStatus.ACTIVE, ActiveStatus.HIDDEN)) {
            PlaceException exception = assertThrows(PlaceException.class,
                    () -> adminPlaceService.changeStatus(plSrl, target));
            assertEquals(ERR_PLACE_DELETED_STATUS_LOCKED.name(), exception.getCode());
        }
        assertEquals(ActiveStatus.DELETED, placeRepository.findById(plSrl).orElseThrow().getPlSts());
        assertPlaceNotFound(() -> adminPlaceService.changeStatus(999_999L, ActiveStatus.HIDDEN));
        assertPlaceNotFound(() -> adminPlaceService.deleteByPolicy(999_999L));
    }

    // ===== 신고 목록·상세·처리 =====

    @Test
    void 신고목록은_상태별로_최신신고순이고_페이지정보와_장소_신고자를_담으며_쿼리수가_고정이다() {
        // Given - 장소 3곳에 PENDING 신고 3건, 그중 1건 REJECTED
        List<Long> reportSrls = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            loginAs(WRITER_ID);
            Long plSrl = createPlace("장소" + i, null, LAT, LNG);
            reportSrls.add(report(i == 0 ? MEMBER_ID : OTHER_ID, plSrl));
        }
        loginAsAdmin();
        adminReportService.processReport(reportSrls.get(1), ReportStatus.REJECTED);
        Statistics statistics = statistics();
        statistics.clear();

        // When
        AdminReportPageResponse firstPage = adminReportService.findReports(
                new AdminReportSearchCondition(ReportStatus.PENDING, 0, 1));
        long queryCount = statistics.getPrepareStatementCount();
        AdminReportPageResponse secondPage = adminReportService.findReports(
                new AdminReportSearchCondition(ReportStatus.PENDING, 1, 1));
        AdminReportPageResponse rejected = adminReportService.findReports(
                new AdminReportSearchCondition(ReportStatus.REJECTED, 0, 20));

        // Then - 최신순(pl_report_srl 내림차순): 2 → 0
        assertEquals(List.of(reportSrls.get(2)), srls(firstPage));
        assertEquals(List.of(reportSrls.get(0)), srls(secondPage));
        assertEquals(new AdminReportPageResponse(firstPage.reports(), 0, 1, 2, 2, true), firstPage);
        assertFalse(secondPage.hasNext());
        assertEquals(List.of(reportSrls.get(1)), srls(rejected));
        AdminReportResponse item = firstPage.reports().get(0);
        assertEquals("장소2", item.plNm());
        assertEquals(ActiveStatus.ACTIVE, item.plSts());
        assertEquals(OTHER_ID, item.reporterUserId());
        assertEquals(ReportReason.SPAM, item.reason());
        assertEquals("상세", item.detail());
        assertEquals(ReportStatus.PENDING, item.status());
        assertNotNull(item.createdAt());
        assertTrue(queryCount <= 2, "목록 + count 쿼리만 나가야 한다(N+1 없음): " + queryCount);
    }

    @Test
    void 신고상세는_숨김_삭제된_장소의_신고도_보이고_없으면_404다() {
        // Given
        Long plSrl = createPlace("경복궁", null, LAT, LNG);
        Long reportSrl = report(MEMBER_ID, plSrl);
        loginAsAdmin();
        adminPlaceService.deleteByPolicy(plSrl);

        // When
        AdminReportResponse detail = adminReportService.findReport(reportSrl);

        // Then
        assertEquals(reportSrl, detail.plReportSrl());
        assertEquals(plSrl, detail.plSrl());
        assertEquals(ActiveStatus.DELETED, detail.plSts());
        assertEquals(ReportStatus.RESOLVED, detail.status());
        PlaceException exception = assertThrows(PlaceException.class, () -> adminReportService.findReport(999_999L));
        assertEquals(ERR_PLACE_REPORT_NOT_FOUND.name(), exception.getCode());
    }

    @Test
    void 신고처리는_PENDING에서만_되고_이미처리됐으면_409_없으면_404다() {
        // Given
        Long plSrl = createPlace("경복궁", null, LAT, LNG);
        Long reportSrl = report(MEMBER_ID, plSrl);
        loginAsAdmin();

        // When
        AdminReportResponse processed = adminReportService.processReport(reportSrl, ReportStatus.RESOLVED);

        // Then
        assertEquals(ReportStatus.RESOLVED, processed.status());
        assertEquals(ReportStatus.RESOLVED, reportStatus(reportSrl));
        PlaceException again = assertThrows(PlaceException.class,
                () -> adminReportService.processReport(reportSrl, ReportStatus.REJECTED));
        assertEquals(ERR_PLACE_REPORT_ALREADY_PROCESSED.name(), again.getCode());
        assertEquals(ReportStatus.RESOLVED, reportStatus(reportSrl));
        PlaceException missing = assertThrows(PlaceException.class,
                () -> adminReportService.processReport(999_999L, ReportStatus.REJECTED));
        assertEquals(ERR_PLACE_REPORT_NOT_FOUND.name(), missing.getCode());
        // 신고 처리는 장소 상태를 바꾸지 않는다
        assertEquals(ActiveStatus.ACTIVE, placeRepository.findById(plSrl).orElseThrow().getPlSts());
    }

    // ===== 동시성 =====

    @Test
    void 두_관리자가_같은신고를_동시에_처리하면_먼저_커밋한쪽만_성공하고_나중쪽은_409다() throws Exception {
        // Given - 다른 관리자 트랜잭션이 신고 행 락을 잡고 REJECTED로 바꾼 뒤 아직 커밋하지 않았다
        Long reportSrl = report(MEMBER_ID, createPlace("경복궁", null, LAT, LNG));

        // When - 이쪽은 RESOLVED로 처리하려다 신고 행 락을 기다린다
        Throwable thrown = whileAnotherTransactionHolds(
                () -> placeReportRepository.findByIdForUpdate(reportSrl).orElseThrow().process(ReportStatus.REJECTED),
                () -> adminReportService.processReport(reportSrl, ReportStatus.RESOLVED));

        // Then - 락이 풀린 뒤 최신 상태(REJECTED)를 보고 409, 먼저 처리한 결과가 남는다
        PlaceException exception = assertInstanceOf(PlaceException.class, thrown);
        assertEquals(ERR_PLACE_REPORT_ALREADY_PROCESSED.name(), exception.getCode());
        assertEquals(ReportStatus.REJECTED, reportStatus(reportSrl));
    }

    @Test
    void 신고반려_트랜잭션이_신고행을_잡고있을때_장소를숨기면_반려를_덮어쓰지_않는다() throws Exception {
        // Given - 반려 처리 중인 신고 1건 + 다른 PENDING 신고 1건
        Long plSrl = createPlace("경복궁", null, LAT, LNG);
        Long rejecting = report(MEMBER_ID, plSrl);
        Long pending = report(OTHER_ID, plSrl);

        // When - 숨김의 일괄 RESOLVED가 반려 중인 행에서 기다린다
        Object result = whileAnotherTransactionHolds(
                () -> placeReportRepository.findByIdForUpdate(rejecting).orElseThrow().process(ReportStatus.REJECTED),
                () -> adminPlaceService.changeStatus(plSrl, ActiveStatus.HIDDEN));

        // Then - 반려는 유지되고 나머지 PENDING만 RESOLVED, 장소는 숨겨졌다
        assertEquals(new AdminPlaceStatusResponse(plSrl, ActiveStatus.HIDDEN, 1), result);
        assertEquals(ReportStatus.REJECTED, reportStatus(rejecting));
        assertEquals(ReportStatus.RESOLVED, reportStatus(pending));
    }

    @Test
    void 장소숨김_트랜잭션이_먼저_신고를_자동처리하면_대기하던_신고처리는_409다() throws Exception {
        // Given
        Long plSrl = createPlace("경복궁", null, LAT, LNG);
        Long reportSrl = report(MEMBER_ID, plSrl);

        // When - 숨김(장소 락 + 일괄 RESOLVED, 미커밋) 중에 다른 관리자가 같은 신고를 반려하려 한다
        Throwable thrown = whileAnotherTransactionHolds(
                () -> adminPlaceService.changeStatus(plSrl, ActiveStatus.HIDDEN),
                () -> adminReportService.processReport(reportSrl, ReportStatus.REJECTED));

        // Then
        PlaceException exception = assertInstanceOf(PlaceException.class, thrown);
        assertEquals(ERR_PLACE_REPORT_ALREADY_PROCESSED.name(), exception.getCode());
        assertEquals(ReportStatus.RESOLVED, reportStatus(reportSrl));
    }

    @Test
    void 신고처리는_장소행_락을_먼저_기다려_숨김_삭제와_같은_장소에서_신고로_락순서를_따른다() throws Exception {
        // Given
        Long plSrl = createPlace("경복궁", null, LAT, LNG);
        Long reportSrl = report(MEMBER_ID, plSrl);

        // When - 다른 트랜잭션이 장소 행 쓰기 락만 잡고(신고 행은 건드리지 않음) 커밋을 미룬다
        Object result = whileAnotherTransactionHolds(
                () -> placeRepository.findByIdForUpdate(plSrl).orElseThrow(),
                () -> adminReportService.processReport(reportSrl, ReportStatus.REJECTED));

        // Then - 신고 처리는 장소 락에서 기다렸다가(락 대기 확인) 풀린 뒤 정상 처리된다
        assertEquals(ReportStatus.REJECTED, assertInstanceOf(AdminReportResponse.class, result).status());
        assertEquals(ReportStatus.REJECTED, reportStatus(reportSrl));
    }

    @Test
    void 숨김_삭제된_장소에_남은_PENDING신고도_처리할수있다() {
        // Given - 숨김·삭제 상태지만 PENDING으로 남은 신고(일괄 처리 이전 데이터 등)
        Long hiddenPlace = createPlace("경복궁", null, LAT, LNG);
        Long deletedPlace = createPlace("창덕궁", null, LAT, LNG);
        Long hiddenReport = report(MEMBER_ID, hiddenPlace);
        Long deletedReport = report(MEMBER_ID, deletedPlace);
        transactionTemplate.executeWithoutResult(status -> {
            placeRepository.findById(hiddenPlace).orElseThrow().hide();
            placeRepository.findById(deletedPlace).orElseThrow().deleteByPolicy();
        });
        loginAsAdmin();

        // When
        adminReportService.processReport(hiddenReport, ReportStatus.REJECTED);
        adminReportService.processReport(deletedReport, ReportStatus.RESOLVED);

        // Then
        assertEquals(ReportStatus.REJECTED, reportStatus(hiddenReport));
        assertEquals(ReportStatus.RESOLVED, reportStatus(deletedReport));
    }

    @Test
    void 장소숨김이_커밋된뒤_대기하던_신고접수는_404이고_신고행이_생기지않는다() throws Exception {
        // Given
        Long plSrl = createPlace("경복궁", null, LAT, LNG);

        // When - 숨김 트랜잭션이 장소 행 쓰기 락을 잡은 동안 회원이 신고한다(공유 락 대기)
        Throwable thrown = whileAnotherTransactionHolds(
                () -> adminPlaceService.changeStatus(plSrl, ActiveStatus.HIDDEN),
                () -> {
                    loginAs(MEMBER_ID);
                    return placeReactionService.report(plSrl, new PlaceReportRequest(ReportReason.SPAM, null));
                });

        // Then - 락이 풀린 뒤 HIDDEN을 보고 404, PENDING 신고가 숨김 뒤에 새로 생기지 않는다
        PlaceException exception = assertInstanceOf(PlaceException.class, thrown);
        assertEquals(ERR_PLACE_NOT_FOUND.name(), exception.getCode());
        assertEquals(0, placeReportRepository.count());
    }

    // ===== 도우미 =====

    /** 지도·추천 4종·내 북마크에서 공통으로 보이는 장소 번호(지도 순서)를 돌려준다. */
    private List<Long> visibleEverywhere() {
        List<Long> map = placeService.findPlacesInMap(SEOUL, new PlaceSearchCondition(null, null)).stream()
                .map(PlaceMarkerResponse::plSrl).toList();
        List<List<Long>> others = new ArrayList<>();
        for (String sort : List.of("LATEST", "POPULAR", "DISTANCE", "TAGS")) {
            others.add(recommendationService.recommend(
                            PlaceRecommendationRequest.of(sort, 50, LAT, LNG, List.of("night", "palace")))
                    .places().stream().map(RecommendedPlaceResponse::place).map(PlaceMarkerResponse::plSrl)
                    .toList());
        }
        others.add(placeReactionService.findMyBookmarks().stream().map(PlaceMarkerResponse::plSrl).toList());
        for (List<Long> other : others) {
            assertEquals(map.stream().sorted().toList(), other.stream().sorted().toList(),
                    "지도와 같은 장소만 보여야 한다");
        }
        return map;
    }

    /**
     * 다른 트랜잭션이 holderAction을 실행해 락을 잡은 채 커밋을 미루는 동안 contender를 다른 스레드에서 실행한다.
     * contender가 DB 락 대기에 들어간 것을 확인한 뒤 holder를 커밋한다. contender의 결과나 예외를 돌려준다.
     */
    private <T> T whileAnotherTransactionHolds(Runnable holderAction, ThrowingSupplier contender) throws Exception {
        CountDownLatch held = new CountDownLatch(1);
        AtomicBoolean contenderBlocked = new AtomicBoolean();
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<?> holder = executor.submit(() -> {
                loginAsAdmin();
                try {
                    transactionTemplate.executeWithoutResult(status -> {
                        holderAction.run();
                        entityManager.flush();
                        held.countDown();
                        contenderBlocked.set(awaitAnotherSessionBlocked());
                    });
                } finally {
                    SecurityContextHolder.clearContext();
                }
            });
            assertTrue(held.await(5, TimeUnit.SECONDS));
            Future<Object> contenderResult = executor.submit(() -> {
                loginAsAdmin();
                try {
                    return contender.get();
                } catch (Throwable throwable) {
                    return throwable;
                } finally {
                    SecurityContextHolder.clearContext();
                }
            });
            holder.get(10, TimeUnit.SECONDS);
            @SuppressWarnings("unchecked")
            T result = (T)contenderResult.get(10, TimeUnit.SECONDS);
            assertTrue(contenderBlocked.get(), "경합 요청이 락 대기에 들어가지 않았다");
            return result;
        } finally {
            executor.shutdownNow();
        }
    }

    @FunctionalInterface
    private interface ThrowingSupplier {
        Object get() throws Throwable;
    }

    private void assertPlaceNotFound(Executable executable) {
        PlaceException exception = assertThrows(PlaceException.class, executable);
        assertEquals(ERR_PLACE_NOT_FOUND.name(), exception.getCode());
    }

    // 현재 로그인 사용자(작성자) 이름으로 장소를 저장한다
    private Long createPlace(String name, List<String> tags, double lat, double lng) {
        return transactionTemplate.execute(status -> placeRepository.save(new Place(new PlaceRequest(
                name, "설명", "서울 종로구 사직로 161", "", "03045", lat, lng, tags
        ))).getPlSrl());
    }

    private Long report(String reporterId, Long plSrl) {
        loginAs(reporterId);
        try {
            return placeReactionService.report(plSrl, new PlaceReportRequest(ReportReason.SPAM, "상세")).plReportSrl();
        } finally {
            loginAs(WRITER_ID);
        }
    }

    private ReportStatus reportStatus(Long plReportSrl) {
        return transactionTemplate.execute(status ->
                placeReportRepository.findById(plReportSrl).map(PlaceReport::getReportStatus).orElseThrow());
    }

    private String reportUpdatedBy(Long plReportSrl) {
        return transactionTemplate.execute(status ->
                placeReportRepository.findById(plReportSrl).map(PlaceReport::getUpdatedBy).orElseThrow());
    }

    private List<Long> srls(AdminReportPageResponse page) {
        return page.reports().stream().map(AdminReportResponse::plReportSrl).toList();
    }

    private Statistics statistics() {
        return entityManager.getEntityManagerFactory().unwrap(SessionFactory.class).getStatistics();
    }

    private void loginAs(String userId) {
        SessionUserPrincipal principal = new SessionUserPrincipal(1L, userId, UserRole.USER);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                principal, null, List.of(new SimpleGrantedAuthority("ROLE_USER"))
        ));
    }

    private void loginAsAdmin() {
        SessionUserPrincipal principal = new SessionUserPrincipal(4L, ADMIN_ID, UserRole.ADMIN);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                principal, null, List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))
        ));
    }

    // 다른 세션이 락을 기다리는 상태(H2 INFORMATION_SCHEMA.SESSIONS.BLOCKER_ID)가 될 때까지 기다린다. 5초 안에 안 되면 false
    private boolean awaitAnotherSessionBlocked() {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (System.nanoTime() < deadline) {
            Number blocked = (Number)entityManager
                    .createNativeQuery("SELECT COUNT(*) FROM INFORMATION_SCHEMA.SESSIONS WHERE BLOCKER_ID IS NOT NULL")
                    .getSingleResult();
            if (blocked.longValue() > 0) {
                return true;
            }
            LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(5));
        }
        return false;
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
