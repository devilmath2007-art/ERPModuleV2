-- SCOTT에서 사용자가 수동 실행한다. 애플리케이션/테스트에서 자동 실행하지 않는다.
-- 기존 비활성 계정과 이번 회원가입으로 생성된 승인 대기 계정을 구분한다.
-- 기존 모든 계정은 0을 유지하며 ENABLED, ROLE, PASSWORD, Permission은 변경하지 않는다.
-- Oracle DDL은 암묵적 COMMIT을 수반하므로 다른 작업이 없는 세션에서 한 번 실행한다.
ALTER TABLE ACCOUNT ADD (
    REGISTRATION_PENDING NUMBER(1) DEFAULT 0 NOT NULL
        CONSTRAINT CK_ACCOUNT_REG_PENDING CHECK (REGISTRATION_PENDING IN (0, 1))
);

-- 읽기 전용 적용 확인 (비밀번호/해시 출력 없음)
SELECT COLUMN_NAME, DATA_TYPE, NULLABLE
FROM USER_TAB_COLUMNS
WHERE TABLE_NAME = 'ACCOUNT' AND COLUMN_NAME = 'REGISTRATION_PENDING';
