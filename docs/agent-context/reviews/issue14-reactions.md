# 리뷰 안내 — issue14-reactions (#14 메인 지도·장소 추천 · 2단계 좋아요·북마크·신고)

- 위험도: HIGH · 확인 토큰: e09bab78c1d9
- 한 줄 요약: 회원이 장소에 좋아요·북마크·신고를 할 수 있게 하고, 장소 응답에 좋아요 수와 내 반응 상태를 넣었으며, 장소 삭제 시 좋아요는 함께 지우고 처리 대기 신고가 있으면 409로 막는다.

## 구현한 기능
1. 좋아요 `PUT/DELETE /api/places/{plSrl}/like` — 멱등, 응답 `{liked, likeCount}`. 동시 중복 요청도 성공으로 처리.
   - 흐름: `PlaceReactionController.java:like` → `PlaceReactionService.java:like` → `PlaceReactionCommandService.java:addLike` → (충돌 시) `findLikeStateAfterConflict` → (반응 없음) `retryOnce`
   - 테스트: `PlaceReactionIntegrationTest.java`, `PlaceReactionServiceTest.java`, `PlaceReactionCommandServiceTest.java`
2. 북마크 `PUT/DELETE /api/places/{plSrl}/bookmark`(응답 `{bookmarked}`), 내 북마크 목록 `GET /api/users/me/bookmarks`(최근순, 마커 형식).
   - 흐름: `PlaceReactionController.java:bookmark` → `PlaceReactionCommandService.java:addBookmark` / `MyBookmarkController.java:findMyBookmarks` → `PlaceMarkerAssembler.java:toMarkers`
   - 테스트: `PlaceReactionIntegrationTest.java:내북마크목록은_최근북마크순이고_좋아요수가_있으며_조회쿼리수가_고정이다`
3. 신고 `POST /api/places/{plSrl}/reports {reason, detail}` → 201 + Location. 사유는 INAPPROPRIATE/WRONG_LOCATION/SPAM/COPYRIGHT/ETC 이름 문자열만, 상세는 500자(코드 포인트). 같은 사람이 다시 신고하면 409, 본인 장소 신고는 403.
   - 흐름: `PlaceReactionController.java:report` → `PlaceReportRequest`(검증) → `PlaceReactionCommandService.java:createReport`
   - 테스트: `PlaceReactionControllerTest.java`, `PlaceReactionIntegrationTest.java`
4. 장소 응답: 상세에 `likeCount`, `liked`, `bookmarked`, 지도 마커에 `likeCount`(집계 쿼리 1회).
5. 장소 삭제: 좋아요·처리된 신고는 함께 삭제, 처리 대기(PENDING) 신고가 있으면 409 `ERR_PLACE_HAS_PENDING_REPORTS`, 북마크 등은 기존 409 유지.
   - 흐름: `PlaceService.java:deletePlace`
6. 운영 DB 수동 마이그레이션 `docs/database/issue-14.sql` 2단계(tb_place_like, tb_place_report, tb_bookmark NOT NULL+UNIQUE, 조건부 인덱스).

## 꼭 직접 확인할 곳
- [x] `docs/database/issue-14.sql:35-154` — 2단계 사전 조회 3~10과 DDL·되돌리기 순서, 특히 tb_bookmark NOT NULL 변경 전 중복·NULL·FK 규칙 확인 (이유: 운영 DB 스키마 변경, 사람이 직접 실행)
  ```diff
  @@ -32,4 +32,123 @@
   -- 되돌리기(필요할 때만 실행, 태그 데이터가 함께 사라진다):
   -- DROP TABLE tb_place_tag;
   
  --- #14 이후 단계(좋아요·신고·장소 상태)는 이 파일에 이어서 추가
  +-- ============================================================
  +-- [#14 2단계] 장소 좋아요 tb_place_like, 장소 신고 tb_place_report, 북마크 중복 방지 tb_bookmark
  +-- ============================================================
  +
  +-- 사전 조회 3: tb_user.user_srl, tb_place.pl_srl이 bigint(부호 있음)이고 InnoDB여야 FK를 만들 수 있다.
  +--   기대 결과: 2행, 모두 DATA_TYPE = bigint, COLUMN_TYPE에 unsigned 없음, ENGINE = InnoDB
  +SELECT c.TABLE_NAME, c.COLUMN_NAME, c.DATA_TYPE, c.COLUMN_TYPE, t.ENGINE
  +FROM information_schema.COLUMNS c
  +JOIN information_schema.TABLES t
  +  ON t.TABLE_SCHEMA = c.TABLE_SCHEMA AND t.TABLE_NAME = c.TABLE_NAME
  +WHERE c.TABLE_SCHEMA = DATABASE()
  +  AND ((c.TABLE_NAME = 'tb_user' AND c.COLUMN_NAME = 'user_srl')
  +    OR (c.TABLE_NAME = 'tb_place' AND c.COLUMN_NAME = 'pl_srl'));
  +-- 사전 조회 4: 새로 만들 테이블이 아직 없어야 한다. 기대 결과: 빈 결과
  +SELECT TABLE_NAME FROM information_schema.TABLES
  +WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME IN ('tb_place_like', 'tb_place_report');
  +-- 사전 조회 5: tb_bookmark의 user_srl·pl_srl 정의 확인. MODIFY 문이 이 정의를 그대로 유지해야 한다.
  +--   기대 결과: 2행, COLUMN_TYPE = bigint, COLUMN_DEFAULT = NULL, COLUMN_COMMENT 빈 값
  +--   (기본값·코멘트가 있으면 아래 MODIFY 문에 그대로 옮겨 적은 뒤 실행한다)
  +SELECT COLUMN_NAME, COLUMN_TYPE, IS_NULLABLE, COLUMN_DEFAULT, COLUMN_COMMENT
  +FROM information_schema.COLUMNS
  +WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'tb_bookmark'
  +  AND COLUMN_NAME IN ('user_srl', 'pl_srl');
  +-- 사전 조회 6: user_srl 또는 pl_srl이 NULL인 북마크. 기대 결과: 빈 결과
  +--   결과가 있으면 중단하고 데이터 담당자가 해당 행을 정리한 뒤 다시 조회한다.
  +SELECT bmk_srl, user_srl, pl_srl FROM tb_bookmark
  +WHERE user_srl IS NULL OR pl_srl IS NULL;
  +-- 사전 조회 7: 같은 회원이 같은 장소를 두 번 이상 북마크한 행. 기대 결과: 빈 결과
  +--   결과가 있으면 중단하고 남길 행을 정해 중복을 먼저 정리한다.
  +SELECT pl_srl, user_srl, COUNT(*) AS cnt FROM tb_bookmark
  +GROUP BY pl_srl, user_srl HAVING COUNT(*) > 1;
  +-- 사전 조회 8: 북마크에 같은 이름의 제약이 아직 없어야 한다. 기대 결과: 빈 결과
  +SELECT INDEX_NAME FROM information_schema.STATISTICS
  +WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'tb_bookmark'
  +  AND INDEX_NAME = 'uk_bookmark_place_user';
  +-- 사전 조회 9: tb_bookmark FK의 삭제·변경 규칙. 기대 결과: DELETE_RULE·UPDATE_RULE이 모두 SET NULL이 아님
  +--   (NO ACTION·RESTRICT·CASCADE면 그대로 진행)
  +--   SET NULL이면 NOT NULL 변경(MODIFY)이 ERROR 1830으로 실패한다. 이때는 중단하고, 해당 FK를
  +--   DROP FOREIGN KEY 후 ON DELETE/UPDATE SET NULL 없이 같은 이름·같은 참조로 다시 만든 뒤 MODIFY를 실행한다.
  +SELECT rc.CONSTRAINT_NAME, kcu.COLUMN_NAME, rc.REFERENCED_TABLE_NAME, rc.DELETE_RULE, rc.UPDATE_RULE
  +FROM information_schema.REFERENTIAL_CONSTRAINTS rc
  +JOIN information_schema.KEY_COLUMN_USAGE kcu
  +  ON kcu.CONSTRAINT_SCHEMA = rc.CONSTRAINT_SCHEMA AND kcu.CONSTRAINT_NAME = rc.CONSTRAINT_NAME
  + AND kcu.TABLE_NAME = rc.TABLE_NAME
  +WHERE rc.CONSTRAINT_SCHEMA = DATABASE() AND rc.TABLE_NAME = 'tb_bookmark';
  +-- 사전 조회 10: tb_bookmark 인덱스 목록. 내 북마크 목록 조회(WHERE user_srl = ?)에 쓸 인덱스가 있는지 본다.
  +--   Column_name = user_srl 이고 Seq_in_index = 1 인 행(user_srl이 선두인 인덱스)이 있으면 아래 idx_bookmark_user는 만들지 않는다.
  +--   uk_bookmark_place_user(pl_srl, user_srl)는 pl_srl이 선두라 이 조회에 쓰이지 않는다.
  +SHOW INDEX FROM tb_bookmark;
  +
  +-- 사전 조회가 모두 기대와 같음을 확인한 후 아래 DDL을 한 문장씩 별도로 실행한다.
  +
  +-- 장소 좋아요(회원 1명당 장소 1개에 한 번). 감사 컬럼은 BaseEntity 매핑과 같다.
  +-- FK ON DELETE는 지정하지 않는다: 장소·회원 삭제 시 애플리케이션이 좋아요 행을 먼저 지운다.
  +-- uk_place_like의 선두 컬럼이 pl_srl이라 장소 FK용 인덱스를 따로 만들지 않는다.
  +CREATE TABLE tb_place_like (
  +    pl_like_srl BIGINT NOT NULL AUTO_INCREMENT,
  +    user_srl BIGINT NOT NULL,
  +    pl_srl BIGINT NOT NULL,
  +    created_by VARCHAR(255) NULL,
  +    updated_by VARCHAR(255) NULL,
  +    created_at DATETIME NULL,
  +    updated_at DATETIME NULL,
  +    PRIMARY KEY (pl_like_srl),
  +    CONSTRAINT uk_place_like UNIQUE (pl_srl, user_srl),
  +    INDEX idx_place_like_user (user_srl), -- 내가 좋아요한 장소 조회용(회원 FK 인덱스 겸용)
  +    CONSTRAINT fk_place_like_user FOREIGN KEY (user_srl)
  +        REFERENCES tb_user (user_srl),
  +    CONSTRAINT fk_place_like_place FOREIGN KEY (pl_srl)
  +        REFERENCES tb_place (pl_srl)
  +);
  +
  +-- 장소 신고(회원 1명당 장소 1개에 한 번). report_reason·report_sts는 Java enum 이름 문자열로 저장한다.
  +--   report_reason: INAPPROPRIATE, WRONG_LOCATION, SPAM, COPYRIGHT, ETC
  +--   report_sts: PENDING(접수), RESOLVED(처리), REJECTED(반려) — 처리 상태 변경은 관리자 단계에서 사용
  +-- FK ON DELETE는 지정하지 않는다: 장소·회원 삭제 시 애플리케이션이 신고 행을 먼저 지운다.
  +CREATE TABLE tb_place_report (
  +    pl_report_srl BIGINT NOT NULL AUTO_INCREMENT,
  +    reporter_srl BIGINT NOT NULL,
  +    pl_srl BIGINT NOT NULL,
  +    report_reason VARCHAR(30) NOT NULL,
  +    report_detail VARCHAR(500) NULL,
  +    report_sts VARCHAR(20) NOT NULL DEFAULT 'PENDING',
  +    created_by VARCHAR(255) NULL,
  +    updated_by VARCHAR(255) NULL,
  +    created_at DATETIME NULL,
  +    updated_at DATETIME NULL,
  +    PRIMARY KEY (pl_report_srl),
  +    CONSTRAINT uk_place_report UNIQUE (pl_srl, reporter_srl),
  +    INDEX idx_place_report_sts (report_sts, pl_srl), -- 관리자 상태별 신고 목록 조회용
  +    CONSTRAINT fk_place_report_reporter FOREIGN KEY (reporter_srl)
  +        REFERENCES tb_user (user_srl),
  +    CONSTRAINT fk_place_report_place FOREIGN KEY (pl_srl)
  +        REFERENCES tb_place (pl_srl)
  +);
  +
  +-- 북마크 회원·장소를 필수로 바꾼다. NULL이 있으면 UNIQUE가 중복을 막지 못하므로 UNIQUE보다 먼저 실행한다.
  +-- 사전 조회 5의 정의(BIGINT, 기본값 없음)를 그대로 유지하고 NULL 허용만 바꾼다.
  +ALTER TABLE tb_bookmark
  +    MODIFY COLUMN user_srl BIGINT NOT NULL,
  +    MODIFY COLUMN pl_srl BIGINT NOT NULL;
  +
  +-- 같은 회원이 같은 장소를 한 번만 북마크하도록 막는다.
  +ALTER TABLE tb_bookmark
  +    ADD CONSTRAINT uk_bookmark_place_user UNIQUE (pl_srl, user_srl);
  +
  +-- 조건부: 사전 조회 10에서 user_srl이 선두인 인덱스가 없을 때만 실행한다(있으면 건너뛴다).
  +-- 내 북마크 목록(BookmarkRepository.findAllByUserIdWithPlace)이 user_srl로 찾으므로 전체 스캔을 막는다.
  +ALTER TABLE tb_bookmark ADD INDEX idx_bookmark_user (user_srl);
  +
  +-- 되돌리기(필요할 때만, 위 실행의 역순으로 실행. 테이블 DROP은 좋아요·신고 데이터가 함께 사라진다):
  +-- ALTER TABLE tb_bookmark DROP INDEX idx_bookmark_user;  -- 위 조건부 인덱스를 만든 경우에만
  +--   (user_srl FK가 이 인덱스를 쓰고 있어 실패하면 먼저 실행: ALTER TABLE tb_bookmark ADD INDEX idx_bookmark_user_fk (user_srl);)
  +-- ALTER TABLE tb_bookmark DROP INDEX uk_bookmark_place_user;
  +--   (pl_srl FK가 이 인덱스를 쓰고 있어 실패하면 먼저 실행: ALTER TABLE tb_bookmark ADD INDEX idx_bookmark_pl (pl_srl);)
  … 5줄 더 (devhub review에서 전체)
  ```
- [x] `src/main/java/talkingpotatoes/pickplaceapi/place/service/PlaceService.java:93-106` — 삭제 검사 순서(락 → 작성자 → 참조 409 → PENDING 409 → 좋아요·처리된 신고 삭제) (이유: 요청하신 삭제 정책, 트랜잭션·락 경로)
  ```diff
  @@ -89,6 +96,11 @@
           if (placeRepository.hasReferences(place)) {
               throw new PlaceException(ERR_PLACE_HAS_REFERENCES);
           }
  +        if (placeReportRepository.existsByPlaceAndReportStatus(place, ReportStatus.PENDING)) {
  +            throw new PlaceException(ERR_PLACE_HAS_PENDING_REPORTS);
  +        }
  +        placeLikeRepository.deleteAllByPlace(place);
  +        placeReportRepository.deleteAllByPlaceAndReportStatusNot(place, ReportStatus.PENDING); // 위에서 PENDING 없음을 확인
           fileService.deletePlacePhotos(place); // 장소 사진·파일 정리 (FK 참조 행을 먼저 삭제)
           placeRepository.delete(place);
       }
  ```
- [x] `src/main/java/talkingpotatoes/pickplaceapi/place/service/PlaceReactionService.java:1-96` — 제약 위반을 잡아 멱등 성공·409·404로 바꾸고 한 번 재시도하는 구조 (이유: 동시성·트랜잭션 경계, H2로만 검증)
  ```diff
  +package talkingpotatoes.pickplaceapi.place.service;
  +
  +import java.util.List;
  +import java.util.function.Supplier;
  +
  +import org.springframework.dao.DataIntegrityViolationException;
  +import org.springframework.stereotype.Service;
  +import org.springframework.transaction.annotation.Transactional;
  +
  +import lombok.RequiredArgsConstructor;
  +import talkingpotatoes.pickplaceapi.global.security.UserInfoProvider;
  +import talkingpotatoes.pickplaceapi.place.domain.entity.Place;
  +import talkingpotatoes.pickplaceapi.place.dto.PlaceBookmarkResponse;
  +import talkingpotatoes.pickplaceapi.place.dto.PlaceLikeResponse;
  +import talkingpotatoes.pickplaceapi.place.dto.PlaceMarkerResponse;
  +import talkingpotatoes.pickplaceapi.place.dto.PlaceReportCreateResponse;
  +import talkingpotatoes.pickplaceapi.place.dto.PlaceReportRequest;
  +import talkingpotatoes.pickplaceapi.place.repository.BookmarkRepository;
  +import talkingpotatoes.pickplaceapi.user.domain.entity.Bookmark;
  +
  +/**
  + * 장소 좋아요·북마크·신고 서비스 (컨트롤러 진입점).
  + * 쓰기 메서드는 일부러 트랜잭션 밖에 둔다: 동시 요청의 UNIQUE 위반으로 저장 트랜잭션이 롤백되면
  + * 롤백 전용이 된 트랜잭션을 이어 쓰지 않고, 새 트랜잭션에서 상태를 다시 확인해 멱등 성공·409·404로 바꾼다.
  + */
  +@Service
  +@RequiredArgsConstructor
  +public class PlaceReactionService {
  +
  +    private final PlaceReactionCommandService commandService;
  +    private final PlaceMarkerAssembler placeMarkerAssembler;
  +    private final BookmarkRepository bookmarkRepository;
  +    private final UserInfoProvider userInfoProvider;
  +
  +    /** 좋아요 (멱등). */
  +    public PlaceLikeResponse like(Long plSrl) {
  +        try {
  +            return commandService.addLike(plSrl);
  +        } catch (DataIntegrityViolationException exception) {
  +            return commandService.findLikeStateAfterConflict(plSrl)
  +                    .orElseGet(() -> retryOnce(() -> commandService.addLike(plSrl), exception));
  +        }
  +    }
  +
  +    /** 좋아요 취소 (멱등). */
  +    public PlaceLikeResponse unlike(Long plSrl) {
  +        return commandService.removeLike(plSrl);
  +    }
  +
  +    /** 북마크 (멱등). */
  +    public PlaceBookmarkResponse bookmark(Long plSrl) {
  +        try {
  +            return commandService.addBookmark(plSrl);
  +        } catch (DataIntegrityViolationException exception) {
  +            return commandService.findBookmarkStateAfterConflict(plSrl)
  +                    .orElseGet(() -> retryOnce(() -> commandService.addBookmark(plSrl), exception));
  +        }
  +    }
  +
  +    /** 북마크 취소 (멱등). */
  +    public PlaceBookmarkResponse unbookmark(Long plSrl) {
  +        return commandService.removeBookmark(plSrl);
  +    }
  +
  +    /** 신고 접수. 동시 중복 신고의 UNIQUE 위반도 409로 바꾼다. */
  +    public PlaceReportCreateResponse report(Long plSrl, PlaceReportRequest request) {
  +        try {
  +            return commandService.createReport(plSrl, request);
  +        } catch (DataIntegrityViolationException exception) {
  +            commandService.resolveReportConflict(plSrl, exception); // 항상 예외를 던진다
  +            throw exception;
  +        }
  +    }
  +
  +    /**
  +     * 제약 위반 뒤 내 반응이 없을 때(그 사이 같은 회원의 DELETE가 커밋됨) PUT을 새 트랜잭션에서 한 번 다시 적용한다.
  +     * 재시도도 제약 위반이면 원래 예외를 던진다. 장소가 없으면 재시도가 404를 그대로 던진다.
  +     */
  +    private <T> T retryOnce(Supplier<T> put, DataIntegrityViolationException cause) {
  +        try {
  +            return put.get();
  +        } catch (DataIntegrityViolationException retryFailure) {
  +            cause.addSuppressed(retryFailure);
  +            throw cause;
  +        }
  +    }
  +
  +    /** 내 북마크 장소 목록을 최근 북마크순 마커 응답으로 조회한다. */
  +    @Transactional(readOnly = true)
  +    public List<PlaceMarkerResponse> findMyBookmarks() {
  +        List<Place> places = bookmarkRepository.findAllByUserIdWithPlace(userInfoProvider.getUserId()).stream()
  +                .map(Bookmark::getPlace)
  +                .toList();
  +        return placeMarkerAssembler.toMarkers(places);
  +    }
  +}
  ```
- [x] `src/main/java/talkingpotatoes/pickplaceapi/place/service/PlaceReactionCommandService.java:40-141` — 반응 추가 시 장소 공유 락(FOR SHARE), 본인 장소 신고 거부, 좋아요 취소의 쿼리 순서 (이유: 인가·동시성, MySQL에서 미검증)
  ```diff
  +    private final PlaceRepository placeRepository;
  +    private final PlaceLikeRepository placeLikeRepository;
  +    private final BookmarkRepository bookmarkRepository;
  +    private final PlaceReportRepository placeReportRepository;
  +
  +    /** 좋아요를 추가한다. 이미 있으면 그대로 두고 현재 상태를 돌려준다. */
  +    @Transactional
  +    public PlaceLikeResponse addLike(Long plSrl) {
  +        Place place = getPlaceForShare(plSrl);
  +        User user = userInfoProvider.getUser();
  +        if (!placeLikeRepository.existsByPlaceAndUser(place, user)) {
  +            placeLikeRepository.saveAndFlush(new PlaceLike(user, place)); // 제약 위반이 이 메서드 안에서 드러나게 즉시 flush
  +        }
  +        return new PlaceLikeResponse(true, placeLikeRepository.countByPlace(place));
  +    }
  +
  +    /** 좋아요를 지우고 남은 좋아요 수를 돌려준다. 없어도 성공이다. */
  +    @Transactional
  +    public PlaceLikeResponse removeLike(Long plSrl) {
  +        // MySQL REPEATABLE READ의 스냅샷은 첫 일반 SELECT에서 만들어진다. 집계 전 쿼리를 잠금 읽기·DELETE로만 두어
  +        // 같은 회원의 동시 취소가 먼저 커밋해도 집계(countByPlace)가 그 삭제를 보게 한다.
  +        Place place = getPlaceForShare(plSrl);
  +        placeLikeRepository.deleteByPlaceAndUserId(place, userInfoProvider.getUserId());
  +        return new PlaceLikeResponse(false, placeLikeRepository.countByPlace(place));
  +    }
  +
  +    /** 좋아요 저장의 제약 위반 뒤 상태를 확인한다. 장소가 없으면 404, 내 좋아요가 있으면 그 상태, 없으면 빈 값. */
  +    @Transactional(readOnly = true)
  +    public Optional<PlaceLikeResponse> findLikeStateAfterConflict(Long plSrl) {
  +        Place place = getPlace(plSrl);
  +        if (!placeLikeRepository.existsByPlaceAndUser(place, userInfoProvider.getUser())) {
  +            return Optional.empty();
  +        }
  +        return Optional.of(new PlaceLikeResponse(true, placeLikeRepository.countByPlace(place)));
  +    }
  +
  +    /** 북마크를 추가한다(메모·평가 없음). 이미 있으면 그대로 둔다. */
  +    @Transactional
  +    public PlaceBookmarkResponse addBookmark(Long plSrl) {
  +        Place place = getPlaceForShare(plSrl);
  +        User user = userInfoProvider.getUser();
  +        if (!bookmarkRepository.existsByPlaceAndUser(place, user)) {
  +            bookmarkRepository.saveAndFlush(new Bookmark(user, place));
  +        }
  +        return new PlaceBookmarkResponse(true);
  +    }
  +
  +    /** 북마크를 지운다. 없어도 성공이다. */
  +    @Transactional
  +    public PlaceBookmarkResponse removeBookmark(Long plSrl) {
  +        Place place = getPlace(plSrl);
  +        bookmarkRepository.deleteByPlaceAndUser(place, userInfoProvider.getUser());
  +        return new PlaceBookmarkResponse(false);
  +    }
  +
  +    /** 북마크 저장의 제약 위반 뒤 상태를 확인한다. 규칙은 findLikeStateAfterConflict와 같다. */
  +    @Transactional(readOnly = true)
  +    public Optional<PlaceBookmarkResponse> findBookmarkStateAfterConflict(Long plSrl) {
  +        Place place = getPlace(plSrl);
  +        if (!bookmarkRepository.existsByPlaceAndUser(place, userInfoProvider.getUser())) {
  +            return Optional.empty();
  +        }
  +        return Optional.of(new PlaceBookmarkResponse(true));
  +    }
  +
  +    /**
  +     * 신고를 PENDING으로 저장한다.
  +     * 순서: 장소 없음 404 → 본인 장소 403(작성자 판단은 checkUserAuthorization과 같은 createdBy 기준) → 중복 409.
  +     */
  +    @Transactional
  +    public PlaceReportCreateResponse createReport(Long plSrl, PlaceReportRequest request) {
  +        Place place = getPlaceForShare(plSrl);
  +        if (userInfoProvider.getUserId().equals(place.getCreatedBy())) {
  +            throw new PlaceException(ERR_PLACE_REPORT_OWN_PLACE);
  +        }
  +        User reporter = userInfoProvider.getUser();
  +        if (placeReportRepository.existsByPlaceAndReporter(place, reporter)) {
  +            throw new PlaceException(ERR_PLACE_ALREADY_REPORTED);
  +        }
  +        PlaceReport report = placeReportRepository.saveAndFlush(
  +                new PlaceReport(reporter, place, request.reason(), request.detail()));
  +        return new PlaceReportCreateResponse(report.getPlReportSrl());
  +    }
  +
  +    /** 신고 저장의 제약 위반을 해석한다. 장소가 없으면 404, 이미 신고했으면 409, 그 밖은 원래 예외를 던진다. */
  +    @Transactional(readOnly = true)
  +    public void resolveReportConflict(Long plSrl, DataIntegrityViolationException cause) {
  +        Place place = getPlace(plSrl);
  +        if (placeReportRepository.existsByPlaceAndReporter(place, userInfoProvider.getUser())) {
  +            throw new PlaceException(ERR_PLACE_ALREADY_REPORTED);
  +        }
  +        throw cause;
  +    }
  +
  +    private Place getPlace(Long plSrl) {
  +        return placeRepository.findById(plSrl).orElseThrow(() -> new PlaceException(ERR_PLACE_NOT_FOUND));
  +    }
  +
  +    private Place getPlaceForShare(Long plSrl) {
  +        return placeRepository.findByIdForShare(plSrl).orElseThrow(() -> new PlaceException(ERR_PLACE_NOT_FOUND));
  +    }
  +}
  ```
- [x] `src/main/java/talkingpotatoes/pickplaceapi/place/dto/PlaceReportRequest.java:1-56` — 신고 사유·상세 검증 규칙 (이유: 요구에 없어 에이전트가 정한 입력 규칙, 신고 상세는 원문 저장이라 관리자 화면에서 출력 이스케이프 필요)
  ```diff
  +package talkingpotatoes.pickplaceapi.place.dto;
  +
  +import jakarta.validation.constraints.AssertTrue;
  +import jakarta.validation.constraints.NotNull;
  +import talkingpotatoes.pickplaceapi.place.domain.ReportReason;
  +import talkingpotatoes.pickplaceapi.place.domain.entity.PlaceReport;
  +import tools.jackson.core.JsonParser;
  +import tools.jackson.core.JsonToken;
  +import tools.jackson.databind.DeserializationContext;
  +import tools.jackson.databind.ValueDeserializer;
  +import tools.jackson.databind.annotation.JsonDeserialize;
  +
  +/**
  + * 장소 신고 요청
  + * <pre>
  + *  - reason은 enum 이름 문자열만 받는다. 숫자·숫자 문자열(enum 순번)은 400이다.
  + *  - detail은 앞뒤 공백을 제거한 뒤 코드 포인트 수로 길이를 검증한다. 공백만 있으면 null로 본다.
  + *  - 검증 메시지는 입력값을 담지 않는 고정 문구다.
  + * </pre>
  + */
  +public record PlaceReportRequest(
  +        @NotNull(message = "신고 사유를 선택해 주세요.")
  +        @JsonDeserialize(using = ReasonNameDeserializer.class)
  +        ReportReason reason, // 신고 사유 (필수)
  +
  +        String detail // 신고 상세 (선택)
  +) {
  +    /** detail을 trim해 저장·검증 기준을 맞춘다. */
  +    public PlaceReportRequest {
  +        detail = (detail == null || detail.isBlank()) ? null : detail.strip();
  +    }
  +
  +    /** detail 길이를 MySQL VARCHAR와 같은 문자(코드 포인트) 수로 검증한다. @Size는 UTF-16 길이라 이모지를 2자로 센다. */
  +    @AssertTrue(message = "신고 상세 내용은 500자 이하로 입력해 주세요.")
  +    public boolean isDetailLengthValid() {
  +        return detail == null || detail.codePointCount(0, detail.length()) <= PlaceReport.MAX_DETAIL_LENGTH;
  +    }
  +
  +    /** 신고 사유를 enum 이름 문자열로만 읽는다. Jackson 기본값은 순번(2, "2")도 받으므로 이 필드에서만 막는다. */
  +    static final class ReasonNameDeserializer extends ValueDeserializer<ReportReason> {
  +
  +        @Override
  +        public ReportReason deserialize(JsonParser parser, DeserializationContext context) {
  +            if (parser.currentToken() == JsonToken.VALUE_STRING) {
  +                String name = parser.getString();
  +                for (ReportReason reason : ReportReason.values()) {
  +                    if (reason.name().equals(name)) {
  +                        return reason;
  +                    }
  +                }
  +            }
  +            // 입력값을 메시지에 넣지 않는다. 전역 핸들러가 공통 400 문구로 바꾼다.
  +            return context.reportInputMismatch(ReportReason.class, "허용되지 않은 신고 사유입니다.");
  +        }
  +    }
  +}
  ```
- [x] `src/main/java/talkingpotatoes/pickplaceapi/place/controller/PlaceReactionController.java:1-69` — 경로·메서드·응답 형식이 웹 연동에 맞는지 (이유: 외부 API 계약)
  ```diff
  +package talkingpotatoes.pickplaceapi.place.controller;
  +
  +import static talkingpotatoes.pickplaceapi.global.api.SuccessCode.*;
  +
  +import java.net.URI;
  +
  +import org.springframework.http.ResponseEntity;
  +import org.springframework.web.bind.annotation.DeleteMapping;
  +import org.springframework.web.bind.annotation.PathVariable;
  +import org.springframework.web.bind.annotation.PostMapping;
  +import org.springframework.web.bind.annotation.PutMapping;
  +import org.springframework.web.bind.annotation.RequestBody;
  +import org.springframework.web.bind.annotation.RequestMapping;
  +import org.springframework.web.bind.annotation.RestController;
  +
  +import jakarta.validation.Valid;
  +import lombok.RequiredArgsConstructor;
  +import talkingpotatoes.pickplaceapi.global.api.ApiResponse;
  +import talkingpotatoes.pickplaceapi.place.dto.PlaceBookmarkResponse;
  +import talkingpotatoes.pickplaceapi.place.dto.PlaceLikeResponse;
  +import talkingpotatoes.pickplaceapi.place.dto.PlaceReportCreateResponse;
  +import talkingpotatoes.pickplaceapi.place.dto.PlaceReportRequest;
  +import talkingpotatoes.pickplaceapi.place.service.PlaceReactionService;
  +
  +/**
  + * 장소 좋아요·북마크·신고 컨트롤러. 모두 로그인이 필요하다(SecurityConfig anyRequest().authenticated()).
  + */
  +@RestController
  +@RequiredArgsConstructor
  +@RequestMapping("/api/places/{plSrl}")
  +public class PlaceReactionController {
  +
  +    private final PlaceReactionService placeReactionService;
  +
  +    /** 좋아요 (이미 했으면 그대로 200). */
  +    @PutMapping("/like")
  +    public ResponseEntity<ApiResponse<PlaceLikeResponse>> like(@PathVariable Long plSrl) {
  +        return ApiResponse.ok(SUC_PLACE_LIKE, placeReactionService.like(plSrl));
  +    }
  +
  +    /** 좋아요 취소 (안 했어도 200). */
  +    @DeleteMapping("/like")
  +    public ResponseEntity<ApiResponse<PlaceLikeResponse>> unlike(@PathVariable Long plSrl) {
  +        return ApiResponse.ok(SUC_PLACE_UNLIKE, placeReactionService.unlike(plSrl));
  +    }
  +
  +    /** 북마크 (이미 했으면 그대로 200). */
  +    @PutMapping("/bookmark")
  +    public ResponseEntity<ApiResponse<PlaceBookmarkResponse>> bookmark(@PathVariable Long plSrl) {
  +        return ApiResponse.ok(SUC_PLACE_BOOKMARK, placeReactionService.bookmark(plSrl));
  +    }
  +
  +    /** 북마크 취소 (안 했어도 200). */
  +    @DeleteMapping("/bookmark")
  +    public ResponseEntity<ApiResponse<PlaceBookmarkResponse>> unbookmark(@PathVariable Long plSrl) {
  +        return ApiResponse.ok(SUC_PLACE_UNBOOKMARK, placeReactionService.unbookmark(plSrl));
  +    }
  +
  +    /** 신고를 접수하고 201 Created와 신고 경로(Location)를 돌려준다. */
  +    @PostMapping("/reports")
  +    public ResponseEntity<ApiResponse<PlaceReportCreateResponse>> report(
  +            @PathVariable Long plSrl,
  +            @Valid @RequestBody PlaceReportRequest request
  +    ) {
  +        PlaceReportCreateResponse response = placeReactionService.report(plSrl, request);
  +        URI location = URI.create("/api/places/" + plSrl + "/reports/" + response.plReportSrl());
  +        return ApiResponse.created(location, SUC_PLACE_REPORT_CREATE, response);
  +    }
  +}
  ```
- [x] `src/main/java/talkingpotatoes/pickplaceapi/place/controller/MyBookmarkController.java:1-30` — `/api/users/me/bookmarks`를 place 패키지에 둔 것과 내 것만 조회하는지 (이유: 사용자 데이터 조회, 에이전트가 정한 위치)
  ```diff
  +package talkingpotatoes.pickplaceapi.place.controller;
  +
  +import static talkingpotatoes.pickplaceapi.global.api.SuccessCode.*;
  +
  +import java.util.List;
  +
  +import org.springframework.http.ResponseEntity;
  +import org.springframework.web.bind.annotation.GetMapping;
  +import org.springframework.web.bind.annotation.RestController;
  +
  +import lombok.RequiredArgsConstructor;
  +import talkingpotatoes.pickplaceapi.global.api.ApiResponse;
  +import talkingpotatoes.pickplaceapi.place.dto.PlaceMarkerResponse;
  +import talkingpotatoes.pickplaceapi.place.service.PlaceReactionService;
  +
  +/**
  + * 내 북마크 목록 컨트롤러. 경로는 회원 하위(/api/users/me)지만 장소 도메인이라 place 패키지에 둔다.
  + */
  +@RestController
  +@RequiredArgsConstructor
  +public class MyBookmarkController {
  +
  +    private final PlaceReactionService placeReactionService;
  +
  +    /** 내가 북마크한 장소를 최근 북마크순으로 조회한다. */
  +    @GetMapping("/api/users/me/bookmarks")
  +    public ResponseEntity<ApiResponse<List<PlaceMarkerResponse>>> findMyBookmarks() {
  +        return ApiResponse.ok(SUC_PLACE_BOOKMARK_FIND, placeReactionService.findMyBookmarks());
  +    }
  +}
  ```

## 훑어보면 되는 곳
- 엔티티·enum: `PlaceLike`, `PlaceReport`, `ReportReason`, `ReportStatus`, `Bookmark`(nullable=false, UNIQUE)
- 저장소: `PlaceLikeRepository`, `PlaceReportRepository`, `BookmarkRepository`, `PlaceRepository.findByIdForShare`
- 응답 DTO·`PlaceMarkerAssembler`, `ExceptionCode`·`SuccessCode` 추가 코드
- 테스트: `PlaceReactionIntegrationTest`(H2 동시성 포함), `PlaceReactionControllerTest`, `PlaceReactionServiceTest`, `PlaceReactionCommandServiceTest`, 기존 장소 테스트 수정

## 자동으로 확인한 것
- unit-tests: passed (295건) · lint: passed · build: passed
- integration-tests: passed (H2) · api-contract-tests: passed
- concurrency-review: passed · db-review: passed
- sast: passed · injection-review: passed
- dependency-scan: waived (#24 기존 취약점) · secrets-scan: waived (docs/project·증거 오탐)
- cross-review: Codex 6건 → 확인자 2명: 5건 확인(모두 minor로 하향, 수정 완료), 1건 기각(삭제 409 우선순위는 설계 선택)
- 남은 minor: F15(좋아요 취소 DELETE의 회원 서브쿼리 락 범위, 실DB 확인 또는 userSrl 사용으로 개선), F3(rate limit 없음), F7(InnoDB 데드락·락 타임아웃 시 500), F8(신고 Location의 GET 없음 — 관리자 단계)

## 에이전트가 정한 것
- 반응 API 응답은 200 + 상태 객체(204 아님) — 웹이 바로 개수를 갱신하도록 — 바꾸려면 컨트롤러만
- 반응 추가 시 장소 공유 락 + 제약 위반 후 새 트랜잭션 재판단 + 1회 재시도 — 삭제와 겹쳐도 500 대신 404/성공 — MySQL 실측 없음
- 내 북마크 목록 경로를 place 패키지 컨트롤러에 둠 — 북마크가 장소 마커 조립에 의존 — user 패키지로 옮겨도 동작 같음
- 북마크 최근순은 bmk_srl 내림차순 — 옛 행의 created_at이 비어 있을 수 있음
- 좋아요 취소는 회원 행이 없어도 200 `{liked:false}`(멱등) — 북마크 취소는 기존처럼 인증 오류(비대칭, 원하면 통일)
