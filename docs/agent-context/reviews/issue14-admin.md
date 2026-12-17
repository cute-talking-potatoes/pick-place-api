# 리뷰 안내 — issue14-admin (#14 메인 지도·장소 추천 · 4단계 관리자 기능)

- 위험도: HIGH · 확인 토큰: 1db2a0dd50c8
- 한 줄 요약: `/api/admin/**`를 ADMIN만 쓰게 하고, 관리자가 신고를 검토·처리하고 장소를 숨김·복구·정책 위반 삭제(논리 삭제)하며, 숨김·삭제 장소는 일반 사용자에게 어디서도 보이지 않게 했다.

## 구현한 기능
1. 인가: `/api/admin/**`는 ROLE_ADMIN만. 비로그인 401, 일반 회원 403 공통 형식(`ERR_AUTH_ACCESS_DENIED`). CSRF 실패 403도 이제 공통 형식(`ERR_AUTH_INVALID_CSRF`).
   - 흐름: `SessionAuthenticationFilter`(DB 역할) → `SecurityConfig.java:securityFilterChain` → `JsonAccessDeniedHandler.java:handle`
   - 테스트: `AdminAuthorizationTest.java`, `AdminPlaceControllerTest.java`
2. 신고 검토: `GET /api/admin/reports?status=PENDING&page=0&size=20`(최신순 페이지), `GET /api/admin/reports/{id}`, `PATCH /api/admin/reports/{id} {status: RESOLVED|REJECTED}`(PENDING에서만, 아니면 409).
   - 흐름: `AdminReportController` → `AdminReportService.java:processReport`(장소 공유 락 → 신고 쓰기 락) → `PlaceReport.process`
   - 테스트: `PlaceAdminIntegrationTest.java`, `PlaceReportTest.java`
3. 장소 관리: `PATCH /api/admin/places/{plSrl}/status {status: HIDDEN|ACTIVE}`(삭제된 장소는 409), `DELETE /api/admin/places/{plSrl}` → DELETED. 숨김·삭제하면 그 장소의 처리 대기 신고는 자동 RESOLVED.
   - 흐름: `AdminPlaceController` → `AdminPlaceService`(장소 쓰기 락) → `Place.hide|restore|deleteByPolicy` → `PlaceReportRepository.resolveAllPendingByPlace`
   - 테스트: `PlaceAdminIntegrationTest.java`, `PlaceStatusTest.java`
4. 노출 차단: 숨김·삭제 장소는 지도·추천·내 북마크에서 빠지고, 상세·사진·좋아요·북마크·신고·작성자 수정·삭제는 404(작성자 본인도). 복구하면 다시 보인다.
   - 흐름: `PlaceService.java:getPlace|getPlaceForUpdate`, `PlaceReactionCommandService.java:getPlace|getPlaceForShare`의 `isActive` 필터, 지도·추천·북마크 JPQL의 `plSts = ACTIVE`
5. 신고 접수 201의 Location이 관리자 상세 경로(`/api/admin/reports/{id}`)로 바뀜.
6. 운영 DB 수동 마이그레이션 `docs/database/issue-14.sql` 4단계: `tb_place.pl_sts`(INSTANT), 지도·신고 목록 인덱스(INPLACE, LOCK=NONE), 사전·사후 조회, 되돌리기.

## 꼭 직접 확인할 곳
- [x] `src/main/java/talkingpotatoes/pickplaceapi/global/config/SecurityConfig.java:45-70` — `/api/admin/**` 규칙 위치와 403 처리기 등록, 기존 공개 경로·CSRF 불변 (이유: 인증·인가 설정, 위험도 바닥 HIGH 근거)
  ```diff
  @@ -51,6 +53,8 @@
                           // 나머지 인증 관련 조회/변경 API 는 로그인 세션이 필요하다.
                           .requestMatchers(HttpMethod.GET, "/api/auth/me").authenticated()
                           .requestMatchers(HttpMethod.POST, "/api/auth/logout").authenticated()
  +                        // 관리자 API 는 DB 기준 ROLE_ADMIN 권한이 있는 사용자만 호출할 수 있다.
  +                        .requestMatchers("/api/admin/**").hasRole("ADMIN")
                           .anyRequest().authenticated()
                   )
                   // 필요할 때만 세션을 만들고, 세션이 존재하면 그 인증 상태를 사용한다.
  @@ -58,6 +62,8 @@
                   .exceptionHandling(exception -> exception
                           // 브라우저 리다이렉트 대신 401 을 내려 SPA/클라이언트가 직접 처리하게 한다.
                           .authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED))
  +                        // 권한 부족·CSRF 실패 403 을 공통 응답 형식으로 내린다(CsrfFilter 도 이 핸들러를 쓴다).
  +                        .accessDeniedHandler(new JsonAccessDeniedHandler(jsonMapper))
                   )
                   // 직접 구현한 세션 로그인 방식을 사용하므로 기본 로그인 기능은 비활성화한다.
                   .formLogin(AbstractHttpConfigurer::disable)
  ```
- [x] `src/main/java/talkingpotatoes/pickplaceapi/global/security/JsonAccessDeniedHandler.java:1-52` — 권한 부족과 CSRF 실패를 다른 code의 공통 형식으로 응답, 내부 정보 미노출 (이유: 보안 응답, 웹의 CSRF 재시도 처리와 연동)
  ```diff
  +package talkingpotatoes.pickplaceapi.global.security;
  +
  +import java.io.IOException;
  +import java.nio.charset.StandardCharsets;
  +
  +import org.springframework.http.MediaType;
  +import org.springframework.security.access.AccessDeniedException;
  +import org.springframework.security.web.access.AccessDeniedHandler;
  +import org.springframework.security.web.csrf.CsrfException;
  +
  +import jakarta.servlet.http.HttpServletRequest;
  +import jakarta.servlet.http.HttpServletResponse;
  +import talkingpotatoes.pickplaceapi.global.api.ApiResponse;
  +import talkingpotatoes.pickplaceapi.global.exception.ExceptionCode;
  +import tools.jackson.databind.json.JsonMapper;
  +
  +/**
  + * 인가 실패(403)를 공통 ApiResponse 형식으로 내려주는 핸들러
  + * <pre>
  + *  - 로그인했지만 권한이 부족한 요청(예: USER의 /api/admin/** 호출)은 ERR_AUTH_ACCESS_DENIED.
  + *  - CSRF 토큰 누락·불일치는 ERR_AUTH_INVALID_CSRF로 구분해 프론트가 토큰 재발급 후 재시도할 수 있게 한다.
  + *  - 예외 메시지·클래스명은 응답에 넣지 않고 예외 코드의 고정 메시지만 쓴다.
  + * </pre>
  + * @author : 박지혁
  + * @since : 2026/12/11
  + */
  +public class JsonAccessDeniedHandler implements AccessDeniedHandler {
  +
  +    private final JsonMapper jsonMapper;
  +
  +    public JsonAccessDeniedHandler(JsonMapper jsonMapper) {
  +        this.jsonMapper = jsonMapper;
  +    }
  +
  +    /** 403 응답 본문을 실패 원인(CSRF/권한 부족)에 맞는 고정 코드로 쓴다. */
  +    @Override
  +    public void handle(HttpServletRequest request, HttpServletResponse response,
  +            AccessDeniedException accessDeniedException) throws IOException {
  +        if (response.isCommitted()) {
  +            return;
  +        }
  +        ExceptionCode code = accessDeniedException instanceof CsrfException
  +                ? ExceptionCode.ERR_AUTH_INVALID_CSRF
  +                : ExceptionCode.ERR_AUTH_ACCESS_DENIED;
  +
  +        response.setStatus(code.getStatus().value());
  +        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
  +        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
  +        jsonMapper.writeValue(response.getOutputStream(),
  +                ApiResponse.error(code.name(), code.getKorErrorMessage(), null));
  +    }
  +}
  ```
- [x] `docs/database/issue-14.sql:159-267` — 4단계 사전 조회·DDL·사후 조회(EXPLAIN 포함)·되돌리기 순서 (이유: 운영 DB 스키마 변경, 사람이 직접 실행)
  ```diff
  @@ -151,4 +151,117 @@
   -- DROP TABLE tb_place_report;
   -- DROP TABLE tb_place_like;
   
  --- #14 3·4단계(장소 상태)는 이 파일에 이어서 추가
  +-- ============================================================
  +-- [#14 3단계] 스키마 변경 없음(기존 테이블과 엔티티만으로 구현)
  +-- ============================================================
  +
  +-- ============================================================
  +-- [#14 4단계] 관리자 신고 검토·장소 숨김·정책 위반 삭제: tb_place.pl_sts, 지도 조회 인덱스, 신고 목록 인덱스
  +-- ============================================================
  +
  +-- 사전 조회 11: MySQL 버전. 8.0.12 이상이어야 아래 ADD COLUMN을 INSTANT(데이터 재구성 없음)로 실행할 수 있다.
  +--   기대 결과: 8.0.12 이상 (8.0.29 미만이면 INSTANT 컬럼은 맨 끝에만 추가된다. 아래 문은 위치 지정이 없어 그대로 된다)
  +SELECT VERSION();
  +-- 사전 조회 12: tb_place에 pl_sts 컬럼이 아직 없어야 한다. 기대 결과: 빈 결과
  +SELECT COLUMN_NAME, COLUMN_TYPE, IS_NULLABLE, COLUMN_DEFAULT FROM information_schema.COLUMNS
  +WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'tb_place' AND COLUMN_NAME = 'pl_sts';
  +-- 사전 조회 13: tb_place 크기·행 형식과 전체 행 수(참고값).
  +--   기대 결과: ENGINE = InnoDB, ROW_FORMAT이 Compressed가 아님(Compressed면 INSTANT 불가)
  +--   TABLE_ROWS는 추정치다. 정확한 수는 다음 COUNT(*) 결과를 적어 둔다(빈 테이블이면 0).
  +--   이 값은 DDL 동안 장소 등록·삭제를 멈춘 경우에만 사후 조회 1의 전체 건수와 대조한다.
  +SELECT ENGINE, ROW_FORMAT, TABLE_ROWS, ROUND((DATA_LENGTH + INDEX_LENGTH) / 1024 / 1024, 1) AS size_mb
  +FROM information_schema.TABLES
  +WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'tb_place';
  +SELECT COUNT(*) AS place_cnt FROM tb_place;
  +-- 사전 조회 14: tb_place 인덱스 목록. 두 가지를 본다.
  +--   (1) Key_name = idx_place_sts_lat_lng가 없어야 한다(있으면 인덱스 DDL은 건너뛴다).
  +--   (2) Index_type = FULLTEXT인 인덱스가 없어야 한다. 있으면 INSTANT도 INPLACE도 안 된다
  +--       (FULLTEXT가 있는 테이블의 재구성은 INPLACE를 지원하지 않는다). 그때는 아래 '락·재구성 영향'의 COPY 절차를 따른다.
  +--   (pl_sts, pl_lat, pl_lng) 순서의 다른 이름 인덱스가 이미 있으면 새로 만들지 않고 그 인덱스를 쓴다.
  +--   (pl_lat, pl_lng) 등 좌표 인덱스가 따로 있으면 이번에는 지우지 않는다. 상태 필터가 모든 조회에 들어간 뒤
  +--   sys.schema_unused_indexes로 쓰이지 않음을 확인하고 별도 작업으로 정리한다.
  +SHOW INDEX FROM tb_place;
  +-- 사전 조회 15: tb_place_report 인덱스 목록. 기대 결과: idx_place_report_sts(report_sts, pl_srl)가 있고
  +--   idx_place_report_sts_srl은 없음(있으면 해당 DDL은 건너뛴다)
  +SHOW INDEX FROM tb_place_report;
  +
  +-- 락·재구성 영향(MySQL 8, InnoDB):
  +--   - ADD COLUMN ... DEFAULT, ALGORITHM=INSTANT: 메타데이터만 바꾸므로 행 수와 관계없이 즉시 끝나고 테이블을 다시 쓰지 않는다.
  +--     기존 행은 저장된 기본값 'ACTIVE'로 읽힌다. INSTANT가 안 되면 오류로 멈추므로(조용히 테이블 복사로 바뀌지 않음)
  +--     실패 원인에 따라 다음처럼 바꿔 실행한다.
  +--     (a) FULLTEXT 인덱스가 있는 경우(사전 조회 14의 (2)): INPLACE로 재시도하지 않는다(같은 이유로 실패한다).
  +--         장소 등록·수정·삭제와 관리자 처리를 멈출 쓰기 중단 시간을 확보한 뒤 ALGORITHM=COPY로 실행한다.
  +--         COPY는 테이블 전체를 새로 복사하며(행 수에 비례해 오래 걸림), 그동안 읽기는 되지만 쓰기는 막힌다(LOCK=SHARED).
  +--         ALTER TABLE tb_place ADD COLUMN pl_sts VARCHAR(20) NOT NULL DEFAULT 'ACTIVE', ALGORITHM = COPY, LOCK = SHARED;
  +--     (b) 그 밖의 원인(MySQL 8.0.12 미만, ROW_FORMAT=COMPRESSED, INSTANT 변경 횟수 한도 초과 등):
  +--         ALGORITHM=INPLACE, LOCK=NONE으로 바꿔 실행한다. INPLACE는 테이블을 재구성(행 수에 비례)하지만 읽기·쓰기는 계속된다.
  +--   - ADD INDEX, ALGORITHM=INPLACE, LOCK=NONE: 재구성 없이 인덱스만 만든다. 만드는 동안 읽기·쓰기가 계속되지만 행 수에 비례해 오래 걸린다.
  +--   - 모든 ALTER는 시작과 끝에 잠깐 메타데이터 락(MDL)을 잡는다. tb_place를 쓰는 긴 트랜잭션이 열려 있으면 ALTER가 기다리고,
  +--     그 뒤에 오는 조회까지 줄줄이 막힌다. 실행 전 SHOW PROCESSLIST로 긴 트랜잭션이 없는지 보고, 트래픽이 적을 때 실행한다.
  +--     필요하면 세션에서 SET SESSION lock_wait_timeout = 10; 으로 오래 기다리지 않고 실패하게 한다.
  +
  +-- 사전 조회가 모두 기대와 같음을 확인한 후 아래 DDL을 한 문장씩 별도로 실행한다.
  +
  +-- 장소 노출 상태. 값은 ActiveStatus enum 이름 중 ACTIVE(노출), HIDDEN(관리자 숨김), DELETED(정책 위반 삭제)만 쓴다.
  +-- 기존 장소는 모두 노출 중이므로 DEFAULT 'ACTIVE'로 채운다. 지도·추천 조회는 ACTIVE만 보여 준다.
  +ALTER TABLE tb_place
  +    ADD COLUMN pl_sts VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
  +    ALGORITHM = INSTANT;
  +
  +-- 지도 영역 조회용: pl_sts = 'ACTIVE' 등치로 범위를 좁힌 뒤 pl_lat BETWEEN으로 인덱스 범위 검색,
  +-- pl_lng BETWEEN은 같은 인덱스 안에서 걸러낸다(Index Condition Pushdown).
  +ALTER TABLE tb_place
  +    ADD INDEX idx_place_sts_lat_lng (pl_sts, pl_lat, pl_lng),
  +    ALGORITHM = INPLACE, LOCK = NONE;
  +
  +-- 관리자 신고 목록(WHERE report_sts = ? ORDER BY pl_report_srl DESC LIMIT n)용.
  +-- 판단 근거: 기존 idx_place_report_sts(report_sts, pl_srl)는 InnoDB에서 실제로 (report_sts, pl_srl, pl_report_srl) 순서라
  +--   같은 상태 안에서 장소 번호 순으로 정렬돼 있다. 최신순(pl_report_srl DESC)으로 읽으려면 그 상태의 신고 전체를 filesort해야 하고,
  +--   PENDING이 쌓이면 페이지마다 전체를 정렬한다. (report_sts, pl_report_srl)이면 인덱스 순서 그대로 LIMIT만큼만 읽는다.
  +--   기존 인덱스는 장소별 상태 확인(existsByPlaceAndReportStatus)과 장소별 묶음 조회에 쓰이므로 그대로 둔다.
  +--   최신순 기준을 created_at이 아닌 pl_report_srl(IDENTITY라 등록 순서와 같음)로 정렬해야 이 인덱스를 탄다.
  +ALTER TABLE tb_place_report
  +    ADD INDEX idx_place_report_sts_srl (report_sts, pl_report_srl),
  +    ALGORITHM = INPLACE, LOCK = NONE;
  +
  +-- 사후 조회 1: 관리자 기능 배포 전, 기존 행이 모두 ACTIVE인지. 기대 결과: not_active_cnt = 0, null_cnt = 0 (빈 테이블도 0, 0)
  +--   전체 건수(total_cnt)를 사전 조회 13의 place_cnt와 대조하는 것은 DDL 동안 동시 쓰기를 멈춘 경우에만 한다
  +--   (쓰기가 계속됐으면 장소 등록·삭제만큼 달라지는 것이 정상이다).
  +SELECT COALESCE(SUM(pl_sts <> 'ACTIVE'), 0) AS not_active_cnt, COALESCE(SUM(pl_sts IS NULL), 0) AS null_cnt,
  +       COUNT(*) AS total_cnt
  +FROM tb_place;
  +-- 사후 조회 2: 컬럼 정의. 기대 결과: COLUMN_TYPE = varchar(20), IS_NULLABLE = NO, COLUMN_DEFAULT = ACTIVE
  +SELECT COLUMN_TYPE, IS_NULLABLE, COLUMN_DEFAULT FROM information_schema.COLUMNS
  +WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'tb_place' AND COLUMN_NAME = 'pl_sts';
  +-- 사후 조회 3: 지도 조회가 새 인덱스를 타는지. 기대 결과: key = idx_place_sts_lat_lng, type = range
  +--   (행이 적으면 옵티마이저가 전체 스캔을 고를 수 있다. 데이터가 쌓인 뒤 다시 확인한다)
  +EXPLAIN SELECT pl_srl FROM tb_place
  +WHERE pl_sts = 'ACTIVE' AND pl_lat BETWEEN 37.4 AND 37.7 AND pl_lng BETWEEN 126.8 AND 127.2;
  +-- 사후 조회 4: 관리자 신고 목록(PlaceReportRepository.findPageByStatus)이 정렬 없이 인덱스 순서로 읽는지.
  +--   기대 결과: r 행이 먼저 나오고 key = idx_place_report_sts_srl, type = ref, Extra에 Backward index scan이 있고
  +--   Using filesort·Using temporary가 없음. p·u는 type = eq_ref, key = PRIMARY.
  +--   (신고가 적으면 옵티마이저가 다른 순서를 고를 수 있다. 신고가 쌓인 뒤 다시 확인하고, filesort가 계속 나오면 백엔드에 알린다)
  +EXPLAIN SELECT r.pl_report_srl, p.pl_srl, u.user_srl
  +FROM tb_place_report r
  +JOIN tb_place p ON p.pl_srl = r.pl_srl
  +JOIN tb_user u ON u.user_srl = r.reporter_srl
  +WHERE r.report_sts = 'PENDING'
  +ORDER BY r.pl_report_srl DESC
  +LIMIT 20 OFFSET 0;
  +-- 사후 조회 5: 최신순 추천(PlaceRecommendationRepository.findLatestPlSrls)이 PK 역순으로 읽는지.
  +--   기대 결과: key = PRIMARY, type = index, Extra에 Backward index scan과 Using where, Using filesort 없음.
  +--   key = idx_place_sts_lat_lng(type = ref)에 Using filesort가 나오면 ACTIVE 행 전체를 정렬하는 계획이다. 백엔드에 알린다.
  +EXPLAIN SELECT pl_srl FROM tb_place WHERE pl_sts = 'ACTIVE' ORDER BY pl_srl DESC LIMIT 50;
  +
  +-- 되돌리기(필요할 때만, 위 실행의 역순으로 실행):
  +--   주의: pl_sts를 지우면 숨김·삭제 처리한 장소가 다시 노출된다. 먼저 HIDDEN·DELETED 장소를 확인하고 처리 방법을 정한다.
  +--   SELECT pl_srl, pl_sts FROM tb_place WHERE pl_sts <> 'ACTIVE';
  +--   순서: 앱을 #14 4단계 이전 버전으로 먼저 배포한 뒤 DROP COLUMN을 실행한다.
  +--   (4단계 앱은 pl_sts를 매핑하므로 실행 중에 컬럼을 지우면 장소 조회·저장이 Unknown column 오류로 실패한다.
  +--    이전 버전 배포가 끝난 것을 확인한 뒤 아래 세 문장을 순서대로 실행한다)
  +-- ALTER TABLE tb_place_report DROP INDEX idx_place_report_sts_srl;
  +-- ALTER TABLE tb_place DROP INDEX idx_place_sts_lat_lng;
  +-- ALTER TABLE tb_place DROP COLUMN pl_sts;
  +--   (8.0.29 이상은 INSTANT로 즉시 끝난다. 그 미만은 테이블을 재구성하므로 트래픽이 적을 때 실행한다)
  +
  +-- #14 마이그레이션 끝(1~4단계)
  ```
- [x] `src/main/java/talkingpotatoes/pickplaceapi/place/service/AdminReportService.java:1-61` — 신고 처리의 락 순서(장소 → 신고)와 PENDING 재확인 (이유: 동시성·교착 방지, MySQL에서 미검증)
  ```diff
  +package talkingpotatoes.pickplaceapi.place.service;
  +
  +import static talkingpotatoes.pickplaceapi.global.exception.ExceptionCode.*;
  +
  +import org.springframework.stereotype.Service;
  +import org.springframework.transaction.annotation.Transactional;
  +
  +import lombok.RequiredArgsConstructor;
  +import talkingpotatoes.pickplaceapi.global.exception.PlaceException;
  +import talkingpotatoes.pickplaceapi.place.domain.ReportStatus;
  +import talkingpotatoes.pickplaceapi.place.domain.entity.PlaceReport;
  +import talkingpotatoes.pickplaceapi.place.dto.AdminReportPageResponse;
  +import talkingpotatoes.pickplaceapi.place.dto.AdminReportResponse;
  +import talkingpotatoes.pickplaceapi.place.dto.AdminReportSearchCondition;
  +import talkingpotatoes.pickplaceapi.place.repository.PlaceReportRepository;
  +import talkingpotatoes.pickplaceapi.place.repository.PlaceRepository;
  +
  +/**
  + * 관리자 신고 검토 서비스 (목록·상세·처리). 관리자 권한은 SecurityConfig의 /api/admin/** 규칙이 보장한다.
  + */
  +@Service
  +@RequiredArgsConstructor
  +public class AdminReportService {
  +
  +    private final PlaceReportRepository placeReportRepository;
  +    private final PlaceRepository placeRepository;
  +
  +    /** 상태별 신고 목록을 최신 신고순 페이지로 조회한다. */
  +    @Transactional(readOnly = true)
  +    public AdminReportPageResponse findReports(AdminReportSearchCondition condition) {
  +        return AdminReportPageResponse.from(
  +                placeReportRepository.findPageByStatus(condition.status(), condition.pageable()));
  +    }
  +
  +    /** 신고 상세를 조회한다. 숨김·삭제된 장소의 신고도 보인다. 없으면 404. */
  +    @Transactional(readOnly = true)
  +    public AdminReportResponse findReport(Long plReportSrl) {
  +        return placeReportRepository.findDetailById(plReportSrl)
  +                .map(AdminReportResponse::from)
  +                .orElseThrow(() -> new PlaceException(ERR_PLACE_REPORT_NOT_FOUND));
  +    }
  +
  +    /**
  +     * PENDING 신고를 RESOLVED·REJECTED로 처리한다. 없으면 404, 이미 처리됐으면 409.
  +     * 숨김·삭제(AdminPlaceService)와 같은 '장소 → 신고' 순서로 락을 잡아 교착을 피하고,
  +     * 신고 행 쓰기 락 안에서 PENDING을 다시 확인해 다른 관리자·숨김의 일괄 처리와 결과가 섞이지 않게 한다.
  +     * 장소 상태는 거르지 않으므로 숨김·삭제된 장소에 남은 신고도 처리할 수 있다.
  +     */
  +    @Transactional
  +    public AdminReportResponse processReport(Long plReportSrl, ReportStatus result) {
  +        Long plSrl = placeReportRepository.findPlSrlById(plReportSrl)
  +                .orElseThrow(() -> new PlaceException(ERR_PLACE_REPORT_NOT_FOUND));
  +        // 공유 락: 숨김·삭제(쓰기 락)와는 직렬화되고, 같은 장소의 다른 신고 처리·신고 접수끼리는 서로 막지 않는다.
  +        // 신고 처리는 장소 행을 바꾸지 않으므로 쓰기 락이 필요 없다. 장소 행이 없어도 신고 처리는 계속한다.
  +        placeRepository.findByIdForShare(plSrl);
  +        PlaceReport report = placeReportRepository.findByIdForUpdate(plReportSrl)
  +                .orElseThrow(() -> new PlaceException(ERR_PLACE_REPORT_NOT_FOUND));
  +        report.process(result);
  +        return AdminReportResponse.from(report);
  +    }
  +}
  ```
- [x] `src/main/java/talkingpotatoes/pickplaceapi/place/service/AdminPlaceService.java:1-66` — 숨김·복구·삭제 상태 전이와 대기 신고 자동 RESOLVED (이유: 요청하신 정책, 트랜잭션·락)
  ```diff
  +package talkingpotatoes.pickplaceapi.place.service;
  +
  +import static talkingpotatoes.pickplaceapi.global.exception.ExceptionCode.*;
  +
  +import java.time.LocalDateTime;
  +
  +import org.springframework.stereotype.Service;
  +import org.springframework.transaction.annotation.Transactional;
  +
  +import lombok.RequiredArgsConstructor;
  +import talkingpotatoes.pickplaceapi.global.domain.ActiveStatus;
  +import talkingpotatoes.pickplaceapi.global.exception.PlaceException;
  +import talkingpotatoes.pickplaceapi.global.security.UserInfoProvider;
  +import talkingpotatoes.pickplaceapi.place.domain.entity.Place;
  +import talkingpotatoes.pickplaceapi.place.dto.AdminPlaceStatusResponse;
  +import talkingpotatoes.pickplaceapi.place.repository.PlaceReportRepository;
  +import talkingpotatoes.pickplaceapi.place.repository.PlaceRepository;
  +
  +/**
  + * 관리자 장소 숨김·복구·정책 위반 삭제(논리 삭제) 서비스.
  + * 장소 행 쓰기 락 안에서 상태를 바꿔 작성자 수정·삭제, 반응·신고 추가(공유 락)와 직렬화한다.
  + */
  +@Service
  +@RequiredArgsConstructor
  +public class AdminPlaceService {
  +
  +    private final PlaceRepository placeRepository;
  +    private final PlaceReportRepository placeReportRepository;
  +    private final UserInfoProvider userInfoProvider;
  +
  +    /**
  +     * 장소를 숨기거나(HIDDEN) 복구한다(ACTIVE). 숨기면 그 장소의 PENDING 신고를 RESOLVED로 일괄 처리한다.
  +     * 없으면 404, 정책 위반 삭제된 장소면 409. 같은 상태로 다시 요청해도 성공이다.
  +     */
  +    @Transactional
  +    public AdminPlaceStatusResponse changeStatus(Long plSrl, ActiveStatus target) {
  +        Place place = getPlaceForUpdate(plSrl);
  +        if (target == ActiveStatus.HIDDEN) {
  +            place.hide();
  +            return new AdminPlaceStatusResponse(plSrl, place.getPlSts(), resolvePendingReports(place));
  +        }
  +        if (target == ActiveStatus.ACTIVE) {
  +            place.restore();
  +            return new AdminPlaceStatusResponse(plSrl, place.getPlSts(), 0);
  +        }
  +        // 요청 DTO가 HIDDEN·ACTIVE만 넘기므로 여기 오면 호출부 오류다.
  +        throw new IllegalArgumentException("장소 상태는 HIDDEN 또는 ACTIVE로만 바꿀 수 있습니다.");
  +    }
  +
  +    /** 장소를 정책 위반으로 논리 삭제(DELETED)하고 PENDING 신고를 RESOLVED로 처리한다. 이미 DELETED여도 성공이다. */
  +    @Transactional
  +    public AdminPlaceStatusResponse deleteByPolicy(Long plSrl) {
  +        Place place = getPlaceForUpdate(plSrl);
  +        place.deleteByPolicy();
  +        return new AdminPlaceStatusResponse(plSrl, place.getPlSts(), resolvePendingReports(place));
  +    }
  +
  +    private int resolvePendingReports(Place place) {
  +        return placeReportRepository.resolveAllPendingByPlace(place, userInfoProvider.getUserId(), LocalDateTime.now());
  +    }
  +
  +    // 관리자는 숨김·삭제 장소도 다뤄야 하므로 상태로 거르지 않는다.
  +    private Place getPlaceForUpdate(Long plSrl) {
  +        return placeRepository.findByIdForUpdate(plSrl).orElseThrow(() -> new PlaceException(ERR_PLACE_NOT_FOUND));
  +    }
  +}
  ```
- [x] `src/main/java/talkingpotatoes/pickplaceapi/place/service/PlaceService.java:175-192` — 숨김 장소를 작성자에게도 404로 막는 조회 필터 (이유: 요구에 없어 에이전트가 정한 동작 — 작성자도 숨김 장소를 볼 수 없음)
  ```diff
  @@ -175,12 +175,17 @@
           }
       }
   
  +    /** 노출 중(ACTIVE)인 장소를 읽는다. 없거나 숨김·삭제된 장소는 작성자에게도 404다. */
       private Place getPlace(Long placeId) {
  -        return placeRepository.findById(placeId).orElseThrow(() -> new PlaceException(ERR_PLACE_NOT_FOUND));
  +        return placeRepository.findById(placeId)
  +                .filter(Place::isActive)
  +                .orElseThrow(() -> new PlaceException(ERR_PLACE_NOT_FOUND));
       }
   
  +    /** 노출 중(ACTIVE)인 장소를 쓰기 락으로 읽는다. 관리자 숨김·삭제가 먼저 커밋됐으면 락을 얻은 뒤 404다. */
       private Place getPlaceForUpdate(Long placeId) {
           return placeRepository.findByIdForUpdate(placeId)
  +                .filter(Place::isActive)
                   .orElseThrow(() -> new PlaceException(ERR_PLACE_NOT_FOUND));
       }
   
  ```
- [x] `src/main/java/talkingpotatoes/pickplaceapi/place/controller/AdminReportController.java:1-58` — 관리자 API 경로·파라미터·응답(신고자 userId 포함)이 관리자 화면 기획과 맞는지 (이유: 외부 API 계약, 신고자 정보 노출 범위)
  ```diff
  +package talkingpotatoes.pickplaceapi.place.controller;
  +
  +import static talkingpotatoes.pickplaceapi.global.api.SuccessCode.*;
  +
  +import org.springframework.http.ResponseEntity;
  +import org.springframework.web.bind.annotation.GetMapping;
  +import org.springframework.web.bind.annotation.PatchMapping;
  +import org.springframework.web.bind.annotation.PathVariable;
  +import org.springframework.web.bind.annotation.RequestBody;
  +import org.springframework.web.bind.annotation.RequestMapping;
  +import org.springframework.web.bind.annotation.RequestParam;
  +import org.springframework.web.bind.annotation.RestController;
  +
  +import lombok.RequiredArgsConstructor;
  +import talkingpotatoes.pickplaceapi.global.api.ApiResponse;
  +import talkingpotatoes.pickplaceapi.place.dto.AdminReportPageResponse;
  +import talkingpotatoes.pickplaceapi.place.dto.AdminReportProcessRequest;
  +import talkingpotatoes.pickplaceapi.place.dto.AdminReportResponse;
  +import talkingpotatoes.pickplaceapi.place.dto.AdminReportSearchCondition;
  +import talkingpotatoes.pickplaceapi.place.service.AdminReportService;
  +
  +/**
  + * 관리자 신고 검토 컨트롤러. /api/admin/** 는 SecurityConfig가 ROLE_ADMIN만 허용한다.
  + */
  +@RestController
  +@RequiredArgsConstructor
  +@RequestMapping("/api/admin/reports")
  +public class AdminReportController {
  +
  +    private final AdminReportService adminReportService;
  +
  +    /** 신고 목록을 status(기본 PENDING)·page(기본 0)·size(기본 20, 1~50)로 최신 신고순 조회한다. */
  +    @GetMapping
  +    public ResponseEntity<ApiResponse<AdminReportPageResponse>> findReports(
  +            @RequestParam(required = false) String status,
  +            @RequestParam(required = false) Integer page,
  +            @RequestParam(required = false) Integer size
  +    ) {
  +        AdminReportSearchCondition condition = AdminReportSearchCondition.of(status, page, size);
  +        return ApiResponse.ok(SUC_ADMIN_REPORT_FIND, adminReportService.findReports(condition));
  +    }
  +
  +    /** 신고 상세를 조회한다. (신고 접수 201의 Location이 가리키는 경로) */
  +    @GetMapping("/{plReportSrl}")
  +    public ResponseEntity<ApiResponse<AdminReportResponse>> findReport(@PathVariable Long plReportSrl) {
  +        return ApiResponse.ok(SUC_ADMIN_REPORT_DETAIL_FIND, adminReportService.findReport(plReportSrl));
  +    }
  +
  +    /** PENDING 신고를 RESOLVED 또는 REJECTED로 처리한다. */
  +    @PatchMapping("/{plReportSrl}")
  +    public ResponseEntity<ApiResponse<AdminReportResponse>> processReport(
  +            @PathVariable Long plReportSrl,
  +            @RequestBody AdminReportProcessRequest request
  +    ) {
  +        return ApiResponse.ok(SUC_ADMIN_REPORT_PROCESS,
  +                adminReportService.processReport(plReportSrl, request.targetStatus()));
  +    }
  +}
  ```

## 훑어보면 되는 곳
- `Place.java`(plSts와 상태 전이), `PlaceReport.java`(process), `PlaceReportRepository.java`(목록·상세·락·일괄 UPDATE·findPlSrlById)
- `PlaceRepository`·`BookmarkRepository`·`PlaceRecommendationRepository`의 ACTIVE 조건, `RankedPlaces` 주석
- `AdminPlaceController`, 관리자 DTO 6개, `ExceptionCode`·`SuccessCode` 추가 코드, `PlaceReactionController` Location

## 자동으로 확인한 것
- unit-tests: passed (389건) · lint: passed · build: passed
- integration-tests: passed (H2, 노출 차단 전 경로·동시 처리 경합) · api-contract-tests: passed (실제 SecurityConfig로 401/403/200)
- concurrency-review: passed · db-review: passed
- sast: passed · injection-review: passed (/api/admin 우회 경로 없음)
- dependency-scan: waived (#24) · secrets-scan: waived (docs/project·증거·SecurityConfig 문맥 줄 오탐)
- cross-review: Codex 5건 → 확인자 2명: 2건 기각(추천 스냅샷, 북마크 해제 경합), 2건 확인 후 수정(페이지 오프셋 500, FULLTEXT 마이그레이션 절차), 1건 minor 수정(사후 검증 기준)
- 남은 것: F2(신고 목록·최신순 추천 EXPLAIN은 실DB 실행 필요, minor), F5(Spring Security·Tomcat 인가 우회 계열 CVE — 새 관리자 보호가 의존하므로 #24 우선순위 상향)

## 에이전트가 정한 것
- 숨김·삭제 장소는 작성자에게도 404 — 숨김 상태를 일반 사용자와 같게 — 작성자에게 보이게 하려면 조회 필터에 작성자 예외
- 숨김 장소의 좋아요·북마크 취소도 404 — '없는 장소'와 같은 동작 — 행은 남아 복구 시 다시 보임
- 같은 상태로의 숨김·복구와 반복 삭제는 성공(no-op) — 관리자 재시도 안전
- 상태 변경 응답에 `resolvedReportCount`(자동 처리된 신고 수) 추가
- 신고 처리는 장소 공유 락 → 신고 쓰기 락 — 숨김과 같은 락 순서로 교착 방지, 같은 장소 신고 처리끼리는 서로 막지 않음
- 서비스 레벨 역할 재확인 없이 URL 규칙(`/api/admin/**`)에만 의존 — 관리자 기능을 다른 경로에 만들면 보호되지 않음
