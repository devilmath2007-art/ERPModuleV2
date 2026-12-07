# 5단계 — 공통 모듈 재사용 구조 설계

2026-12-05 적용 메모: 6~8단계는 단일 WAR·명시적 접점 원칙으로 구현했다. audit/analytics 패키지와 내부 python/ 서비스를 추가했으며 기존 업무 Entity/Repository/Service를 분리·중복 생성하지 않았다. 현재 구현 위치/의존성/테스트는 MODULE_CATALOG, 단계별 실행 결과는 STATUS와6~8단계 기록을 따른다. 아래5단계 당시 설계/제약 이력은 보존한다.

설계일: 2026-12-04. 기준 소스: main `2eac2c0`. 이 문서는 현재 단일 Gradle/WAR·Vite 구조를 유지한 논리적 경계와 이식 계약이다. 독립 라이브러리·Gradle 하위 프로젝트·패키지 이동·새 인터페이스를 구현한 상태가 아니다. 파일별 후보/테스트는 [MODULE_CATALOG](MODULE_CATALOG.md), 후속 개발은 [ROADMAP](ROADMAP.md)을 따른다.

## 1. 조사 결과와 선택

기존 Controller → Service → Repository/Store 계층과 React 화면 → api 분리를 그대로 재사용한다. 공통화를 이유로 Generic CRUD, 공통 BaseEntity, 별도 인증 서버, 새 저장소 추상화·DTO 계층을 일괄 추가하지 않는다. 필요한 기능 단위 파일 묶음과 필수 의존성만 선별 이식한다.

인증·권한·SSE는 현재 서로 결합되어 있다. RegistrationService·AccountPermissionAdminService·UserAccountAdminService는 PermissionEvents의 중첩 이벤트를 발행한다. SecurityConfig도 SSE 완료 디스패치·로그아웃 정리에 참여한다. 따라서 지금 이를 독립 패키지라고 부르거나 SSE 파일 하나만 복사하지 않는다. 최초 이식은 이 묶음 전체를 사용하고, 향후 실제 분리가 승인될 때만 중립 이벤트 계약을 도입할지 검토한다.

## 2. 논리적 경계와 의존 방향

| 경계 | 책임·공개 사용 지점 | 필요한 내부 의존성 | 다른 프로젝트에서 바꿀 부분 |
| --- | --- | --- | --- |
| 실행/설정 | setup/check/start/stop.bat, Project.ps1/Common.ps1, RequiredEnvironment, ManagedShutdown, OracleProbe | JDK/Node/Wrapper, config import·spring.factories, 로컬 파일 ACL | 앱 루트·WAR명·필수 키·포트, JDBC 드라이버/읽기 probe |
| 계정·인증 | formLogin/logout, `/api/auth/me`, `/api/csrf`, CustomUserDetailsService, RegistrationPolicy/Service | ACCOUNT/ACCOUNT_SEQ, BCrypt·CSRF·세션, Store, 현재 SSE 이벤트/정리 묶음 | 사용자 식별/DB 매핑·가입 정책·화면 URL. 기본 보안은 유지 |
| 권한·승인 | `/api/admin/**`, AccountPermissionAdminService, UserAccountAdminService, RegistrationService | 계정/권한 Repository, pending/read-policy Store, 인증·트랜잭션·SSE | 업무 권한 코드와 화면/URL 대응, 승인 규칙 |
| 알림 전송 | PermissionEvents/Controller, 세션 listener, `/api/auth/events` | 인증 세션·SecurityConfig, 커밋 후 이벤트 | 알림 종류/소비 대상. 인가 판단을 전송 계층으로 옮기지 않음 |
| 프런트 인증·공통 UI | api/security.js·authState.js, authorization.js, Fields/PasswordField, 공통 메뉴 | Axios 전역 interceptor, 브라우저 이벤트·React mount/unmount, 서버 권한 API | 앱 진입점·domain 코드·navigation selector·문구·테마 |
| 업무 도메인 | Dept/Emp/Emp2 Service·REST·Entity·Repository, CSV/통계 | Oracle 업무 스키마, 인증/세부 권한·검증 | 실제 업무 필드·URL·제약, 업무별 React 화면 |

의존 흐름은 호스트 앱의 라우팅·설정 → 계정/권한/업무 서비스 → 해당 저장소다. 알림은 서비스가 발행하고 커밋 후 전송하며, 화면은 알림 후 서버의 최신 상태를 재조회한다. 프런트에서 DB 또는 Python으로 직접 연결하지 않는다. 업무 도메인은 공통 인증의 계정 엔티티를 직원 엔티티로 대체하지 않는다(ACCOUNT와 EMP는 독립).

공통 UI도 완전 독립 위젯이 아니다. main.jsx의 `api/security.js`는 전역 Axios interceptor를 설치하므로 앱당 한 번만 초기화해야 한다. authState의 cleanup, approvalNotifications의 DOM selector, Thymeleaf navigation, StrictMode 중복 mount를 이식 시 함께 점검한다. 보안 로딩은 단순 렌더링 부수효과로 중복 등록하지 않는다.

## 3. 유지할 계약

| 계약 | 유지 조건 |
| --- | --- |
| 인증 | 기존 세션·BCrypt·14일 Remember-Me·비활성 차단, API 401과 페이지 로그인 이동, POST logout/CSRF. 테스트용 계정 설정을 운영에 등록하지 않음 |
| 인가 | DEVELOPER/OPERATOR/USER와 12개 업무 권한, USER managed-read·승급/강등·쓰기 회수, OPERATOR/USER의 세션/Remember-Me 최신 검사. 프런트 버튼 숨김은 서버 검사를 대체하지 않음 |
| 가입/승인 | disabled USER 가입, USERNAME 유일성, pending 준비 검사, 승인 대상 제한·원자성. 승인/권한 바뀐 뒤 알림은 커밋 후에만 전송 |
| SSE | `ready`, `permissions-changed`, `approval-pending-changed`, `session-ended` 및 keepalive. 데이터는 재조회 신호이며 권한/상태의 원본이 아님 |
| 업무 | 기존 입력·UTF-8 바이트·FK·기간/통계·CSV 중복/원자성. Entity·Service 중복 생성 없이 기존 테스트와 이식 |
| 오류/비밀정보 | 기존 HTTP 상태·안전한 메시지 유지, 엔티티/예외/요청 전체를 자동 직렬화해 비밀번호·해시·토큰을 기록하지 않음 |
| 설정/운영 | DB_*·SERVER_PORT 외부화, 루트 작업 디렉터리, 일치하는 V2 관리 프로세스만 정상 종료. ERP_REMEMBER_ME_KEY 미설정 시 재시작 인증 유지가 보장되지 않는 현재 특성 문서화 |

## 4. DB와 환경 의존성

| 묶음 | 최소 DB 계약 | 이식 전 확인 |
| --- | --- | --- |
| 계정 | ACCOUNT 및 ACCOUNT_SEQ, USERNAME 유일 제약, BCrypt 저장 길이·ROLE/ENABLED | Entity 매핑·실제 제약·시퀀스·비활성 정책 |
| 권한 | PERMISSIONS, ACCOUNT_PERMISSION, ACCOUNT_PERMISSION_SEQ 및 FK/중복 제약 | 실제 허용 코드·읽기 계약·계정 lock·트랜잭션 경계 |
| 가입·개별 조회 | ACCOUNT.REGISTRATION_PENDING와 READ_POLICY_MANAGED, 기존 Store JDBC 쿼리 | JPA와 JdbcTemplate가 같은 datasource/transaction을 사용하는지 확인 |
| 업무 | DEPT, EMP의 부서 FK, EMP2와 EMP2_SEQ 및 기존 컬럼 | 값 범위·NULL·바이트·날짜·통계 정밀도 |
| 설정·SSE·공통 UI | 새 테이블 없음(계정 알림 조회는 위 DB에 의존) | API/세션·동일 출처·CORS·React 자산 경로 |

실제 DDL은 이 설계의 산출물이 아니다. 다른 프로젝트에서 DB가 없으면 이식 완료로 판정하지 않는다. 먼저 스키마 계약·마이그레이션/데이터 준비를 별도 승인받으며, 공유 SCOTT에 자동 설치하지 않는다. V1과 V2는 현재 같은 스키마를 쓰므로 V2 전용 변경이 V1에 무영향인지 사전 확인한다.

ApiCorsConfig에는 기존 출처 설정이 남아 있다. 새 호스트/출처에 그대로 복사하거나 광범위 허용으로 바꾸지 않는다. 통합 WAR와 Vite `/api` 프록시의 동일 출처 흐름을 먼저 사용하고, CORS/CSRF/쿠키 변경은 별도 보안 검토한다. 현 단계에서는 기존 설정을 수정하지 않는다.

## 5. 재사용·이식 순서

1. 대상 프로젝트의 목적·기존 구현·DB·실행 구조를 조사하고 중복 기능과 필요한 후보만 선택한다. 복사할 파일/테스트 목록·설정 차이·제외 범위를 기록한다.
2. 외부 설정·Wrapper·실행 계약을 먼저 맞춘다. 경로와 WAR명 등 프로젝트별 값만 최소 수정하고 .env/원본 캐시·산출물은 복사하지 않는다.
3. 계정/권한/승인/SSE를 현재 결합된 묶음으로 이식한다. 엔티티·저장소·Store·보안 필터·컨트롤러·세션 정리·필요 템플릿을 함께 확인한다. 기존 계정 초기화 코드는 기본 비활성화하거나 명시 승인 없이는 제외한다.
4. 공통 React API 보안 초기화·authState·authorization·Fields·menu를 연결한다. 동일 initializer/observer를 중복 등록하지 않는다.
5. 필요한 업무 서비스·저장소·REST/화면만 추가한다. 설정/권한 코드의 대응을 검토하고 원본 DB/프로젝트에는 쓰지 않는다.
6. 아래 검증표를 수행하고 실제 수행/미검증을 분리하여 대상 프로젝트 기록을 남긴다. 같은 ERPModuleV2에서의 재사용은 기존 파일 호출을 우선하고, 이 순서를 이유로 파일을 복제하지 않는다.

## 6. 검증 계약과 인수 기준

| 범위 | 우선 실행할 기존 검증 | 추가 확인 |
| --- | --- | --- |
| 설정/정상 종료 | RequiredEnvironmentTest, ManagedShutdownTest, Test-ProjectScripts.ps1 | 누락 값 비노출, .env 보존, 경로/포트/프로세스 보호 |
| 인증/가입 | AccountSecurityTest, RegistrationWorkflowTest, RegistrationPendingStoreTest, SecurityIntegrationTest | Mock 쓰기·실제 HTTP의 모의 로그인, BCrypt·CSRF·Remember-Me·비활성 차단 |
| 권한/승인 | AccountPermissionSecurityTest, RoleAuthorizationTest, PermissionAdminTest, UserReadPolicyStoreTest | 12개 권한, USER 조회·승급/강등, 이전 세션/쿠키의 우회 차단 |
| SSE/프런트 | SseRegressionTest, SseHttpIntegrationTest, live-permissions/registration/admin/role UI 테스트 | 커밋/롤백·대상별 알림·EOF/오류 정리·재연결 재조회·중복 리스너 |
| 업무 | Dept/Emp/Emp2 Service·REST·ReadIntegration, Emp2Csv/Statistics, CsvTransaction, management/validation tests | 실제 Oracle 읽기와 Mock 쓰기, 통계/CSV/제약처리 불변 |

실제 모듈 분리 인수는 별도 단계다. 승인 후에만 패키징 방식을 결정하고, 호스트 간 최소 구성 smoke·DB 계약·라이선스/의존성·설치 문서·전체 관련 회귀가 충족되어야 한다. 이번 5단계 완료 조건은 소스 근거, 경계/결합/계약, 의존성/DB, 순서/제외 범위, 검증 매핑을 문서화하고 상호 링크·보안·문서 전용 변경을 확인하는 것이다.

## 7. 이후 확장 접점과 제외

- 6단계 Audit Log는 기존 서비스/인증의 명시적 이벤트 지점에 최소 연결하며 비밀값을 포함하는 일반 AOP/요청 덤프를 도입하지 않는다.
- 7단계는 기존 PermissionEvents/authState 수명주기와 최신 권한 재조회 계약을 강화한다. 감사 테이블을 SSE 메시지 큐로 사용하지 않는다.
- 8단계는 Java의 검증·권한·업무 조회를 재사용하여 최소 분석 데이터만 내부 Python 어댑터로 전달한다. Python에 Oracle 계정·세션·권한 원본을 이식하지 않는다.
- 지금은 멀티모듈 Gradle, 별도 npm 패키지, 플러그인 로더, 메시지 브로커, 분산 세션, 새 공통 Base 계층을 도입하지 않는다. 필요성과 승인 없이 규모를 늘리지 않는다.

## 9-17 공통 설명 재사용 원칙

`front/src/common/Explanation.jsx`는 기존 Bootstrap 모달로 term/actual을 구분한다. 정적 descriptor(한글/영어 기준/정의/목적/적용/수식/변수/가상 예시/출처/해석/한계)와 인가된 실제 계산 노드를 분리한다. descriptor 버전을 기록하고 업무별 정의는 해당 모듈이 소유한다. 새 업무도 먼저 기존 설명/API/계산 엔진을 재사용한다. 설명을 위해 DB 조회 권한을 넓히거나 비밀값/개인 데이터를 정적 도움말에 저장하지 않는다. 미래 챗봇은 같은 정의와 인가 API를 사용할 수 있으나 이번에는 챗봇/새 프레임워크를 구현하지 않았다.

## 10-1 챗봇 연결 경계(설계만)

[ARCHITECTURE](chatbot/ARCHITECTURE.md)는기존단일WAR/서비스경계를유지하고NLU후보→서버검증plan→고정도구/현재인가→기존서비스→정확한근거응답으로연결한다. 독립서버/GenericCRUD/인증복제/동적plugin은추가하지않는다. [도구계약](chatbot/TOOL_CONTRACT_DESIGN.md)은기존모듈소유정의/DTO·상한을재사용하며사전및 [NLU교체계약](chatbot/NLU_ADAPTER_DESIGN.md)만느슨한연결지점으로설계한다.

Legacy Controller의URL 인가를Service직접호출이자동상속하지않음을확인했다.10-5에서기존정책의최소공유접점및전후인가테스트가필요하며현재안전도구가이미존재한다고주장하지않는다. EMP3는현재scope/필수감사를그대로호출하고대화·캐시도회수한다. 9-20 B형은 [COMMON_UI](COMMON_UI.md)그대로재사용한다. 모델/threshold·외부전송/보존·감사저장확장은별도결정이며이번소스/설정/DB변경은없다。
