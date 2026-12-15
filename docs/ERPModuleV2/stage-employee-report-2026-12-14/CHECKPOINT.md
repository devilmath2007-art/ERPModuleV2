# EMP3 직원 종합 보고 1차

## 구현·범위

- 기존 연구 nlu.py의 명시적 직원 정보 표현을 EMP_REPORT/LIST로 해석하고 기존 Dialogue의 조직 확인을 재사용. erp_interpret.py에 employee_query만 선택 확장, 직원 목록/업무 결과는 Python으로 보내지 않는다. 저장 모델/학습자료/ExecutionGate false 유지. 이름·직원 코드·ID는 Java의 허용된 직원 후보에서 정확히 대조한다. 여러 후보/동명이인은 먼저 목록을 제공하며 버튼 또는 직원 코드로 선택한다. 후보/소유자/dataset/asOf/revision 재확인, 기존 조직 확인과 직원 선택 질문 예산의 합3 유지.
- Emp3EmployeeReport는 기존 Workspace/Service/Analysis/Evaluation/Insights를 조합하는 읽기 보고만 담당한다. 기준일 재직자·직접 주 소속의 기본 정보, 해당 연도 시작~기준일 다음날 미포함의 평가/성과/계약 보수, 해당 범위의 완결 월 경제·기여 원천을 표시한다. 기존 서비스의 distinct/Temporal/Decimal/귀속/0·누락·임시·확정 계산식은 변경하지 않았다.
- Service.listEmployee는 기존 list 구현에 바인딩된 직원 조건만 추가한 공통 경로다. 기존 list는 빈 직원 조건으로 같은 경로를 호출한다. 기존 행·필드·기간·금융 관측 제외·페이지·감사/재인가를 유지하며 전 직원 원천을 읽어 프런트에서 필터하지 않는다. 보고 원천은 직원별 자원100행 페이지·1000건 상한, 후보는 기존 chart500 제한. 초과는 오류이며 잘린 결과를 전체라고 표시하지 않는다.
- 평가·보수·원가의 직원 행 권한을 각각 확인한다. 금융 모델은 기존 preview context가 추가 금융 행 권한을 검사하며 부족하면 해당 평가를 제한 표시한다. 감사 실패는 잡아 숨기지 않고 전체 응답을 차단한다. 완료 직전 행/권한 Scope·dataset LOCK_VERSION·계산 설정 재확인. 결과 카드는 메모리 이력에만 유지하고 기존 무효화/reset/401/403/epoch를 보존한다.

## 변경 파일

- Java: src/main/java/jin/boot/erp/emp3/EmpCountChatbot.java, Emp3Service.java, 신규 Emp3EmployeeReport.java.
- React: front/src/emp3/countConversation.js, EmpCountChatbot.jsx. 이전 카드 유지 변경을 보존한 상태에 보고·목록 표시를 추가했다.
- Java 테스트: EmpCountChatbotTest.java, 신규 Emp3EmployeeReportTest.java·Emp3EmployeeQueryTest.java. React 기존 countConversation.test.cjs·countChatbot.test.cjs 보강.
- 연구: C:/PythonStudy/Condamin/ERPChatbotResearch/nlu.py, erp_interpret.py, tests/test_erp_interpret.py 및 STATUS. 시작 시 기존 I02 변경과 미추적 문서를 보존했다. 새로운 연구 모델/학습/독립시험 평가 없음.
- 문서: docs/STATUS.md, MODULE_CATALOG.md, 본 체크포인트. 실행/감사 집계용 파일은 Git 제외 .runtime/employee-report-validation 및 .runtime/*EmployeeReport*에만 보관한다.

## 검증

- PASS: Java EmpCountChatbotTest28 + EmployeeReportTest7 + EmployeeQueryTest1 + Emp3AuditTest3 =39, FAIL/ERROR/SKIP0. 최초 테스트 컴파일에서 테스트 필드 org와 패키지명 충돌을 확인해 import로 수정 후 최종 통과했다.
- PASS: React countConversation/countChatbot/emp3-state 선택23, FAIL0(이전21 보존+직원 이력/품질 표시2). 연구 저장 모델 어댑터13·기존 NLU/Dialogue 계약88, FAIL0. 이름 끝 '의' 보존도 어댑터 사례로 확인했다. 전체 테스트/holdout 반복/재학습 없음.
- PASS: React/WAR 빌드. 기존 bundle500kB 경고가 있으며 이번 범위에서 분할 변경하지 않았다.
- PASS 실제 브라우저: 정상 DEVELOPER 로그인·실제 Oracle의 SYN-full-009a46312bca, 2025-12-31 기준 E00001 코드 보고, 연구개발 (가상) 조건의 E00051 보고, 전체 직원 목록에서 SYN-E00002 코드 선택 보고. 최종 빌드 재로그인 후 이름 '가상직원-E00001 직원 정보 보여줘.'의 보고·관측 성과 표시, 기존 직원 수와 부서 목록 응답이 이전 직원 보고와 함께 유지됨을 확인했다. 합성·연구용 자료이며 실제 인사 타당성 검증을 뜻하지 않는다.
- NOT TESTED: 실계정 권한 변경/회수 및 실제 감사 장애 주입, 실제 동명이인 자료의 브라우저 선택(동명이인은 Mock 통과), 다른 PC/장기 부하. 실제 권한·감사 성공과 모의 실패 차단을 구분한다.

## 실제 감사·실행 보호

- 사용자 명시 승인: 이번 실제 보고 브라우저 검증에 필요한 기존 감사 로그 INSERT만. SELECT 전용 트랜잭션으로 전후 집계했다. 이전185건/MAX ID185 →334건/MAX ID334, 신규149건: EMP3/READ/SUCCESS145, AUTH/LOGIN/SUCCESS2, SECURITY/ACCESS/DENIED2. 화면 초기 조회/후보 재확인/여러 원천별 필수 감사가 포함돼 보고서 수와 감사 행 수는 다르다. 기존 감사 UPDATE/DELETE, 업무/스키마/grant DML·DDL은 수행하지 않았다.
- 기존8088 PID28724/RunId와 WAR 경로·생성시각 대조 후 Project Stop 실행했으나45초 정상 종료 시간 초과. 해당 JVM에 종료 감시 스레드가 없는 것을 thread dump로 확인했다. 강제 종료/실행관리 소스 수정 없이 이번에 쓴 stop 파일만 경로·RunId 대조 후 철회했다. 원래8088/8000과 관리 상태 파일은 보존한다. 기존 JVM 종료 원인의 추가 수정은 범위 밖이다.
- 검증은 별도 loopback8089(Java)/8001(Python), ERP_REPORT_SESSION 쿠키로 수행했다. 테스트 권한/모의 감사가 아니라 기존 실제 계정·Emp3Policy·Emp3Audit를 사용한다. ddl-auto=none/sql.init=never/bootstrap=false, Python 환경 allowlist와 고유 실행 ID·PID 상태를 재사용했다. 검증 전반 중 자체 인스턴스만 정상 종료·재기동했다. 현재 최종8089는 사용자 확인용 실행 중이며 상태는 .runtime/employee-report-validation/state.json, 정상 종료는 .runtime/Stop-EmployeeReportValidation.ps1이다. 원래 서비스는 이 스크립트의 대상이 아니다.

## 저장·다음

- 로컬 저장/선택 검증/최종 WAR까지 완료. stage/commit/push 없음, ERP 기준 HEAD1c6c238. 시작 시 기존 미커밋·백업·미추적 파일 모두 보존. V1·EMP·EMP2·계산식·보안 정책 변경 없음.
- 이번 직원 보고 범위 종료. 부서 종합 보고/전월 원인 분석/EMP·EMP2 통합은 미착수. 다음 최소 작업은 별도 승인 후 원래8088의 정상 종료 문제를 확인하고 최종 빌드를 안전하게 반영하는 것. 현재 새 기능은 http://localhost:8089/Emp3View에서 확인한다.
