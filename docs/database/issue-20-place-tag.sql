-- MySQL 8 수동 DDL. ddl-auto=none이므로 API 배포 전에 DB 담당자가 검토·적용한다.
-- 이 파일은 애플리케이션에서 자동 실행되지 않는다.
-- 아래 조회로 테이블 중복 및 기존 단일 취향 연결을 먼저 확인한다.
SELECT COUNT(*) AS existing_place_tag_table
FROM information_schema.tables
WHERE table_schema = DATABASE() AND table_name = 'tb_place_tag';
SELECT COUNT(*) AS legacy_place_preference_count
FROM tb_place WHERE pref_srl IS NOT NULL;

-- 기존 tb_prefer/pref_srl 값은 자동 변환하지 않는다. 실제 데이터가 있으면 분류·값을 검토한 뒤 백필한다.
-- 기존 장소는 태그를 추가하기 전까지 취향 추천 목록에 나타나지 않는다.
CREATE TABLE tb_place_tag (
    pl_srl BIGINT NOT NULL,
    preference_category VARCHAR(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL,
    preference_type VARCHAR(40) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL,
    CONSTRAINT uk_place_tag UNIQUE (pl_srl, preference_category, preference_type),
    CONSTRAINT fk_place_tag_place FOREIGN KEY (pl_srl) REFERENCES tb_place (pl_srl) ON DELETE CASCADE,
    INDEX idx_place_tag_preference (preference_category, preference_type, pl_srl)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin;
