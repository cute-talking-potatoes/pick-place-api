-- MySQL 8 수동 마이그레이션. 앱 기동 전, 쓰기를 중단한 상태에서 한 번만 적용한다.
-- 아래 사전 조회 결과가 있으면 중단하고 데이터 담당자가 중복/고아/교통수단 값을 먼저 정리한다.
-- 자동 실행/Flyway 등록 스크립트가 아니다. 운영 DB에 적용하지 않음.
SELECT user_srl, COUNT(*) FROM tb_user_details GROUP BY user_srl HAVING COUNT(*) > 1;
SELECT d.user_dtl_srl FROM tb_user_details d LEFT JOIN tb_user u ON u.user_srl = d.user_srl
WHERE d.user_srl IS NULL OR u.user_srl IS NULL;
SELECT user_dtl_srl, preferred_transport FROM tb_user_details
WHERE preferred_transport IS NOT NULL
  AND BINARY preferred_transport NOT IN ('WALK', 'PUBLIC_TRANSIT', 'CAR', 'BICYCLE');

-- 사전 조회가 모두 빈 결과임을 확인한 후 아래 DDL을 별도로 실행한다.
ALTER TABLE tb_user ADD COLUMN onboarding_completed BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE tb_user_details
    MODIFY COLUMN user_srl BIGINT NOT NULL,
    ADD CONSTRAINT uk_user_details_user UNIQUE (user_srl),
    ADD COLUMN latitude DECIMAL(10,7) NULL,
    ADD COLUMN longitude DECIMAL(10,7) NULL,
    ADD COLUMN profile_file_srl BIGINT NULL;
CREATE TABLE tb_preference (
    user_details_srl BIGINT NOT NULL,
    preference_category VARCHAR(20) NOT NULL,
    preference_type VARCHAR(40) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL,
    CONSTRAINT uk_user_preference UNIQUE (user_details_srl, preference_category, preference_type),
    CONSTRAINT fk_preference_user_details FOREIGN KEY (user_details_srl)
        REFERENCES tb_user_details (user_dtl_srl)
);
