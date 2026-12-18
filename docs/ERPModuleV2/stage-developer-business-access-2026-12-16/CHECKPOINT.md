# DEVELOPER 전체 업무 접근 — 2026-12-16

## 1. 승인 정책
- 최신 사용자 명시 지시에 따라 기존 EMP3의 DEVELOPER grant 필수 정책을 대체한다.인증된현재DB DEVELOPER는전체ERP업무접근,USER/OPERATOR는기존정책유지.Oracle DBA/시스템권한과계정역할변경은포함하지않는다.CHATBOT_USE는업무조회권한이아닌분리된사용권한으로유지했다.

## 2. 최소 수정
- Emp3Policy.java:기존활성·승인계정조회후인증authority와현재DB ROLE를둘다확인,DEVELOPER이면해당dataset의모든E3_ORG ID를scope에포함.직원identity를임의생성하지않고self/assigned우회없음.모든업무capability의공통require/has경로로후속권한도처리한다.기존비개발자grant·기간·행·필드필터유지.워크플로검증/계산식/실제자료시간필터는건너뛰지않는다.
- LatestPermissionFilter.java:DEVELOPER도매요청현재DB사용자역할·활성상태를갱신,강등후과거DEVELOPER세션재사용차단.기존USER/OPERATOR처리·CSRF·감사·SSE구조유지.
- Emp3PolicyUnitTest.java:현재DB확인개발자의전체조직/기간·읽기/쓰기/승인/미래capability테스트,DB강등/authority미일치거부.기존자동거부테스트는현재DB확인이없는오래된authority거부로이름정정.
- 신규LatestPermissionFilterTest.java:개발자강등시ROLE_OPERATOR와명시업무권한만유지,DB실패시503/업무chain미실행.Mock검증.
- Emp3AccessGrantAdminTest.java:기존개발자거부fixture가현재DB ROLE확인을제공하지않는테스트임을이름에명확화,기존기대값/검증유지.다른소스변경없음.

## 3. 검증
- Java115 PASS/FAIL0:정책8/EMP3권한관리20/계정권한7/챗봇권한20,이후필터2/챗봇44/직원보고서14.기존USER/OPERATOR명시권한/회수/권한조회실패차단회귀유지.전체테스트·Oracle쓰기테스트실행없음.
- bootWar -x buildReact -x syncReact PASS.기존검증된프런트/확대CSS/성과연결산출물재사용,Java권한변경만새빌드.실제로그인·성과수치·COUNT·감사행확인은아직NOT TESTED.

## 4. 적용·보존
- 기존8088 PID3064/실행경로/run ID/시각/hash검증후정상stop신호로종료,포트해제.새artifact별도복사/기존WAR보존/실행중덮어쓰기없음.
- 새PID2080,run ID8af7a0f841184e35bce81b550f62f4a9,시작2026-12-16T06:27:51.6685020Z,WarPath .runtime/chatbot-layout-8af7a0f841184e35bce81b550f62f4a9/ERPModuleV2.war,hashBC2E6818327E0173D3EC6B80A0DF7F50271D2DB2C774F83D9D332615FC878080.기존수동준비Start-ChatbotLayout.ps1로시작/ready/login200확인.별도배포경로는기존공통관리함수의고정경로와다르므로runtime기록기반신원확인이필요하다.
-8089PID30176/8000PID30504/8001PID17872유지.Python/React/모델/V1/Oracle업무데이터·스키마·계정·권한DML없음.정책변경은서버소스에만적용,기존미커밋/미추적보존.Gitstage/commit/push없음.

## 5. 다음 한 동작
- 사용자직접로그인후devil2026의현재DEVELOPER역할/EMP3capabilities확인,영업부성과실제수치·출처·기간/COUNT/감사조회검증.안전성미확인시중단,자동권한추가·Oracle DML없음.

### 최종 실제 검증 — PASS, 이번 단계 종료

- 사용자 직접 로그인 후 메인 ROLE:DEVELOPER 확인. 기존 EMP3 조직도23노드 정상, 평가·통계/연봉/인건비/목표·실적/업무 성과/기여도/평가 관리 메뉴 표시. 별도 읽기 전용 Oracle SELECT에서도 활성·승인 계정 devil2026의 현재 ROLE=DEVELOPER 확인. 계정 역할/권한/업무 데이터 쓰기 없음.
- 실제 네 질문을 각각 새 대화로 실행: `영업부 성과 분석해 줘`, `영업 성과 보여줘`, `SALES 성과 분석`, `2025년 영업부 성과 분석해 줘` 모두 성과 결과 카드 PASS. 조직SALES, 조회2025-01-01 이상~2026-01-01 미만, 기준일2025-12-31 일치. APPRAISAL_READ 부족 차단 해소. 각 질문의 Python 내부통신200/NONE,244/121/102/110ms는 Python 구간만의 지연이며 전체 성과 조회 시간은 별도 정밀 계측하지 않았다.
- 실제 표시 승인 업무 성과 가치2,317,456,143.88 KRW. 기존 Insights.manpower 산식의 기간 전체 하위 조직 소속 원가와 같은 하위 조직 프로젝트 승인 가치이며 개인 귀속 합이 아니다. 합성 성과/실제 매출 아님/상하위 재합산 금지 문구 확인. 이 금액 범위와 직접 소속 평가 범위를 혼동하지 않는다.

|직접 소속 평가 기간|부서 목표 달성 목표|실적|기존 적용 점수|MANAGER 임시 평균|
|---|---|---|---|---|
|2025 Q1|465|459.59282762|98.83716723010752688172043010752688|66.98|
|2025 Q2|259|270.72588008|104.5273668262548262548262548262548|67.99|
|2025 Q3|420|400.53318857|95.36504489761904761904761904761905|74.55|
|2025 Q4|284|314.36941222|110.6934550070422535211267605633803|72.32|

- 각 분기 직접 소속 평가1건, 모델MANAGER v1. 실제값/추정값/결측을 구분하고 Q4 추정 공정한 갈등 조정의 입력5/5와 적용 점수 자료 없음(추정 허용 정책에 따른 기존 계산 결과)을 확인. 세부 근거 펼치기에서 Emp3Analysis/Emp3EvaluationService·동일 원천·모델 버전별 최신 회차·임시 통계·확정 검토 대기 표시 확인. 공식 평가 확정으로 표현하지 않는다.
- 기존 COUNT 실제 회귀: `2025-12-31 기준 영업부 직접 소속 직원 수 알려줘`→영업(가상)1명, 직접 주 소속 중복 제외/합성자료 PASS. 성과 화면 스크린샷 도구 출력도 확인했다.
- 기존 관리자 일반 감사 API는 EMP3 domain을 의도적으로 제외하므로 이를 수정하지 않았다. 승인된 감사 확인 목적의 .runtime/Check-DeveloperAudit.java에서 SELECT만 실행해 지정5요청의 ACTOR/DOMAIN=EMP3/ACTION=READ/RESULT=SUCCESS를 대조했다. 자격 증명은 환경에서만 읽고 출력하지 않았다.

|요청|감사 request ID|성공 행 수|ID 범위|
|---|---|---|---|
|영업부 성과 분석해 줘|be89c086-c5a6-48d9-bb9f-405b5084458a|457|1743~2199|
|영업 성과 보여줘|6c5897a8-1641-48de-be22-581a981b8516|457|2200~2656|
|SALES 성과 분석|c6ffcdce-abbb-4431-9785-218be5c38e9a|457|2657~3113|
|2025년 영업부 성과 분석해 줘|fdae19a1-03d5-42f4-9b61-1be36250d502|457|3114~3570|
|COUNT|fefda2c3-cc62-4a7e-bb61-e62b7b36859a|7|3571~3577|

- 위5요청 합계1,835행은 기존 원천/페이지별 필수 감사 방식의 결과다. 이번에 감사 정책을 추가·변경하거나 기록을 삭제하지 않았다. 로그인/화면 로딩 등 별도 요청의 전체 감사 건수 증감으로 해석하지 않는다.
- 최종8088 PID2080/별도WAR BC2E6818…/stderr0bytes.8089 PID30176/8000 PID30504/8001 PID17872 유지. Java115 PASS 및 실제 DEVELOPER 목표 충족. 일반 USER/OPERATOR 권한 차단은 기존/신규 Mock 회귀 PASS이며 이번 실제 계정 전환 로그인·SSE 정밀 검증·감사 장애 주입은 NOT TESTED. DB 권한·계정 변경/업무 계산식 변경·V1 변경/commit·push 없음. 이번 단계 종료.
