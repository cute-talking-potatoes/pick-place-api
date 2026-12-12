package talkingpotatoes.pickplaceapi.place.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static talkingpotatoes.pickplaceapi.global.exception.ExceptionCode.*;

import java.time.LocalDateTime;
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
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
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
import talkingpotatoes.pickplaceapi.global.exception.PlaceException;
import talkingpotatoes.pickplaceapi.global.security.SessionUserPrincipal;
import talkingpotatoes.pickplaceapi.global.security.SpringSecurityAuditorAware;
import talkingpotatoes.pickplaceapi.global.security.UserInfoProvider;
import talkingpotatoes.pickplaceapi.place.domain.ReportReason;
import talkingpotatoes.pickplaceapi.place.domain.ReportStatus;
import talkingpotatoes.pickplaceapi.place.domain.entity.Place;
import talkingpotatoes.pickplaceapi.place.domain.entity.PlaceLike;
import talkingpotatoes.pickplaceapi.place.domain.entity.PlaceReport;
import talkingpotatoes.pickplaceapi.place.dto.MapBound;
import talkingpotatoes.pickplaceapi.place.dto.PlaceBookmarkResponse;
import talkingpotatoes.pickplaceapi.place.dto.PlaceDetailResponse;
import talkingpotatoes.pickplaceapi.place.dto.PlaceLikeResponse;
import talkingpotatoes.pickplaceapi.place.dto.PlaceMarkerResponse;
import talkingpotatoes.pickplaceapi.place.dto.PlaceReportCreateResponse;
import talkingpotatoes.pickplaceapi.place.dto.PlaceReportRequest;
import talkingpotatoes.pickplaceapi.place.dto.PlaceRequest;
import talkingpotatoes.pickplaceapi.place.dto.PlaceSearchCondition;
import talkingpotatoes.pickplaceapi.place.repository.BookmarkRepository;
import talkingpotatoes.pickplaceapi.place.repository.PlaceLikeRepository;
import talkingpotatoes.pickplaceapi.place.repository.PlaceReportRepository;
import talkingpotatoes.pickplaceapi.place.repository.PlaceRepository;
import talkingpotatoes.pickplaceapi.user.domain.UserRole;
import talkingpotatoes.pickplaceapi.user.domain.entity.User;
import talkingpotatoes.pickplaceapi.user.domain.repository.UserRepository;

/**
 * 장소 좋아요·북마크·신고 실DB 통합 테스트 (H2, MySQL 호환 모드)
 * <pre>
 *  - 실제 서비스 빈과 JPA 리포지토리로 반응 저장, 응답 집계, 장소 삭제 정책, 동시성 처리를 검증한다.
 *  - 커밋 결과와 다른 트랜잭션의 락을 확인하기 위해 테스트 메서드 트랜잭션을 끈다. (NOT_SUPPORTED)
 * </pre>
 */
@DisplayName("장소 좋아요·북마크·신고 실DB 통합 테스트")
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@TestPropertySource(
        locations = "classpath:place-delete-h2.properties",
        properties = "spring.datasource.url="
                + "jdbc:h2:mem:place-reaction-it;MODE=MySQL;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=1500"
)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@Import({
    PlaceService.class,
    PlaceMarkerAssembler.class,
    PlaceReactionService.class,
    PlaceReactionCommandService.class,
    FileService.class,
    FileMetadataService.class,
    LocalFileStorageService.class,
    FileDownloadService.class,
    UserInfoProvider.class,
    FileProp.class,
    PlaceReactionIntegrationTest.AuditingConfig.class
})
class PlaceReactionIntegrationTest {

    private static final String WRITER_ID = "writer";
    private static final String MEMBER_ID = "member";
    private static final String OTHER_ID = "other";
    private static final MapBound SEOUL = new MapBound(37.0, 126.0, 38.0, 127.0);

    @Autowired
    private PlaceReactionService placeReactionService;
    @MockitoSpyBean // 동시성 테스트에서 복구 경로를 실제로 지났는지 확인한다
    private PlaceReactionCommandService placeReactionCommandService;
    @Autowired
    private PlaceService placeService;
    @Autowired
    private PlaceRepository placeRepository;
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
            userRepository.save(User.createLocalUser(WRITER_ID, "writer@example.com", "dummy-hash", "작성자",
                    LocalDateTime.now()));
            userRepository.save(User.createLocalUser(MEMBER_ID, "member@example.com", "dummy-hash", "회원",
                    LocalDateTime.now()));
            userRepository.save(User.createLocalUser(OTHER_ID, "other@example.com", "dummy-hash", "다른회원",
                    LocalDateTime.now()));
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

    @Test
    void 좋아요는_여러번해도_한행만_저장되고_취소도_여러번_성공한다() {
        // Given
        Long plSrl = createPlace("경복궁");
        loginAs(MEMBER_ID);

        // When & Then - 처음 좋아요
        assertEquals(new PlaceLikeResponse(true, 1), placeReactionService.like(plSrl));
        // When & Then - 다시 좋아요해도 그대로 (멱등)
        assertEquals(new PlaceLikeResponse(true, 1), placeReactionService.like(plSrl));
        assertEquals(1, placeLikeRepository.count());

        // When & Then - 다른 회원의 좋아요는 집계에 더해진다
        loginAs(OTHER_ID);
        assertEquals(new PlaceLikeResponse(true, 2), placeReactionService.like(plSrl));

        // When & Then - 취소는 내 좋아요만 지우고, 없어도 성공한다
        assertEquals(new PlaceLikeResponse(false, 1), placeReactionService.unlike(plSrl));
        assertEquals(new PlaceLikeResponse(false, 1), placeReactionService.unlike(plSrl));
        assertEquals(1, placeLikeRepository.count());
    }

    @Test
    void 없는장소에_좋아요_북마크_신고를하면_404_ERR_PLACE_NOT_FOUND다() {
        // Given
        loginAs(MEMBER_ID);
        PlaceReportRequest request = new PlaceReportRequest(ReportReason.SPAM, null);

        // When & Then
        List<Executable> calls = List.of(
                () -> placeReactionService.like(Long.MAX_VALUE),
                () -> placeReactionService.unlike(Long.MAX_VALUE),
                () -> placeReactionService.bookmark(Long.MAX_VALUE),
                () -> placeReactionService.unbookmark(Long.MAX_VALUE),
                () -> placeReactionService.report(Long.MAX_VALUE, request)
        );
        for (Executable call : calls) {
            PlaceException exception = assertThrows(PlaceException.class, call);
            assertEquals(ERR_PLACE_NOT_FOUND.name(), exception.getCode());
            assertEquals(HttpStatus.NOT_FOUND, exception.getStatus());
        }
    }

    @Test
    void 북마크는_멱등이고_메모와_평가는_비어있다() {
        // Given
        Long plSrl = createPlace("경복궁");
        loginAs(MEMBER_ID);

        // When & Then
        assertEquals(new PlaceBookmarkResponse(true), placeReactionService.bookmark(plSrl));
        assertEquals(new PlaceBookmarkResponse(true), placeReactionService.bookmark(plSrl));
        assertEquals(1, bookmarkRepository.count());
        bookmarkRepository.findAll().forEach(bookmark -> assertAll(
                () -> assertNull(bookmark.getBmkMemo()),
                () -> assertNull(bookmark.getBmkRating())
        ));

        assertEquals(new PlaceBookmarkResponse(false), placeReactionService.unbookmark(plSrl));
        assertEquals(new PlaceBookmarkResponse(false), placeReactionService.unbookmark(plSrl));
        assertEquals(0, bookmarkRepository.count());
    }

    @Test
    void 내북마크목록은_최근북마크순이고_좋아요수가_있으며_조회쿼리수가_고정이다() {
        // Given - 장소 3개를 A, C, B 순서로 북마크, 다른 회원 북마크는 섞이지 않는다
        Long placeA = createPlace("A", List.of("night"));
        Long placeB = createPlace("B");
        Long placeC = createPlace("C");
        loginAs(MEMBER_ID);
        placeReactionService.bookmark(placeA);
        placeReactionService.bookmark(placeC);
        placeReactionService.bookmark(placeB);
        placeReactionService.like(placeC);
        loginAs(OTHER_ID);
        placeReactionService.bookmark(placeA);
        placeReactionService.like(placeC);
        loginAs(MEMBER_ID);
        Statistics statistics = statistics();
        statistics.clear();

        // When
        List<PlaceMarkerResponse> result = placeReactionService.findMyBookmarks();

        // Then
        assertAll(
                () -> assertEquals(List.of(placeB, placeC, placeA),
                        result.stream().map(PlaceMarkerResponse::plSrl).toList()),
                () -> assertEquals(List.of(0L, 2L, 0L),
                        result.stream().map(PlaceMarkerResponse::likeCount).toList()),
                () -> assertEquals(List.of("night"), result.get(2).tags()),
                () -> assertEquals(0, statistics.getEntityFetchCount(), "지연 로딩 추가 조회(N+1)가 없어야 한다"),
                () -> assertEquals(0, statistics.getCollectionFetchCount(), "태그 지연 로딩이 없어야 한다"),
                () -> assertEquals(3, statistics.getPrepareStatementCount(), "북마크+장소+태그, 사진, 좋아요 수 쿼리 3회")
        );
    }

    @Test
    void 북마크가_없으면_빈목록이다() {
        // Given
        loginAs(MEMBER_ID);

        // When & Then
        assertTrue(placeReactionService.findMyBookmarks().isEmpty());
    }

    @Test
    void 신고하면_PENDING으로_저장되고_detail은_앞뒤공백이_제거된다() {
        // Given
        Long plSrl = createPlace("경복궁");
        loginAs(MEMBER_ID);

        // When
        PlaceReportCreateResponse response = placeReactionService.report(
                plSrl, new PlaceReportRequest(ReportReason.WRONG_LOCATION, "  위치가 달라요  "));

        // Then
        PlaceReport saved = transactionTemplate.execute(status -> {
            PlaceReport report = placeReportRepository.findById(response.plReportSrl()).orElseThrow();
            assertEquals(MEMBER_ID, report.getReporter().getUserId());
            assertEquals(plSrl, report.getPlace().getPlSrl());
            return report;
        });
        assertAll(
                () -> assertEquals(ReportReason.WRONG_LOCATION, saved.getReportReason()),
                () -> assertEquals("위치가 달라요", saved.getReportDetail()),
                () -> assertEquals(ReportStatus.PENDING, saved.getReportStatus()),
                () -> assertEquals("PENDING", reportStatusColumn(response.plReportSrl()))
        );
    }

    @Test
    void 같은장소를_다시신고하면_409_ERR_PLACE_ALREADY_REPORTED다() {
        // Given
        Long plSrl = createPlace("경복궁");
        loginAs(MEMBER_ID);
        placeReactionService.report(plSrl, new PlaceReportRequest(ReportReason.SPAM, null));

        // When & Then
        PlaceException exception = assertThrows(PlaceException.class,
                () -> placeReactionService.report(plSrl, new PlaceReportRequest(ReportReason.ETC, "다시")));
        assertEquals(ERR_PLACE_ALREADY_REPORTED.name(), exception.getCode());
        assertEquals(HttpStatus.CONFLICT, exception.getStatus());
        assertEquals(1, placeReportRepository.count());

        // 다른 회원은 같은 장소를 신고할 수 있다
        loginAs(OTHER_ID);
        placeReactionService.report(plSrl, new PlaceReportRequest(ReportReason.SPAM, null));
        assertEquals(2, placeReportRepository.count());
    }

    @Test
    void 본인이_등록한_장소는_신고할수없다() {
        // Given
        Long plSrl = createPlace("경복궁");

        // When & Then
        PlaceException exception = assertThrows(PlaceException.class,
                () -> placeReactionService.report(plSrl, new PlaceReportRequest(ReportReason.SPAM, null)));
        assertEquals(ERR_PLACE_REPORT_OWN_PLACE.name(), exception.getCode());
        assertEquals(HttpStatus.FORBIDDEN, exception.getStatus());
        assertEquals(0, placeReportRepository.count());
    }

    @Test
    void 장소상세에_좋아요수와_내좋아요_내북마크여부가_있다() {
        // Given
        Long plSrl = createPlace("경복궁");
        loginAs(MEMBER_ID);
        placeReactionService.like(plSrl);
        placeReactionService.bookmark(plSrl);
        loginAs(OTHER_ID);
        placeReactionService.like(plSrl);

        // When & Then - 좋아요·북마크한 회원
        loginAs(MEMBER_ID);
        PlaceDetailResponse member = placeService.findPlaceDetail(plSrl);
        assertAll(
                () -> assertEquals(2, member.likeCount()),
                () -> assertTrue(member.liked()),
                () -> assertTrue(member.bookmarked()),
                () -> assertFalse(member.isOwner())
        );

        // When & Then - 반응이 없는 작성자
        loginAs(WRITER_ID);
        PlaceDetailResponse writer = placeService.findPlaceDetail(plSrl);
        assertAll(
                () -> assertEquals(2, writer.likeCount()),
                () -> assertFalse(writer.liked()),
                () -> assertFalse(writer.bookmarked()),
                () -> assertTrue(writer.isOwner())
        );
    }

    @Test
    void 지도마커의_좋아요수는_집계쿼리_한번으로_가져온다() {
        // Given
        Long placeA = createPlace("A");
        Long placeB = createPlace("B");
        Long placeC = createPlace("C");
        loginAs(MEMBER_ID);
        placeReactionService.like(placeA);
        placeReactionService.like(placeC);
        loginAs(OTHER_ID);
        placeReactionService.like(placeA);
        Statistics statistics = statistics();
        statistics.clear();

        // When
        List<PlaceMarkerResponse> result = placeService.findPlacesInMap(SEOUL, PlaceSearchCondition.empty());

        // Then - 장소 번호 내림차순
        assertAll(
                () -> assertEquals(List.of(placeC, placeB, placeA),
                        result.stream().map(PlaceMarkerResponse::plSrl).toList()),
                () -> assertEquals(List.of(1L, 0L, 2L),
                        result.stream().map(PlaceMarkerResponse::likeCount).toList()),
                () -> assertEquals(0, statistics.getEntityFetchCount()),
                () -> assertEquals(3, statistics.getPrepareStatementCount(), "장소+태그, 사진, 좋아요 수 쿼리 3회")
        );
    }

    @Test
    void 좋아요와_처리된신고가_있는_장소를_삭제하면_함께_삭제되고_다른장소의_반응은_남는다() {
        // Given
        Long plSrl = createPlace("경복궁");
        Long otherPlSrl = createPlace("창덕궁");
        loginAs(MEMBER_ID);
        placeReactionService.like(plSrl);
        placeReactionService.like(otherPlSrl);
        Long resolved = placeReactionService.report(plSrl, new PlaceReportRequest(ReportReason.SPAM, null))
                .plReportSrl();
        loginAs(OTHER_ID);
        placeReactionService.like(plSrl);
        Long rejected = placeReactionService.report(plSrl, new PlaceReportRequest(ReportReason.ETC, null))
                .plReportSrl();
        placeReactionService.report(otherPlSrl, new PlaceReportRequest(ReportReason.SPAM, null));
        updateReportStatus(resolved, ReportStatus.RESOLVED);
        updateReportStatus(rejected, ReportStatus.REJECTED);

        // When
        loginAs(WRITER_ID);
        placeService.deletePlace(plSrl);

        // Then
        assertAll(
                () -> assertTrue(placeRepository.findById(plSrl).isEmpty()),
                () -> assertEquals(1, placeLikeRepository.count()),
                () -> assertEquals(1, placeReportRepository.count()),
                () -> assertTrue(placeRepository.findById(otherPlSrl).isPresent())
        );
    }

    @Test
    void 처리대기중인_신고가_있는_장소는_삭제되지않고_409_ERR_PLACE_HAS_PENDING_REPORTS다() {
        // Given
        Long plSrl = createPlace("경복궁");
        loginAs(MEMBER_ID);
        placeReactionService.like(plSrl);
        placeReactionService.report(plSrl, new PlaceReportRequest(ReportReason.SPAM, null));

        // When & Then
        loginAs(WRITER_ID);
        PlaceException exception = assertThrows(PlaceException.class, () -> placeService.deletePlace(plSrl));
        assertAll(
                () -> assertEquals(ERR_PLACE_HAS_PENDING_REPORTS.name(), exception.getCode()),
                () -> assertEquals(HttpStatus.CONFLICT, exception.getStatus()),
                () -> assertTrue(placeRepository.findById(plSrl).isPresent()),
                () -> assertEquals(1, placeLikeRepository.count(), "삭제가 거부되면 좋아요도 그대로다"),
                () -> assertEquals(1, placeReportRepository.count())
        );
    }

    @Test
    void 북마크가_있는_장소는_기존처럼_409_ERR_PLACE_HAS_REFERENCES다() {
        // Given
        Long plSrl = createPlace("경복궁");
        loginAs(MEMBER_ID);
        placeReactionService.bookmark(plSrl);

        // When & Then
        loginAs(WRITER_ID);
        PlaceException exception = assertThrows(PlaceException.class, () -> placeService.deletePlace(plSrl));
        assertEquals(ERR_PLACE_HAS_REFERENCES.name(), exception.getCode());
        assertTrue(placeRepository.findById(plSrl).isPresent());
    }

    @Test
    void 장소삭제가_장소행락을_잡고있으면_좋아요_북마크_신고는_대기하다_실패하고_반응행이_생기지않는다() throws Exception {
        // Given
        Long plSrl = createPlace("경복궁");
        loginAs(MEMBER_ID);
        List<Executable> reactions = List.of(
                () -> placeReactionService.like(plSrl),
                () -> placeReactionService.bookmark(plSrl),
                () -> placeReactionService.report(plSrl, new PlaceReportRequest(ReportReason.SPAM, null))
        );

        // When & Then - 삭제 트랜잭션처럼 장소 행 쓰기 락을 잡은 동안 반응 추가는 락을 기다린다
        withPlaceWriteLock(plSrl, () -> {
            for (Executable reaction : reactions) {
                assertThrows(PessimisticLockingFailureException.class, reaction);
            }
        });
        assertAll(
                () -> assertEquals(0, placeLikeRepository.count()),
                () -> assertEquals(0, bookmarkRepository.count()),
                () -> assertEquals(0, placeReportRepository.count())
        );
    }

    @Test
    void 장소삭제가_커밋된뒤_대기하던_좋아요는_FK위반_500대신_404다() throws Exception {
        // Given
        Long plSrl = createPlace("경복궁");
        CountDownLatch lockAcquired = new CountDownLatch(1);
        AtomicBoolean likeWaitedForLock = new AtomicBoolean();
        ExecutorService executor = Executors.newFixedThreadPool(2);

        try {
            // 삭제 트랜잭션: 장소 행 락 → 좋아요 요청이 이 락을 기다리는 것을 DB에서 확인한 뒤 장소 삭제 커밋
            Future<?> deleter = executor.submit(() -> transactionTemplate.executeWithoutResult(status -> {
                Place place = placeRepository.findByIdForUpdate(plSrl).orElseThrow();
                lockAcquired.countDown();
                likeWaitedForLock.set(awaitAnotherSessionBlocked());
                placeRepository.delete(place);
            }));
            assertTrue(lockAcquired.await(5, TimeUnit.SECONDS));

            // When - 좋아요 요청 (회원 인증은 요청 스레드에 둔다)
            Future<Throwable> liker = executor.submit(() -> {
                loginAs(MEMBER_ID);
                try {
                    placeReactionService.like(plSrl);
                    return null;
                } catch (Throwable throwable) {
                    return throwable;
                } finally {
                    SecurityContextHolder.clearContext();
                }
            });
            deleter.get(5, TimeUnit.SECONDS);
            Throwable thrown = liker.get(5, TimeUnit.SECONDS);

            // Then - 실제로 락을 기다렸고, 락이 풀린 뒤 장소가 없어 404가 됐다(제약 위반 복구 경로는 타지 않음)
            assertTrue(likeWaitedForLock.get(), "좋아요 요청이 장소 행 락 대기에 들어가지 않았다");
            PlaceException exception = assertInstanceOf(PlaceException.class, thrown);
            assertEquals(ERR_PLACE_NOT_FOUND.name(), exception.getCode());
            assertEquals(0, placeLikeRepository.count());
            verify(placeReactionCommandService, times(1)).addLike(plSrl);
            verify(placeReactionCommandService, never()).findLikeStateAfterConflict(plSrl);
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void 동시에_같은회원의_좋아요가_UNIQUE위반이되면_멱등성공으로_처리한다() throws Exception {
        // Given - 다른 트랜잭션이 같은 회원의 좋아요 행을 넣고 아직 커밋하지 않았다
        Long plSrl = createPlace("경복궁");
        CountDownLatch inserted = new CountDownLatch(1);
        AtomicBoolean likeWaitedForInsert = new AtomicBoolean();
        ExecutorService executor = Executors.newFixedThreadPool(2);

        try {
            // 다른 트랜잭션: 같은 키 INSERT(미커밋) → 요청 쪽이 존재 검사를 마치고 INSERT에 들어간 것을 DB에서 확인한 뒤 커밋
            Future<?> other = executor.submit(() -> transactionTemplate.executeWithoutResult(status -> {
                User member = userRepository.findByUserId(MEMBER_ID).orElseThrow();
                placeLikeRepository.saveAndFlush(new PlaceLike(member, placeRepository.getReferenceById(plSrl)));
                inserted.countDown();
                likeWaitedForInsert.set(awaitAnotherSessionExecuting("insert into tb_place_like"));
            }));
            assertTrue(inserted.await(5, TimeUnit.SECONDS));

            // When - 존재 검사는 미커밋 행을 보지 못해 통과하고, INSERT에서 대기하다 UNIQUE 위반이 난다
            Future<Object> liker = executor.submit(() -> {
                loginAs(MEMBER_ID);
                try {
                    return placeReactionService.like(plSrl);
                } catch (Throwable throwable) {
                    return throwable;
                } finally {
                    SecurityContextHolder.clearContext();
                }
            });
            other.get(5, TimeUnit.SECONDS);
            Object result = liker.get(5, TimeUnit.SECONDS);

            // Then - INSERT 대기 → UNIQUE 위반 → 새 트랜잭션 복구 확인을 실제로 지나 멱등 성공했다
            assertTrue(likeWaitedForInsert.get(), "좋아요 요청이 같은 키 INSERT 대기에 들어가지 않았다");
            assertEquals(new PlaceLikeResponse(true, 1), result);
            assertEquals(1, placeLikeRepository.count());
            verify(placeReactionCommandService, times(1)).addLike(plSrl);
            verify(placeReactionCommandService, times(1)).findLikeStateAfterConflict(plSrl);
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void UNIQUE위반_뒤_장소가_이미_삭제되었으면_404로_바꾼다() {
        // Given - 반응 저장 중 제약 위반이 났고, 확인 시점에는 장소가 없다
        Long plSrl = createPlace("경복궁");
        transactionTemplate.executeWithoutResult(status -> placeRepository.deleteById(plSrl));
        loginAs(MEMBER_ID);
        DataIntegrityViolationException cause =
                new DataIntegrityViolationException("FK");

        // When & Then
        List<Executable> calls = List.of(
                () -> placeReactionCommandService.findLikeStateAfterConflict(plSrl),
                () -> placeReactionCommandService.findBookmarkStateAfterConflict(plSrl),
                () -> placeReactionCommandService.resolveReportConflict(plSrl, cause)
        );
        for (Executable call : calls) {
            PlaceException exception = assertThrows(PlaceException.class, call);
            assertEquals(ERR_PLACE_NOT_FOUND.name(), exception.getCode());
        }
    }

    @Test
    void 제약위반_뒤_장소도있고_반응행도없으면_좋아요북마크는_빈결과_신고는_원래예외다() {
        // Given
        Long plSrl = createPlace("경복궁");
        loginAs(MEMBER_ID);
        DataIntegrityViolationException cause =
                new DataIntegrityViolationException("other");

        // When & Then - 빈 결과면 PlaceReactionService가 PUT을 한 번 다시 적용한다
        assertTrue(placeReactionCommandService.findLikeStateAfterConflict(plSrl).isEmpty());
        assertTrue(placeReactionCommandService.findBookmarkStateAfterConflict(plSrl).isEmpty());
        assertSame(cause, assertThrows(DataIntegrityViolationException.class,
                () -> placeReactionCommandService.resolveReportConflict(plSrl, cause)));
    }

    private Long createPlace(String name) {
        return createPlace(name, null);
    }

    // 현재 로그인 사용자(작성자) 이름으로 장소를 저장한다
    private Long createPlace(String name, List<String> tags) {
        return transactionTemplate.execute(status -> placeRepository.save(new Place(new PlaceRequest(
                name, "설명", "서울 종로구 사직로 161", "", "03045", 37.5786111111, 126.9772222222, tags
        ))).getPlSrl());
    }

    private void updateReportStatus(Long plReportSrl, ReportStatus reportStatus) {
        transactionTemplate.executeWithoutResult(status -> entityManager
                .createNativeQuery("UPDATE tb_place_report SET report_sts = :sts WHERE pl_report_srl = :srl")
                .setParameter("sts", reportStatus.name())
                .setParameter("srl", plReportSrl)
                .executeUpdate());
    }

    private String reportStatusColumn(Long plReportSrl) {
        return transactionTemplate.execute(status -> (String)entityManager
                .createNativeQuery("SELECT report_sts FROM tb_place_report WHERE pl_report_srl = :srl")
                .setParameter("srl", plReportSrl)
                .getSingleResult());
    }

    // 다른 트랜잭션이 장소 행 쓰기 락을 잡고 있는 동안 action을 실행한다 (장소 삭제 진행 중 상황)
    private void withPlaceWriteLock(Long plSrl, Executable action) throws Exception {
        CountDownLatch lockAcquired = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            Future<?> holder = executor.submit(() -> transactionTemplate.executeWithoutResult(status -> {
                placeRepository.findByIdForUpdate(plSrl).orElseThrow();
                lockAcquired.countDown();
                awaitQuietly(release);
            }));
            assertTrue(lockAcquired.await(5, TimeUnit.SECONDS));
            try {
                action.execute();
            } catch (Throwable throwable) {
                throw new AssertionError(throwable);
            }
            release.countDown();
            holder.get(5, TimeUnit.SECONDS);
        } finally {
            release.countDown();
            executor.shutdownNow();
        }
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

    private static void awaitQuietly(CountDownLatch latch) {
        try {
            latch.await(10, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    // 다른 세션이 주어진 SQL로 시작하는 문장을 실행 중(H2 INFORMATION_SCHEMA.SESSIONS.EXECUTING_STATEMENT)일 때까지 기다린다.
    // H2는 UNIQUE 키 대기에는 BLOCKER_ID를 채우지 않아 실행 중인 문장으로 확인한다. 5초 안에 안 되면 false
    private boolean awaitAnotherSessionExecuting(String sqlPrefix) {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (System.nanoTime() < deadline) {
            Number executing = (Number)entityManager
                    .createNativeQuery("SELECT COUNT(*) FROM INFORMATION_SCHEMA.SESSIONS"
                            + " WHERE SESSION_ID <> SESSION_ID() AND LOWER(EXECUTING_STATEMENT) LIKE :pattern")
                    .setParameter("pattern", sqlPrefix + "%")
                    .getSingleResult();
            if (executing.longValue() > 0) {
                return true;
            }
            LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(5));
        }
        return false;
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
