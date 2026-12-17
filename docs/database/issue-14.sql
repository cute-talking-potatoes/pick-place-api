-- MySQL 8 수동 마이그레이션. 앱 기동 전 한 번만 사람이 직접 적용한다.
-- 자동 실행/Flyway 등록 스크립트가 아니다. 운영 DB에 바로 적용하지 않음(로컬·스테이징에서 먼저 확인).
-- 아래 사전 조회 결과가 기대와 다르면 중단하고 DDL을 먼저 맞춘다.

-- [#14 1단계] 장소 태그 저장 테이블 tb_place_tag

-- 사전 조회 1: tb_place.pl_srl이 bigint(부호 있음)이고 tb_place가 InnoDB여야 FK를 만들 수 있다.
--   기대 결과: DATA_TYPE = bigint, COLUMN_TYPE에 unsigned 없음, ENGINE = InnoDB
SELECT c.DATA_TYPE, c.COLUMN_TYPE, t.ENGINE
FROM information_schema.COLUMNS c
JOIN information_schema.TABLES t
  ON t.TABLE_SCHEMA = c.TABLE_SCHEMA AND t.TABLE_NAME = c.TABLE_NAME
WHERE c.TABLE_SCHEMA = DATABASE() AND c.TABLE_NAME = 'tb_place' AND c.COLUMN_NAME = 'pl_srl';
-- 사전 조회 2: 같은 이름의 테이블이 아직 없어야 한다. 기대 결과: 빈 결과
SELECT TABLE_NAME FROM information_schema.TABLES
WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'tb_place_tag';

-- 사전 조회가 기대와 같음을 확인한 후 아래 DDL을 별도로 실행한다.
-- 장소별 태그 목록(JPA @ElementCollection 컬렉션 테이블). tb_preference처럼 별도 PK 없이 UNIQUE로 중복을 막는다.
-- tag_nm은 utf8mb4_bin으로 대소문자·악센트를 구분해 저장·비교한다.
-- FK ON DELETE는 지정하지 않는다: 장소 삭제 시 애플리케이션이 컬렉션 행을 먼저 지운다.
-- uk_place_tag의 선두 컬럼이 pl_srl이라 FK용 인덱스를 따로 만들지 않는다.
CREATE TABLE tb_place_tag (
    pl_srl BIGINT NOT NULL,
    tag_nm VARCHAR(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL,
    CONSTRAINT uk_place_tag UNIQUE (pl_srl, tag_nm),
    INDEX idx_place_tag_nm (tag_nm), -- 태그로 장소를 찾는 검색용
    CONSTRAINT fk_place_tag_place FOREIGN KEY (pl_srl)
        REFERENCES tb_place (pl_srl)
);

-- 되돌리기(필요할 때만 실행, 태그 데이터가 함께 사라진다):
-- DROP TABLE tb_place_tag;

-- ============================================================
-- [#14 2단계] 장소 좋아요 tb_place_like, 장소 신고 tb_place_report, 북마크 중복 방지 tb_bookmark
-- ============================================================

-- 사전 조회 3: tb_user.user_srl, tb_place.pl_srl이 bigint(부호 있음)이고 InnoDB여야 FK를 만들 수 있다.
--   기대 결과: 2행, 모두 DATA_TYPE = bigint, COLUMN_TYPE에 unsigned 없음, ENGINE = InnoDB
SELECT c.TABLE_NAME, c.COLUMN_NAME, c.DATA_TYPE, c.COLUMN_TYPE, t.ENGINE
FROM information_schema.COLUMNS c
JOIN information_schema.TABLES t
  ON t.TABLE_SCHEMA = c.TABLE_SCHEMA AND t.TABLE_NAME = c.TABLE_NAME
WHERE c.TABLE_SCHEMA = DATABASE()
  AND ((c.TABLE_NAME = 'tb_user' AND c.COLUMN_NAME = 'user_srl')
    OR (c.TABLE_NAME = 'tb_place' AND c.COLUMN_NAME = 'pl_srl'));
-- 사전 조회 4: 새로 만들 테이블이 아직 없어야 한다. 기대 결과: 빈 결과
SELECT TABLE_NAME FROM information_schema.TABLES
WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME IN ('tb_place_like', 'tb_place_report');
-- 사전 조회 5: tb_bookmark의 user_srl·pl_srl 정의 확인. MODIFY 문이 이 정의를 그대로 유지해야 한다.
--   기대 결과: 2행, COLUMN_TYPE = bigint, COLUMN_DEFAULT = NULL, COLUMN_COMMENT 빈 값
--   (기본값·코멘트가 있으면 아래 MODIFY 문에 그대로 옮겨 적은 뒤 실행한다)
SELECT COLUMN_NAME, COLUMN_TYPE, IS_NULLABLE, COLUMN_DEFAULT, COLUMN_COMMENT
FROM information_schema.COLUMNS
WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'tb_bookmark'
  AND COLUMN_NAME IN ('user_srl', 'pl_srl');
-- 사전 조회 6: user_srl 또는 pl_srl이 NULL인 북마크. 기대 결과: 빈 결과
--   결과가 있으면 중단하고 데이터 담당자가 해당 행을 정리한 뒤 다시 조회한다.
SELECT bmk_srl, user_srl, pl_srl FROM tb_bookmark
WHERE user_srl IS NULL OR pl_srl IS NULL;
-- 사전 조회 7: 같은 회원이 같은 장소를 두 번 이상 북마크한 행. 기대 결과: 빈 결과
--   결과가 있으면 중단하고 남길 행을 정해 중복을 먼저 정리한다.
SELECT pl_srl, user_srl, COUNT(*) AS cnt FROM tb_bookmark
GROUP BY pl_srl, user_srl HAVING COUNT(*) > 1;
-- 사전 조회 8: 북마크에 같은 이름의 제약이 아직 없어야 한다. 기대 결과: 빈 결과
SELECT INDEX_NAME FROM information_schema.STATISTICS
WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'tb_bookmark'
  AND INDEX_NAME = 'uk_bookmark_place_user';
-- 사전 조회 9: tb_bookmark FK의 삭제·변경 규칙. 기대 결과: DELETE_RULE·UPDATE_RULE이 모두 SET NULL이 아님
--   (NO ACTION·RESTRICT·CASCADE면 그대로 진행)
--   SET NULL이면 NOT NULL 변경(MODIFY)이 ERROR 1830으로 실패한다. 이때는 중단하고, 해당 FK를
--   DROP FOREIGN KEY 후 ON DELETE/UPDATE SET NULL 없이 같은 이름·같은 참조로 다시 만든 뒤 MODIFY를 실행한다.
SELECT rc.CONSTRAINT_NAME, kcu.COLUMN_NAME, rc.REFERENCED_TABLE_NAME, rc.DELETE_RULE, rc.UPDATE_RULE
FROM information_schema.REFERENTIAL_CONSTRAINTS rc
JOIN information_schema.KEY_COLUMN_USAGE kcu
  ON kcu.CONSTRAINT_SCHEMA = rc.CONSTRAINT_SCHEMA AND kcu.CONSTRAINT_NAME = rc.CONSTRAINT_NAME
 AND kcu.TABLE_NAME = rc.TABLE_NAME
WHERE rc.CONSTRAINT_SCHEMA = DATABASE() AND rc.TABLE_NAME = 'tb_bookmark';
-- 사전 조회 10: tb_bookmark 인덱스 목록. 내 북마크 목록 조회(WHERE user_srl = ?)에 쓸 인덱스가 있는지 본다.
--   Column_name = user_srl 이고 Seq_in_index = 1 인 행(user_srl이 선두인 인덱스)이 있으면 아래 idx_bookmark_user는 만들지 않는다.
--   uk_bookmark_place_user(pl_srl, user_srl)는 pl_srl이 선두라 이 조회에 쓰이지 않는다.
SHOW INDEX FROM tb_bookmark;

-- 사전 조회가 모두 기대와 같음을 확인한 후 아래 DDL을 한 문장씩 별도로 실행한다.

-- 장소 좋아요(회원 1명당 장소 1개에 한 번). 감사 컬럼은 BaseEntity 매핑과 같다.
-- FK ON DELETE는 지정하지 않는다: 장소·회원 삭제 시 애플리케이션이 좋아요 행을 먼저 지운다.
-- uk_place_like의 선두 컬럼이 pl_srl이라 장소 FK용 인덱스를 따로 만들지 않는다.
CREATE TABLE tb_place_like (
    pl_like_srl BIGINT NOT NULL AUTO_INCREMENT,
    user_srl BIGINT NOT NULL,
    pl_srl BIGINT NOT NULL,
    created_by VARCHAR(255) NULL,
    updated_by VARCHAR(255) NULL,
    created_at DATETIME NULL,
    updated_at DATETIME NULL,
    PRIMARY KEY (pl_like_srl),
    CONSTRAINT uk_place_like UNIQUE (pl_srl, user_srl),
    INDEX idx_place_like_user (user_srl), -- 내가 좋아요한 장소 조회용(회원 FK 인덱스 겸용)
    CONSTRAINT fk_place_like_user FOREIGN KEY (user_srl)
        REFERENCES tb_user (user_srl),
    CONSTRAINT fk_place_like_place FOREIGN KEY (pl_srl)
        REFERENCES tb_place (pl_srl)
);

-- 장소 신고(회원 1명당 장소 1개에 한 번). report_reason·report_sts는 Java enum 이름 문자열로 저장한다.
--   report_reason: INAPPROPRIATE, WRONG_LOCATION, SPAM, COPYRIGHT, ETC
--   report_sts: PENDING(접수), RESOLVED(처리), REJECTED(반려) — 처리 상태 변경은 관리자 단계에서 사용
-- FK ON DELETE는 지정하지 않는다: 장소·회원 삭제 시 애플리케이션이 신고 행을 먼저 지운다.
CREATE TABLE tb_place_report (
    pl_report_srl BIGINT NOT NULL AUTO_INCREMENT,
    reporter_srl BIGINT NOT NULL,
    pl_srl BIGINT NOT NULL,
    report_reason VARCHAR(30) NOT NULL,
    report_detail VARCHAR(500) NULL,
    report_sts VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    created_by VARCHAR(255) NULL,
    updated_by VARCHAR(255) NULL,
    created_at DATETIME NULL,
    updated_at DATETIME NULL,
    PRIMARY KEY (pl_report_srl),
    CONSTRAINT uk_place_report UNIQUE (pl_srl, reporter_srl),
    INDEX idx_place_report_sts (report_sts, pl_srl), -- 관리자 상태별 신고 목록 조회용
    CONSTRAINT fk_place_report_reporter FOREIGN KEY (reporter_srl)
        REFERENCES tb_user (user_srl),
    CONSTRAINT fk_place_report_place FOREIGN KEY (pl_srl)
        REFERENCES tb_place (pl_srl)
);

-- 북마크 회원·장소를 필수로 바꾼다. NULL이 있으면 UNIQUE가 중복을 막지 못하므로 UNIQUE보다 먼저 실행한다.
-- 사전 조회 5의 정의(BIGINT, 기본값 없음)를 그대로 유지하고 NULL 허용만 바꾼다.
ALTER TABLE tb_bookmark
    MODIFY COLUMN user_srl BIGINT NOT NULL,
    MODIFY COLUMN pl_srl BIGINT NOT NULL;

-- 같은 회원이 같은 장소를 한 번만 북마크하도록 막는다.
ALTER TABLE tb_bookmark
    ADD CONSTRAINT uk_bookmark_place_user UNIQUE (pl_srl, user_srl);

-- 조건부: 사전 조회 10에서 user_srl이 선두인 인덱스가 없을 때만 실행한다(있으면 건너뛴다).
-- 내 북마크 목록(BookmarkRepository.findAllByUserIdWithPlace)이 user_srl로 찾으므로 전체 스캔을 막는다.
ALTER TABLE tb_bookmark ADD INDEX idx_bookmark_user (user_srl);

-- 되돌리기(필요할 때만, 위 실행의 역순으로 실행. 테이블 DROP은 좋아요·신고 데이터가 함께 사라진다):
-- ALTER TABLE tb_bookmark DROP INDEX idx_bookmark_user;  -- 위 조건부 인덱스를 만든 경우에만
--   (user_srl FK가 이 인덱스를 쓰고 있어 실패하면 먼저 실행: ALTER TABLE tb_bookmark ADD INDEX idx_bookmark_user_fk (user_srl);)
-- ALTER TABLE tb_bookmark DROP INDEX uk_bookmark_place_user;
--   (pl_srl FK가 이 인덱스를 쓰고 있어 실패하면 먼저 실행: ALTER TABLE tb_bookmark ADD INDEX idx_bookmark_pl (pl_srl);)
-- ALTER TABLE tb_bookmark MODIFY COLUMN user_srl BIGINT NULL, MODIFY COLUMN pl_srl BIGINT NULL;
-- DROP TABLE tb_place_report;
-- DROP TABLE tb_place_like;

-- ============================================================
-- [#14 3단계] 스키마 변경 없음(기존 테이블과 엔티티만으로 구현)
-- ============================================================

-- ============================================================
-- [#14 4단계] 관리자 신고 검토·장소 숨김·정책 위반 삭제: tb_place.pl_sts, 지도 조회 인덱스, 신고 목록 인덱스
-- ============================================================

-- 사전 조회 11: MySQL 버전. 8.0.12 이상이어야 아래 ADD COLUMN을 INSTANT(데이터 재구성 없음)로 실행할 수 있다.
--   기대 결과: 8.0.12 이상 (8.0.29 미만이면 INSTANT 컬럼은 맨 끝에만 추가된다. 아래 문은 위치 지정이 없어 그대로 된다)
SELECT VERSION();
-- 사전 조회 12: tb_place에 pl_sts 컬럼이 아직 없어야 한다. 기대 결과: 빈 결과
SELECT COLUMN_NAME, COLUMN_TYPE, IS_NULLABLE, COLUMN_DEFAULT FROM information_schema.COLUMNS
WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'tb_place' AND COLUMN_NAME = 'pl_sts';
-- 사전 조회 13: tb_place 크기·행 형식과 전체 행 수(참고값).
--   기대 결과: ENGINE = InnoDB, ROW_FORMAT이 Compressed가 아님(Compressed면 INSTANT 불가)
--   TABLE_ROWS는 추정치다. 정확한 수는 다음 COUNT(*) 결과를 적어 둔다(빈 테이블이면 0).
--   이 값은 DDL 동안 장소 등록·삭제를 멈춘 경우에만 사후 조회 1의 전체 건수와 대조한다.
SELECT ENGINE, ROW_FORMAT, TABLE_ROWS, ROUND((DATA_LENGTH + INDEX_LENGTH) / 1024 / 1024, 1) AS size_mb
FROM information_schema.TABLES
WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'tb_place';
SELECT COUNT(*) AS place_cnt FROM tb_place;
-- 사전 조회 14: tb_place 인덱스 목록. 두 가지를 본다.
--   (1) Key_name = idx_place_sts_lat_lng가 없어야 한다(있으면 인덱스 DDL은 건너뛴다).
--   (2) Index_type = FULLTEXT인 인덱스가 없어야 한다. 있으면 INSTANT도 INPLACE도 안 된다
--       (FULLTEXT가 있는 테이블의 재구성은 INPLACE를 지원하지 않는다). 그때는 아래 '락·재구성 영향'의 COPY 절차를 따른다.
--   (pl_sts, pl_lat, pl_lng) 순서의 다른 이름 인덱스가 이미 있으면 새로 만들지 않고 그 인덱스를 쓴다.
--   (pl_lat, pl_lng) 등 좌표 인덱스가 따로 있으면 이번에는 지우지 않는다. 상태 필터가 모든 조회에 들어간 뒤
--   sys.schema_unused_indexes로 쓰이지 않음을 확인하고 별도 작업으로 정리한다.
SHOW INDEX FROM tb_place;
-- 사전 조회 15: tb_place_report 인덱스 목록. 기대 결과: idx_place_report_sts(report_sts, pl_srl)가 있고
--   idx_place_report_sts_srl은 없음(있으면 해당 DDL은 건너뛴다)
SHOW INDEX FROM tb_place_report;

-- 락·재구성 영향(MySQL 8, InnoDB):
--   - ADD COLUMN ... DEFAULT, ALGORITHM=INSTANT: 메타데이터만 바꾸므로 행 수와 관계없이 즉시 끝나고 테이블을 다시 쓰지 않는다.
--     기존 행은 저장된 기본값 'ACTIVE'로 읽힌다. INSTANT가 안 되면 오류로 멈추므로(조용히 테이블 복사로 바뀌지 않음)
--     실패 원인에 따라 다음처럼 바꿔 실행한다.
--     (a) FULLTEXT 인덱스가 있는 경우(사전 조회 14의 (2)): INPLACE로 재시도하지 않는다(같은 이유로 실패한다).
--         장소 등록·수정·삭제와 관리자 처리를 멈출 쓰기 중단 시간을 확보한 뒤 ALGORITHM=COPY로 실행한다.
--         COPY는 테이블 전체를 새로 복사하며(행 수에 비례해 오래 걸림), 그동안 읽기는 되지만 쓰기는 막힌다(LOCK=SHARED).
--         ALTER TABLE tb_place ADD COLUMN pl_sts VARCHAR(20) NOT NULL DEFAULT 'ACTIVE', ALGORITHM = COPY, LOCK = SHARED;
--     (b) 그 밖의 원인(MySQL 8.0.12 미만, ROW_FORMAT=COMPRESSED, INSTANT 변경 횟수 한도 초과 등):
--         ALGORITHM=INPLACE, LOCK=NONE으로 바꿔 실행한다. INPLACE는 테이블을 재구성(행 수에 비례)하지만 읽기·쓰기는 계속된다.
--   - ADD INDEX, ALGORITHM=INPLACE, LOCK=NONE: 재구성 없이 인덱스만 만든다. 만드는 동안 읽기·쓰기가 계속되지만 행 수에 비례해 오래 걸린다.
--   - 모든 ALTER는 시작과 끝에 잠깐 메타데이터 락(MDL)을 잡는다. tb_place를 쓰는 긴 트랜잭션이 열려 있으면 ALTER가 기다리고,
--     그 뒤에 오는 조회까지 줄줄이 막힌다. 실행 전 SHOW PROCESSLIST로 긴 트랜잭션이 없는지 보고, 트래픽이 적을 때 실행한다.
--     필요하면 세션에서 SET SESSION lock_wait_timeout = 10; 으로 오래 기다리지 않고 실패하게 한다.

-- 사전 조회가 모두 기대와 같음을 확인한 후 아래 DDL을 한 문장씩 별도로 실행한다.

-- 장소 노출 상태. 값은 ActiveStatus enum 이름 중 ACTIVE(노출), HIDDEN(관리자 숨김), DELETED(정책 위반 삭제)만 쓴다.
-- 기존 장소는 모두 노출 중이므로 DEFAULT 'ACTIVE'로 채운다. 지도·추천 조회는 ACTIVE만 보여 준다.
ALTER TABLE tb_place
    ADD COLUMN pl_sts VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    ALGORITHM = INSTANT;

-- 지도 영역 조회용: pl_sts = 'ACTIVE' 등치로 범위를 좁힌 뒤 pl_lat BETWEEN으로 인덱스 범위 검색,
-- pl_lng BETWEEN은 같은 인덱스 안에서 걸러낸다(Index Condition Pushdown).
ALTER TABLE tb_place
    ADD INDEX idx_place_sts_lat_lng (pl_sts, pl_lat, pl_lng),
    ALGORITHM = INPLACE, LOCK = NONE;

-- 관리자 신고 목록(WHERE report_sts = ? ORDER BY pl_report_srl DESC LIMIT n)용.
-- 판단 근거: 기존 idx_place_report_sts(report_sts, pl_srl)는 InnoDB에서 실제로 (report_sts, pl_srl, pl_report_srl) 순서라
--   같은 상태 안에서 장소 번호 순으로 정렬돼 있다. 최신순(pl_report_srl DESC)으로 읽으려면 그 상태의 신고 전체를 filesort해야 하고,
--   PENDING이 쌓이면 페이지마다 전체를 정렬한다. (report_sts, pl_report_srl)이면 인덱스 순서 그대로 LIMIT만큼만 읽는다.
--   기존 인덱스는 장소별 상태 확인(existsByPlaceAndReportStatus)과 장소별 묶음 조회에 쓰이므로 그대로 둔다.
--   최신순 기준을 created_at이 아닌 pl_report_srl(IDENTITY라 등록 순서와 같음)로 정렬해야 이 인덱스를 탄다.
ALTER TABLE tb_place_report
    ADD INDEX idx_place_report_sts_srl (report_sts, pl_report_srl),
    ALGORITHM = INPLACE, LOCK = NONE;

-- 사후 조회 1: 관리자 기능 배포 전, 기존 행이 모두 ACTIVE인지. 기대 결과: not_active_cnt = 0, null_cnt = 0 (빈 테이블도 0, 0)
--   전체 건수(total_cnt)를 사전 조회 13의 place_cnt와 대조하는 것은 DDL 동안 동시 쓰기를 멈춘 경우에만 한다
--   (쓰기가 계속됐으면 장소 등록·삭제만큼 달라지는 것이 정상이다).
SELECT COALESCE(SUM(pl_sts <> 'ACTIVE'), 0) AS not_active_cnt, COALESCE(SUM(pl_sts IS NULL), 0) AS null_cnt,
       COUNT(*) AS total_cnt
FROM tb_place;
-- 사후 조회 2: 컬럼 정의. 기대 결과: COLUMN_TYPE = varchar(20), IS_NULLABLE = NO, COLUMN_DEFAULT = ACTIVE
SELECT COLUMN_TYPE, IS_NULLABLE, COLUMN_DEFAULT FROM information_schema.COLUMNS
WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'tb_place' AND COLUMN_NAME = 'pl_sts';
-- 사후 조회 3: 지도 조회가 새 인덱스를 타는지. 기대 결과: key = idx_place_sts_lat_lng, type = range
--   (행이 적으면 옵티마이저가 전체 스캔을 고를 수 있다. 데이터가 쌓인 뒤 다시 확인한다)
EXPLAIN SELECT pl_srl FROM tb_place
WHERE pl_sts = 'ACTIVE' AND pl_lat BETWEEN 37.4 AND 37.7 AND pl_lng BETWEEN 126.8 AND 127.2;
-- 사후 조회 4: 관리자 신고 목록(PlaceReportRepository.findPageByStatus)이 정렬 없이 인덱스 순서로 읽는지.
--   기대 결과: r 행이 먼저 나오고 key = idx_place_report_sts_srl, type = ref, Extra에 Backward index scan이 있고
--   Using filesort·Using temporary가 없음. p·u는 type = eq_ref, key = PRIMARY.
--   (신고가 적으면 옵티마이저가 다른 순서를 고를 수 있다. 신고가 쌓인 뒤 다시 확인하고, filesort가 계속 나오면 백엔드에 알린다)
EXPLAIN SELECT r.pl_report_srl, p.pl_srl, u.user_srl
FROM tb_place_report r
JOIN tb_place p ON p.pl_srl = r.pl_srl
JOIN tb_user u ON u.user_srl = r.reporter_srl
WHERE r.report_sts = 'PENDING'
ORDER BY r.pl_report_srl DESC
LIMIT 20 OFFSET 0;
-- 사후 조회 5: 최신순 추천(PlaceRecommendationRepository.findLatestPlSrls)이 PK 역순으로 읽는지.
--   기대 결과: key = PRIMARY, type = index, Extra에 Backward index scan과 Using where, Using filesort 없음.
--   key = idx_place_sts_lat_lng(type = ref)에 Using filesort가 나오면 ACTIVE 행 전체를 정렬하는 계획이다. 백엔드에 알린다.
EXPLAIN SELECT pl_srl FROM tb_place WHERE pl_sts = 'ACTIVE' ORDER BY pl_srl DESC LIMIT 50;

-- 되돌리기(필요할 때만, 위 실행의 역순으로 실행):
--   주의: pl_sts를 지우면 숨김·삭제 처리한 장소가 다시 노출된다. 먼저 HIDDEN·DELETED 장소를 확인하고 처리 방법을 정한다.
--   SELECT pl_srl, pl_sts FROM tb_place WHERE pl_sts <> 'ACTIVE';
--   순서: 앱을 #14 4단계 이전 버전으로 먼저 배포한 뒤 DROP COLUMN을 실행한다.
--   (4단계 앱은 pl_sts를 매핑하므로 실행 중에 컬럼을 지우면 장소 조회·저장이 Unknown column 오류로 실패한다.
--    이전 버전 배포가 끝난 것을 확인한 뒤 아래 세 문장을 순서대로 실행한다)
-- ALTER TABLE tb_place_report DROP INDEX idx_place_report_sts_srl;
-- ALTER TABLE tb_place DROP INDEX idx_place_sts_lat_lng;
-- ALTER TABLE tb_place DROP COLUMN pl_sts;
--   (8.0.29 이상은 INSTANT로 즉시 끝난다. 그 미만은 테이블을 재구성하므로 트래픽이 적을 때 실행한다)

-- #14 마이그레이션 끝(1~4단계)
