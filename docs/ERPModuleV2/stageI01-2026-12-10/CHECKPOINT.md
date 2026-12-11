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


**EMP_COUNT 최소 연결 구현 중간 저장 — 2026-12-10**

최신승인에따라설계전용경계는이번직접주소속HEADCOUNT1경로만구현승인으로대체. 기준ERP c344794/연구 c807173, 연구 STATUS/I01_checkpoint기존미커밋2파일보존·이작업커밋에포함하지않는다. 내부FastAPI/AnalyticsClient 인증·상한·timeout재사용, 연구erp_interpret.py는기존저장모델+NLU/Dialogue를bounded transcript로재사용. Python으로직원/chart/결과/세션cookie/DB자격을보내지않는다. Java새POST /api/chatbot/emp-count는DEVELOPER/CSRF·최신HRscope·인가orgsnapshot·sessionrevision·응답schema·집계직전/후재인가·기존chart/audit만사용한다. 신규집계SQL·모델학습·UI없음.

저장: Java컨트롤러/경계테스트·보안HTTP테스트, 내부transport추출·FastAPI어댑터·환경allowlist추가. 실제모델예시질문→measures확인→HEADCOUNT·EMP_COUNT·SALES_T1·2025-12-31·gatefalse확인. 기존95+신규5중신규5 PASS, FastAPI경계4 PASS/기존EMP2 Python7 PASS. 실제adapter→모델worker3.375초/ANALYSIS_READY 확인(4초worker예산). Java테스트초기컴파일/Mockito재설정오류수정후선택재검증중. 다음은Java검증·필요회귀·빌드·새경로실인증준비후grant적용/조회/회수·정리다. 아직이번grant적용/서버시작없음. 의미있는단위완료후재개.


연결 경계 최종 선택검증 저장: Java23 PASS(새경계10/새실HTTP보안2/기존transport4/security4/audit3), ERP FastAPI4+기존EMP2 Python7=11 PASS, 연구어댑터5 PASS. 기존연구95는core/model불변으로재사용. PowerShell수정2파일구문PASS·bootWar PASS. 신규Java상태저장은의존성/감사실패전에는확정하지않아기존transcript/revision/예산을보존하며권한실패는문맥폐기한다. 날짜READ ONLY확인2026-12-10. 이번grant미적용.

새POST실검증을위해기존절차서버시작중. ERP_CHATBOT_ENABLED=true와trusted research root/python은외부process환경에서만설정, 기존분포Python환경/설치불변. src/test/resources/i01-client는테스트용최소JSONPOST폼이며WAR에포함하지않고이번실행의명시static-locations로해당디렉터리만노출(전체.runtime공개없음), 기존CSRF/로그인사용·인증값표시없음. 다음실로그인/새경로부여전차단확인후에만임시grant적용한다. 서버/로그인/새실경로진행결과는계속즉시기록한다.


실검증로그인대기저장: 새WAR/연결소스의이번서버V2 PID8408/runId c81e49c062f34050a49badc1c81824e2/8088, Python PID10308/runId8735986cfd41422cabb25b42ed258f6a/8000(이번시작2026-12-10T04:46Z). 기존 Project Start -SkipBuild 성공. 내부신규 POST /internal/v1/chatbot/interpret는실제무키요청HTTP401 PASS(ERP조회없음). 새테스트클라이언트 /i01-client.html은정상로그인으로리다이렉트, 재시작으로기존세션재사용불가하여사용자계정1로그인필요. 비밀번호/쿠키/토큰열람없음. 아직이번grant INSERT/COMMIT없음. 로그인후새POST의403→적용→필요계산기준확인→실모델/기존chart결과/감사→회수→같은세션403·이번서버정리를진행한다. 기존chart검증을새경로PASS로대체하지않는다. 전체선택테스트완료되어별도백그라운드테스트/자동화/agent없음, 서버는수동로그인대기만한다.


새연결실검증 grant적용즉시기록: 실제정상로그인 auth/me DEVELOPER principal을DB계정1과대조, /api/chatbot/emp-count 최소클라이언트의기존CSRF POST는부여전HTTP403/I01_DENIED 확인. 기존검토SQL/Oracle당일2026-12-10·지정키부재·원본6테이블baseline확인후동일전용실행기로신규grant INSERT1/8컬럼일치1/COMMIT성공. .runtime/I01Execution.properties=APPLY_COMMITTED. 이번권한은새경로검증동안만유지하며실패/중단시정확회수우선. 다음은새POST의해석/누락확인/실count·범위밖·실감사·회수후동일세션차단이다.


새경로검증중안전회수: 부재dataset/기간밖2025-12-30·2026-12-11은새POST HTTP403/I01_DENIED, 권한목록밖회계재무질문은숫자없이CLARIFICATION_REQUIRED/scope/예산1, 명시새로시작WELCOME/예산0·revision2까지실모델응답확인. 이후사용자재개시원래질문요청은클라이언트'요청실패'로정상JSON을얻지못했다. 즉시승인된정확DELETE1/COMMIT을먼저수행해잔존0·원본6테이블행수불변확인(REVOKE_COMMITTED). 서버V2/Python리스너는유지되지만브라우저auth/me가정상응답을주지않아로그인유효성재확인필요. 서버로그에추출가능한예외type없음, 원인을Java집계/모델결함으로추정수정하지않았다. 테스트클라이언트만처리중표시/빈응답HTTP상태·LOGIN_REQUIRED표시를보완(backend보안변경없음). 아직새경로count10/회수후같은정상인증세션403은미완료. 준비된로그인에서계정1재인증후현재일/키부재재확인·동일최소grant검증을계속한다. 현재grant없음.


재인증검증재개: 사용자계정1정상재로그인후새POST부여전403/I01_DENIED재확인. 이전실패사이클grant는정확회수/잔존0완료. Oracle2026-12-10/동일대상·키부재재검증후동일검토SQL신규1행INSERT·8컬럼일치·COMMIT성공(APPLY_COMMITTED), 즉시저장. 승인된같은최소범위의검증재시도이며기존행재사용/기간연장없음. 다음실질문·계산기준확인→결과/감사→정확회수·동일세션차단을연속진행.


최신사용자범위고정: 완료분석/테스트/403반복없이남은실count·감사·회수만수행. 직전새POST HTTP502는숫자없음, 즉시정확회수COMMIT완료. 내부실모델단일응답은HTTP200/EMP_COUNT/계산기준확인으로관찰됐으나새경로성공으로대체하지않음. 남은조회재시도전Oracle당일·기존키부재·동일대상precondition을통과해동일최소grant신규1행적용/8컬럼일치/COMMIT완료(APPLY_COMMITTED). 자동기간연장/기존행재사용/새설계/테스트없음. 이번시도후성공여부와무관하게정확회수·최종잔존·서버정리/결과전달로종료한다.


새경로실성공·회수즉시저장: 같은실제계정1로그인에서원질문'2025년12월31일영업가상팀1의재직인원수는?'→실모델CLARIFICATION_REQUIRED/measures·revision1·budget1→'실제직원수'확인→새POST HTTP200 COUNT_RESULT/영업가상팀1/2025-12-31/headcount10/직접주소속재직자·중복제외/synthetictrue/revision2. 기존chart값을하드코딩하지않고신규실경로응답으로확인. 이전HTTP502시도는실패로보존하고이번성공과구분. 실감사계정1 EMP3/READ/SUCCESS8행/요청그룹[1,7](조직후보1 + 다음요청후보1/chart6)확인. 즉시동일신규grant정확DELETE1/COMMIT성공·잔존0·원본6테이블행수불변확인. 다음은같은정상로그인세션회수차단과이번서버정리·최소문서/작업파일전달만남음. 추가분석/테스트/범위밖403반복없음.


**I01 EMP_COUNT 최소 연결 실검증 종료 — 2026-12-10**

실제경로: 기존로그인/CSRF POST /api/chatbot/emp-count → 현재DEVELOPER/Emp3Policy HR_PROFILE_READ·dataset/기간인가 → 기존scoped org후보만내부loopback/키경계로Python → 고정신뢰연구Python의저장TF-IDF+LinearSVC/Nlu/Dialogue → 엄격한해석후보DTO → Java최신권한재검사 → 기존Emp3Workspace.chart/Service/필수Audit → 최소COUNT_RESULT. 직원/chart/결과를Python에전송하지않고Java신원/역할을client/Python에서받지않는다. 새집계SQL/모델학습/운영UI/다른업무없음. gate=false유지.

실질문: '2025년12월31일영업가상팀1의재직인원수는?' → EMP_COUNT/단일SALES_T1/일자2025-12-31·measures확인요청(budget1/revision1) → '실제직원수' → HTTP200 COUNT_RESULT/영업가상팀1/headcount10/asOf2025-12-31/직접주소속재직자·중복제외/synthetictrue/revision2. Javafixture77결과검증으로10하드코딩없음확인. 최종성공사이클실감사EMP3/READ/SUCCESS8행/요청그룹[1,7]확인·보존. 회수SQL정확DELETE1/COMMIT·잔존0후같은로그인세션의동일새POST HTTP403/I01_DENIED, 이어auth/me는같은계정/DEVELOPER유지확인. 실제모델/새경로검증완료이며과거chart검증을대신보고하지않는다.

이작업의임시grant는총3회1행적용/각회정확1행회수·COMMIT: 중간2회요청/로그인·502실패시회수우선원칙으로끝냈고마지막1회질문/확인/결과·감사·같은세션회수를완료했다. 매회동일검토일/기간·키부재/대상precondition, 동시잔존최대1행, 기존grant재사용/수정/기간연장없음. 중간실패는PASS로바꾸지않고위기록에보존했다. 사용자범위고정후새분석/리팩터링/전체·기존403테스트재실행없이남은조회/감사/회수만수행했다. 502정확원인은미확정이며추가원인분석은이번범위에서종료한다.

기존선택결과재사용: Java23 PASS/FAIL0/ERROR0/SKIP0(연결경계10·실필터/모의신원2·기존transport4/security4/audit3), ERP Python11 PASS(새경계4/기존EMP2 7), 연구신규어댑터5 PASS. 기존연구95 PASS는core/모델/자료불변으로재사용·재실행없음. 실제내부무키HTTP401, 새경로부여전403·부재dataset/기간밖403·권한목록밖조직확인요청/숫자없음은완료기록재사용. 감사실패/타역할·Python오류/응답위조/FTE·복수조직·다른의도/오래된revision·권한변경문맥검사는격리/모의이며실감사장애/실재타dataset교차인가/전체ERP보안인수는NOT TESTED.

최종정리: 신규grant잔존0·원본6테이블대상행수전후불변(셀전체불변SHA증명아님). 이번V2 PID8408/run c81e49c062f34050a49badc1c81824e2와Python run8735986cfd41422cabb25b42ed258f6a는기존Project.ps1 Stop으로Python/V2 graceful shutdown·port release PASS, 8088/8000리스너0확인. 이전종료스크립트문제개선/보호검사우회·타서버종료없음. 남은테스트/worker/자동반복없음.

실행opt-in: ERP_CHATBOT_ENABLED=true, 기존ERP_ANALYTICS_ENABLED/loopback URL/내부키 및ERP_CHATBOT_RESEARCH_ROOT·ERP_CHATBOT_PYTHON(신뢰된모델호환환경)을외부설정. 기본비활성, 모델준비/학습/설치없음. 모델은4초worker/기존5초응답·7초총예산안에서실패시count없음·직전대화/revision보존. 이번실제테스트용static-locations는src/test/resources/i01-client전용경로만외부process환경으로지정했으며운영WAR에는테스트HTML을포함하지않는다. 최소요청JSON은Request(dataset,asOf,message,revision), 계산기준확인답변도다음revision으로POST. 새업무확장/후속구현없음.

전달대상: ERP의연결코드/관련테스트/외부설정예제/최소상태문서만, 연구는이번erp_interpret.py·tests/test_erp_interpret.py·docs/I01_connection.md만각저장소별도commit/push한다. 연구의기존docs/STATUS.md수정·미추적docs/I01_checkpoint.md는변경없이보존·혼입금지. 기준ERP c344794/연구c807173. 최종SHA는실제이력/완료보고에서확인하며SHA기록용반복commit없음. 이번결과는지정EMP_COUNT최소경로완료이며전체챗봇/ERP보안인수완료를뜻하지않는다.


## 2026-12-10 HTTP 502 진단 로그 최소 보완

기준 ERP 7366bc4fedf4fdc27ce049a98d3083714336c19e. 기존 로그만 사용하며 운영 설정·응답계약·인가/감사·조회·모델/환경·시간제한은 변경하지 않았다. 과거 502 원인을 재현하거나 확정한 결과가 아니다. DB/서버 실행 없이 변경 경계만 검증했다. commit/push 미수행.

변경: AnalyticsClient.java, EmpCountChatbot.java, python/app/chatbot.py, AnalyticsClientTest.java, python/tests/test_chatbot.py 및 STATUS/본 체크포인트. Java 6 PASS / Python 5 PASS, FAIL 0 / ERROR 0 / SKIP 0. 전체 회귀 재실행 없음.

로그 위치는 기존 .runtime/process.json의 RunId에 대응하는 .runtime/<RunId>/stdout.log(Java, stderr.log도 확인), .runtime/python-process.json의 RunId에 대응하는 .runtime/<RunId>/stderr.log(Python)이다. 기존 Uvicorn warning 설정에서 Python 오류 WARNING은 기록되고 성공 INFO는 생략될 수 있다. 새로운 로그 파일/테이블/시스템을 만들지 않았다.

502 발생 시 해당 시각의 i01_internal request_id를 찾고 Python i01_worker 및 Java i01_interpretation의 같은 UUID와 대조한다. Java audit_request_id는 기존 감사 요청 UUID이며 미존재 시 none. internal_status=0은 HTTP 응답을 얻기 전 상태를 뜻한다.

| 로그 | 해석 |
| --- | --- |
| i01_internal INTERNAL_HTTP / 503 또는 504 | 내부 FastAPI 상태를 보존한 기록. 기존 외부 502 매핑 유지 |
| i01_worker TIMEOUT / 504 | 연구 프로세스의 기존 4초 제한 초과 |
| i01_worker PROCESS_ERROR / 503 / returncode | 프로세스 실행 실패 또는 비정상 종료. 원시 stderr 미기록 |
| i01_worker CONFIG_ERROR / 503 | 기존 신뢰 경로/설정 확인 단계 실패 |
| i01_worker RESPONSE_ERROR 또는 RESPONSE_TOO_LARGE / 503 | 프로세스 응답 JSON/형식 또는 크기 오류 |
| i01_internal TIMEOUT 또는 CONNECT_ERROR | Java 통신 시간 초과 또는 연결 실패 |
| i01_internal RESPONSE_PARSE / 200 | 내부 HTTP 성공 후 JSON 해석 실패 |
| i01_interpretation CONTRACT_INVALID | 기존 Java 해석 계약 검증 거절 |

로그에는 질문/직원정보/응답본문/키/쿠키/세션/예외문자열을 기록하지 않는다. UUID 및 고정 분류·숫자만 기록한다. 실제 장애 재현/실환경 로그 확인은 NOT TESTED이며 다음 발생 시 위 증거를 수집한다.

재검증 명령(저장소 루트, 기존 환경):

```powershell
.\gradlew.bat test --tests jin.boot.erp.AnalyticsClientTest --tests jin.boot.erp.emp3.EmpCountChatbotTest.malformedOrForgedInterpretationNeverExecutesChart --console=plain
Push-Location python
.\.venv\Scripts\python.exe -B -m unittest discover -s tests -p test_chatbot.py -q
Pop-Location
```

로그 검색은 해당 실행 RunId의 기존 로그에만 `i01_internal|i01_worker|i01_interpretation`을 적용한다. 서버 재시작/실조회/권한 변경은 이번 작업에 포함하지 않았다.


## 2026-12-10 I01 임시 권한 유지·실제 502 확인

- 최신 사용자 승인: 테스트 종료까지 이번 신규 grant 유지, 최종 회수는 후속 테스트 종료 시 기존 SQL로 수행. 이번 단계에서는 반복 부여/회수·소스/설정 변경·빌드·서버 재시작 없음.
- 실제 Edge 로그인 DEVELOPER와 ACCOUNT.ID=1 활성/승인 일치. Oracle 현재일 2026-12-10, 지정 키 부재 확인 후 기존 적용 SQL 사전조건 통과·신규1행/8컬럼 일치·COMMIT. 별도 읽기 전용 DB 세션에서 EXACT_GRANT=1/TARGET_HR_GRANTS=1 확인. 영수증 .runtime/I01Execution.properties의 APPLY_COMMITTED 상태 유지.
- 기존 /api/csrf 발급을 사용한 같은 로그인 세션 POST: 부여 전 HTTP403/I01_DENIED → 부여 후 HTTP502/I01_REJECTED. CSRF 값/쿠키/비밀번호 미기록. 부여 전 결과는 CSRF 누락 요청과 구분한다.
- 실제 오류 연결: request_id=24329234-0c65-4c5b-80fa-eb5fc7d48d91. Java i01_internal internal_status=503/elapsed_ms=137/INTERNAL_HTTP; FastAPI i01_worker internal_status=503/elapsed_ms=0/CONFIG_ERROR/returncode=none. 연구 프로세스 실행 전 신뢰 경로/환경설정 단계 실패이며 Java 결과 계약 검사나 시간 초과가 아님.
- 기존 Get-ProjectSettings 읽기 확인에서 ERP_CHATBOT_RESEARCH_ROOT 및 ERP_CHATBOT_PYTHON 모두 configured=False. 알려진 연구 erp_interpret.py는 존재. 실행 프로세스 환경 메모리를 직접 읽지는 않았으므로 누락된 개별 런타임 변수의 직접 덤프 증거와 구분한다. 실제 요청 실패 지점은 위 동시 로그로 확정. 후속은 신뢰된 연구 경로·모델 호환 Python 외부 설정과 재시작 별도 승인 후 같은 세션 경로 재검증.
- 실제 감사: 이번 기준 이후 actor1 EMP3/READ/SUCCESS 1행(조직 후보 단계). 직원 수/chart 성공 감사로 간주하지 않음. 직원 수 결과 NOT TESTED/미반환, Java 결과 검증 단계 미도달. 운영 감사 장애 재현 없음.
- 신규 grant 최종 유지1행: I01P_A1_SALES_T1_HR_20261210, account1/SYN-full-009a46312bca/ORG SALES_T1/HR_PROFILE_READ, [2025-12-31,2026-12-11). 인원수/하루 전용이 아닌 기존 HR 자원 범위 영향은 GRANT_PLAN 그대로. 최종 테스트 종료 시 기존 회수 SQL로 정확 DELETE1/COMMIT 및 동일 로그인 세션 차단 검증 필요. 만료만으로 회수 검증 대체 금지.
- 사용자 기존 Java PID29836/Python PID30632 유지. 로그: .runtime/3487c07c7e154ada8c3d1b2fc445393c/stdout.log 및 .runtime/2f86555f57254c40b14554fe49649890/stderr.log. 이번 시작/종료 프로세스 없음. 기존 로컬 변경 보존, 문서만 추가 저장·commit/push 없음.

## 2026-12-10 I01 CONFIG_ERROR 설정 보완·재시작 차단

- 사용자 승인 범위에서 기존 .env에 ERP_CHATBOT_RESEARCH_ROOT=C:\PythonStudy\Condamin\ERPChatbotResearch, ERP_CHATBOT_PYTHON=C:\Users\User\.conda\envs\condamin\python.exe를 기존 Java properties 이스케이프 함수로 저장. 기존 Get-ProjectSettings 재로딩 값 일치 PASS. 다른 설정/비밀값 출력·소스수정·재빌드·학습 없음.
- 연구 root/erp_interpret.py/models/intent-v1.joblib 및 실행 Python 경로 존재 PASS. 기존 load_model()을 신뢰된 연구 경로에서 실행하여 Python3.12.16/scikit-learn1.9.1/저장모델 로드 PASS. 연구 파일 수정/학습/평가 재실행 없음.
- 필요한 Python만 기존 scripts/Analytics.ps1 -Action Stop으로 재시작 시도했으나 'Python identity mismatch; unrelated processes protected.'로 종료코드1. 보호 검사 우회·강제종료·스크립트수정·Java 재시작 없음. Start 미실행. 기존 서버 환경에는 새 경로가 반영되지 않았으며 실제 COUNT_RESULT 재검증 미완료. 반복 요청으로 같은 설정 오류를 재현하지 않음.
- 임시 HR grant는 사용자 최신 지시대로 유지, INSERT/DELETE/회수/기간 변경 없음. 최종 테스트 종료 시 기존 SQL로 정확 회수·동일 세션 차단 확인 필요. 오늘 이전 확인된 기간 [2025-12-31,2026-12-11) 및 넓은 기존 HR 범위 영향 유지.
- 변경 파일은 로컬 .env 및 기존 STATUS/CHECKPOINT. .env는 업로드 금지이며 commit/push 없음. 기존 미커밋 소스/테스트/연구 문서 보존. 다음 시작점은 관리 절차의 프로세스 신원 불일치 확인 및 승인된 정상 Python 재시작; 이 문제의 소스 개선/우회는 수행하지 않음.

## 2026-12-10 Python identity mismatch 최소 수정·재시작 PASS (실로그인 대기)

- 실제 기존 관리 PID30632(venv launcher)/자식28796(base Python, parent30632)의 Run-ID·실행경로·생성시각 대조. PID/경로/Run-ID 일치, PowerShell7 ConvertFrom-Json의 CreatedUtc 타입 System.DateTime으로 기존 ISO문자열 비교만 False, UTC 정규화 비교 True. 부모/자식 경로 차이가 이 최초 실패의 원인은 아님.
- scripts/Analytics.ps1: DateTime인 저장 생성시각을 ISO UTC로 정규화하여 문자열일 때와 같은 정확도 비교. PID 조회/Run-ID/실행경로/생성시각 검사 유지. 초기 실제 Stop은 정상 종료 신호 후 종료 중 CIM 필드 조회 경합으로 오류를 반환했으나 기존 Java29836/Python30632·28796 종료/포트해제 확인. 추가 최소 보완으로 프로세스 핸들을 고정한 뒤 동일 신원을 다시 검증하고 기존 stop 파일 신호/최대15초 WaitForExit만 사용. 강제종료/신원검사 제거/다른 프로세스 종료 없음.
- 새 scripts/tests/Test-PythonProcessIdentity.ps1는 기존 함수 AST를 재사용한 격리 fixture. 문자열/DateTime 일치·Run-ID 불일치·1tick 생성시각 불일치·무관실행경로 거절·종료된PID의6검사, PowerShell7 및 Windows PowerShell 각각6 PASS. 실제 DB/종료신호 없는 테스트이며 기존 전체 Test-AnalyticsScripts의 파괴적 서버 사이클은 재실행하지 않음.
- 수정 후 기존 Analytics Start→Stop에서 Python ready/정상종료/포트해제 PASS. 이후 Windows PowerShell 기존 Project.ps1 Start -SkipBuild -NonInteractive로 Python 및 Java 정상 재시작 PASS, 빌드없음. 새 Java PID25944/run1e673a7526ff4cd98a78ac50b0370062, Python 관리PID28920/실리스너24292/run4d2f783cf0404acabd949ff8c9b1908e. 기존 .env의 신뢰된 연구경로/Python설정 상속.
- 실제 Edge에서 기존 CSRF 발급 후 auth/me 및 I01 POST를 호출했으나 재시작으로 기존 세션 만료 HTTP401. 로그인 우회하지 않고 정상 로그인 페이지 준비·사용자 재로그인 요청. COUNT_RESULT 아직 NOT TESTED. 다음 한 동작은 재로그인 후 원질문(revision0)→기존 계산기준 확인→COUNT_RESULT 검증.
- 지정 임시grant는 읽기 전용 재확인 EXACT=1 유지, 권한 적용/회수/변경 없음. 원본업무데이터/V1/모델/연구파일 변경없음. 테스트 종료 시 회수는 별도 사용자 지시대로 남음.
- 이번 변경은 scripts/Analytics.ps1·격리 테스트1개·기존 STATUS/CHECKPOINT. 이전 로그보완 코드/테스트·.env·연구 로컬변경 보존, commit/push 없음. 로그는 새 Run-ID의 기존 stdout/stderr 사용. 재검증: powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/tests/Test-PythonProcessIdentity.ps1.

## 2026-12-10 재로그인 후 실제 요청 HTTP503 — Java opt-in 미설정

- 사용자 재로그인 완료 후 Edge 메인 화면의 동일 DEVELOPER 로그인 확인. 기존 /api/csrf 발급/헤더 사용하여 POST /api/chatbot/emp-count, dataset SYN-full-009a46312bca/asOf2025-12-31/원질문/revision0을 실행. 실제 응답 HTTP503/I01_REJECTED. 비밀번호/쿠키/CSRF 값 미기록.
- 기존 Get-ProjectSettings에서 ERP_ANALYTICS_ENABLED=true, ERP_CHATBOT_ENABLED 미설정 확인. EmpCountChatbot의 기존 기본값 false 및 process 첫 enabled 검사에 따라 Python 호출 전 Java 비활성 분기에서 차단. 새 Run-ID의 Java i01_internal 및 Python i01_worker 오류 기록 없음. 기존 CONFIG_ERROR 재발이나 결과검증 실패로 보고하지 않음.
- 마지막 성공 지점: Python 신원검사 최소수정/격리6검사×두PowerShell환경/Python 정상종료/Java·Python -SkipBuild 재시작 PASS. 현재 COUNT_RESULT 미완료. 실패 시 범위 확대 금지 지시에 따라 ERP_CHATBOT_ENABLED 활성화 설정 추가·추가 재시작·반복요청은 수행하지 않음. 후속은 기존 opt-in ERP_CHATBOT_ENABLED=true의 외부설정 복원 및 Java 정상 재시작 승인 후 정상 로그인·동일 API 검증.
- 임시grant는 회수/재부여하지 않고 유지, 기존 서버 PID25944/Python관리28920 유지. 이번 재개는 소스/설정 변경·빌드·테스트 재실행 없음. 변경 파일 STATUS 및 기존 CHECKPOINT만, commit/push 없음.

## 2026-12-10 I01 활성화 외부설정 반영·정상 재시작 PASS (재로그인 대기)

- 최신 승인으로 .env ERP_CHATBOT_ENABLED=true를1개만 저장(기존0개), 기존 Get-ProjectSettings의 유효값 true PASS. 다른 설정·소스·모델 변경 없음.
- 기존 Windows PowerShell Project.ps1 Stop 정상종료/포트해제 PASS, Start -SkipBuild -NonInteractive 정상기동 PASS. 기존 통합관리 절차가 Python도 함께 정리/시작하며 강제종료·재빌드·신규스크립트 없음. Python·Java ready 확인, 관리 PID/Run-ID는 .runtime의 최신 process.json/python-process.json 참조.
- Java 재시작 후 Edge 정상 로그인 화면 확인. 사용자에게 재로그인 요청, 인증/CSRF 우회하지 않음. COUNT_RESULT/실제 직원 수는 재로그인 후 검증 대기. 기존 미로그인401·비활성503 요청을 반복하지 않음.
- 임시 HR grant 유지, 적용/회수/변경 없음. EMP3원본/V1/연구모델/소스 불변. 이번 변경 .env(비공개 로컬설정)/STATUS/기존 CHECKPOINT, commit/push 없음. 다음 동작은 로그인 완료 후 원질문 revision0→필요시 실제직원수 확인답변→COUNT_RESULT 및 로그 확인뿐.

## 2026-12-10 I01 활성화 후 실제 COUNT_RESULT PASS

- 사용자 재로그인 완료 후 Edge의 정상 DEVELOPER 세션·기존 /api/csrf 헤더를 사용했다. 질문 '2025년 12월 31일 영업 가상 팀1의 재직 인원수는?'(dataset SYN-full-009a46312bca/asOf2025-12-31/revision0) → HTTP200 CLARIFICATION_REQUIRED/measures/revision1/budget_used1/max3. 이어 '실제직원수'/revision1 → HTTP200 COUNT_RESULT/revision2/organization 영업 가상 팀1/asOf2025-12-31/headcount10/synthetictrue/countBasis 허용 범위 내 기준일 재직자·직접 주 소속 인원(중복 제외). 실제 새 API 응답이며 과거 10명 값을 대체/하드코딩하지 않음.
- Java 내부로그 두 요청 모두 internal_status200/error_type NONE, elapsed_ms2919 및2557. request_id c470cdc1-c24a-471b-8b91-15f4435f8344 및4903ba61-f900-4516-ad4b-33797da9f1af. 설정 누락 CONFIG_ERROR·비활성503을 해소한 실제 Python 해석→Java 집계 응답 성공 확인. 이번 감사 DB 행의 별도 재조회는 수행하지 않았으며 기존 필수 감사 경로는 유지했다.
- 기존 .env 활성화키1개/로더true 및 정상종료·-SkipBuild 재시작 PASS 결과 재사용. 이번 재개는 추가 소스/설정/모델/업무데이터 변경·빌드·학습·자동테스트 재실행 없음. 이번 변경 STATUS/기존 CHECKPOINT만, commit/push 없음. 설정은 .env 로컬 비공개 유지.
- 임시 HR grant는 최신 지시대로 유지하며 회수/재부여하지 않음. 최종 테스트 종료 후 별도 회수·동일 세션 차단 확인이 남음. Java PID28756/run0f1a03db760047b2be1c836fe6beb425, Python 관리PID15524/runcf3cabf14ca846a9bcb89ba8bec985c2는 실행 유지. 추가 작업/후속 기능/반복 검증 없음.

## 2026-12-10 I01 최종 권한 회수·단계 종료 PASS

- 최신 사용자 승인에 따라 기존 GRANT_PLAN/회수SQL 및 이번 APPLY_COMMITTED 영수증(apply_time_utc=2026-12-10T07:21:22.472481100Z)을 대조했다. 지정 복합키 I01P_A1_SALES_T1_HR_20261210/SYN-full-009a46312bca, account1/HR_PROFILE_READ/ORG SALES_T1/[2025-12-31,2026-12-11)의 전체8컬럼 정확일치1행 확인. 과거 영수증의 남은 필드가 아닌 최신 phase/적용시각·실제 행을 기준으로 했다.
- 기존 .runtime/I01Execution.java revoke가 검토된 i01_sales_t1_grant_revoke.sql 블록을 전용 트랜잭션으로 실행: 정확 DELETE1/잔여키0/COMMIT CONFIRMED. 이후 별도 연결의 final 및 별도 읽기 전용 감사 확인 연결에서 지정grant0 확인 PASS. 영수증 phase REVOKE_COMMITTED/remaining_grant0 저장.
- 로그아웃/재로그인/서버재시작 없이 같은 Edge 인증 세션과 기존 CSRF를 사용하여 동일 dataset/asOf/원질문/revision2 POST → HTTP403/I01_DENIED PASS. 이어 auth/me HTTP200/같은 DEVELOPER 신원 유지 PASS. 만료로 차단된 것이 아니라 실제 DELETE/COMMIT 후 최신인가 재조회 결과다.
- 데이터 보호: 최초 적용 전 기록과 비교해 대상 dataset의 ORG23/EMPLOYEE105/EMPLOYMENT105/ASSIGNMENT400/REPORTING396/ORG_PARENT23 행수 불변 PASS. 셀 전체 SHA 검증은 수행하지 않았으며 전체 내용 불변 증명으로 확대하지 않는다. 이번 DB 쓰기는 지정grant1행 DELETE·COMMIT와 기존 거절감사 정책뿐, 다른계정/권한/원본/스키마 변경 없음.
- 감사 보존: 회수 직전 ERP_AUDIT_LOG 최대ID/건수를 읽기 전용 기준으로 저장하고 회수 후 그 ID이하 건수가 동일함을 확인. 실제 최종 COUNT_RESULT 성공 두 요청의 EMP3/READ/SUCCESS8행도 전후 동일 보존 PASS. 감사 DELETE/UPDATE/비활성화 없음. 근거 .runtime/I01FinalAudit.properties(비밀/직원상세 없음). 감사 모든 컬럼의 해시검증은 하지 않음.
- I01 최종 결과는 실제 HTTP200 COUNT_RESULT/영업 가상 팀1/2025-12-31/headcount10/직접 주 소속 재직자·중복제외/합성자료, 회수후같은세션403까지 PASS. 이번 종료단계 소스수정/재빌드/테스트재실행/모델재학습/서버재시작 없음. Java PID28756/Python관리PID15524 실행 유지. 이번 변경 STATUS/기존 CHECKPOINT, commit/push 없음; 기존 로컬변경 보존.
- I01 종료. 남은 임시grant0. 후속 챗봇 개발은 별도 결정하며 자동 착수·권한재부여·추가 검증 없음.

## 2026-12-11 EMP3 EMP_COUNT 사용자 패널 구현

- DEVELOPER의 기존 EMP3 화면에 넓은 대화 패널 추가. 기존 Axios/세션/CSRF·EMP_COUNT API 재사용, 대화이력/확인문자응답/로딩·중복차단/서버 결과카드/오류·재시도·새대화 제공. 없는 구조화 선택지 계약을 만들지 않음. 서버 조직·기준일·인원정의·합성표시만 사용.
- POST /api/chatbot/emp-count/reset 최소 추가: 기존 DEVELOPER/CSRF 정책 아래 세션 대화만 synchronized 초기화, 조회/DB/grant 변경 없음. 기존 COUNT 실행·행/기간/필드·필수감사 경로 불변. 새 요청·오류에서 과거 숫자 숨김, 권한변경/401·403/화면이탈/컨텍스트변경·초기화 후 늦은응답 무시.
- 이번 실행: 프런트 선택49 PASS, Java EmpCountChatbotTest12 PASS + 추가 reset CSRF1 PASS(서버/DB 없는 MockMvc), 대상 oxlint PASS, Vite build PASS(기존500kB chunk 경고). 테스트용 토큰은 기본 XOR 발급 방식으로 검증했고 제품 CSRF 설정은 변경하지 않음. 전체 회귀/모델/실제서버·DB/민감조회/감사쓰기/권한변경 실행 없음.
- 확인된 12월10일 CONFIG_ERROR는 실행경로 설정 누락 근거와 과거 수정·재검증 기록으로 구분. 로그 추가 전 다른502 원인은 미확정 유지. 이번에는 502 원인 재현/시간제한 변경 없음.
- 이번13파일만 분리 stage/commit/push 대상으로 하며 이전 ERP9개·연구2개 로컬변경 보존. EmpCountChatbot.java는 reset 추가만, STATUS/체크포인트는 본 항목만 stage하여 기존 로그보완·과거기록 미혼입. 실행관리/연구모델/기존자료 변경없음.
- 다음 한 작업: 별도 승인 후 실제 DEVELOPER 로그인·현재 유효한 EMP3 조회권한을 준비하여 EMP3 패널의 질문→확인→결과→새대화/회수차단을 브라우저 검증. 현재 권한/서버 상태는 이번에 확인하지 않음. 실제 로그인·Oracle·감사·회수는 NOT TESTED. 자동 후속업무 없음.

## 2026-12-11 EMP3 챗봇 실제 화면 검증 부분 완료·정확 회수/종료

- 실행기준21a2ed9 + 기존미커밋4개(AnalyticsClient/EmpCountChatbot 진단로그, python/app/chatbot.py 진단로그, scripts/Analytics.ps1 관리수정). 커밋단독결과아님. 기존ERP9개/연구2개변경보존. 이번소스수정/테스트재실행/모델학습없음. 기존 Project Start의 WindowsPowerShell 빌드경고출력 RemoteException(line113)은 스크립트변경없이 기존gradlew bootWar 성공 후 Project Start -SkipBuild로분리기동했다.
- 정상계정1 DEVELOPER 로그인 후 실제 /Emp3View 메뉴·챗봇진입/넓은패널/질문입력 확인. 부여전질문 HTTP403·숫자비노출 PASS. 원본업무화면의기본시작일2025-01-01은grant밖이어서, UI에서2025-12-31로맞춘후허용조직도만표시됨. 기존조직도직접10명·하위10명은관찰했지만 챗봇결과카드성공을대신하지않는다.
- Oracle현재일2026-12-11/계정·SYNdataset·SALES_T1·leaf·기존HRgrant부재등기존SQL사전조건확인. 원본SQL보존, .runtime의날짜검토사본사용: dayguard2026-12-11/키I01P_A1_SALES_T1_HR_20261211/account1/HR_PROFILE_READ/ORG SALES_T1/[2025-12-31,2026-12-12). 기존HR상세등더넓은권한영향유지. 로그인준비/부여전차단후신규1행·8컬럼일치·COMMIT영수증저장, 검증중1회적용/1회회수만수행.
- 실제질문 '2025년 12월 31일 영업 가상 팀1 직원 수는?' 및화면재전송1회 모두 HTTP502. request_id a4d2f175-cb1b-465d-94f1-dd73627ed8bb: Java INTERNAL_HTTP/internal504/4484ms, Python TIMEOUT/internal504/4250ms. b6d85f14-6e46-4b8d-9708-7c55638ab48e: Java504/4056ms, PythonTIMEOUT/4047ms. 이번원인은기존4초worker제한초과이며설정누락CONFIG_ERROR와다름. 느린실행의세부원인은미확인, timeout임의증가/환경·모델변경없음. 로그추가전모든502해결주장없음.
- 실제화면처리중전송disabled·오류/재시도안내·숫자비노출 PASS. 새대화초기화후입력재활성화확인. 실제COUNT_RESULT/계산기준확인/성공후연속질문·결과카드·초기화후늦은성공응답·별도허용조직/기간밖챗봇질문은 NOT TESTED(정상해석이TIMEOUT으로차단). 과거49/Java13 PASS를이번실검증으로세지않음.
- 실패후정확회수우선: 이번신규행전체8컬럼일치후검토revoke블록 DELETE1/COMMIT CONFIRMED. 별도연결final 및감사확인연결에서grant0 PASS. 영수증 .runtime/I01PanelExecution.properties REVOKE_COMMITTED/remaining_grant0. 원본6테이블대상행수는적용전과동일(셀전체해시검증아님), 새EMP3 READ/SUCCESS8행전후보존·과거기록된감사ID이하건수보존true. 이8행은조직도/후보등의감사이며챗봇COUNT_RESULT성공감사로해석하지않음. 감사장애유발/감사삭제없음.
- 로그아웃/재로그인없이같은브라우저세션에서회수후동일질문 HTTP403·민감정보/대화정리 PASS, auth/me HTTP200 DEVELOPER. 실제패널resourceTiming관찰순서403→502→502→403, 반환숫자없음. 권한회수뒤기존조직도도비노출. 초기화/권한변경효과를로그인만료와혼동하지않음.
- 이번Java4908/run47cbde147cc245bdacb6253eece96440·Python관리26464/run148aa3b41ec34abda66bda7fafa47618는 기존 Project Stop으로Python/V2 graceful shutdown/port release PASS. 두관리PID없음·8000/8088리스너0확인, 타프로젝트/V1조작없음.
- 이번최종변경은STATUS/기존CHECKPOINT2개결과기록만분리commit/push. 중간로그인대기·적용메모는본항목으로통합, 기존로컬기록/코드보존. 다음한작업은별도범위에서신뢰된연구worker의4초초과원인을측정하고최소대응을정한후실제카드검증재개. 추가grant/서버/후속Intent자동착수없음.

## 2026-12-11 Python worker TIMEOUT 원인 격리 측정 완료

- 기준ERP2102db7/연구ee2d7a7 및기존로컬변경보존. 이번에는기존미커밋python/app/chatbot.py의실행파일/cwd/argv/환경allowlist를참조하여동일한로컬child호출을재현했으며FastAPI/Java/실행관리코드를실행하지않음. DB·grant·ERP서버·민감조회없음. 기존실로그의동일UUID TIMEOUT→내부504→Java502와CONFIG_ERROR를구분했다.
- 신규 python/tools/measure_chatbot_worker.py + 연구erp_interpret.py 선택stderr진단. 실제설정의condamin Python3.12.16·기존root·저장모델·합성질문/최소조직1개·기존JSON계약. 새프로세스3회(진단2/비진단대조1), 격리실행만명시15초상한/종료보장, 운영worker4초·HTTP5초·future7초/연결2초는변경없음. 진단출력은고정stage/수치만, 질문/환경비밀/모델응답미출력. .runtime/worker-timing-20261211.jsonl에집계보존.
- 실측ms(1회/2회): 시작~entry47.305/45.838, stdlib16.933/16.485, Dialogue/NLU import91.992/71.100, sklearn계열import합5035.091/2007.619, 모델검증/역직렬화잔여7.468/5.693, NLU/Dialogue157.704/35.127, 입력JSON0.068/0.037, 직렬화0.021/0.022, stdoutflush0.014/0.013, 출력후종료·수집204.659/192.424. 모델load전체5042.559/2013.312는import포함이므로중복합산금지. 총5561.875/2374.525, 비진단대조2115.081. 최초는이번측정의첫실행이며OS cold보장없음. 진단오버헤드별도정량화안함.
- 검증: 세실행exit0/stdoutJSON완전일치/gatefalse PASS, 연구기존어댑터선택5 PASS(1.743초), 진단소스구문PASS. 최초import만4초초과, 새프로세스/모델load매요청반복확인. 실제화면timeout의정확한미완료단계는당시내부stage로그가없어추적불가하나현재동일경로에서import병목재현. 백신/디스크/개별하위라이브러리원인·정상/최악지연분포·16턴최대부하미확정. 모델정확도실험아님, 전체테스트/재학습/과거실험재실행없음.
- 최소해결안(제안만): 신뢰된연구Python관리형단일worker를기동시준비·저장모델1회로드후기존interpret재사용. ERP Python환경으로모델을옮기거나라이브러리를설치하지않음. 변경예상은연구worker입출력루프·FastAPI child수명관리/준비완료/종료·실패시폐기와재준비·동시요청상한및해당선택테스트. 현재처럼요청마다새프로세스를만들면함수캐시만추가해도효과없음. worker제한만증가하면첫총5.562초가JavaHTTP5초도넘으므로단독조정은충분하지않다. 제안효과는아직미검증, 이번에는실행방식/운영제한을변경하지않음.
- 이번변경만저장소별분리commit/push, 기존ERP9개/연구2개변경은보존·혼입없음. 다음은관리형worker최소구현범위승인후준비/반복/동시/timeout/종료·gate/JSON계약검증. 실제ERP권한/브라우저재검증은별도단계.

## 2026-12-11 준비된 연구 worker 재사용 구현·로컬 검증

- FastAPI lifespan에서신뢰된기존연구Python/저장모델worker1개를기동·READY확인후요청처리. 준비한도15초/요청전체4초, JavaHTTP5초/전체7초불변. EMP2전용환경은기존대로선택적, 연구설정이있는경우준비실패시기동실패. 운영handler는재사용경로만사용하며단발fallback없음; 기존app.chatbot.interpret는호환용으로보존·미커밋진단변경미혼입.
- subprocess소유핸들·세션별최대1응답큐·요청ID/dataset/candidateVersion/gatefalse대조. 요청대기열0(동시진입즉시503/BUSY),4초는쓰기/읽기/검증을포함. 실패worker분리·폐기후최대1회자동복구(1초대기/준비15초),그동안즉시503;무한재시도없음. 종료EOF우선·필요시자기Popen만정리,미종료확인시소유기록보존. 기존Uvicorn stderr 고정UUID/상태/경과/오류로그 및HTTP503/504계약유지,내부키/DB환경child제외.
- 실제저장모델로컬측정: 준비2199.545ms/준비후5요청35.510,7.243,8.325,9.684,8.468ms/종료165.375ms. A확인예산1→독립B예산0/다른조직→A확인완료예산1→반복일치→A초기질문재생예산1,동일process/반복응답일치/소유잔존0 PASS. 최초상태cold보장/최악지연분포아님. 모델만공유하며연구Dialogue/NLU·조직후보는매요청새로생성·라인종료시참조제거/조직정규식캐시정리.
- 선택검증: ERP Python20 PASS(재사용/복구8·기존호환5·공통EMP2분포7),연구8 PASS(serve3·기존어댑터5). 자원정리수정후재사용8만추가PASS(중복합산안함). 합성fixture로동시BUSY/응답대응·timeout/늦은응답폐기·종료/잘못된응답·READYtimeout/복구상한/수명종료/child비밀제외확인. ERP서버/DB/grant/실제민감조회/학습/전체회귀/실브라우저없음; 실제브라우저해결판정보류.
- 이번ERP파일: python/app/main.py, app/research_worker.py, tests/test_research_worker.py, tools/measure_reusable_worker.py 및기존STATUS/CHECKPOINT. 연구별도worker/serve선택테스트/기존문서변경. 기존ERP9·연구2로컬변경보존,이번변경만저장소별분리commit/push. Java인가/감사/revision/gate변경없음. 다음은별도승인후현재유효권한·정상로그인하에서실제패널질문/카드·회수/서버종료를통합검증. 과거CONFIG_ERROR·로그이전미확정502구분유지.

## 2026-12-11 I02-17 EMP3 DEPT_LIST 계약 구현·선택 검증 PASS

- 기준ERP0b8ab00/연구5b54600의현재작업트리. 사용자의미커밋AGENTS/OPERATOR접근·DEVELOPER조회정책/실행관리·진단·테스트/백업·zip등을보존하고정책파일은수정하지않음. 기존공통진입·HR_PROFILE_READ/asOf·후보버전/revision/예산3/재인가·감사경로재사용. 기존/api/dept·DeptService연결없음.
- Python organizations는선택ID만유지: DEPT_LIST READY의빈선택은현재권한범위전체,1개선택은그ID만. Java가workspace.rows(org,asOf)를재조회/재인가하여ID·이름만반환. DEPT_LIST_RESULT(dataset/asOf/revision/organizations/organizationScope AUTHORIZED또는SELECTED/includeDescendants=false/complete=true). 기존100행페이지/500건상한을모두읽되초과는기존422로차단·부분목록을전체로표시하지않음;기존worker본문상한유지. 하위자동확장없음(권한정책의기존허용범위는그대로),EMPTY후보의기존거부도유지.
- bare목록은추가조직확인/임의기준일없음. asOf누락은기존확인응답,명시된다른일자는거부. 동명은기존ID확인. 잘못된선택ID/dataset/후보버전/목록해석·권한회수/조회중scope변경/후보변경/감사실패·상한오류는결과반환전차단. EMP_COUNT의COUNT/HEADCOUNT/단일조직·응답은불변.
- 실제저장모델에서'영업부 목록 보여줘'가EMP_LIST로분류되는실패테스트를먼저확인하여,사전공지후nlu.py의조직단독대상+LIST결합4행만수정. 명시직원LIST는EMP_LIST그대로. 신규파일0/코드·테스트5개(연구3·Java2)+기존상태문서4개. Dialogue/worker/UI/서비스/권한/모델/학습자료변경없음.
- 이번선택실행: Java EmpCountChatbotTest22 PASS/FAIL0/ERROR0/SKIP0(기존15+신규7);Python108 PASS(어댑터10/모델7/공통NLU·대화계약88/serve3). 초기회귀노출및테스트컴파일문제수정후최종통과. 실제ERP계정권한·Oracle·감사INSERT/회수/서버·실브라우저·목록UI는NOT TESTED/미실행. Java감사실패/권한회수는Mock검증이며실환경성공으로표현하지않음.
- 로컬저장만완료,이번 stage/commit/push없음(별도승인대기). 기존미커밋·미추적보존. 다음은별도승인후목록응답UI연결·실브라우저검증. I02-17계약단계에서종료하고다음단계자동착수없음.
