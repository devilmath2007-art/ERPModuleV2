# 재사용 모듈 후보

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

5단계에서 재사용 경계·공통/프로젝트 종속 설정·DB 계약·이식 체크리스트·검증 방법을 상세 설계할 수 있다. 신규 프로젝트용 테이블 생성이나 패키지 이동은 그 자체로 승인된 것이 아니다.
