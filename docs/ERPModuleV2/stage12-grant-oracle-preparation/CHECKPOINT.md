# 12단계 Oracle 통합검증 준비

## 2026-12-23 후속 실행 완료 및 7/7단계 문서 갱신

- 5단계 실제 Oracle 롤백 통합 테스트는 2 PASS / 0 FAIL / 0 SKIP으로 완료됐다.
- 후속 6단계 실제 Oracle COMMIT·SSE 통합 테스트도 1 PASS / 0 FAIL / 0 SKIP. 실제 SSE 수신과 권한 회수 후 동일 시험 세션403 검증 PASS, 정리 완료 `.cleaned`와 대응 manifest 존재 확인.
- 기존 Oracle 데이터 보존 판정은 테스트 내부 검증 결과에 근거하며, 별도 수동 조회는 수행하지 않았다. 기존 main·운영 서버 변경 없음.
- 아래 준비 단계의 NOT RUN/SKIP/BLOCKED 기록은 당시 사실로 보존한다. 실행 상태는 본 후속 기록으로 갱신하며, GitHub 반영 준비는 READY다. 이번 작업은 지정 문서 갱신만 수행했고 Oracle 접속·테스트 재실행·commit/push/merge는 하지 않았다.

## 범위와 현재 상태

- 독립 폴더 C:\ERPModuleV2-GrantTest, detached HEAD d755cd5e97f1b930e83d552dd2d1f6783f85c7be. 브랜치 이동/원본 main/기존 서버 변경 없음.
- 이번 단계는 준비만 승인됨. Oracle에는 SELECT만 실행: CURRENT_SCHEMA=SCOTT, CON_NAME=FREEPDB1, 기존 E3_ACCESS_GRANT3건/ERP_EMP3_GRANT_AUDIT17건 확인. ACCOUNT의 활성/승인/읽기정책 필수 컬럼·기본값·ROLE/boolean CHECK·PK/USERNAME UNIQUE, ACCOUNT_PERMISSION의 ACCOUNT 참조 확인. 비밀번호 값은 조회하지 않음.

## 테스트와 격리

- 신규 Emp3GrantOracleIntegrationTest: 기본 비활성 환경변수 게이트, 추가 승인 문구, 독립 폴더·SCOTT/FREEPDB1·26ai 버전·기준 건수 확인 후에만 쓰기 가능. Boot 서버/스케줄러 없이 실제 JPA AccountRepository, JpaTransactionManager와 동일 DataSource의 JdbcTemplate, 실제 서비스/정책/감사 프록시 사용. DDL 설정 none.
- 매 트랜잭션마다 GT12_ 데이터셋/조직, gt12_ 임시 계정3개(DEVELOPER/OPERATOR/USER)를 생성한다. 기존 ID와 충돌을 검사하고 ACCOUNT_SEQ는 사용하지 않는다. PASSWORD는 로그인 불가 sentinel이며 기존 계정/역할/승인/비밀번호에 UPDATE하지 않는다. 계정 생성·승인 API 자체를 검증하는 테스트는 아니다.
- 모든 fixture와 서비스 grant·감사 DML은 강제 rollback-only 외부 트랜잭션에 참가. 실제 commit 및 rollback 이전 autoCommit 전환/네이티브 Connection 우회를 차단하고 종료 시 잔여 트랜잭션도 rollback. 정리 DELETE 없이 롤백 후 계정/권한/감사 baseline digest와 fixture 소멸을 확인한다. 기존 계정/감사 값은 assertion/report에 노출하지 않는다.
- 13종 부여, OPERATOR/USER 관리자 거부, 허용되지 않은 USER 대상, 중복 요청 replay/변경 payload 충돌, revision 충돌, EDIT_PERIOD 동일 grant ID, 회수 후 실제 Emp3Policy 거부, 감사 헤더/상세28행의 키·대상 일치, 두 번째 감사 이후 Oracle SELECT 1/0 오류로 전체 롤백, rollback 시 AFTER_COMMIT 알림0건을 검증하도록 작성했다.
- 실제 HTTP SecurityFilterChain/CSRF 및 성공 commit 후 production SSE 전달은 이번 새 테스트가 실행하지 않는다. 기존 두 단위 테스트 클래스/React 빌드 PASS는 사용자 확인 결과를 재사용한다. 위 새 테스트의 결과를 실제 API/SSE 성공으로 확대하지 않는다.

## 검증 결과

- 신규 Java 컴파일 PASS. Emp3GrantOracleSafetyTest3개 PASS(Mock JDBC: commit/조기 implicit commit 차단, close 전 rollback, native unwrap 차단).
- ERP_GRANT_ORACLE_IT=false로 실제 Oracle 테스트2개 SKIP/NOT RUN. 실제 계정/데이터셋/grant/audit 쓰기는0건. 초기 safety 테스트 선언 오타는 테스트 코드에서 수정 후 컴파일·3개 검사 PASS. 기존 테스트/React/WAR 재빌드·기존 서버 조작 없음.

## 실행 명령 — 별도 사용자 승인 전 실행 금지

독립 폴더의 PowerShell에서만:

```powershell
Set-Location C:\ERPModuleV2-GrantTest
. .\scripts\Project.Common.ps1
Set-ChildEnvironment (Get-ProjectSettings)
$env:ERP_GRANT_ORACLE_IT='true'
$env:ERP_GRANT_ORACLE_IT_APPROVAL='ROLLBACK_FIXTURES_AND_SEQUENCE_GAPS'
.\gradlew.bat test --tests jin.boot.erp.emp3.Emp3GrantOracleIntegrationTest -x buildReact -x syncReact --console=plain
```

로그 상세화 옵션을 추가하거나 환경변수 값을 출력하지 않는다. 예상과 다른 스키마·버전·건수이면 쓰기 전에 중단한다. 실패하면 임의 재실행/권한 변경/기존 행 삭제/시퀀스 초기화 없이 보고한다.

## 실행 전 승인·남은 차단 사항

- 롤백형 검증 준비는 완료. 승인 범위에는 임시 계정3개/데이터셋/조직의 비영속 INSERT, 새 grant 생성·삭제/감사 INSERT와 롤백을 명시해야 한다.
- ERP_AUDIT_LOG_SEQ.NEXTVAL은 롤백되지 않아 번호 공백이 생긴다. ACCOUNT_SEQ 사용/어떤 시퀀스도 초기화·감소하지 않는다. 이 비영속 행 검증에도 감사 시퀀스 번호 소비 승인이 필요하다.
- 실제 commit 성공과 commit 후 SSE 전달은 현재 공유 DB의 무영속 검증으로 입증할 수 없다. 전체12항목의 실제 통합 완료 판정은 BLOCKED. 이를 검증하려면 전용 폐기 가능 스키마 또는 신규 시험 데이터/신규 시험 감사만 정확히 정리할 별도 승인·설계가 필요하다. 기존17건을 삭제하거나 Mock 성공으로 대체 판정하지 않는다.
- 다음 작업은 사용자 범위 결정이다. 실제 Oracle 쓰기·commit/push/원본 반영을 진행하지 않는다.
