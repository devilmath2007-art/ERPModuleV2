# 직원·부서 자연어 조회 2단계

## 범위·구현

- 사용자 승인: 앞선 A~G 원인에 대한 최소 소스 수정과 비영속 검증만. Oracle/감사 쓰기/서버 운영 변경/모델 재학습/V1/EMP/EMP2/계산식 변경 금지. 전체 회귀 대신 아래 선택 테스트를 사용했다.
- NLU는 사번 뒤 한글 조사와 공백을 ASCII 식별자 경계로 처리하고 사번 단독/직원 이름의 앞뒤 표현을 해석한다. malformed SYN 식별자·해석 실패한 명시 직원 표현을 비어 있는 검색어로 바꾸지 않는다. 복수 사번은 기존 확인 경로로 차단한다. 직원 이름/코드는 Java의 현재 허용 후보에서 정확히 비교하며 동명이인은 자동 확정하지 않는다.
- 부서명 단독→DEPT_LIST, 명시 직원 명단→EMP_LIST. 원래 EMP_LIST를 전부 허용하지 않고 명시 직원 식별/명단 규칙에서 나온 계약만 허용한다. '목록 보여줘'처럼 대상 없는 기존 입력은 계속 차단한다. COUNT/FTE/조직 확인 복구의 기존 조건을 보존한다.
- Dialogue는 lookup 직원 검색어/의도 병합과 독립 대상 변경을 함께 처리한다. 확인 중 E1→E2는 기존 SWITCH/YES/NO와 동일 episode 예산으로 전환한다. 조직 선택 답변은 기존 COUNT/날짜/FTE를 덮지 않는다. 새 READY 질문은 새 task를 사용한다.
- Java는 목록의 정확한 ID/코드 선택은 기존 빠른 경로를 쓰고, 다른 자연어는 NLU에 전달한다. 모호한 선택 답변만 기존 직원 확인 예산에 반영한다. 서버 확정 lastEmployee/lastOrg/lastAt/lastStart/lastEnd를 후속 질문에 사용하며 클라이언트 과거 결과를 인가 근거로 쓰지 않는다. 새 직원/조직·실패한 명시 새 대상·초기화·로그아웃은 이전 직원 문맥을 제거한다. 명시 부서는 이전 부서 참조보다 우선하며 명시 기준일 변경은 이전 기간을 무조건 이어받지 않는다.
- 직원 평가는 기존 종합 보고의 평가 영역을 사용한다. 명시 명단은 1명이어도 목록으로 제공하고 선택 후 기존 보고를 호출한다. EMP_TREND/DEPT_STATS는 기존 Emp3Analysis.report의 숫자/그룹을 재사용한다. 같은 종류의 평가 기간을 지정 범위 내에서 최근 최대6개(통계는 최신1개) 선택하며, 부서 그룹은 해당 organizationId만 반환하고 직원 원천 행은 부서 통계 DTO에서 제외한다. 새 평균/점수/증가율 계산식은 없다.
- query_period는 [start,end)·최대10년이며 기준일 이후를 거절한다. 기존 report 기본 기간은 그대로이고 명시 기간만 reportWindow로 전달한다. 기준일 프로필 인가와 평가 기간 인가는 별도로 검사한다. 기간별 권한·직원 행·원천 버전/설정 재검사·필수 감사 실패 차단·페이지/원천 상한을 유지한다. 상한 초과는 오류이며 일부 결과를 전체처럼 표시하지 않는다.

## 이번 수정 파일

| 저장소 | 파일·이유 |
|---|---|
|연구|nlu.py: 식별·정보/명단/통계/추세 해석; dialogue.py: 직원/의도 전환·병합; erp_interpret.py: 기존 allowlist 계약의 최소 확장; tests/test_erp_interpret.py: 지정 질문·식별·전환·기간 회귀|
|ERP Java|EmpCountChatbot.java: 서버 확정 문맥·새 질문/선택 구분·실행 분기; Emp3EmployeeReport.java: 기존 보고의 명시 기간 및 기존 분석 호출 조합|
|ERP React|countConversation.js: EMP3_ANALYSIS_RESULT 검증/이력; EmpCountChatbot.jsx: 연구 통계·추세 결과 표|
|ERP 테스트|EmpCountChatbotTest.java, Emp3EmployeeReportTest.java, countConversation.test.cjs, countChatbot.test.cjs: 문맥/범위/실행·결과/삭제 회귀|
|기록|양 저장소 docs/STATUS.md, ERP MODULE_CATALOG.md, 본 문서|

기존 미커밋 직원 보고/인원 정보 수정/I02 연구 변경/미추적 백업은 보존했다. Emp3Service/Policy/Audit/Calculator/Analysis의 기존 계산 및 보안 구현은 이번에 변경하지 않았다. Entity/Repository·라이브러리 추가 없음.

## 변경 전·후와 비영속 검증

|질문/문제|변경 전|변경 후 검증|
|---|---|---|
|SYN-E00001|대상 미확정|저장 모델 어댑터에서 EMP_REPORT/검색어 보존/확인0|
|직원 SYN-E00032의 상세 정보·날짜 포함 표현|빈 검색어→전체 후보 위험|EMP_REPORT/사번 추출·조사/공백/위치 변형 확인|
|SYN-E00001의 평가 결과|조회 동작 재질문|기존 직원 보고의 평가 결과로 연결|
|기획실|COUNT/LIST 동작 재질문|허용 조직 후보가 있을 때 DEPT_LIST; 실제 기획실의 존재는 검증하지 않음|
|기획실 직원 명단|어댑터 UNSUPPORTED|EMP_LIST→허용 직원 목록, 한 명도 선택 후 보고|
|기획실의 평가 통계|동작 재질문/도구 없음|DEPT_STATS→기존 조직·모델별 연구 집계 계약|
|이 직원의 평가 추세|이전 직원 소실/미지원|서버 확정 직원·기간 재사용→EMP_TREND/기간별 결과|
|확인 중 다른 직원·선택 중 새 질문|검색어 미병합/무조건 선택 오류|기존 전환 확인·예산 보존/새 질문 NLU 전달|
|잘못된 명시 식별자·미등록 직원·동명이인|일부 표현에서 검색어 공백|전체 조회로 확대 안 함/0건·복수 후보 유지|

- 최종 Java53 PASS / FAIL0 / ERROR0 / SKIP0: EmpCountChatbotTest37, Emp3EmployeeReportTest12, Emp3EmployeeQueryTest1, Emp3AuditTest3. 실제 Spring Security LogoutHandler를 Mock 요청/세션에 적용해 서버 문맥 소멸과 새 세션의 후속 대상 미확정을 확인했다. 권한/감사 장애/회수는 Mock이며 실제 계정·DB 조작이 아니다.
- 최종 React26 PASS / FAIL0 / SKIP0: countConversation/countChatbot/emp3-state. 직원 보고·새 분석 결과·COUNT/부서 목록 카드 누적, 부정/부분 계약 차단, 권한/인증/pagehide 무효화 삭제 및 결과 렌더링을 VM/모의 API로 검증했다.
- 최종 Python107 PASS / FAIL0 / SKIP0: 기존 NLU/Dialogue 계약88, 저장 모델 어댑터19. 기존 예산·조직 복구와 새 지정 질문/실패 식별자/직원 전환/기간을 검증했다. model fit·학습자료 변경·holdout 재평가 없음. 기존 EMP_LIST 미지원 기대 중 이번 승인으로 지원된 명시 명단만 기대를 변경하고 대상 불명 목록·FTE/하위/복수 조직 차단은 유지했다.
- Java 명령: gradlew test의 위4개 클래스 --tests 선택 및 -x buildReact -x syncReact -x processResources. 실행 중인 WAR/운영 자원을 갱신하지 않았다. React npm run build PASS(기존500kB chunk 경고). Java 초기 중간 실패는 변경된 NLU 경로를 모의 응답이 잘못 고정하던 것을 확인해 테스트 더블을 실제 TARGET_UNRESOLVED 응답에 맞춰 보강한 뒤 통과했다.
- NOT TESTED: 실제 Oracle 데이터·실브라우저·실계정 권한 회수/감사 장애·현재8089의 새 동작·부하/응답 지연. 위 결과는 비영속 계약·단위·모의 UI 검증이며 실환경 완료로 간주하지 않는다.

## 보존·종료

- 이번 Oracle 접속/실제 감사 INSERT/업무·스키마·권한 DDL/DML 없음. V1/EMP/EMP2·기존 평가 계산식 변경 없음. 서버 시작/종료/재시작·포트 점유 프로세스 조작·실행 WAR 덮어쓰기 없음. 현재 실행 서버는 이전 빌드이며 이번 소스는 미적용이다.
- 로컬 소스·문서 저장과 위 검증 완료. Git stage/commit/push/branch 변경 없음. 기존 유효 검증은 재사용하고 무관한 모듈·전체 테스트는 실행하지 않았다.
- 다음은 별도 사용자 승인 후 새 빌드를 격리 경로에 준비하고, 서버 운영 변경 및 필요한 기존 감사 INSERT 승인을 받은 뒤 실제 브라우저의 지정 질문을 확인하는 것이다. 이번 승인 범위에서 종료한다.

## 3단계 — 8089 적용·실제 브라우저 검증 (2026-12-14)

### 적용·보존

- 승인된 8089 재시작/업무 SELECT/기존 감사 INSERT만 수행. 실행 경로·run ID·부모 PID·리스너를 대조한 기존 Java27716/Python launcher20092(server180)를 stop marker로 정상 종료했다. 강제 종료 없음. 실행 중 WAR를 덮지 않고 새 archive에 bootWar(buildReact/syncReact/processResources 포함) BUILD SUCCESSFUL. React asset index-C5r1iJpG.js 포함, 기존 chunk 크기 경고만 발생.
- 실행 WAR: `.runtime/employee-report-validation/employee-report-natural-v3.war`, SHA256 `4FAADAB72D2BCA636FB840B22EA02711A611CB2315C90A108FAE63CAB8FE7779`. Java30176/8089, Python launcher20864→server17872/8001. run ID/ready 및 기존 연구 worker 연결 확인. 기존 session cookie/인증/Oracle/포트·ddl-auto=none/sql.init=never 유지. Python 소스 보완 적용 때 소유 Python만 두 차례 정상 갱신했고 Java 로그인 세션은 유지했다.
- 원래8088 PID28724,8000 PID19656 유지. 기존8088 종료 문제·WAR를 건드리지 않았다. V1/EMP/EMP2/Oracle 서비스/업무 데이터·스키마·권한/기존 계산식/학습자료·모델 변경 없음. 기존 미커밋·미추적/백업 보존. stage/commit/push/branch 변경 없음. HEAD ERP1c6c238/연구1c391ab.

### 실제 질문 결과

대상 Edge `http://localhost:8089/Emp3View`, 기존 DEVELOPER 계정 로그인, dataset `SYN-full-009a46312bca`, 기본 기준일2025-12-31. 표의 상태는 실제 UI와 검증된 결과 카드 계약이다. 기획실 이름은 실제 자료에 없고 PLAN 이름은 **경영기획 (가상)**으로 Oracle READ ONLY SELECT 및 허용 조직 UI에서 확인했다.

|질문|실제 결과|내부 NLU ms / UI 완료 관측 상한 ms|요청별 EMP3 감사 행|
|---|---|---|---|
|SYN-E00001|PASS 직원 보고 E00001/생산 (가상), 재질문0|277 / 7081|29|
|2025-12-31 기준 직원 SYN-E00032의 상세 정보를 보여줘.|PASS E00032/영업 가상 팀1, 전체 명단 확대 없음, 재질문0|106 / 11719|29|
|SYN-E00001의 평가 결과를 보여줘|PASS E00001 보고의 평가 표, 재질문0|47 / 11078|29|
|기획실|미확인 조직 안전 안내, 대상 조회 미실행. 실제 경영기획 (가상) 대체는 PASS DEPT_LIST_RESULT/PLAN, 재질문0|원문46/11840, 대체38/11928|원문 후보확인1, 대체2|
|경영기획 (가상) 직원 명단 (원문 기획실 대체)|PASS EMPLOYEE_LIST_RESULT, E00097~E00100 4명. 실제 버튼 선택→E00097 보고 제목/사번/경영기획 소속 확인|44 / 15293 (명단)|8 + 선택보고28|
|경영기획 (가상)의 평가 통계 (원문 기획실 대체)|PASS EMP3_ANALYSIS_RESULT, PLAN/Q202510/2025-10-01~2026-01-01 표. EXECUTIVE1명55.750000, MANAGER1명60.210000, WORKER2명79.015000. 연구 통계 표시|50 / 9607|114|
|직원 E00001 재조회 후 이 직원의 평가 추세를 보여줘|PASS EMP3_ANALYSIS_RESULT, 직원 E00001/2025년 네 분기 표, MANAGER v1, 59.47→49.66→63.41→56.15. 재질문0|50 / 9787|39 (선행 보고29 별도)|

- 공통 보고·분석 범위 `[2025-01-01,2026-01-01)`, 기준일2025-12-31. Oracle 원천에서 두 직원의 MANAGER v1/REVIEW 및 Q202501/Q202504/Q202507/Q202510 기간을 대조했다. 실제/기본/추정/누락과 적격 점수 자료 없음·임시 점수, 연구용/확정 평가 구분이 표시됐다. 숫자는 기존 평가 엔진·분석 메서드 결과이며 새 계산 없음. 추세·통계는 **표**이고 그래프는 구현/표시하지 않는다.
- 내부 NLU 수치는 기존 AnalyticsClient 로그의 HTTP200/elapsed_ms이며 전체 업무 조회 시간이 아니다. UI 상한은 전송~완료 스냅샷 확인까지(도구 왕복·관측 대기 포함). 큰 카드의 UI Automation 캡처 timeout/child_limit이 있어 실제 HTTP 전체 응답 시간이나 사용자 체감 지연으로 단정하지 않는다. 전체 HTTP 정밀 타이밍·부하 분포 NOT TESTED. 새 대화 COUNT는 첫 완료 관측1219ms. 모든 지정 해석 요청의 internal_status200/error_typeNONE 확인.
- 요청별 audit_request_id: Q1 027380a1-0039-4348-af05-470a2c34a0be, Q2 c035cc31-11b3-4cb0-a9bb-236e5ccd312a, Q3 97ad8aaf-e1c6-4515-8308-e218784ddfaf, Q4대체8b5e787e-afa6-4e28-9fa3-b0bbbf685899, Q5 629e7ebe-4bd5-411c-b880-d591401127de, Q6 bfe29420-ea21-42b3-b108-ba6272a1d8ec, Q7 6dd9157d-6f02-4ff0-bf94-45f39afc70ee. 원문 기획실 직원명단/평가통계는 실재하지 않는 조직이므로 원문 성공 검증 NOT APPLICABLE, 위 실제 조직 대체 성공과 혼동하지 않는다.

### 발견·최소 보완 및 회귀

- COUNT 안내가 제시하는 '직접 소속 인원'과 '직접 주 소속 인원 수'를 기존 HEADCOUNT 규칙이 인식하지 않아 계산 기준 확인이 반복됨을 실제 재현. 연구 nlu.py의 HEADCOUNT 정규식에 안내 표현만 추가. 새 대화에서 동일 전체 질문→PLAN4명/기준일2025-12-31/재질문0 PASS. 직원 명단4명과 일치.
- FTE 미지원 후 새 직원 질문에서 Dialogue ASK_SWITCH_CONFIRMATION이 나와도 erp_interpret.py의 이전 FTE 검사로 UNSUPPORTED가 덮임을 확인. 기존 전환 확인 상태만 해당 덮어쓰기에서 제외(실행 allowlist/gate false 유지). 실제 FTE→직원명단 전환 확인→응→4명 목록→E00097 버튼 보고 PASS. FTE 실행은 계속 미지원. 미등록 SYN-INVALID는0명/자료 없음으로 전체 확대 없이 처리.
- 이번 코드 변경은 연구 nlu.py(규칙1줄), erp_interpret.py(전환 응답 조건1줄), tests/test_erp_interpret.py(회귀2개)뿐. Java/React/권한·감사·SSE/계산식의 추가 변경 없음. task-local 시작/정상종료 재사용 스크립트와 READ ONLY probe는 ignored .runtime에 보관.
- 최종 이번 Python109 PASS/FAIL0/ERROR0/SKIP0: 기존 contract88+저장모델 adapter21. 지정7질문·식별·상태·기존 COUNT/FTE와 새 안내/전환 회귀 포함. 학습/holdout 실행 없음. 2단계 Java53·React26 PASS는 동일 코드의 유효 결과 재사용(이번 재실행 수로 세지 않음). bootWar/React 빌드 PASS.
- 실제 카드 이력 유지(직원 전환/확인/미지원 포함), 새 대화 민감 카드 제거, 로그아웃→로그인 이동과 뒤로가기 시 보고/문맥 비노출 PASS. E00001→E00032→E00001의 새 보고 식별자/소속 일치. 과거 카드 보존을 새 대상 정보 혼입으로 간주하지 않았다.
- 실제 제한 계정·기간 권한/권한 회수/SSE 회수/감사 쓰기 장애/동명이인 선택은 NOT TESTED(계정·권한·데이터 변경 없이 해당 조건을 만들 수 없음). 관련2단계 Mock 인가·감사 실패·권한 회수/세션 무효화 테스트 PASS는 유지되나 실제 장애 검증으로 보고하지 않는다. 현재 실제 데이터의 두 이름/코드는 합성 고유 식별자이다. 미등록 조직·무효 식별자와 로그아웃 검증은 실제 수행했다.

### 감사·종료·다음

- READ ONLY 트랜잭션 SELECT/rollback probe: 시작 COUNT463/MAX463 → 종료 COUNT845/MAX845. **신규382행 = EMP3 READ/SUCCESS379 + AUTH LOGIN FAILURE1/SUCCESS1 + LOGOUT SUCCESS1**. 로그인 감사는 사용자의 수동 로그인 과정. 화면 초기 로딩·후보 조회·선택·반복 회귀의 기존 필수 감사를 포함하며 보고서 개수와 같지 않다. 지정 요청 ID별 감사 행 존재 확인. 기존ID<=463 COUNT463 유지, 감사 수정/삭제 없음. 직접 probe의 DML/DDL 없음. 업무 데이터·스키마·계정·권한 쓰기 없음.
- 실제 마지막 브라우저는 로그아웃 상태, 서버8089/8001 정상 실행 유지. 기존8088/8000 원래 PID 유지. 로컬 소스/기록 저장만, Git stage/commit/push 없음. ACL 보호된 ignored 증거 `.runtime/natural-lookup-stage3-evidence/`의 질문별 UI tree와 server.log 참조. 브라우저 UIA 캡처 실패와 업무 요청 실패를 구분했다. 서버의 SSE AsyncRequestTimeout 경고2회는 관찰됐으나 원인/회수 기능 장애를 확정하지 않았고 범위 밖 설정을 변경하지 않았다.
- 달력 기간 선택 UI는 후속 승인 후 적용 가능. 기존 EMP3 날짜 입력(시작/종료 미포함/기준일), query_period [start,end), 최대10년·기준일 초과 금지와 서버 인가/감사를 재사용해야 한다. 챗봇 현재 props는 dataset/asOf만 받으므로 기간 UI를 추가할 때 명시 계약 전달 및 dataset/asOf/기간 변경의 초기화·보안 무효화 정책을 함께 검증한다. 이번 달력 UI 구현/설계 변경 없음. 실제 제한 권한/감사 장애 검증 및 HTTP 전체 정밀 계측은 미완료로 남긴다. 승인 범위의 적용·검증을 마치고 중단한다.
