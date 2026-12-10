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

-- #14 이후 단계(좋아요·신고·장소 상태)는 이 파일에 이어서 추가
