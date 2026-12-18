# CHATBOT_USE 계정별 권한 관리 — 소스 구현·비접속 검증

## 실제 적용 단계 — 2026-12-15 진행 중

### 최종 결과 — 적용·권한 수명주기·원상복원 완료, 기존8000 계약 문제 잔존

- DEVELOPER devil2026(ID1)과 OPERATOR test1204(ID6)의 CHATBOT_USE를 각각 부여→회수→재부여→최종 회수했다. 최종 Oracle CHATBOT_USE 연결0건이며 기존9개 연결의 ID/계정/권한이 최초 기준과 정확히 일치한다. 마스터 ID301은 유지한다. 역할·EMP3 grant·기간·보수/평가 권한 변경 없음.
- 실제 관리자 UI 독립 권한 영역/현재 상태/저장, 무권한 버튼 숨김, 두 계정의 재로그인 없는 부여·회수 반영 PASS. OPERATOR는 회계재무(가상) 1개 조직 범위 유지. 회수 후 버튼/대화/기존 결과가 사라졌고 재부여 후 열면 예시만 있는 빈 대화로 시작했다.
- 실제 조회 PASS: OPERATOR `2025-12-31 기준 회계재무 (가상) 직원 수` →6명, DEVELOPER `2025-12-31 기준 영업 가상 팀1 직원 수` →10명. 실제 기존 조회 감사 정상 기록. 최종 DEVELOPER 회수 후 결과 카드 삭제 및 조직도110% 유지 확인.
- 실제 직접 API 접근: OPERATOR 회수 상태의 GET /api/chatbot/emp-count HTTP403 화면 확인. 익명 POST emp-count/reset은 유효 CSRF 포함 HTTP401(배포 직후). OPERATOR reset 직접 GET의 도구 호출은 제어 세션 오류로 결과 확인이 끊겼으므로 NOT TESTED로 남긴다. 유효 POST/reset 역할별 조합은 자동 테스트 PASS.
- 창 전환/포커스 권한 재확인이 SSE 관찰과 함께 일어났다. 따라서 SSE만의 순수 전달 지연·백그라운드 즉시 반영을 정밀 검증했다고 주장하지 않는다. 로그인 유지 갱신·회수 차단·대화 폐기는 실제 확인했다. 전체 EMP3 상태 초기화 없음은 조직도110%·노드 유지와 기존 Mock 검증으로 확인하며, 통계 조작/픽셀 스크롤 좌표의 실제 정밀 대조는 NOT TESTED다.
- 실제 감사 최종 COUNT1436/MAX1436, 최초1388 대비 +48. 구성: ACCOUNT/PERMISSIONS/SUCCESS8, ACCOUNT/ACCESS/FAILURE1, AUTH/LOGIN/SUCCESS2·FAILURE3, EMP3/READ/SUCCESS30, SECURITY/ACCESS/DENIED4. 이는 검증 구간 전체 증가분이며 모든 로그인 실패를 자동화가 발생시켰다고 단정하지 않는다. 기존 ID<=1388의1388건 존재 확인, 기존 감사 UPDATE/DELETE 실행 없음.
- 권한 감사8건 모두 actor1/SUCCESS: ID1398 target1 G,1414 target6 G,1422 target6 R,1425 target6 G,1426 target6 R,1427 target1 R,1428 target1 G,1436 target1 R. 실제 권한 변경과 감사의 영속 결과를 대조했다. 실제 감사 장애 주입/롤백·동시 경합은 실행하지 않았으며 기존 Mock/JDBC 검증과 구분한다.
- 최종 포트:8088 PID33624,8089 PID30176,8000 PID19656,8001 PID17872. 새8088 정상 유지. Git HEAD64296d7/staged 없음, git diff --check PASS. 이번 후속 단계에서 업무 소스 추가 수정·기존 계산 변경·V1/연구 변경·Python 재시작·git commit/push 없음.
- 알려진 실패는 기존8000의 직원 명단/직원 상세 실행 계약이다. EMP_LIST/UNSUPPORTED+employee_query 누락을 엄격 Java가 거부한다. 인원 수 표현·직접 소속 확인 반복도 기록했다. 정상적인 `직원 수` 질문은 실제 성공했다. 명단/상세까지 전체 정상 완료로 표시하지 않는다.
- 브라우저 제어 세션의 input_required 오류/자동 초기화로 지연이 있었으며, 화면 재확인 후 승인된 변경만 수행했다. 실패한 UI 호출을 근거로 권한 변경 성공을 추정하지 않았고 최종8건/연결0건으로 복원을 확정했다.
- 종료: 이번 적용·검증 범위에서 중단. 다음은 별도 승인 후8000의 실행 코드/연결 계약을8001의 검증된 상태와 맞추는 최소 조치를 검토한다. 이번에8000 재시작/FASTAPI_URL 우회/연구 수정은 하지 않는다.

- 사용자 승인: 013 적용·8088 정상 재시작·빌드·Oracle 읽기 및 필수 감사 INSERT. 추가 승인으로 devil2026(ID1)/test1204(ID6)의 CHATBOT_USE 부여→회수→재부여 검증 및 최초 권한 없음 상태 복원. 기존 EMP3 grant 변경은 제외한다.
- 기존 백업 `ERPMODULEV2_SCOTT_20261215_150119.DMP` 완료는 사용자 제공 기록을 참조하며 재백업하지 않았다. 기존 012는 재적용하지 않고 테이블 존재만 확인했다.
- 실제 Oracle 필수 전제 확인: PERMISSION_ID BY DEFAULT IDENTITY, UK_PERMISSIONS_CODE ENABLED, 기존201~212의 코드12개 일치. 기존 연결9행.
- 013 PL/SQL 원문 블록 실행 후 전후 마스터/연결 전체 대조를 통과해 COMMIT했다. 신규 CHATBOT_USE ID301 1행, 기존 마스터12행/계정 연결9행 그대로, 자동 연결0행. SQL SHA256 `712d20717f6cf8d8cf422a5db119eca85bae3a3a58427f9f0110f8acae6d11bc`.
- 한글 이름의 실제 코드포인트를 별도 읽기로 확인해 정상임을 검증했다. PowerShell에서 Java 출력 일부의 문자 인코딩 표시 차이가 있었으며 DB 명칭을 재수정하지 않았다.
- React build/sync + WAR build PASS. 관련 Java99 PASS/FAIL0/ERROR0/SKIP0. 첫 Gradle 호출 옵션 순서 오류는 빌드 시작 전 실패였고 수정한 호출은 성공했다. 기존 chunk 크기 경고만 유지.
- 실행 중 WAR를 덮어쓰지 않도록 별도 .runtime WAR 빌드, 기존 WAR/프로세스 기록 보존. 실제 기존8088 PID9780의 Java 경로/WAR/runtime ID/경로/정상 종료 스레드를 확인했다. 오래된 process.json PID28724는 종료 대상으로 사용하지 않았다.
- PID9780 정상 종료 후 표준 WAR 적용·새 PID33624 기동·ready/login HTTP200 확인. RunId e18cf6ee557a403f8e495969b18bbe02, 배포 WAR SHA256 `A42B4F5FB5CF605E83956F963A9AFF1D78837EA804CE678175FFD49005E5E16D`. 새 PID/시각으로 관리 기록을 갱신했다.
- 기존8089 PID30176/8000 PID19656/8001 PID17872 유지. .env/Oracle 설정/ddl-auto=none/sql.init=never 유지. 연구/V1 변경 및 Git stage/commit/push 없음.
- 실제 익명 POST /api/chatbot/emp-count 및 /reset은 유효 CSRF 포함 HTTP401 확인. 감사 기준은 COUNT1388/MAX1388, CHATBOT_USE 변경 감사0건. 계정 연결 기준9행은 .runtime/chatbot-use-deploy-20261215/audit-baseline.log에 기록.
- 브라우저 Edge 8088 재조회 후 로그인 화면 확인. 현재 사용자 직접 로그인 대기 중이며 실계정 권한 변경은 아직0건. 이후 첫 미완료 작업은 DEVELOPER 관리 화면/무권한 거부→승인된 두 계정의 사용 권한 수명주기·SSE·감사·최초 상태 복원이다. 이번 진행 기록은 아래의 당시 미적용 기록을 대체하거나 삭제하지 않는다.
- 후속 진행: 사용자의 devil2026 로그인 완료 확인. 기존 EMP3 탭에 CHATBOT_USE 없을 때 버튼 없음, 별도 관리자 탭에 독립 영역/현재 거부 상태 표시 PASS. 승인된 ID1 사용 권한 부여 저장 성공 및 기존 EMP3 탭에 재로그인 없이 버튼 표시 PASS. 조직도7노드 유지, 확대110% 설정. ID6 사용 권한은 아직 변경하지 않았다.
- 실제 질문: `2025-12-31 기준 영업 가상 팀1 인원 수`와 후속 `직접 소속 인원`은 계산 기준 확인을 반복했다. 새 대화의 직원 명단 질문은 요청 실패 안내. 실제 서버 내부 해석 HTTP200 로그와 비교 요청으로 8000의 EMP_LIST/UNSUPPORTED 응답에 employee_query가 없고 8001은 EMP_LIST/ANALYSIS_READY+employee_query를 반환함을 확인했다. Java의 엄격 계약 검증을 완화하지 않았다. 기존8000 응답 계약 차이로 직원 명단 정상 실행은 FAIL, 권한 부여/차단과 구분한다. Python/연구/설정 변경·서버 재시작 없음.
- 기존 표현 `2025-12-31 기준 영업 가상 팀1 직원 수`는 8000 해석에서 EMP_COUNT/ANALYSIS_READY/COUNT/HEADCOUNT 및 누락 없음 확인(해석 API만, 실제 ERP 조회 아님). 이후 UI의 새 대화에서 이 표현으로 실제 조회를 확인할 예정이다.
- 현재 Brave의8088 로그인 화면을 별도 준비했고 test1204 직접 로그인 대기 중이다. **ID1 CHATBOT_USE는 검증 중 부여 상태, ID6은 없음**. 승인된 회수·재부여 검증 및 두 계정 최초 상태 복원이 아직 남았다. 로그인 입력과 충돌하지 않도록 사용자 응답 전 추가 UI 조작을 멈췄다.

## 범위와 적용 상태

- 2026-12-15 사용자 통합 구현 승인 범위. 소스·미적용 SQL·자동 테스트·문서만 변경한다.
- `CHATBOT_USE`는 `PERMISSIONS`/`ACCOUNT_PERMISSION`에 저장하는 사용 권한이다. 유효기간 없음. `E3_ACCESS_GRANT` 및 업무 데이터 접근 권한을 대체하지 않는다.
- DEVELOPER가 자기 자신/다른 DEVELOPER/OPERATOR를 관리한다. USER는 연결 행이 있어도 사용/관리 불가. DEVELOPER 자동 허용 없음. 사용 권한이 없어도 DEVELOPER의 관리 API 접근은 가능하다.
- 기존 EMP3 grant 관리 미커밋 변경·기존 백업/검토 사본을 보존했다. V1/연구 저장소·계산식·학습자료 변경 없음.
- Oracle 접속·실제 감사/권한 쓰기·SQL 적용·서버 조작·WAR 배포·Git stage/commit/push 없음. HEAD `64296d7231f566648120c1e9f86be501ee8dd21b` 유지.

## 관리 계약

- `GET /api/admin/accounts/{id}/chatbot-permission`
- 응답: `{accountId, enabled, revision, configured}`. 마스터 미적용이면 configured=false, 기본 거부.
- `PUT` 같은 경로, JSON `{enabled: boolean, revision: 64자리 SHA-256, requestId: UUID}`. 응답은 변경 후 현재 상태. CSRF 필요.
- 403: 관리 역할/대상 자격 없음. 409: 오래된 revision/요청 ID 충돌/중복 키. 503: 마스터 미적용/권한·감사 저장소 장애.
- actor/target 계정 ID 순서로 기존 PESSIMISTIC_WRITE 잠금을 요청하고 활성·승인 상태와 최신 DB 역할을 재검사한다. 같은 계정 관리도 같은 검증을 적용한다.
- 중복 부여/회수는 연결을 중복 생성하지 않는다. no-op도 감사 영수증을 남긴다. 같은 요청 ID 재전송은 당시 변경을 재실행하지 않고 현재 상태를 돌려준다. 오래된 부여 재전송이 나중 회수를 뒤집지 않는다.
- 기존 12개 권한 replace는 해당 12개 코드만 변경하며 CHATBOT_USE를 보존한다. 기존 편집 응답은 12개만 포함한다. 강등 시 사용 권한도 같은 트랜잭션에서 감사 후 제거하며 승급으로 복원하지 않는다.

## 서버 인가·대화 무효화

- SecurityConfig의 `/api/chatbot/**` URL 조건: 역할 D/O + 새 필터의 최신 DB 검사 완료. 필터가 없거나 사용 권한 확인에 실패하면 거부한다.
- 실제 Controller 직접 호출/질문 시작/처리 경로/reset/결과 반환 직전에도 ChatbotUsePolicy를 검사한다. 기존 Emp3Policy의 조직·기간·정보별 권한 검사와 필수 조회 감사는 그대로다. Python 결과로 권한을 만들지 않는다.
- 단일 SQL 스냅샷의 최신 역할·마스터/연결 ID·대상 계정의 CHATBOT_USE 감사 변경 건수로 revision을 계산한다. 세션의 이전 권한 authority만으로 허용하지 않는다.
- 서버 메모리의 챗봇 세션만 추적한다. commit 후 `I01_COUNT`/사용 revision만 제거한다. 로그인과 EMP3 workspace 속성은 유지한다. 변경 알림 누락 시 다음 요청에서 revision 차이를 거부한다.
- 사용 revision 없는 기존 대화도 인수하지 않는다. 회수 후 재부여는 새 연결/revision이며 과거 문맥 재사용을 거부한다.
- 권한 변경/DB 확인 실패는 고정 응답 코드 `CHATBOT_ACCESS_INVALIDATED`(409/503)로 클라이언트의 과거 카드도 제거한다. 일반 업무/Python 오류의 이전 정상 결과 보존은 유지한다.

## 감사·SSE

- 기존 `ERP_AUDIT_LOG`만 사용. Domain ACCOUNT / Action PERMISSIONS, 실행/대상 ID, UUID event/request ID, UTC 시각, SUCCESS/NONE, bounded SUMMARY를 기록한다.
- SUMMARY 계약: `CHATBOT_USE|G 또는 R|변경 전 연결 ID 또는 -|변경 후 ID 또는 -|요청 의미 SHA-256`. before=after이면 no-op이다. 128자 이내이며 질문/직원정보/토큰/비밀번호를 넣지 않는다.
- ChatbotPermissionAudit는 호출자 트랜잭션 MANDATORY, 관리 Service와 같은 JdbcTemplate. 기존 AuditStore의 REQUIRES_NEW 의미를 변경하지 않았다. EMP3 grant 전용 감사 상세 테이블에 혼합하지 않는다.
- 감사 실패는 연결 변경 롤백, 연결 변경 실패는 성공 감사 없음. no-op 영수증도 같은 트랜잭션이다.
- AFTER_COMMIT에 챗봇 세션 무효화 및 기존 PermissionEvents.Changed → permissions-changed SSE를 사용한다. 전송 장애가 commit된 변경을 취소하는 구조로 만들지 않았다.

## React와 기존 화면 유지

- 기존 AccountPermissions에 독립 ChatbotPermission 영역. D/O 대상, 현재 상태·저장·중복 클릭 차단·409 재조회·미적용/403 안내·불확실한 결과 재시도 ID 보존.
- `/api/auth/me`에 chatbotAllowed/chatbotRevision 추가. 최신 사용 권한만 별도 조회하며 그 조회 실패는 챗봇 false로 반환하여 전체 EMP3 인증 응답을 실패시키지 않는다.
- App은 역할 D/O AND 서버 chatbotAllowed AND 확인 완료일 때만 챗봇을 제공한다.
- 기존 authState permissions-changed/재연결/연결 오류 때 챗봇만 먼저 제거하고 사용자 상태를 재조회한다. 재부여는 챗봇 child key의 revision을 바꾼다.
- Emp3 부모 key, 조직도·참조·평가 key/상태와 context 로딩 의존성은 사용 권한 변경에 연결하지 않았다. 기존 챗봇 dispose가 진행 요청 abort/늦은 응답 폐기를 담당한다.
- 조직도/참조 객체·평가 child identity 및 추가 context 조회 없음은 Mock 검증했다. 실제 브라우저 픽셀 스크롤·도움말/가중치 조작은 NOT TESTED이며 상태 초기화 코드를 추가하지 않았다.

## 미적용 마이그레이션

- `db/migrations/013_chatbot_use.sql`만 작성. 새 테이블/컬럼 없음. 계정 자동 부여 없음.
- Permission.java의 IDENTITY 정의 기준이며 실제 Oracle 스키마 생성 규칙은 NOT TESTED다. 213 등 고정 ID를 가정하지 않는다.
- USER_TAB_IDENTITY_COLS/단일 코드 UNIQUE/기존 201~212의 12개 코드 사전 검사 후 ID를 생략해 삽입한다. 불일치 시 중단한다. 기존 동일 행은 보존하고 다른 기존 행을 덮어쓰지 않는다.
- 실행 전후 마스터/계정 연결 대조 SQL, commit 전 rollback, commit 후 이 실행에서 생성한 마스터이며 연결 0건일 때만 별도 승인 후 정확한 행을 복구하는 절차를 주석으로 제공한다. 자동 COMMIT/복구 DELETE 없음.
- 승인된 실행 전에 실제 스키마/ID 생성기 상태·제약·백업·기존 행을 확인해야 한다. 생성기가 기존 ID와 충돌하면 실패 후 중단하며 임의 보정하지 않는다.

## 수정 파일

서버 신규:

- src/main/java/jin/boot/erp/security/ChatbotPermissionAdminController.java
- src/main/java/jin/boot/erp/security/ChatbotPermissionAdminService.java
- src/main/java/jin/boot/erp/security/ChatbotPermissionAudit.java
- src/main/java/jin/boot/erp/security/ChatbotSessions.java
- src/main/java/jin/boot/erp/security/ChatbotUseEvents.java
- src/main/java/jin/boot/erp/security/ChatbotUseFilter.java
- src/main/java/jin/boot/erp/security/ChatbotUsePolicy.java

서버 수정:

- src/main/java/jin/boot/erp/security/AccountPermissionAdminService.java
- src/main/java/jin/boot/erp/security/CurrentUserController.java
- src/main/java/jin/boot/erp/security/CustomUserDetailsService.java
- src/main/java/jin/boot/erp/security/SecurityConfig.java
- src/main/java/jin/boot/erp/security/UserAccountAdminService.java
- src/main/java/jin/boot/erp/emp3/EmpCountChatbot.java

화면 신규/수정:

- front/src/admin/ChatbotPermission.jsx (신규)
- front/src/api/chatbotPermissionAdminApi.js (신규)
- front/src/admin/AccountPermissions.jsx
- front/src/api/authState.js
- front/src/App.jsx
- front/src/emp3/Emp3.jsx
- front/src/emp3/countConversation.js

테스트:

- src/test/java/jin/boot/erp/security/ChatbotPermissionTest.java (신규)
- src/test/java/jin/boot/erp/security/ChatbotAuditConnectionTest.java (신규)
- src/test/java/jin/boot/erp/AccountPermissionSecurityTest.java
- src/test/java/jin/boot/erp/PermissionAdminTest.java
- src/test/java/jin/boot/erp/emp3/EmpCountChatbotTest.java
- src/test/java/jin/boot/erp/EmpCountSecurityIntegrationTest.java (새 사용 권한을 명시한 fixture만 수정, 실제 실행 NOT TESTED)
- front/src/chatbot-permission.test.cjs (신규)
- front/src/admin-permissions.test.cjs
- front/src/emp3-state.test.cjs
- front/src/emp3/countConversation.test.cjs

SQL/문서:

- db/migrations/013_chatbot_use.sql (신규)
- docs/STATUS.md (기존 기록 유지하며 추가)
- 본 CHECKPOINT.md (신규)

## 자동 검증

- Java 최종 161 PASS / FAIL0 / ERROR0 / SKIP0. 마지막 변경 관련 ChatbotPermissionTest20 및 EmpCountChatbotTest41 재검증, 영향 없는 기존100 PASS 결과를 재사용했다. Oracle 없는 Mockito 저장소+실제 Security/Controller/트랜잭션 proxy와 실제 JdbcTemplate/DataSourceTransactionManager+모의 JDBC Connection을 사용한다.
- React 97 PASS / FAIL0 / SKIP0. 실제 JSX를 Vite 변환한 VM/hook harness 및 기존 대화 상태 테스트이며 실제 브라우저 검증과 구분한다.
- 중간 실패는 기존 정책 가정(Developer 저장소 무조회/reset 시 이전 대화 보존), 신규 테스트 body 형식 오류였다. 새 정책/기존 계약에 맞춰 수정했고 기존 테스트 삭제·인가 기대값 완화 없음.
- Java 실행: gradlew.bat test, 정확한 클래스 --tests 지정, -x buildReact -x syncReact -x processResources --console=plain. 전체 테스트/React 정적 자원 빌드/WAR 작업 없음.
- 최종 Java 대상: ChatbotPermissionTest, ChatbotAuditConnectionTest, EmpCountChatbotTest, PermissionAdminTest, AccountPermissionSecurityTest, SseRegressionTest, SseResilienceTest, UserReadPolicyStoreTest, Emp3AccessGrantAdminTest, Emp3GrantTransactionConnectionTest, Emp3PolicyUnitTest, Emp3EmployeeReportTest, Emp3AuditTest, Emp3EventsTest.
- React 대상: chatbot-permission, admin-permissions, emp3-state, emp3/countChatbot, emp3/countConversation, emp3-grant-admin, live-permissions, role-ui, user-account-ui, emp3-ui의 test.cjs 10개.

| 요구 | 검증 근거 | 상태 |
|---|---|---|
| D/O grant 유무, USER grant 보유 거부 | usageMatrix / 실제 emp-count+reset URL 조합 | PASS(Mock) |
| 직접 호출/반환 직전 회수·재부여 | EmpCountChatbotTest 신규 보안 4개 | PASS(Mock) |
| 부여·회수 UI, 로그인 유지 갱신 | chatbot-permission / live-permissions / 기존 SSE | PASS(Mock) |
| 회수 후 재부여·알림 누락·기존 무표식 대화 | ChatbotPermissionTest, countConversation | PASS(Mock) |
| 12개 replace 보존/강등·승급 미복원 | PermissionAdminTest | PASS(Mock) |
| 중복 요청/오래된 revision/역할 재검사 | ChatbotPermissionTest | PASS(Mock) |
| 감사 실패 롤백·단일 연결 | ChatbotPermissionTest / ChatbotAuditConnectionTest | PASS(Mock JDBC) |
| DB 장애 기본 거부 | ChatbotPermissionTest / countConversation | PASS(Mock) |
| 회계부만 허용·다른 부서/기간 차단 | EmpCountChatbotTest / 기존 Policy·보고서 회귀 | PASS(Mock) |
| 기존 EMP3 유지·조직도/참조/평가 identity | emp3-state / emp3-ui | PASS(Mock) |
| 실제 스크롤·실계정·Oracle·브라우저 | 실행하지 않음 | NOT TESTED |

## 보장 범위·남은 위험·다음 승인

- 시작과 최종 검사 사이 회수/재부여는 revision 비교로 결과를 폐기한다. 최종 검사 직후 DB commit과 HTTP 전송 사이의 경쟁까지 절대 무지연 차단한다고 주장하지 않는다. SSE 도착 시 클라이언트가 취소/폐기하며 다음 요청은 최신 DB 검사로 차단한다.
- 단일 JVM 세션 추적이 즉시 삭제를 담당한다. 다중 인스턴스에서 직접 삭제 이벤트 공유는 별도 검증 대상이지만 각 요청의 DB revision 검사는 공통 적용된다.
- 실제 Oracle row lock·JPA/JDBC 동일 트랜잭션 참여·DDL/실행 계획·감사 COUNT 비용·실제 네트워크 SSE는 미검증이다. 계정별 감사 집계 비용은 적용 전 점검한다. 무단 인덱스/스키마 변경 없음.
- 기존 계정에 자동 부여하지 않으므로 적용 직후 D/O 모두 기본 거부된다. DEVELOPER 관리 API에서 별도 명시 부여 후 사용한다.
- 다음은 별도 승인 후 실제 스키마/백업 확인 → SQL 적용 → 승인된 서버 빌드·적용 → 승인된 계정 부여/회수·Oracle 감사/동시성·실브라우저 검증 순서다. 실제 업무 데이터·기존 감사 삭제는 포함하지 않는다.
- 이번 단계 종료 후 사용자 승인 없이 위 운영 작업을 시작하지 않는다.
