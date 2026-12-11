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

-- #14 3·4단계(장소 상태)는 이 파일에 이어서 추가
