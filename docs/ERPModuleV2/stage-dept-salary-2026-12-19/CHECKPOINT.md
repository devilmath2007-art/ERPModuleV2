# 챗봇 4/6단계 — 부서별 평균 계약 기본연봉

## 1. 승인 범위와 보존

- 기준 ERP HEAD be4434a / 연구 HEAD 3acbbc6. 시작 당시 두 저장소에 3단계 미커밋 소스·테스트·STATUS와 미추적 백업/CSV/검토 파일이 있었으며 그대로 보존했다. 이번 작업은 구현·합성/Mock 단위 검증만 수행했다.
- Oracle 접속·DML·DDL·계정/권한 변경·실제 감사 INSERT·서버 중지/재시작·WAR 생성/배포·V1 접근·commit/push·GitHub 설정 변경 없음. 모델 파일의 작업 트리 Git blob과 HEAD가 9b160e0bae479ff64226559bef43d77164872d67로 동일하다.
- 확정 정책은 ANNUAL_BASE/ANNUAL/KRW/KNOWN, 기준일 재직자, 팀 포함 최근접 상위 부서, 공개 최소1명이다. 기존 직접 소속 직원 수 집계와 기존 계산식은 변경하지 않았다.

## 2. 구현과 수정 파일

- 연구 nlu.py: 명시적 전체/부서별 평균 연봉 문장만 DEPT_SALARY_AVG/AVERAGE/ANNUAL_BASE로 보정한다. COMPARISON과 구분하고 기존 직원·단일 조직·추세·복합 질문을 확대 해석하지 않는다. 명시 날짜 우선, YYYY년은 해당 연도12-31 스냅샷, 생략 시 화면 defaultAsOf 사용. Dialogue의 기존 독립 질문 전환/날짜 확인 경로에 의도를 추가했다. erp_interpret.py는 이 좁은 실행 계약만 허용한다. Python ExecutionGate=false 유지, 인가 근거로 사용하지 않는다.
- 연구 dialogue.py/erp_interpret.py/tests/test_erp_interpret.py/docs/STATUS.md 및 위 nlu.py 변경. 기존 모델·학습 파일 변경 없음.
- ERP Emp3Workspace.java: salaryComparison 추가. 기존 chart의 기준일 유효 조직·재직·직원별 마지막 주 소속 결과와 rows(compensation)의 기존 유효일/대체 이력/권한/감사 페이지 조회를 재사용한다. 별도 SQL·Entity·Repository는 추가하지 않았다.
- ERP EmpCountChatbot.java: 기존 단일 EMP_COUNT/DEPT_HEADCOUNT와 별도의 엄격한 DEPT_SALARY_AVG 분기. 서버에서 날짜와 조직 미선택·AVERAGE/ANNUAL_BASE 계약을 검사하고 전후 인사/보수 권한 및 기존 CHATBOT_USE/세션 검사를 적용한다.
- ERP front/src/emp3/countConversation.js: DEPT_SALARY_RESULT 계약 검증과 메시지별 결과 보존/기존 무효화 재사용. EmpCountChatbot.jsx: 부서/평균/산정/제외 표, 기준일·KRW·팀 포함·허용 범위·결측/미귀속 설명. 금액은 정확한 문자열을 서식화하며 개인별 금액/식별자는 집계 응답에 넣지 않는다. CSS/기존 카드·그래프 변경 없음.
- ERP 테스트: 신규 src/test/java/jin/boot/erp/emp3/Emp3SalaryComparisonTest.java, 기존 EmpCountChatbotTest.java/countConversation.test.cjs/countChatbot.test.cjs 보완. 문서는 본 체크포인트와 docs/STATUS.md만 추가 기록한다.

## 3. 산식·자료 품질·보안

- 각 직원은 현재 허용된 주 소속에서 유효 HR 조직 계층을 따라 가장 가까운 DEPARTMENT에 한 번 귀속한다. 부서별 합/산정인원, 전체 조회 범위는 직원별 원금액 총합/산정인원이다. 부서 평균을 재평균하지 않는다. BigDecimal로 계산하고 소수2자리 HALF_UP 후 문자열 반환한다.
- 기존 service.temporal이 유효일과 SUPERSEDES_ID로 대체된 행을 제외한다. 그 후 기준에 맞는 유효 계약이 직원당2건 이상이면422로 차단한다. 임의 선택하지 않는다. 계약 없음/MISSING/ZERO/비대상 보수는 산정에서 제외하고 자료 없음(null)과 제외인원으로 표시한다. KNOWN 금액이 유효하지 않거나 직원 중복/계층 순환이면 차단한다.
- 조직 권한만으로 보수 권한을 추정하지 않는다. HR chart에 있는 직원에 대해 현재 주 소속 보수 ORG 또는 SELF 가능 여부와 기존 requiredRow(employee,COMPENSATION_READ)를 함께 적용한다. ASSIGNED는 기존 모델상 평가용이므로 보수 접근으로 확대하지 않는다.
- SELF나 팀 전용 보수 권한은 허용 직원만 집계한다. 상위 부서 이름은 HR에서 이미 허용된 경우에만 표시하며 그 부서의 다른 직원 보수까지 포함하지 않는다. 허용 부모를 알 수 없으면 직원은 미귀속 인원으로 표시하고 평균에서 제외한다. 권한 없는 직원은 제외인원에도 넣지 않는다.
- 전체회사임을 추측하지 않고 organizationScope=AUTHORIZED 및 '현재 인사·보수 권한 교집합'으로 표시한다. 전체 범위를 가진 계정은 전체 허용 직원 합산이 가능하지만 부분 결과를 전사 평균이라고 표시하지 않는다. 최소인원1명 허용, 별도 비공개 임계값 없음.
- 기존 서비스 페이지 감사와 집계 완료 감사가 실패하면 응답을 반환하지 않는다. 조회 후 HR/보수 Scope와 기존 챗봇 이용 권한 재검사/세션 무효화 유지. 최종 검사와 응답 전달 사이의 동시 권한 변경까지 절대적으로 무지연 차단한다고 보장하지 않으며 기존 SSE/클라이언트 늦은 응답 무효화를 함께 사용한다.

## 4. 실제 실행한 자동 검증

| 구분 | PASS | FAIL | SKIP | 근거 |
|---|---:|---:|---:|---|
| Python 어댑터 |38|0|0|condamin python -B, test_erp_interpret.py. 신규3개 테스트 메서드 포함. 질문/명시일/화면일/연도/날짜 후속/질문 전환/과도한 확대 방지|
| Python 기존 연구 계약 |88|0|0|test_contract.py, 기존 인원/추세/질문 전환/확인 한도 회귀|
| Java |74|0|0|Emp3SalaryComparisonTest15, EmpCountChatbotTest51, Emp3PolicyUnitTest8|
| React |48|0|0|countConversation/countChatbot/countChatbotLayout node tests. 연봉 표/1명/결측/금액/이력/무효화·기존 인원/카드/레이아웃|

- Java는 8개 합성 부서와 팀 귀속, 가중 평균, 한 명 공개, 결측/비대상, 중복 계약/직원, 기존 유효일·대체 이력 SQL 조건, 직원별 제한/SELF/팀 전용/숨겨진 부모, 기간 거부, 권한 회수, 감사 실패 차단을 검증했다. 실제 Oracle 동작으로 해석하지 않는다.
- 첫 Python 시도는 ERP venv에 sklearn 부재로0개/환경 ERROR1. 기존 condamin 환경 경로를 확인한 후 위 검증에 성공했다. 첫 Java 컴파일은 추가 분기의 괄호 누락으로 실패했고 해당 구문만 정정 후 성공했다. 테스트 기대값을 완화하지 않았다.
- 최초 Gradle test는 기존 의존 작업 buildReact/syncReact를 한 번 실행하여 Vite build PASS. 이후 Java 수정 검증은 -x buildReact -x syncReact로 반복 프런트 빌드를 생략했다. WAR 빌드/배포는 수행하지 않았다. 기존 번들 크기 경고와 Java deprecated/unchecked 경고는 남아 있다.
- git diff --check는 저장소의 CRLF 특성을 반영한 일회성 core.whitespace=cr-at-eol 옵션으로 확인했다. 저장소 설정은 변경하지 않았다.

## 5. 미검증과 다음 단계

- 실제 Oracle 평균 금액·8개 실제 부서·기준일별100명 귀속/보수 제외 건수, Java↔Python HTTP 새 계약, 실제 제한 계정/SELF/기간, 실제 감사 REQUEST_ID, 브라우저 표·SSE는 모두 NOT TESTED이다. 실행 서비스에는 아직 반영하지 않았다.
- 5/6단계는 별도 승인 후 안전한 코드 반영, Oracle SELECT 독립 대조, 기존 권한 계정의 실제 허용/차단 요청과 정상 감사 INSERT, 브라우저 표시를 검증해야 한다. 실제 계정/권한 변경은 별도 승인 없이는 하지 않는다.
- 구현·단위 검증 완료, 저장 상태이며 commit/push 미수행. 이 단계에서 종료하고 5단계 승인 대기.

## 6. 2026-12-20 5/6단계 실제 적용·통합 검증

### 실행·배포와 보존

- 사용자 승인 범위에서만 실행했다. ERP main/be4434a, 연구 main/3acbbc6와 기존 미커밋·미추적 파일을 확인/보존했다. 이번 단계에서 소스·설정·모델·계정·권한은 수정하지 않았다. 문서는 본 기록과 ERP STATUS만 추가했다.
- 사전 8088 PID2820, 관리 run422ac36cf8d548b7b107df446a21f262, 기존 분리 app.war 63,757,417bytes/2026-12-19 20:55:20. Get-ManagedProcess 및 Analytics Check로 신원을 확인한 후 stop.bat 정상 종료 PASS. 8088/8000 포트 반환 확인, 강제 종료 없음. 이전 WAR/실행 기록 보존.
- gradlew bootWar 한 번 PASS, Vite 번들 크기 경고는 실패가 아니다. 새 WAR 63,761,230bytes, 빌드2026-12-20 14:37:42 KST, SHA-256 B0074D0027DC54A4F5F3975DA78D991D73F07E2E65E2AD72806AD5A8F378096C.
- start.bat -SkipBuild가 새 고유 경로 C:\ERPModuleV2\.runtime\95ba9689cd834ba1847c437c65c10827\app.war로 복사·기동했다. 새8088 PID30016, Tomcat 시작14:39:03, GET /login200 및 사용자 실제 로그인 PASS. 실행 WAR 해시·크기 및 Emp3Workspace/EmpCountChatbot class와 최신 React index-CHlb7WJ9.js/index-CEiAJae4.css 포함 확인. 실행 중 WAR를 덮어쓰지 않았다.
- 8000 관리 launcher PID23668/run ae5e5263e56641cbab606e17e9501af1, 실제 리스너 PID32216(부모23668) 확인. 기존 venv launcher와 Python312 서버 관계 및 인증 health PASS. 8089 PID30176/8001 PID17872 유지. V1 접근·Oracle 서비스 재시작·commit/push·GitHub 공개 변경 없음.

### Oracle 독립 SELECT와 브라우저 대조

- 유효 E3_ORG/E3_ORG_PARENT/E3_EMPLOYMENT/E3_ASSIGNMENT를 별도 CTE로 결합하고 기존 chart와 같은 직원별 마지막 유효 발령(ID DESC)·재직 조건을 적용했다. 유효 계층을 재귀 탐색해 가장 가까운 DEPARTMENT로1회 귀속했다. E3_COMPENSATION은 ANNUAL_BASE/ANNUAL/KRW 및 유효일/대체 이력 제외 후 직원별 계약 개수와 KNOWN 양수 금액을 검증했다. 개인별 금액/이름/코드는 출력하지 않았다.
- 두 기준일 모두 재직100/산정100/제외0/미귀속0/중복 발령0/중복 계약0. Oracle ROUND(AVG(직원 금액),2)와 Java BigDecimal HALF_UP 소수2자리 결과를 비교했다. 부서별8행씩 총16행의 평균·산정·제외인원과 전체 평균이 실제 브라우저에 모두 일치했다. 2025년 화면 캡처로 표8행/KRW/팀 포함/입력창을 확인했다.

| 부서(합성) | 2025 산정 | 2025 평균 KRW | 2024 산정 | 2024 평균 KRW |
|---|---:|---:|---:|---:|
| FIN 회계재무 |6|58,369,637.23|6|56,669,550.71|
| HR 인사총무 |5|54,697,026.95|5|53,103,909.66|
| PLAN 경영기획 |4|79,884,957.43|4|77,558,211.10|
| PROD 생산 |30|54,299,234.61|29|52,701,168.16|
| QA 품질관리 |10|57,554,806.37|10|55,878,452.78|
| RD 연구개발 |15|54,694,925.99|15|53,101,869.90|
| SALES 영업 |20|53,633,983.87|21|52,125,419.46|
| SUPPLY 물류구매 |10|54,892,527.82|10|53,293,716.34|
| 전체 직원 기준 |100|55,897,967.36|100|54,269,871.22|

- 이 금액은 합성 계약 기본연봉이며 지급액·발생 보수가 아니다. 전체 평균은 부서 평균의 단순평균이 아니라 직원별 합/산정100명과 일치한다. 위 표는 권한 있는 DEVELOPER로 확인한 전체 허용 데이터이며 UI는 보수적으로 '현재 권한 범위'라고 표시한다.
- 최초 임시 SELECT 도구의 소문자 Oracle 사용자명을 인용해 ORA-01017이1회 발생했다. 기존 JDBC SELECT1 성공과 표준 SCOTT 계정임을 확인한 뒤 임시 접속 표현의 대소문자만 바로잡아 SELECT에 성공했다. 계정/비밀번호/설정 파일 변경 없음. SQLPlus 출력의 한국어 인코딩 문제는 숫자/조직ID 대조에 영향을 주지 않으며 이름은 실제 브라우저와 대조했다.

### 실제 질문·권한·회귀

| 계정/질문 | 결과 | 실제 근거 |
|---|---|---|
| DEVELOPER 전체 부서의 평균 연봉을 비교해줘 |PASS|2025-12-31/8행/100명/제외0, Oracle 일치|
| DEVELOPER 2024년 부서별 평균 연봉을 비교해줘 |PASS|2024-12-31/8행/100명/제외0, Oracle 일치; 이전2025카드 유지|
| DEVELOPER 영업 부서의 평균 연봉을 알려줘 |NOT SUPPORTED|Python SALARY_AVG/UNSUPPORTED, 브라우저도 미지원 안내. 새 평균값·인원 결과를 만들어내지 않음. 안내문이 기존 직접 소속 인원 설명인 한계가 있으나 이번에 수정하지 않음|
| DEVELOPER 부서별 직원 수를 표로 보여줘 |PASS|2025-12-31/8행/직접 소속합20명. 팀 포함 연봉 산정100명과 기준 구분|
| DEVELOPER 2024-12-31 기준 영업부 직원 수를 알려줘 |PASS|직접 소속2명, 독립 SELECT와 일치; 기존 카드 유지|
| OPERATOR 부서별 직원 수 표 |PASS|허용 FIN 회계재무6명1행만 표시|
| OPERATOR 2025-12-31 기준 영업부 직원 수 |PASS(미실행)|현재 조회 가능한 조직 목록 미확인 안내, 해당 조직 결과 미노출|
| OPERATOR 2020-12-31 기준 회계재무 직원 수 |PASS(거부)|허용2022-01-01~2028-12-01 밖. SECURITY/ACCESS/DENIED 및 대화 삭제/입력 잠금|
| OPERATOR 전체 부서 평균 연봉 |PASS(거부)|현재 COMPENSATION_READ grant 없음. SECURITY/ACCESS/DENIED 및 대화 삭제/입력 잠금, 연봉 미노출|
| DEVELOPER 로그아웃 |PASS|기존 팝업이 로그인 화면으로 전환, 이전 연봉 수치 삭제. 이후 OPERATOR 새 대화에 DEVELOPER 결과 없음|

- 실제 계정은 기존 DEVELOPER(ID1)와 FIN 제한 OPERATOR(ID6)이며 두 계정 모두 CHATBOT_USE 연결1건, 역할을 서버/현재 DB와 대조했다. OPERATOR HR_PROFILE_READ는 FIN ORG/current+requested 기간, COMPENSATION_READ 없음. 계정이나 grant를 추가·회수하지 않았다.
- 실제8000 HTTP도 지정4문장으로 별도 확인했다. 첫2개 DEPT_SALARY_AVG/AVERAGE/ANNUAL_BASE/READY/날짜정확, 단일부서 SALARY_AVG/UNSUPPORTED, 직원수 DEPT_HEADCOUNT/COUNT/HEADCOUNT/READY. 모두 gate_allowed=false. HTTP 호출은 해석만 수행하며 인가 근거가 아니다.
- 실제8088 브라우저 전송은 기존 API/CSRF/세션을 사용했다. 총9개 챗봇 요청이 Java→Python 로그와 감사ID로 연결됐고 Python 내부 HTTP는 모두200/error_type NONE이었다. 내부 교환시간은35~348ms, 전체 Java/Oracle/브라우저 응답시간 정밀 측정은 하지 않았다.

### 감사 대조

| 질문 순서 | Java/Oracle REQUEST_ID | EMP3 READ 수 | 기타 |
|---|---|---:|---|
| 개발자2025연봉 |6b806a55-24a5-4d22-8659-0d5616a934b0|9|마지막 SUMMARY count=8|
| 개발자2024연봉 |dbc76b3a-aa76-4bd7-a460-bc0785882d56|9|마지막 SUMMARY count=8|
| 개발자단일부서연봉 미지원 |aa7e9e16-dd8a-40c4-9582-c14fdc76d839|1|조직 후보 사전 조회뿐; 업무 성공으로 해석하지 않음|
| 개발자부서직원수 |8d9e65df-18bf-4fcb-a98e-0f48d01000ad|7|정상 표|
| 개발자2024영업인원 |8b1b0205-83e7-4f9b-953b-a5bf699e628e|7|정상2명|
| 제한계정부서직원수 |46f45866-2a4b-4758-b5f3-a4440c371ed0|7|FIN6명|
| 제한계정영업인원 미실행 |a4bab2d3-2f34-4028-9fc6-50e53647d1f5|1|후보 사전 조회만|
| 제한계정기간거부 |5b3864fc-a977-4a98-a13c-b212009e75dc|1|SECURITY ACCESS DENIED/AUTHORIZATION 1건|
| 제한계정보수거부 |ce743d97-55f3-4be7-a10b-0db94e750755|1|SECURITY ACCESS DENIED/AUTHORIZATION 1건|

- 검증 시간 구간 ID13310~13369의 정상 자동 INSERT 총60건: EMP3 READ SUCCESS55, AUTH LOGIN SUCCESS2/LOGOUT SUCCESS1, SECURITY ACCESS DENIED2. 이 중 챗봇 요청9개의 READ43건, 두 계정 EMP3 화면 초기 조회 READ12건이다. 기존 감사 행을 수정/삭제하지 않았다.
- Python request_id와 Java audit_request_id는 서로 다르며 위 표는 Java/Oracle ID이다. SUMMARY count=8은 반환 부서 행 수이지 직원 수가 아니다. 사전 READ/SUCCESS가 있는 거부/미지원 요청을 전체 성공으로 판정하지 않았다. 현재 권한 재검사 경로의 성공 응답은 확인했으나 별도의 재인가 성공 감사 필드는 없다.

### 최종 판정·미검증

- 핵심 배포/두 날짜8부서 평균/100명/반올림/기존 인원·이력/보수·조직·기간 거부/정상 감사 연결은 실제 검증 PASS. 기존 Python126/Java74/React48=248 PASS는 재사용했으며 테스트 전체를 반복하지 않았다.
- NOT TESTED: 제한 OPERATOR의 보수 허용·일부 보수 범위 평균·SELF 실제 조회, 실제1명 보수 집계, CHATBOT_USE 미부여 계정, 실제 권한 회수/재부여, 감사 저장 장애 강제 유도/동시 변경 경쟁 조건, 실데이터 결측/중복 오류, 전체 HTTP 정밀 계측. 기존 권한·데이터 변경 없이 만들 수 없어 Mock 결과와 구분한다. 현재 실제 부서 최소 인원4명이므로1명 사례는 기존 단위 테스트만 PASS이다.
- 전체 시나리오의 무조건 완료 판정은 위 미검증 항목 때문에 보류한다. 이번에 가능한5단계 핵심 검증은 완료했고 서버/데이터 이상은 발견하지 않았다. 소스·업무 데이터·기존 감사행·권한은 보존했으며 승인된 정상 감사 INSERT/관리 실행 기록·WAR/문서만 생성·갱신했다. 제한 계정의 마지막 거부 뒤 문맥은 삭제·입력 잠금 상태이다.
- 6단계 저장·commit/push·GitHub 공개 전환은 착수하지 않는다. 다음은 사용자 결과 검토이며 권한 변경이 필요한 추가 실제 검증은 별도 승인 대상이다.

## 5단계 화면 보완 — 2026-12-21 실제 세로 막대그래프

- 사용자 추가 지시로 직원 수/계약 기본연봉을 **세로 막대**로 표시했다. 기존 Bootstrap ProgressBar와 ExpandableVisual 재사용, 신규 라이브러리 없음. 값은 위·부서명은 아래, 연봉 산정/제외인원과 KRW·기준일·팀 포함/직접 소속 기준 표시. 기존 상세 표는 그래프 아래의 독립 영역으로 유지한다.
- 변경: front/src/emp3/EmpCountChatbot.jsx, countChatbot.css, countChatbot.test.cjs, countChatbotLayout.test.cjs 및 본 체크포인트/ERP STATUS. Java/Python/API/계산/권한 로직·연구 파일·Oracle 업무 데이터/계정/권한 변경 없음. 기존 미커밋·미추적 파일 보존.
- 그래프/표는 같은 message.result.organizations를 사용한다. 표시 금액은 원본 소수 문자열, 막대 높이만 BigInt 정수 비율을 퍼센트로 변환한다. null을0으로 그리지 않으며 잘못된 그래프 값은 안내를 반환하고 표를 제거하지 않는다. 막대 기준선과190px 높이를 맞추고, 좁은 창에서는130px 최소 열 너비/그래프 내부 가로 스크롤로 이름·값을 보존한다. 새 결과의 처음을 보여주는 스크롤만 보완, 기존 이력과 무효화 정책 유지.
- React 관련52 PASS/FAIL0/SKIP0. 8개 막대/표 동일 응답, 정확한 큰 금액/결측/0, 확대 재사용, 반응형/스크롤, 권한 무효화·이력·기존6카드 회귀 포함. 최초 테스트는 기존 fixture의 const shown= 분할과 새 지역 변수 이름 충돌로 실패했고 지역 이름을 displayValue로 바꾼 후 통과했다. 기대값 완화 없음. Java74/Python126 기존 기록 재사용, 재실행 안 함.
- 작업 중 세로 요청을 반영하여 React/WAR 빌드·적용을2회 수행했다. 두 빌드 PASS, 번들 크기 경고는 비실패. 최종 WAR 빌드2026-12-21 09:40:40 KST/63,762,136bytes/SHA256 BFAC3B0C9B84EC33AF06380133DABB8C3F4256D6ADE9BB3B98902D8FE5AAB4AB. 실행 `.runtime/87ff6a366dc641049d13d2e5b8c63d57/app.war`, PID14848, Get-ManagedProcess 신원 및 빌드 해시 일치 PASS. 최종 JS index-Bpf95ROE.js/CSS index-BsgHBf8d.css.
- 최초 적용은 기존 stop/start로30016→36008 정상 갱신. 세로 재적용은 기존 관리 run ID stop 제어로8088만 정상 종료 후 start.bat -SkipBuild 사용, Python8000 PID26460 유지(스크립트도 already running 확인). 8089 PID30176/8001 PID17872 유지. 실행 중 WAR 덮어쓰기 없음, 기존95ba.../중간6c9c... WAR 모두 보존. EmpCountChatbot/Emp3Workspace 바이트코드도 기존 배포와 동일 확인.
- 세로 재적용 종료 직후 Get-ManagedProcess에서 Managed WAR path mismatch가1회 발생했다. 추가 종료 조작 없이 읽기 전용으로 PID36008 부재/8088 리스너0/Get-ManagedProcess null을 재확인했고, 동일 JVM의 Tomcat Graceful shutdown complete 및 Hikari Shutdown completed 로그를 확인했다. 이를 근거로 새 서버를 기동했다. 종료 경계 재검사 경합 가능성은 있으나 정확한 CIM 필드 소실은 미확정이며 실행 스크립트는 수정하지 않았다. 강제 종료·신원 검사 완화 없음.
- 기존 이름 팝업은 이전 가로 코드가 남아 있었으므로 정상 새로고침 후 세로 제목/8개 막대/실제 화면을 다시 확인했다. 이전 가로 결과를 최종 세로 검증 PASS로 사용하지 않았다. 재로그인으로 무효화된 기존 대화는 수동 새 대화로만 다시 시작했고 서버 권한 우회 없음.

| 실제 최종 세로 화면 검증 | 결과 | 근거 |
|---|---|---|
| 부서별 직원 수를 표로 보여줘 |PASS|8개 세로 막대·표8행, 부서명과6/5/4/1/1/1/1/1명 모두 일치, 직접 소속/2025-12-31 안내|
| 전체 부서의 평균 연봉을 비교해줘 |PASS|8개 세로 막대·표8행 정확한 소수 금액 일치, KRW/팀 포함/산정·제외 표시, 실제 화면 캡처|
| 2024년 부서별 평균 연봉을 비교해줘 |PASS|2024-12-31/8개 값 일치/전체 평균54,269,871.22원, 이전2025 그래프·표와 직원 수 카드 유지|
| 독립 팝업/좁은 창 |PASS|853x1019 실제 창, 그래프 내부 가로 스크롤로 영업·물류구매 등 마지막 열까지 접근 확인, 이름·금액·입력창 보존|
| 로그아웃 |PASS|팝업 로그인 화면 전환, 세로 그래프/표/연봉 수치 모두 삭제|
| 제한 OPERATOR 직원 수 |PASS|FIN 회계재무6명 막대1개·표1행만 표시, 타 부서 이름·값 미노출|
| 제한 OPERATOR 연봉 |PASS(거부)|COMPENSATION_READ 없음. 서버 거부 후 기존 그래프/표 삭제·입력 잠금, 감사 DENIED 대조|

- 최종 세로 요청의 Java/Oracle 감사ID: 직원 수 a167f689-ac16-44ee-97e0-02d80d8b1fa7(READ7),2025연봉76c56c7f-4b5d-4eb1-9afc-f8d6c3c60b8a(READ9),2024연봉a47bbc03-5a26-49f8-b6b6-2c2b7ef20612(READ9),제한직원수6f76692d-2e24-4fec-9401-bc683d62d353(READ7),제한연봉2d7bab13-c294-44f3-8fda-76d46838f467(READ1+SECURITY DENIED1). 내부 Python HTTP200은 Java 조회 성공과 구분했다.
- SELECT 확인 구간 ID13372~13458은 자동 감사87건(EMP3 READ83/AUTH3/SECURITY DENIED1)이며 중간 가로 화면 검증과 화면 초기 조회도 포함한다. 이전 기록 수정·삭제 및 수동 DML/DDL 없음. 감사 실패 강제 유도·실제 권한 회수·600px 미만 실기기·최종 세로 확대 모달 실브라우저는 NOT TESTED이며 기존 Mock/소스 검증과 구분한다.
- 백업: `.runtime/chatbot-comparison-graphs-before-20261221-092939`(작업 전4파일), `.runtime/chatbot-vertical-before-20261221-093954`(세로 변경 전4파일). 기존 백업은 모두 보존했다.
- 최종 판정: 요청한 실제 ERP 두 질문의 세로 그래프+표 표시와8개 값 일치 완료. 현재 제한 계정의 마지막 거부 뒤 결과는 삭제/입력 잠금 상태다. 소스 저장/문서 기록 완료, commit/push/공개 전환/6단계 미착수. 이 범위에서 종료한다.
