# I01 — 최소 연결 사전 조사·재개 체크포인트

기준일: 2026-12-10 (Asia/Seoul). I01-B 재개 후 실제 데이터/기존 grant 부재로 중단(구현 전). 아래 I01-A 기록은 보존하며 최신 결과는5항 말미를 따른다. ERP 기준2a5b9ca, 연구 기준c807173. 두 저장소 시작 작업트리 깨끗함. 최신 사용자 I01 지시가 과거10-2/ERP 연결 미승인을 이 한정 범위만 대체한다. 중단 조건 때문에 범위를 확대하지 않았다.

## 1. 확인 범위·재사용 후보

AGENTS/STATUS/PROJECT_CONTEXT, ROADMAP의8/10단계, MODULE_CATALOG/MODULE_REUSE_DESIGN의 관련 부분, AI_CHATBOT_DESIGN/TOOL_CONTRACT_DESIGN/SECURITY_DESIGN 및 아래 실제 소스만 조사했다. 과거 보고서/실험 전체 재분석 없음.

- src/main/java/jin/boot/erp/service/EmpService.java: findAll/findById는 현재 EMP 목록/단건. EmpRepository는 부서별·기준일 count 조회를 제공하지 않는다. GET /api/emp/selectAll은 급여·수당 포함 전체 DTO이며 부서/asOf 필터가 없다. 목록을 새로 세는 wrapper는 신규 집계 로직이므로 이번 금지 범위에서 만들지 않았다.
- DeptService/DeptRepository/Dept.java: DEPTNO 정수·DNAME. findAll/findById만 있고 이름 unique 조회·시점 조직 매핑 없음. 삭제 메서드의 EMP COUNT SQL은 쓰기 트랜잭션의 삭제 방어 로직으로 조회 서비스가 아니다. 이를 호출/복제하지 않았다.
- Emp.java: 현재 부서/입사일은 있으나 재직·퇴직/배치 이력으로 asOf headcount를 계산하는 서비스 계약 없음. 입사일 필터만으로 과거 재직자를 추정하지 않는다.
- GET /api/emp3/{dataset}/chart → Emp3Workspace.chart(dataset,asOf): 기존 HR_PROFILE_READ·dataset/기간/행 scope를 적용하고 허용 범위 내 재직자·직접 소속·중복 제외 headcount, 하위포함 totalHeadcount/FTE를 제공한다. rows는500초과 시422이며 일부만 세어 전체인 것처럼 반환하지 않는다. 직접/하위포함 의미는 구분해야 한다. DEPT/EMP와 독립된 E3 조직ID/dataset이며 이름만으로 연결하지 않는다.
- SecurityConfig.permissionAccess: 레거시 READ는 DEVELOPER 또는 EMP_READ를 가진 OPERATOR/USER. ROLE_ADMIN은 현재 정책에 없으며 '관리자 이상'을 DEVELOPER만/OPERATOR 포함 중 임의 확정할 수 없다. URL policy는 private이며 EmpService 직접 호출은 인가를 보장하지 않는다.
- LatestPermissionFilter는 매 요청 최신 계정/권한 재조회, 실패 시401/503으로 차단한다. Emp3Policy는 현재 enabled/승인 계정·현재/요청기간 grant 교집합을 검사하고 시스템 역할만으로 HR grant를 주지 않는다. 새 챗봇 conversation/epoch 검사는 아직 구현되어 있지 않다.
- Emp3Service.list 및 Emp3Audit는 민감 READ 응답 전 감사 append 성공이 필수다. 실제 chart 호출은 Oracle SELECT만으로 끝나지 않고 감사 쓰기가 수반된다. 이번 '테스트는 조회만' 조건에서 실제 호출/감사 쓰기를 실행하지 않았다.
- AnalyticsClient/python/app/main.py/server.py: 고정 loopback·내부키·본문/응답상한·timeout을 가진 EMP2 점수 분포 전용 통신. 내부 /health 및 /internal/v1/emp2/distribution만 구현. NLU/session/intent endpoint 없음. 이 경계는 재사용 후보이나 기존 분포 요청에 질문을 끼워 넣거나 Python에 DB/세션 권한을 넘기지 않는다.

## 2. 구현 전 중단 사유

1. 레거시 EMP를 대상으로 하면 기존 기준일별/부서별 직원 수 서비스가 없다. 신규 SQL/집계 금지 조건을 만족하며 그대로 재사용할 수 없다.
2. EMP3에는 집계가 있으나 대상 dataset/실제 조직ID, 직접소속/하위포함 선택, 계정의 기존 HR grant를 확인하지 않았다. 합성 DEMO-03 또는 영업부라는 이름을 실제 조직ID로 간주할 수 없다.
3. '관리자 이상'과 기존 DEVELOPER/OPERATOR/USER·HR grant의 정확한 교집합이 미확정이다. 기존 권한을 확대하거나 서비스 인가를 생략하지 않았다.
4. 모델을 호출할 내부 endpoint·Java 대화 소유권/상태/권한회수 연결은 현재 없다. 기존 통신이 이미 챗봇에 안전하게 연결된 것으로 간주하지 않는다. 새 계약 범위는 위 데이터/권한 결정 뒤 확정해야 한다.

사용자 중단 조건(직원 수 서비스 부적합/계산·조직·권한 불명확)에 따라 I01-B/C 구현·서버실행·실데이터 조회를 시작하지 않았다.

## 3. 최소 재개 결정

- 우선 대상 선택: (A) 기존 EMP3 chart 재사용 — 명시 dataset/asOf/인가된 조직ID와 headcount 또는 totalHeadcount를 지정하고 실제 기존 HR grant 보유 계정을 사용한다. 또는 (B) DEPT/EMP 현재 저장행 수 — 과거/재직자 수로 표현하지 않는 집계 서비스의 별도 최소 구현 승인이 필요하다. 새 SQL/집계 금지를 유지하면 B는 진행 불가다.
- 역할 조건: 허용할 정확한 기존 시스템 역할과 EMP_READ 또는 HR_PROFILE_READ/행 scope의 교집합을 확정한다. 관리자 역할로 HR grant를 자동 부여하지 않는다.
- EMP3 실환경 검증 시 기존 필수 감사 append의 명시 허용 또는 모의 감사만 사용하는 검증 구분이 필요하다. 기존 감사 테이블/기록 삭제·계정/grant 변경은 제안하지 않는다.
- 그 후 loopback/내부키/상한/timeout을 보존하는 EMP_COUNT 전용 NLU 계약과 Java 소유 상태·재인가 연결의 최소 구현 범위만 승인·검증한다. 일반 registry/UI/다른 업무/EMP3 확장은 포함하지 않는다.

## 4. 검증 상태

SOURCE REVIEW: 위 API/서비스/권한/계산/감사/통신 경계 확인. 신규 자동 테스트·모의 통합·실환경 검증은 NOT TESTED(중단 조건으로 구현 없음). 연구95 PASS는 c807173 기존 기록 재사용이며 이번 실행 아님. ERP 관련 기존 기록을 새 PASS로 집계하지 않았다. 직원 수/조직 존재/조회 기준일은 NOT TESTED이며 숫자를 반환하지 않았다. 모델/데이터 변경·재학습/평가·Oracle 접속/SQL·계정/감사쓰기·V1·프로세스 변경 없음.

## 5. 저장·다음 한 동작

변경은 이 파일, ERP docs/STATUS.md·docs/ROADMAP.md 및 연구 docs/STATUS.md·docs/I01_checkpoint.md 총5문서만 로컬 저장. 정상 완료 조건 미충족으로 commit/push하지 않는다. 두 저장소는 독립 유지. 다음 한 동작은 위 대상·역할·감사 검증 범위의 사용자 결정이다. I01 중단, M01/F01~F04 완료·연구 gate=false 유지.


**I01-B 재개 결과 — 2026-12-10**

최신 승인으로 대상은 기존 EMP3 집계, 챗봇 업무 조회는 DEVELOPER만 허용하고 기존 HR grant/행·기간 권한을 교집합 적용, 기존 필수 감사 INSERT·서버 시작/종료가 허용됐다. 앞선 역할·감사 미승인 사유는 해소됐으며 전체 ERP 역할정책에는 확대하지 않는다. 원본 데이터·grant 변경은 여전히 금지다.

집계 의미 SOURCE REVIEW:
- Emp3Workspace.chart의 headcount는 요청 asOf의 [당일,다음날)에 유효한 고용 이력이 있는 직원 중 허용 scope의 직접 주 소속 인원이다. totalHeadcount는 허용된 하위 조직을 포함한 distinct 인원이다. 서로 혼동하거나 상하위 수를 합산하지 않는다.
- org/employee/employment/assignment/reporting을 사용하며 appraisal/평가점수/평가대상 조건을 사용하지 않는다. 평가 대상자 수가 아니다. 고용 이력 없음·소속 없음·권한 밖·시점 밖·superseded 이력은 집계 입력에서 제외된다. 제외 인원의 총수를 별도로 계산/추정하지 않았다. 권한 밖 전체 조직 인원을 나타내지 않는다.
- 조직도는 직원ID별 assignment Map을 사용한다. 현 DATABASE 설계는 단일 주 소속 중심, 관리 겸직은 RESPONSIBILITY다. 복수 동시 소속 전체의 headcount를 보장하는 구현으로 확대하지 않는다.500행 초과는422로 차단하며 일부 결과를 전체로 응답하지 않는다. 기존 집계/SQL/권한 로직을 변경하지 않았다.
- Emp3Policy.require + Emp3Service.list의 현재 계정/현재 및 요청기간 grant/행 scope 재검사와 Emp3Audit 필수 append를 재사용해야 한다. DEVELOPER 역할만으로 HR 접근을 허용할 수 없다. 기존 chart에는 챗봇 전용 DEVELOPER 제한이 추가된 상태가 아니며, 연결 미구현 상태다.

실제 읽기 전용 준비점검 PASS:
- 기존 Project.Common.ps1의 설정/Java/Oracle driver 탐색을 재사용, 비밀값은 환경으로만 전달했다. 진단 코드 .runtime/I01Readiness.java는 SET TRANSACTION READ ONLY 후 SELECT만 실행하고 rollback했다. 업무 집계 SQL/서비스는 만들지 않았다.
- E3_DATASET KIND 분포: SYNTHETIC1, LIVE0.
- 현재 활성/승인 DEVELOPER 중 유효한 HR_PROFILE_READ grant 보유 계정 수:0.
- E3_ORG NAME='영업부' 정확 일치:0.
- HR_PROFILE_READ grant 전체 행 수:0.
- 계정명/ID/비밀번호/연결값/직원 원문/급여는 출력하지 않았다. 이 결과는 준비 상태 점검이며 인증된 업무 조회 또는 실보안 통과가 아니다. 합성 dataset을 실제 운영 인원으로 제시하지 않았다. 다른 이름을 영업부로 임의 alias하지 않았다.

현재 중단 사유는 역할·감사 정책이 아니라 실제 조직/dataset·기존 grant 부재다. 신규 조직/직원/LIVE dataset·권한 부여가 필요하지만 이번에 금지된 원본/grant 변경이므로 수행하지 않았다. Python/Java 연결·서버실행·실제 chart/감사 INSERT는 하지 않았다. 실 직원 수/기준일 결과 반환·인증/회수/직접Python 우회 테스트는 NOT TESTED. 모델/연구95개·ERP 회귀는 구현 변경 없음으로 재실행하지 않고 기존 결과와 구분했다.

문서5개만 기존 파일에 갱신(이 체크포인트/ERP STATUS·ROADMAP/연구 STATUS·I01_checkpoint). 별도 로컬 진단파일1개는 .runtime의 Git 제외 산출물이며 소스/모델/데이터 수정 없음. commit/push는 정상 완료 조건 미충족으로 미수행. 다음 한 동작: 실제 dataset/영업부 조직 및 DEVELOPER의 기존 HR_PROFILE_READ scope가 준비된 대상 환경을 확인한다. 별도 승인·정상 관리 절차 없이 데이터를 만들거나 grant를 부여하지 않는다. 준비 후 기존 집계 범위/기준일을 확인하고 최소 연결을 재개한다.


**I01-P 준비 점검 완료 — 2026-12-10(권한 변경/연결 금지)**

최신 사용자는 기존 SYNTHETIC를 명시 대상으로 선택하고 조직·기간·DEVELOPER/HR grant·관리절차만 READ ONLY 확인하도록 승인했다. 과거 LIVE/영업부 부재는 이 합성 검증의 차단 조건이 아니다. 이번 단계는 감사 INSERT도 포함한 모든 Oracle 쓰기를 금지하며, I01-B의 쓰기/구현 승인을 자동 재사용하지 않는다.

- dataset: SYN-full-009a46312bca, 가온제조유통 — 합성 연구 전용, SYNTHETIC. 적용기간 [2021-01-01,2026-01-01). 추천 asOf=2025-12-31, chart 요청구간[2025-12-31,2026-01-01). 조직은2021-01-01부터 유효(종료 NULL), dataset 자료기간을 넘는 현재2026-12-10을 합성 직원 수 기준일로 쓰지 않는다.
- 실제 부서명/ID: 회계재무 (가상)/FIN, 인사총무 (가상)/HR, 경영기획 (가상)/PLAN, 생산 (가상)/PROD, 품질관리 (가상)/QA, 연구개발 (가상)/RD, 영업 (가상)/SALES, 물류구매 (가상)/SUPPLY. 팀은 PROD_T1~3, QA_T1~2, RD_T1~2, SALES_T1~2, SUPPLY_T1~2가 존재한다. SALES는 영업부라는 alias로 바꾸지 않는다.
- 추천: 영업 가상 팀1/SALES_T1. 영업 계열 질문을 유지하면서 하위 조직이 없는 leaf를 사용해 범위가 단순하다. parent=SALES. 기존 소속/고용의 유효·비superseded 행 존재를2025-12-31 조건의 EXISTS로 확인했다. FIN/HR도 같은 조건 자료가 존재한다. 업무 headcount 숫자를 새 SQL로 집계하지 않았고 chart를 호출하지 않았다.
- 집계: headcount=권한 범위 내 해당일 재직·직접 주 소속 직원, totalHeadcount=권한 범위의 하위포함 distinct. SALES_T1은 하위 없음이 기존 관계 조회로 확인돼 같은 범위가 된다. 평가 대상자 수가 아니며 권한 밖/고용·소속 없음·유효기간 밖/정정으로 대체된 행을 포함하지 않는다. 전체23조직(회사1/사업부3/부서8/팀11)이 존재하나 현재 계정 grant가 없어 chart로 접근 가능한 조직은 없다. 인원 자료 존재와 실제 인가된 결과 반환은 구분한다.
- 계정: ACCOUNT.ID=1, ROLE=DEVELOPER, ENABLED=1, REGISTRATION_PENDING=0 확인. 비밀번호/해시/계정명 출력 없음, 실제 로그인은 미검증. HR_PROFILE_READ grant 전체0. DEVELOPER 역할은 HR grant를 대신하지 않는다.
- 최소 필요 grant(미적용 제안): actor_account_id=1, dataset=SYN-full-009a46312bca, capability=HR_PROFILE_READ, scope_kind=ORG, org_id=SALES_T1. 부모 SALES/COMPANY 전체를 허용하지 않는다. SELF/ASSIGNED는 LIVE ACCOUNT 동일인 매핑이 필요하므로 SYNTHETIC 준비에는 부적합하다. 보수/평가/쓰기 capability 불필요.
- 기간 주의: Emp3Policy는 VALID_FROM<=조회 start, VALID_TO>=조회 end와 현재 TRUNC(SYSDATE) 유효성을 모두 요구한다. 본 점검일2026-12-10에 승인·검증한다면 예시 최소 구간은 [2025-12-31,2026-12-11)로 두 날짜 조건을 포괄해야 한다(영구권한 아님). 실제 적용일이 바뀌면 종료일을 재검토해야 한다. 과거 하루 grant만으로 현재 조회를 허용할 수 없고 이 정책을 완화하지 않는다.
- 관리절차: IMPLEMENTATION의 기존 절차는 운영자가 대상 계정/업무/조직/기간을 결정하고 별도 검토 후 E3_ACCESS_GRANT를 등록하는 것이다. 현재 소스에는 전용 grant 부여/회수 API/UI가 없고 records allowlist에도 ACCESS_GRANT가 없다. 기존 일반12개 권한 관리 화면으로 HR grant를 부여할 수 없다. 적용·회수는 별도 명시 승인된 변경안/SQL·복구/검증 절차로 준비해야 하며 이번에는 생성·적용하지 않았다. 기간 종료/별도 승인 회수 후 매 요청 현재 DB grant 재검사로 차단하는 정책이며 실제 회수 테스트는 미실행이다.
- 감사: 이후 chart는 기존 scoped list마다 Emp3Audit→AuditStore 필수 EMP3/READ append가 성공해야 응답한다. 감사 비활성/실패는503, 원문 질문/직원 이름/급여는 기록하지 않는다. I01 재개 시 감사 INSERT 허용을 유지하되 이번 I01-P에서는 SELECT만 수행해 감사 쓰기0.

검증: 기존 .runtime/I01Readiness.java를 목적에 맞게 갱신, Project.Common.ps1의 설정/Java/driver를 재사용했다. SET TRANSACTION READ ONLY, SELECT, rollback만 실행(PASS); 첫 조회의 한글 stdout 인코딩 확인을 위해 이름을 ASCII Unicode escape로 재확인했다. 실제 직원명/급여/인증값 출력·DB 쓰기/권한 부여/회수·서버실행/연결/모델·업무 코드 변경·테스트 재실행 없음. 집계 실제 수치/로그인·HR 인가/감사/회수는 NOT TESTED. 기존 연구95 PASS를 이번 실행으로 세지 않는다.

I01-P 완료, I01 연결은 미구현 상태다. 다음 한 동작은 추천 대상·기준일과 위 최소 grant의 별도 부여/회수·검증 절차 승인 여부 확인이다. 준비 결과를 보고하고 대기하며 권한 변경·연결을 자동 시작하지 않는다. 이전5문서만 누적 갱신하고 기존 Git제외 진단파일을 재사용했다. commit/push 미수행.


**최소 grant 적용·회수안 준비 완료 — 2026-12-10**

최신 승인으로 기존 조사 재사용·SQL/절차 작성·ERP의 승인된문서/SQL commit/push만 수행한다. [GRANT_PLAN](GRANT_PLAN.md)에 실제허용자원/넓은기간/하위포함·고유키/중복중단·정확회수/검증·후속승인을 일원화했다. db/design/i01_sales_t1_grant_apply.sql·revoke.sql은 검토용이며 실행하지 않았다. 고유키 I01P_A1_SALES_T1_HR_20261210, 계정1/dataset SYN-full-009a46312bca/HR_PROFILE_READ/ORG SALES_T1/[2025-12-31,2026-12-11), 적용일2026-12-10로 고정. 하루전용·count전용 제한이 아니며 기존 HR개인행·공통메타 접근 범위를 숨기지 않는다. 날짜/leaf/계정/기존grant 조건이 다르면 중단한다.

기존3문서+새SQL2+절차1=ERP6파일만 저장·정적검토·전송 대상으로 한다. 연구2개 로컬문서는 보존하고 변경/전송하지 않는다. 이번 실제DB 조회/SQL실행/쓰기/서버·민감조회·테스트·전체SHA없음. 소스/모델/테스트/DB불변. SQL구문컴파일/실보안·감사 NOT TESTED. 최종commit/push/SHA는 실제이력/완료보고로 확인하고 반복커밋하지 않는다. 다음 한 동작은 위 실제DB/감사쓰기의 별도사용자승인 대기다.

정적 결과: 스키마8컬럼/고정값·UNISTR실제조직명·DML범위·예외rollback·자동commit없음·절차링크/비밀정보패턴0 PASS. 허용ERP6파일만명시stage, GitHub metadata private 확인. Oracle컴파일/실행/실보안은NOT TESTED이며전체테스트/전체SHA재실행없음.


**실제 적용·회수 검증 착수 체크포인트 — 2026-12-10**

최신 사용자가 검토bf8921f의 지정신규grant INSERT1/COMMIT·실제인증/민감조회/기존감사INSERT·채번·검증후정확DELETE1/COMMIT·기존세션차단·필요서버시작/종료를 승인했다. 챗봇구현/계정·원본·기존grant·schema변경은 제외한다.

시작HEAD=bf8921f2e88c122aa84305e9f105a4aad3eefc85, ERP작업트리clean·SQL2개 기준diff없음. 연구기존 STATUS수정/I01_checkpoint신규는보존. READ ONLY SELECT DUAL로Oracle TRUNC(SYSDATE)=2026-12-10 확인(날짜우회없음).

시작전8088/18089/18090/18091리스너없음, 기록된예전V2는종료상태. 기존 Project.ps1 Start -SkipBuild -NonInteractive로 시작: V2 PID12552/runId76ed93ff9b2f4c6986b5358f24b38468/8088, 동반Python PID29660/runIdffd789698d9b4598a14a51481acbe036/8000(이번시작생성시각2026-12-10T01:47Z). 서버소스/설정변경·재빌드없음. 이번에시작한프로세스만종료예정.

요청계획: 실제계정1로그인→auth/me를ACCOUNT.ID1과대조→부여전 chart(2025-12-31)거절→적용/commit→동일chart 및 기존scoped근거·FIN/타dataset부재ID·asOf2025-12-30/2026-12-11→실감사READ기록최소대조→회수/commit→같은로그인세션chart거절. 실재타dataset교차인가·실감사장애재현은NOT TESTED로구분. 감사실패는기존 Emp3AuditTest 모의선택검증만사용하며운영감사를훼손하지않는다.

현재는실제로그인준비대기. IAB localhost:8088/login 열림, 입력된인증정보없음. 비밀번호/쿠키/토큰출력·인증우회없음. **grant 적용전이며 INSERT/COMMIT하지않았다.** 다음한동작은사용자의계정1정상로그인후principal/부여전차단확인이다. 검증중중단/실패시적용된grant가있으면승인된정확회수부터수행한다.


적용 즉시 기록: 서버 auth/me principal과 DB ACCOUNT.ID1/DEVELOPER/활성·승인 일치 확인, 동일브라우저세션 chart(asOf2025-12-31)는 EMP3_DENIED로 부여전차단. 지정키부재·Oracle2026-12-10·대상원본6테이블scope건수/감사ID baseline확인. 검토SQL의 DECLARE~END 블록을파일에서그대로추출해 전용JDBC세션(autoCommit=false)에서실행(SQL*Plus의SET/WHENEVER는JDBC rollback/예외처리로대응). 전체8컬럼정확1행확인후 **INSERT1·COMMIT 성공**, 키 I01P_A1_SALES_T1_HR_20261210. 로컬 .runtime/I01Execution.properties에APPLY_COMMITTED·UTC시각영수증저장(비밀없음). 기존grant/원본DML없음. 다음은권한유지조회·감사검증후승인된정확DELETE/COMMIT, 실패/중단시회수우선. 기존Emp3AuditTest선택3 PASS/FAIL0/ERROR0/SKIP0(2.335초), 모의감사실패검증이며실장애재현아님.


회수즉시기록: 동일로그인세션 chart(asOf2025-12-31)는조직SALES_T1만/headcount10/totalHeadcount10/직원10명·전원target확인. 기존scoped assignment/employment각고유직원10/유효기간/다음페이지없음으로대조. org목록은SALES_T1만·FIN/부모SALES비노출, 부재dataset I01-NO-SUCH-DATASET과기간밖2025-12-30/2026-12-11은EMP3_DENIED. 실재타dataset 검증은NOT TESTED. 실제감사baseline이후actor1 EMP3/READ/SUCCESS9행·SECURITY/ACCESS/DENIED3행, READ request그룹별[1,1,1,6]으로기존3개records조회+chart6자원과일치(원문/직원명/토큰미기록). 모의감사실패3개검증과실감사성공을구분하며운영감사장애를유발하지않았다.

승인된회수SQL블록을같은방식의전용JDBC세션에서실행, 적용영수증/전체컬럼1행을선확인후 **정확신규행 DELETE1·잔여키0·COMMIT성공**. .runtime/I01Execution.properties=REVOKE_COMMITTED. 감사기록삭제없음. 다음은로그아웃하지않은기존브라우저세션의동일chart차단확인·최종잔존/원본6테이블건수대조·이번시작서버만정상정리다.


**실제 임시권한 적용·검증·회수 완료 — 2026-12-10**

- 기준 bf8921f2e88c122aa84305e9f105a4aad3eefc85. SQL2개는기준과동일하며업무소스/계정/기존grant/인사·급여·평가원본/schema/연구저장소를수정하지않았다. 최신사용자승인범위만실행했다. 검토SQL의DB블록을전용JDBC트랜잭션에서그대로실행하고autoCommit=false·검증후명시commit·예외rollback으로SQL*Plus트랜잭션조건에대응했다. SQL파일자체/날짜검사는변경·우회하지않았다.
- 실제사용자정상로그인브라우저세션auth/me principal을DB계정1/DEVELOPER/활성·승인과대조PASS. 비밀번호/쿠키/토큰출력·인증우회없음. 같은세션부여전EMP3_DENIED → INSERT1/8컬럼정확1/COMMIT → chart2025-12-31 SALES_T1 headcount10·totalHeadcount10·직원10명전원허용조직 → DELETE1/잔여키0/COMMIT → 로그아웃/재로그인없이auth/me는DEVELOPER로유지된상태에서동일chart EMP3_DENIED. **회수후기존세션차단 PASS**, 만료에의한차단으로대체하지않았다.
- 근거대조PASS: 기존scoped assignment/employment각10행·고유직원10/기간유효·next빈값. 조직목록은SALES_T1만/FIN·SALES부모비노출. asOf2025-12-30/2026-12-11거절. 부재dataset I01-NO-SUCH-DATASET거절(실재타dataset교차인가검증은NOT TESTED). 응답원문에있는직원개별정보는보고서/로컬영수증에나열하지않고최소숫자/안전코드만기록했다. 모든HTTP응답상태숫자를별도수집한것은아니며브라우저가표시한EMP3_DENIED로차단을확인했다.
- 실제감사PASS: baseline이후계정1 EMP3/READ/SUCCESS9행, REQUEST_ID그룹크기[1,1,1,6]으로records3회+chart6자원과대응. 승인된실감사INSERT/시퀀스채번을수반하며기록삭제/초기화없음. 감사실패는선택실행Emp3AuditTest3 PASS/0 FAIL/0 ERROR/0 SKIP(2.335초)의모의검증이며실제감사장애/운영DB훼손/감사비활성화는하지않았다. 503 fail-closed 예외코드의소스확인과모의검증을실HTTP감사장애재현으로표현하지않는다.
- 최종DB확인PASS: 지정grant잔존0, 적용전후대상dataset의ORG/EMPLOYEE/EMPLOYMENT/ASSIGNMENT/REPORTING/ORG_PARENT6테이블행수불변. 행수대조가모든셀의불변증명은아니며실행DML은승인된신규grant INSERT/DELETE와기존감사뿐이다. 전체SHA/전체회귀는반복하지않았다. .runtime/I01Execution.properties는REVOKE_COMMITTED/remaining_grant0/source_counts_equaltrue·시각/안전집계만보존한다.

서버정리: 기존 Project.ps1 Stop을실행해V2 stop신호로정상종료했다. Python정리중`Python identity mismatch; unrelated processes protected`로명령종료코드1이발생했으므로스크립트전체PASS로기록하지않는다. 이후CIM PID12552/29660모두없음·8088/8000리스너각0을직접확인했다. 강제kill/타프로세스종료/보호검사우회/소스수정없음. 종료중식별오류의정확한원인은미확정이며필요시별도후속점검대상이다. 이번시작서버의최종잔존없음, grant잔존없음.

실재타dataset·실감사장애·모든브라우저/역할조합·챗봇Python연결은NOT TESTED. 본결과는지정합성범위의임시권한/기존API실검증이며챗봇연결완료/전체ERP보안인수가아니다. 기존GRANT_PLAN은당시준비안으로보존한다. 결과문서/STATUS/ROADMAP만검토후commit/push하며최종SHA는실제이력/완료보고로확인한다. 다음한동작은잔존권한없는상태에서이결과를검토하고별도I01최소연결범위승인여부확인이다. 자동재부여/연결확장금지.
