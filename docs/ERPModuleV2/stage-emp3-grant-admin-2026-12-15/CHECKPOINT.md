# EMP3 권한 관리 2차 — 소스 구현·Oracle 비접속 Mock 검증

## 승인 범위와 정책

- 사용자 첨부 지시(2026-12-15): Java/React, 신규 전용 감사 상세 테이블의 미적용 SQL, 선택 비접속 테스트/기록까지만 승인. Oracle 접속/DDL/DML·실계정 권한 변경·8088/8089/8000/8001 종료/재시작·V1/연구 저장소 변경·Git commit/push/branch 변경 금지.
- DEVELOPER는 grant 관리자이며 자기 자신과 OPERATOR만 관리한다. 역할 자체가 EMP3 업무 접근을 부여하지 않는다. 관리 판단과 업무 인가는 분리한다. 실제 업무는 기존 E3_ACCESS_GRANT/current+requested-period/행·필드·계층 제한을 따른다.
- 1차 변경 범위는 HR_PROFILE_READ / ORG. 다른 capability·SELF·ASSIGNED는 목록에서 보존하고 수정·삭제를 거부한다. USER 및 다른 DEVELOPER 대상은 거부한다. 관리자와 대상은 최신 활성/승인 계정 상태를 확인한다.

## 구현

### 업무·관리 인가

- Emp3Policy.require의 DEVELOPER 전체 조직 조기 반환 제거. 조회·쓰기·승인 모두 실제 grant 필요. 기존 역사 계층/현재 및 요청기간/SELF·ASSIGNED 처리는 유지했다. 자동 허용을 기대하던 테스트는 삭제 대신 무권한 조회·쓰기·승인 거부와 명시 grant의 매핑 제한을 검증하도록 변경했다.
- Emp3GrantAdminPolicy는 ROLE_DEVELOPER와 최신 ACCOUNT(활성·승인·현재 ROLE)를 함께 검사한다. 기존 /api/admin/** SecurityConfig/CSRF를 재사용하며 관리 옵션은 업무 context/chart를 호출하지 않는다. 조직·dataset 명칭과 효력일만 반환하고 직원/보수/평가를 조회하지 않는다.
- GET /api/admin/emp3/grant-options[?dataset=...]
- GET /api/admin/accounts/{id}/emp3-grants?dataset=...
- POST /api/admin/accounts/{id}/emp3-grants
- POST /api/admin/accounts/{id}/emp3-grants/{grantId}/revoke
- 부여 계약: dataset,capability,scope,organization,validFrom,validTo,reason,requestId,revision. 회수 계약: dataset,reason,requestId,revision. 실행 계정·처리 시각은 서버 생성/확정. capability/scope 허용 목록을 서버에서 검사한다. 날짜는 [start,end), 유한 기간 최대10년, NULL 종료는 DDL과 동일하게 허용한다. 조직은 grant 기간 전체에 유효해야 하며 종료 미정이면 조직도 종료 미정이어야 한다. dataset 자료기간은 권한의 현재 유효기간과 다르므로 데이터 END_ON을 grant 종료 상한으로 오해하지 않는다.

### 동시성·정확한 회수

- 기존 AccountRepository.findForPermissionUpdate를 사용해 실행자·대상 ID 오름차순 잠금(자기 자신은 한 번). 잠금 후 최신 자격을 다시 확인한다. 기존 12개 관리 API는 대상 계정 한 행만 잠그며 새 경로와 역순 다중 잠금을 만들지 않는다.
- 전체 대상/dataset grant 목록(다른 capability 포함) 지문의 revision 비교, 불일치409. 동일 HR/ORG/조직/기간 중복 부여409. 겹치는 다른 grant는 별개로 보존하고 실효 권한이 남을 수 있음을 안내한다.
- 회수 DELETE는 dataset/grant ID/account/capability/scope 외 조직·시작·NULL-safe 종료까지 비교한다. 스냅샷이 바뀌었거나 삭제1행이 아니면409/rollback. 만료일 변경은 당일 시작/미래 grant의 날짜 CHECK와 충돌할 수 있어 사용하지 않는다.
- requestId UUID와 정규화 요청 지문/실행자/대상으로 중복 판별. 동일 요청은 기존 감사 영수증과 최신 목록을 반환하고 재변경하지 않는다. 동일 ID의 다른 요청은409. DB UNIQUE 경쟁도409로 처리하며 성공으로 무시하지 않는다. UI의 결과 미확인 재시도는 같은 ID를 유지하고, 계정/dataset 전환·409 후에는 새 요청을 사용한다.

### 감사 원자성·미적용 SQL

- db/migrations/012_emp3_grant_audit.sql: **작성만 했으며 Oracle 미적용**. 새 ERP_EMP3_GRANT_AUDIT 한 테이블/인덱스만 정의했다. 기존 ERP_AUDIT_LOG/AUDIT_LOG 관련 기존 객체, SUMMARY128자, EVENT_ID UNIQUE, NUMBER19 PK/시퀀스는 수정하지 않았다.
- AUDIT_ID PK/FK→ERP_AUDIT_LOG.ID, REQUEST_KEY UNIQUE, REQUEST_HASH, 실행/대상 계정, grant ID/dataset/capability/scope/org/기간, GRANT/REVOKE, before/after CLOB JSON, 사유200자, 시각을 저장한다. 삭제되는 grant/계정/조직에는 FK를 두지 않아 이력을 보존한다. 감사 ID는 기존 ERP_AUDIT_LOG_SEQ에서 생성한다.
- Oracle의 LOB 제약 제한에 따라 CLOB CHECK는 사용하지 않는다. typed Change에서 부여/회수별 before/after 조합 및 대상 일치를 검증한다. [Oracle constraint 문서](https://docs.oracle.com/en/database/oracle/oracle-database/26/sqlrf/constraint.html)의 LOB 제약 제한을 대조했으며 실제 Oracle DDL 실행 검증은 별도 승인 대상이다.
- Emp3GrantAudit는 같은 JdbcTemplate/DataSource를 강제하고 MANDATORY 트랜잭션에 참여한다. grant 변경→기본 감사 EMP3/PERMISSIONS→상세 감사→commit. 실패는 전파/rollback. header와 detail의 INSERT1행도 검증한다. 기존 AuditStore.append REQUIRES_NEW 및 AuditTrail best-effort 의미는 변경하지 않았다. 시퀀스 번호 공백은 rollback의 자연스러운 결과이며 성공 감사 잔존과 구분한다.
- 감사는 typed grant 메타데이터만 만들고 직원 이름/급여/평가/인증 비밀을 자동 첨부하지 않는다. 사유 필수/길이/제어문자·일반적인 비밀/연락처 패턴을 검사하며 UI에 민감정보 입력 금지를 표시한다. 임의 사유 입력의 완전한 DLP 판정을 보장하지는 않는다.
- 상세 테이블 미적용이면 신규 변경 API는 저장소 오류로 실패한다. 테이블 확인을 위한 replay 조회가 grant DML보다 먼저 수행된다. 이번 단계는 실사용 가능/실제 Oracle 원자성 검증 완료를 주장하지 않는다.

### React·SSE

- 기존 AccountPermissions의 12개 체크박스/저장 API는 유지하고 별도 Emp3AccessGrants 컴포넌트를 추가했다. 자기 DEVELOPER 여부는 관리자 옵션의 서버 managerId와 비교한다. 다른 DEVELOPER/USER의 변경 UI는 제공하지 않으며 서버가 최종 제한한다.
- dataset/조직/기간/사유/권한 목록·정확한 회수·409 재조회·저장 후 재조회·중복 클릭 억제·이전 대상의 늦은 응답 폐기. 다른 capability/SELF/ASSIGNED는 변경 불가 표시. crypto.randomUUID가 없는 LAN 환경은 getRandomValues로 UUIDv4를 만들고, 안전한 생성 불가 시 요청하지 않는다.
- Emp3Events.GrantChanged는 AFTER_COMMIT에서 기존 PermissionEvents.invalidateEmp3를 호출한다. 기존 watch가 없는 최초 부여 사용자도 SSE 구독자라면 수신한다. 전송 실패는 commit을 취소하지 않고 고정 경고만 기록한다.
- Emp3.jsx는 scope가 없는 상태의 erp-emp3-check/erp-current-user에도 재조회한다. 기존 invalidation/epoch/abort·챗봇 history 삭제·늦은 응답 폐기, authState의 재연결/focus/fallback을 재사용한다. 새 서버 요청의 인가는 DB 기준이며 SSE의 zero-latency 도착을 보장하지 않는다.

## 변경 파일

- 수정: src/main/java/jin/boot/erp/emp3/Emp3Policy.java, Emp3Events.java
- 신규: src/main/java/jin/boot/erp/security/Emp3GrantAdminPolicy.java
- 신규: src/main/java/jin/boot/erp/emp3/Emp3AccessGrantAdminController.java, Emp3AccessGrantAdminService.java, Emp3GrantAudit.java
- 수정: front/src/admin/AccountPermissions.jsx, front/src/emp3/Emp3.jsx
- 신규: front/src/admin/Emp3AccessGrants.jsx, front/src/api/emp3GrantAdminApi.js
- 수정 테스트: src/test/java/jin/boot/erp/emp3/Emp3PolicyUnitTest.java, front/src/admin-permissions.test.cjs, front/src/emp3-state.test.cjs
- 신규 테스트: src/test/java/jin/boot/erp/emp3/Emp3AccessGrantAdminTest.java, Emp3GrantTransactionConnectionTest.java; front/src/emp3-grant-admin.test.cjs
- SQL/기록: db/migrations/012_emp3_grant_audit.sql, docs/STATUS.md, 본 CHECKPOINT.md

## 검증

- 최종 관련 Java **122 PASS / FAIL0 / ERROR0 / SKIP0**: 신규 관리20, 단일 연결·감사 입력3, Policy6, Events4, EMP3Audit3, Chatbot37, EmployeeReport12, EmployeeQuery1, 기존 PermissionAdmin26, AccountPermissionSecurity6, AuditTrail4. 마지막 감사 입력 검증 추가 후 신규23개를 재실행하고, 영향 없는 기존99개는 직전 선택 실행의 유효 PASS를 재사용했다.
- 위 Java 결과는 실제 SecurityFilter/Controller/Service/트랜잭션 proxy와 모의 저장소·JDBC다. 별도 DataSourceTransactionManager+실제 JdbcTemplate+모의 Connection 테스트에서 grant·기본/상세 감사의 한 연결 commit 및 상세 실패 시 같은 연결 rollback/독립 commit 없음 확인. 실제 Oracle/JPA 연동 연결 검증은 아니다.
- 자동 접근 없는 DEVELOPER 업무 GET/POST403, grant 없는 관리자 API GET200/OPERATOR403/CSRF차단, 자기/OPERATOR 부여·회수, 같은 OPERATOR 인증 재사용 후 회수 즉시 policy 거부, 조직밖404·기간밖거부·보수/평가/쓰기 미부여 차단, revision/중복/정확한 회수/사유·기간·조직 검증, 감사 양단 실패/변경 실패 rollback·성공 감사 없음, SSE 최초 부여·전송 실패 뒤 DB 확정 포함.
- React 최종 선택 **50 PASS / FAIL0 / SKIP0**: 관리자7 + 신규 EMP3관리6 + EMP3상태8 + 챗봇19 + live-permissions10. 카드 보존/회수·401/403/초기화·늦은 응답·재연결/권한 없는 최초 상태 회복/기존12개 저장과 강등 포함. 새 컴포넌트는 Vite의 메모리 JSX 변환+VM/모의 API로 검증했으며 production build/실브라우저 검증이 아니다.
- Java 명령: gradlew test에서 위11개 클래스만 --tests 선택, -x buildReact -x syncReact -x processResources. React 명령: node --test src/emp3-grant-admin.test.cjs src/admin-permissions.test.cjs src/emp3-state.test.cjs src/emp3/countConversation.test.cjs src/emp3/countChatbot.test.cjs src/live-permissions.test.cjs.
- 중간 실패는 새 테스트의 모의 트랜잭션 rollback-only/모의 JDBC 메타데이터/보안 TestSecurityContext 정리 누락을 확인해 테스트 격리만 보완했다. 기존 관리자 회귀26개는 단독·이후 조합 실행 모두 PASS. 초기 실패를 최종 PASS와 중복 합산하지 않았다.
- NOT TESTED: 실제 Oracle DDL 적합성/마이그레이션, 실제 계정 grant·감사 INSERT, 운영 JPA/JDBC 동일 연결·동시성/잠금 대기/실데이터/실브라우저/실제 SSE·회수/배포. Oracle 접속이 필요한 통합 테스트 및 ERP_EMP3_GRANT_WRITE_INTEGRATION는 실행하지 않았다.

## 보존·다음 단계

- 기존 업무 계산/Entity/Repository 중복 생성/12개 권한 API·테이블/기존 AuditStore·AuditTrail·Python/연구 저장소/V1 변경 없음. 기존 tracked 미커밋 없음 기준에서 본 변경만 추가했고, 기존 CSV·백업·검토 사본은 그대로 보존했다. 실제 서버/세션/실행 WAR·static/react 자원 조작 없음. 전체 빌드/전체 테스트/모델 학습 없음.
- 로컬 소스·기록 저장만. HEAD64296d7 유지, git add/commit/push/branch 변경 없음.
- 다음은 별도 승인 후 실제 Oracle 메타데이터와 데이터 소유자 권한·공간·기존 감사 PK/시퀀스를 읽기 점검하고 신규 상세 테이블 마이그레이션 영향/복구 계획을 검토한다. 실제 DDL 적용/서버 빌드·재기동/테스트 계정 grant·감사 DML/정확 회수와 감사 대조는 각각 승인 범위에서만 수행한다. 자동 접근 제거 소스만 먼저 서버에 적용하지 않으며 관리 경로·상세 테이블을 함께 준비한다. 해당 운영 단계는 아직 시작하지 않았다.
