# 재사용 모듈 후보

## 2026-12-14 자연어 직원·부서 조회 접점

Emp3EmployeeReport.reportWindow는 기존 보고의 조회 기간만 전달하고 analysis는 기존 Emp3Analysis.report를 기간별 호출해 직원 추세/조직·모델별 연구 통계를 제공한다. 계산식 재작성 없이 기존 Policy/직원 행 필터/Audit/원천·설정 버전 확인을 사용한다. EmpCountChatbot의 서버 확정 ID·기간 문맥과 기존 React 메시지 이력/무효화를 재사용한다. 2026-12-14 8089 적용 및 지정 브라우저 시나리오 검증을 완료했다. 기획실 관련 조회는 실제 경영기획 (가상)으로 대체 검증했으며, 실제 제한 계정·기간 권한·권한 회수·감사 장애·동명이인·전체 HTTP 정밀 계측은 미검증이다. 상세 결과와 제한은 체크포인트 3단계를 따른다.

## 2026-12-14 직원 종합 보고 조합

emp3/Emp3EmployeeReport.java는 기존 Workspace·Service의 인가 조회/직원 조건 페이지, Analysis의 정확한 Decimal 직렬화, Evaluation의 preview, Insights의 contributionTrace를 조합한다. 기존 Entity/Repository·계산 엔진을 복제하지 않는다. EmpCountChatbot의 기존 세션/후보/revision·감사 경계를 통해서만 직원 보고에 연결하며 프런트의 메시지별 결과 이력/보안 무효화를 재사용한다. 범위·상한·실제 검증/8089 실행 및 감사 INSERT 승인은 [직원 보고 체크포인트](ERPModuleV2/stage-employee-report-2026-12-14/CHECKPOINT.md)에 기록했다.

## 2026-12-06 오프라인 EMP3 연구 모듈

python/emp3_lab은 실제 재사용 가능한 신규 Python 모듈이다. 목적은 합성 기업/인사/시간/원가/성과/평가 생성, CSV 무결성/재현 검증, 허용된 Decimal 평가식/민감도 비교다. 의존성은 Python3.12 표준 라이브러리·로컬 metrics.json/schema.py뿐이며 DB/네트워크/키가 없다. 목적/명령/범위는 [모듈 README](../python/emp3_lab/README.md), DB 설계는 [DATABASE](emp3/DATABASE.md), 결과/설정은 [EXPERIMENTS](emp3/EXPERIMENTS.md)다. 사용법은 python 디렉터리에서 `python -m emp3_lab generate|validate|experiment`다. 기존 FastAPI와 분리되어 있고 자동 로딩/Oracle 적재/운영 HR 서비스를 제공하지 않는다.

검증은 emp3_lab/tests의 정상/부정/재현/8유형·정밀도/단위·0/결측·기여 보존 테스트, sample/full-validation.json·reproducibility.json·실험 manifest를 따른다. 실제 DB가 필요한 단계는9-11 이후이며 이번에 제안된28테이블을 생성했다고 해석하지 않는다.

EMP3 9-1~9-7은 설계 후보이며 구현된 새 모듈이 아니다. 실제 기존 구조·개선 영향은 [EMP3_DESIGN](EMP3_DESIGN.md), 사전 챗봇 경계는 [AI_CHATBOT_DESIGN](AI_CHATBOT_DESIGN.md)을 따른다. Security/LatestPermissionFilter·SSE 재조회/정리·AuditTrail/외부 Python 실행 및 기간 검증은 재사용 후보지만 EMP3의 행/필드 인가·감사 READ/EXPORT/EMP3/AI enum은 추가 설계/검증이 필요하다. 기존 USER/DEVELOPER 조회 권한이나 EMP2 정수 상한을 인사·급여 전체에 그대로 적용하지 않는다. Entity/Repository/Service 중복/실제 분리는 이번에 하지 않는다.

현재는 기존 패키지와 파일을 유지한 후보 목록이며 독립 라이브러리나 실제 분리 완료를 의미하지 않는다. 신규 기능 전에 이 목록과 실제 코드를 확인한다. 기본 사용법은 기존 Controller → Service → Repository 흐름 및 React 화면 → api 계층을 재사용하는 것이다. 호스트 프로젝트의 URL·패키지·환경값 차이만 최소 수정한다.

공통 의존성: Java 21, Boot MVC/JPA/Security/Thymeleaf, Oracle JDBC, React/Axios/Bootstrap. 공통 설정: README의 DB_* 및 SERVER_PORT. 기존 DB·시퀀스·권한을 먼저 읽기 전용으로 확인하고 자동 생성하지 않는다.

| 후보/목적 | 구현 위치 | 의존성·필요 DB | 사용·재사용 조건 | 검증 위치 |
| --- | --- | --- | --- | --- |
| 설정/실행 관리 | 루트 *.bat, scripts/Project*.ps1, OracleProbe.java, config/RequiredEnvironment.java, ManagedShutdown.java | Windows PowerShell 5.1, JDK21/Node/Gradle, 기존 Oracle. 별도 테이블 없음 | 루트 상대 경로, .env Java properties, 런타임 상태 ACL. Gradle rootProject.name/WAR명 변경 시 스크립트 확인 | RequiredEnvironmentTest, ManagedShutdownTest, 단계2 스크립트 검증 |
| 가입·비밀번호 검증 | security/Registration{Controller,Service,Policy,PendingStore}.java, front/src/auth/Register.jsx, registrationPolicy.js, api/registrationApi.js | ACCOUNT, ACCOUNT_SEQ, REGISTRATION_PENDING 컬럼·USERNAME 유일 제약 | 승인 대기 USER 강제, 권한 입력 무시, BCrypt, CSRF·중복경합 처리 유지 | RegistrationWorkflowTest, RegistrationPendingStoreTest, registration-ui.test.cjs |
| 로그인·로그아웃·BCrypt | security/SecurityConfig.java, CustomUserDetailsService.java, LoginController.java, templates/login.html | ACCOUNT, Spring Security, BCrypt | 기존 formLogin/CSRF/세션 정책 사용. DB 초기화 Runner는 일반 재사용 경로에서 비활성화 | AccountSecurityTest, SecurityIntegrationTest, login-remember.test.cjs |
| Remember-Me·최신 권한 | SecurityConfig.java, LatestPermissionFilter.java, CustomUserDetailsService.java | ACCOUNT/ACCOUNT_PERMISSION/PERMISSIONS | 토큰 기반 Remember-Me, 매 요청 최신 권한 확인, ERP_REMEMBER_ME_KEY는 선택 외부 설정(미설정 시 실행별 임의 키) | SecurityIntegrationTest, PermissionAdminTest, RoleAuthorizationTest |
| 가입 승인 | RegistrationService.java, RegistrationPendingStore.java, front/src/admin/AccountApprovals.jsx | ACCOUNT.REGISTRATION_PENDING/ENABLED | DEVELOPER·CSRF·승인 대상 검증·커밋 후 알림 | RegistrationWorkflowTest, registration-ui.test.cjs |
| 역할·12세부 권한 | AccountPermissionAdmin{Controller,Service}.java, UserAccountAdmin{Controller,Service}.java, UserReadPolicyStore.java, front/src/admin | ACCOUNT/ACCOUNT_PERMISSION/PERMISSIONS, READ_POLICY_MANAGED | USER/OPERATOR/DEVELOPER, 조회 설정·승급/강등·쓰기 회수·최신 세션 정책 유지 | PermissionAdminTest, RoleAuthorizationTest, AccountPermissionSecurityTest, role/admin/user UI tests |
| SSE·관리자 알림 | PermissionEvents.java, PermissionEventsController.java, front/src/api/authState.js, approvalNotifications.js, permissionNavigation.js | 인증/세션, 업무 트랜잭션 커밋 이벤트 | 초기 인증과 종료 async 재디스패치 구분, 연결 정리·재연결·대상별 이벤트 보존 | SseRegressionTest, SseHttpIntegrationTest, PermissionAdminTest, live-permissions.test.cjs |
| 공통 UI·검증 | front/src/Fields.jsx, validation.js, auth/PasswordField.jsx, App.css, authorization.js, templates/common/navigation.html | React/Bootstrap, API 세션·CSRF | 서버 검증을 대체하지 않고 입력/blur/저장 UX 재사용. DB 비밀정보 프런트 전달 금지 | validation.test.js, Dept.test.cjs, management.test.cjs 및 UI tests |
| DEPT·EMP 업무 조회/CRUD | controller/*RestController.java, service/{Dept,Emp}Service.java, repository·entity, front/src/dept·emp·api | DEPT, EMP 및 FK/컬럼 제약 | 기존 Entity/Service 재사용, DTO/검증·제약 오류 처리·세부 권한 유지 | Dept/Emp Service·REST·ReadIntegration tests |
| 점수·통계·CSV | Emp2Service.java, Emp2Csv.java, ScoreQuery.java, Emp2RestController.java, front/src/emp2·api/emp2Api.js | EMP2, EMP2_SEQ | 기간/정렬/BigDecimal/반올림/CSV 원자성·중복·인코딩 유지. 쓰기 Mock 검증 우선 | Emp2CsvTest, CsvTransactionTest, Emp2StatisticsTest, ScoreRestTest, ManagementReactIntegrationTest |

경로의 Java 접두사는 `src/main/java/jin/boot/erp`, 테스트는 `src/test/java/jin/boot/erp`다. 실제 DB 매핑은 entity 및 Store의 조회 SQL이 기준이다. 과거 원본 업무의 구체 규칙은 [기능 대응표](react-feature-map.md), 환경/보존은 PROJECT_CONTEXT를 확인한다.

## 5단계 상세 설계와 재사용 상태

2026-12-04 [MODULE_REUSE_DESIGN.md](MODULE_REUSE_DESIGN.md)에 경계·현재 결합·호스트 설정·DB 계약·이식 순서·검증 방법을 설계했다. 위 표는 기존 파일 색인으로 재사용하고 상세 설계를 중복 복제하지 않는다. 실제 모듈 분리/패키지 이동·신규 테이블 생성은 수행하지 않았다.

- 실행/설정은 프로젝트 루트/WAR명/JDBC probe 계약을 함께 이식한다. 전역 공통 런처로 포장하지 않는다.
- 계정/권한/승인은 현재 PermissionEvents의 중첩 이벤트와 SecurityConfig의 SSE 정리에 직접 의존한다. 최초 재사용은 결합 묶음 단위로 하며 SSE 파일만 분리 복사하지 않는다.
- 프런트 공통 코드는 전역 Axios interceptor 1회 초기화, authState cleanup, 공통 메뉴 selector·이벤트명 계약을 함께 확인한다.
- 업무 Entity/Repository/Service는 도메인별 계약을 유지하며 범용 CRUD 추상화를 새로 만들지 않는다.
- 6~8단계는 아래 구현을 추가했다. 실제 패키지 분리 없이 기존 서비스·인증·SSE·기간 검증·권한을 재사용한다. 범위/완료 조건은 [ROADMAP](ROADMAP.md), 실제 검증은 단계 기록을 따른다.

## 2026-12-05 추가 구현

| 모듈/목적 | 위치·의존성 | 사용·DB·설정·테스트 |
| --- | --- | --- |
| 최소 감사 기록/관리자 조회 | audit/*.java, 기존 업무/계정 Service 명시적 hook, SecurityConfig, front/src/admin/AuditLog.jsx·api/auditApi.js | JdbcTemplate·트랜잭션, 신규 ERP_AUDIT_LOG/ERP_AUDIT_LOG_SEQ만 필요. db/migrations/006_audit_log.sql은 별도 승인 수동 적용. erp.audit.enabled 기본true. typed enum·ID·건수만 기록, 본문/이름/비밀값 제외. AuditTrailTest/AuditHooksTest/AuditReadIntegrationTest·audit-ui 테스트 |
| SSE 송신/재동기화 | 기존 security/PermissionEvents.java, api/authState.js/authApi.js | 기존 인증/세션 결합 유지. 송신4개·대기128·연결당 병합, 최신 권한 재조회. 새 DB/브로커 없음. SseResilienceTest·기존 SSE HTTP/권한·live-permissions 테스트 |
| Java 분석 경계 | analytics/*.java, Emp2Service.validateRange, SecurityConfig, emp2/DistributionPanel.jsx·api/analyticsApi.js | EMP2 SELECT 전용, EMP2_READ, ANALYTICS 활성 설정은 README 참조. Python 실패는 업무 기능과 격리. AnalyticsClient/Service/ReadIntegrationTest, opt-in AnalyticsPythonIntegrationTest·analytics-ui 테스트 |
| 내부 분포 계산/실행 관리 | python/app, requirements.lock, scripts/Analytics.ps1, 기존 Project*.ps1 | Python3.12·FastAPI/Uvicorn, 별도 DB 없음. loopback·내부 키·최소 환경·별도 실행 ID/PID. 목적/계약/테스트는 python/README.md. Python unittest·Test-AnalyticsScripts.ps1, .venv/키/실행 로그 업로드 금지 |

## 9-11~9-12 재사용/추가 모듈

- Java emp3/*.java: JdbcTemplate·기존 Security/CSRF·트랜잭션을 재사용하는 조직/인사·보수/원가/성과/귀속·모델/평가 버전/계산/행·필드·기간 인가·안전 조회/사전. 필요 DB는 승인된 E3_28테이블 및 기존 ACCOUNT SELECT. 설정/실제 사용/권한 분리는 [IMPLEMENTATION](emp3/IMPLEMENTATION.md). 기존12개 권한과 DEVELOPER를 HR로 해석하지 않는다. 테스트는 emp3/*Test, Emp3HttpIntegrationTest, Emp3AuthorizedHttpIntegrationTest 및 기존 전체 회귀다.
- scripts/Emp3Schema.java·Emp3-Oracle.ps1·New-Emp3Rehearsal.ps1: 기존 Project.Common의 환경/JDK/JDBC/ACL 재사용. 새 스키마 리허설·명시 수동 DDL/트랜잭션 적재·복구/왕복·기존6테이블 암호화 백업/보존·메타데이터 검사. 자동 앱 초기화가 아니며 현재 적용된 환경에 create/load를 반복하지 않는다.
- python/emp3_lab/oracle_plan.py: 기존 스키마/합성 manifest를 재사용한28개 typed/hash load plan, DB 접속 없음. java_vectors.py: 변경하지 않은 Python 식/원장으로 Java 동등성 자료를 결정적으로 출력. 목적/명령은 IMPLEMENTATION, 신규 단위 검증은 test_oracle_plan.py. 기존 생성/8백만 의미 검증은 동일 원천 hash로 재사용한다.

## 2026-12-06 EMP3 9-13~9-14

React17업무 구분/두 조직도·현재/과거시점·공통 테마와既存 API를 연결하고 서버 행/필드/기간·민감 조회 fail-closed 감사·기존 SSE 무효화를 통합했다. 상세 사용/재사용 의존성과 권한·테스트 경계는 [EMP3 UI 및 보안](emp3/UI_SECURITY.md)을 기준으로 한다. `/Emp3View`는 인증 화면이며 HR 권한을 자동 부여하지 않는다. 테스트 전용 신원은 WAR에 포함하지 않는다. 기존 DB 객체/실제 계정/V1 변경 없음.9-15 이후 미착수.

## 9-15~9-16 재사용 접점

| 목적/위치 | 의존성·사용법·DB/설정 | 검증 |
|---|---|---|
|Emp3Analysis.java·EvaluationPanel.jsx·emp3Api.js:권한별 연구 보고/비교·추세/경제 시각화|기존 Emp3Service scoped list/Emp3EvaluationService/Emp3Calculator·정밀 Decimal·Audit·Bootstrap ProgressBar·기존 테마/SSE. 승인된 E3_28테이블 SELECT만,추가DDL/라이브러리 없음. GET analysis 계약은 UI_SECURITY,외부 설정/새 모델 버전은 IMPLEMENTATION|Emp3AnalysisTest·Emp3ReadContractIntegrationTest·emp3-ui.test.cjs·실제 브라우저|
|scripts/Emp3-Preview.ps1·테스트 Emp3UiServer:읽기 전용 합성 화면 실행/정상 종료|Project.Common/JDK/Gradle·기존 리허설 보호 자격정보·메모리 신원/권한/감사. 업무 쓰기405·쓰기UI숨김,loopback18089. 테스트 클래스는 WAR 제외. 생성/적재/실계정 변경 없음. USER_GUIDE에 시작/종료|실제 Start/Stop·권한별 화면·Emp3PreviewSafetyTest·WAR 제외 검사|

AI 연계는 AI_CHATBOT_DESIGN의 기존4모듈 API/키·단위/사전/용어·계산/권한/관계 문서만 준비했다. registry/챗봇/외부 전송은 구현하지 않았다.

## 9-17 추가 재사용 접점

| 목적/위치 | 사용법·의존성·DB·설정·검증 |
| --- | --- |
| 공통 설명 `front/src/common/Explanation.jsx` | React/기존 react-bootstrap Modal. term 설명 descriptor와 이미 인가한 actual 노드를 분리 전달. DB/새 환경설정 없음. 60항목/8모델 descriptor는 `front/src/emp3/explanations.json`,버전emp3-help-v1. 프런트 테스트/다크·라이트 실제 검증 |
| 업무 표시 `front/src/emp3/presentation.js`, `BusinessTable.jsx` | 이미 인가한 refs에서 이름 해결·원본 ID 일반 fallback 금지. 관리 상세는 서버 inspect 필요. API는 기존 emp3Api.js. ID/0/403·경합 프런트 검증 |
| 읽기 분석 `src/main/java/jin/boot/erp/emp3/Emp3Insights.java` | 기존 service/policy/audit/workspace/evaluation/analysis/Calculator/Contribution 주입. 28개 E3_ 기존 구조 SELECT만. 상세 인가·단일 관측·기여 원장·맨파워·가중치 민감도, 기존 연구 설정 사용. Insights/ReadContract/PreviewSafety 및 회귀 검증 |

설명은 업무 용어/수학 예시를 재사용하되 실제 데이터는 항상 서버 행·필드·기간 인가 후 주입한다. 정적 JSON에 급여/평가 실데이터를 넣지 않는다. 별도 라이브러리·실제 모듈 분리 없음.

## 9-18 미리보기 실행 재사용

루트 preview-local/lan/stop.bat → `scripts/Emp3-Preview.Entry.ps1`(포트선택/UAC/관리 실행 탐색) → 기존 `Emp3-Preview.ps1`(Project.Common 외부 설정·리허설·Gradle test classpath·UUID ManagedShutdown) 흐름이다. `Emp3-Preview.Network.ps1`은 Private 인터페이스/서브넷·임시 방화벽 정책만 분리한다. DB 구조/설정 생성 없이 기존 E3_ 리허설 SELECT만 사용한다. 네트워크 모의 검증은 `scripts/tests/Test-Emp3PreviewNetwork.ps1`, Java 가드는 Emp3PreviewSafetyTest, 실제 검증은9-18 기록을 따른다. 새 라이브러리/운영 프로필·실제 모듈 분리 없음.

## 9-19 상태 유지 재사용

`front/src/emp3/accessState.js`는 context 권한 메타데이터의 안정 비교만 담당한다. 기존 Emp3Events/RevisionSource의 불투명 지문을 재사용하고 새 권한 저장소/DB 객체를 만들지 않는다. `watchCurrentUser`의 preserveVerified는 EMP3만 opt-in,기존 타 업무 기본값은 유지한다. 테스트는 emp3-state.test.cjs(반복 타이머/transport/동일권한/지문변경/늦은 응답/401)·기존 live-permissions 및 실제 Local/LAN 대기를 따른다. [그래프 현황](emp3/GRAPH_STATUS.md)은 개발 완료 주장과 재사용 후보를 구분한다.

## 9-20 공통 도움말 재사용 갱신

Explanation은 EMP3 전용 모양을 없애고 EMP2 분포 설명까지 같은 B형으로 사용한다. 사용 계약/테마/접근성은 [COMMON_UI](COMMON_UI.md). 위치 `front/src/common/Explanation.jsx`, `help.css`; descriptor/actual/children 유지, 별도 API/DB 없음. 정적 적용17곳·고유 내용78단위, 숫자 상세2곳은 기존 흐름에 공통색/실선만 적용. 보존/제외 목록은 [이번 기록](ERPModuleV2/stage9-20-2026-12-07/검증보고서.md)을 따른다.

## 10-1 통합 챗봇 설계상 재사용(구현 아님)

기존인증/LatestPermissionFilter·SSE/권한UI,AuditStore/Emp3Audit,Dept/Emp/Emp2Service,EMP3 Workspace/Service/Evaluation/Analysis/Insights/Calculator,AnalyticsClient/Python 내부분포,기존테마·표/막대·Explanation을재사용한다. 위치/의존성/DB/설정/테스트는위의기존항목이원본이며재복제하지않는다. 정확한19후보별입력/출력/단위/민감분류/한도/소스와사전구조는 [TOOL_CONTRACT_DESIGN](chatbot/TOOL_CONTRACT_DESIGN.md),계약별연결은 [ARCHITECTURE](chatbot/ARCHITECTURE.md)를따른다.

새NLU/registry/챗봇모듈·실행설정·DB는아직없다. 기존URL읽기정책이private SecurityConfig 메서드에있어Service직접호출인가연결은후속필수,EMP금액제거·레거시조회상한·챗봇감사저장매핑도활성화전검증조건이다. 합성계약/부정권한/기존계산동등성·성능계획은후속용이며이번에실행완료로표시하지않는다。

## I01 EMP_COUNT 최소 연결 접점(2026-12-10 진행)

기존 analytics.AnalyticsClient의loopback/내부키/본문상한/timeout과python/app/main.py 인증을재사용한다. 새emp3.EmpCountChatbot은기존Emp3Service.policy/list·Emp3Workspace.chart/Emp3Audit만호출하고신규집계SQL/인가서비스를만들지않는다. 연구erp_interpret.py는기존저장모델/Nlu/Dialogue를재사용하는stdin/stdout해석어댑터이며DB/직원응답을받지않는다. 실행은외부ERP_CHATBOT_ENABLED/ERP_CHATBOT_RESEARCH_ROOT/ERP_CHATBOT_PYTHON설정opt-in, 기존Python환경과모델환경을분리한다. 상세계약/검증상태는I01체크포인트에서진행결과를구분한다.
