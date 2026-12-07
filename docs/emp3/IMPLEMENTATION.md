# EMP3 9-11~9-12 구현·운영 계약

2026-12-06 최신 상태:9-15~9-16까지 구현·영향 검증 후 EMP3 개발 종료. 아래 단계별 미착수/금지 설명은 당시 이력이며 최신 STATUS가 우선이다. [실행/평가·통계 이용 안내](USER_GUIDE.md)와 UI_SECURITY의 최신 계약을 따른다. 검증된 Python 연구 모델·Java Decimal 엔진을 재사용하고 모델 재연구/전체 데이터 재생성은 하지 않았다.10단계 챗봇은 미착수다. 실제 계정/영속 grant/감사 쓰기 테스트/DB 변경/V1 변경 없음.


2026-12-06.9-11은 신규 E3_28테이블과 합성 full 경계만 적용했다.9-12는 Java 백엔드와 안전 조회/분석 API다. React/챗봇/Audit·SSE 확장은9-13 이후이며 이번에는 시작하지 않는다.

## DB 적용·복구·재개

배포 파일은 `db/migrations/011_emp3.sql`이다.9-8 설계와 동일한 논리28테이블/240컬럼/77FK이며 Oracle 예약어 SHARE만 `"SHARE"`로 인용했다.28 PK와16 UNIQUE의44개 암묵 인덱스,42개 명시 인덱스, 총86개다. FK77개 모두 선두 인덱스 커버를 실제 메타데이터로 확인했다. 기존 DEPT/EMP/EMP2/ACCOUNT/PERMISSIONS/ACCOUNT_PERMISSION·시퀀스는 지문 동일, V1 소스 미변경. 기존 문자열 폭·MGR 검증·EMP2 이름 매핑 개선은 필요 검토만 유지한다. 이번 기존 구조 변경은 없다.

작업 순서(새 환경에 적용할 때만, 기존 적용 환경에서는 반복하지 않음):

```powershell
# root; 로컬 FREEPDB1/OS DBA 권한이 있는 별도 리허설 스키마만 생성
./scripts/New-Emp3Rehearsal.ps1
# python 작업 디렉터리
python -m emp3_lab.oracle_plan ../data/emp3/full ../.runtime/emp3-oracle-plan
# root; 리허설 선행, 모든 출력은 로컬 evidence로 저장
./scripts/Emp3-Oracle.ps1 preflight rehearsal
./scripts/Emp3-Oracle.ps1 create rehearsal
./scripts/Emp3-Oracle.ps1 rollback-test rehearsal
./scripts/Emp3-Oracle.ps1 load rehearsal
./scripts/Emp3-Oracle.ps1 verify rehearsal
# 리허설 로그/동일 DDL SHA를 확인한 다음에만 project preflight/create/load/verify/protect
```

리허설 계정은 별도 스키마이며 CREATE SESSION/TABLE 및200M USERS quota만 부여한다. 기존 사용자의 권한은 수정하지 않는다. 자격정보는 ACL 보호 `.runtime/emp3-rehearsal/credentials.json`에서 읽으며 인수/출력에 넣지 않는다. 현재 환경은 이미 적용 완료이므로 위 생성·적재 명령을 다시 실행하지 않는다.9-11-CHECKPOINT.md와 `evidence/project/ddl-progress.txt`·DDL SHA·적재/검증 로그를 먼저 읽는다. 기존 dataset 재적재는 거절하고 부분 DDL은 동일 SHA/진행 기록을 확인한 지점에서만 이어간다. 실패 시 finally rollback, 적재 성공 때만 명시 commit한다. CREATE는 암묵 commit이며 삭제/롤백 DDL을 자동 실행하지 않는다.

실행 스크립트는 저장소 루트 기준 경로·외부 DB_*·기존 JDK/JDBC 탐색을 재사용한다. 다른 서버/PDB는 임의로 생성/변경하지 않는다. 새 PC에서 관리자 리허설 생성은 로컬 Oracle OS 인증/USERS tablespace 확인 후 사용한다. 백업 디렉터리 ACL은 Project.Common.ps1 Protect-LocalPath로 먼저 보호해야 한다. 기존6테이블 백업은 AES256-GCM 암호화 및 복호 바이트 일치 검증으로 로컬 보관한다. 키/nonce/파일은 Git 제외하며 조직별 별도 백업 보관 정책이 필요하다. 기존 자료를 복원해서 덮어쓰는 시험은 하지 않았다.

비파괴 복구: `erp.emp3.enabled=false`(환경 `ERP_EMP3_ENABLED=false`) 또는 이전 WAR 복원으로 신규 경로를 닫고 기존 기능을 유지한다. 신규 객체/자료/로그는 보존한다. 리허설 전체 적재 rollback/미공개 경계 부재·잠금 해제·재적재 commit/왕복을 검증했다. 기존 자료 쓰기 복원·DROP/TRUNCATE/DELETE는 이번 복구 도구에 없으며 별도 영향 검토/승인 대상이다. 장기 부하/DB 장애·백업 매체 분실·타PC 재현은 별도 NOT TESTED다.

## API 및 재사용 경계

기본 경로 `/api/emp3/{dataset}`. 모든 목록은 `start=YYYY-MM-DD&end=YYYY-MM-DD`의 `[start,end)`와 `limit=1..100`, `after=직전ID`를 사용한다. 응답은 dataset/synthetic/researchOnly/조회 기간/rows/next다. 기간 상한10년, 모델 항목1000개, 경제 원천1000건. 입력 값은 PreparedStatement로 바인딩하며 테이블/컬럼은 Emp3Catalog 고정 allowlist다. SQL·표현식·외부 URL·자유 join을 받지 않는다.

| 경로 | 기능/통제 |
| --- | --- |
|GET /records/{resource}|조직/기간 부모·직무·직원·고용/소속/보고/책임·보수·기간·프로젝트/시간/원가·성과/기여·모델/항목·관측/평가/항목·역량·계산 결과. 행/필드/기간 필터·제한 페이지|
|POST /records/{resource}|허용된 조직/인사/보수/원천 사실 추가. `{expectedVersion,values:{대문자 필드명:값},parentId?}`. 기존 행 삭제/일반 덮어쓰기 API 없음|
|POST /models|`expectedVersion,code,version,items[]`의 새 모델 버전. metric/weight/policy/defaultScore/smoothingC/floor/cap 명시. 회사 범위 모델 권한 필요|
|POST /models/{model}/approve|회사 범위 APPRAISAL_MODEL_APPROVE·expectedVersion·현재 DRAFT 검사|
|POST /appraisals|expectedVersion/employee/period/model/evaluator?/revision. 원천 관측의 스냅샷 입력·초안 생성|
|GET /appraisals/{id}/preview|입력이 적어도 임시 점수/trace·실제/기본값/추정/누락 비중·defaultUsed·설정/입력 hash 반환. 읽기 전용|
|POST /appraisals/{id}/calculate|expectedVersion. 불변 EXPeriment 실행/결과·설정/원천/trace 저장. 확정 자료는 재저장 거절|
|POST /appraisals/{id}/transition|expectedVersion/target/resultId?. DRAFT→REVIEW(확정 대기)→FINALIZED→RELEASED. 중복/잘못된 전이409|
|POST /outcomes/{id}/contributions|expectedVersion/items[] (employee/kind/share/approver/evidence). DIRECT/INDIRECT/STRATEGIC 합1·중복/수혜자 승인 방지. 초안 귀속|
|POST /outcomes/{id}/approve|APPRAISAL_CONTRIBUTION_APPROVE·범위·독립 계정↔직원 매핑·모든 귀속의 승인자 일치·합1 검증|
|GET /employees/{id}/economics|완전 월 범위, 승인 원천 귀속의 세 종류/연봉·총인건비 대비 효율·인건비 차감 전후 분리. 급여/원가/평가 범위의 교집합 필요|
|GET /dictionary|현재 capability로 접근 가능한 자원/허용 필드/기간·단위 근거/상한/조인 금지 반환. AI의 동일 Java 조회 경계로 재사용 가능|

새 직원은 profile→employment(parentId=허용된 입사 조직)→assignment 순으로 등록한다. 소속 미확정 프로필은 개인 목록에 노출하지 않는다. 조직 생성 parentId는 현재 허용 범위이며 부모 관계를 같은 트랜잭션에 추가한다. 이력 정정은 새 ID·같은 대상의 SUPERSEDES_ID/증가 REVISION으로 보존하며 기간/두 DAG·FTE/재직·작업 겹침/월 용량·평가 원천·승인 귀속 합1을 확인한다. 모델·귀속·평가/계산은 전용 경로를 사용한다. ACCESS_GRANT/SOURCE_MAP/WORKFLOW_EVENT/CALC_RUN의 범용 쓰기 API는 제공하지 않는다.

초기 인사 관리 범위는 단일 주 소속/FTE와 명시 이력이다. 발령을 기존 기간에 겹쳐 추가하면 거절하고 정정 체인/비중 규칙을 만족해야 한다. 기존 월 원천 사실을 일반 PUT으로 덮어쓰는 경로·전체 bitemporal knownAt 조회·급여 법정 정산·전체 목표/이의/다면 의견 UI는 구현하지 않았다. 현재28테이블이 지원하는 DRAFT/REVIEW/FINALIZED/RELEASED를 백엔드로 제공하며 향후 단계 확장과 구분한다.

## 행·필드·기간 인가

기존 formLogin/CSRF/LatestPermissionFilter/JdbcTemplate/트랜잭션을 재사용한다. SecurityConfig는 EMP3 경로를 인증 전용으로 먼저 매칭하고 모든 Service가 현재 ACCOUNT의 enabled/승인 상태와 E3_ACCESS_GRANT를 확인한다. DEVELOPER/OPERATOR/USER·기존12개 권한은 HR 접근을 부여하지 않는다. 실제 계정에 신규 권한을 자동 부여하지 않았다. 권한이 없으면403, 미인증401이다.

capability는 HR_PROFILE_READ/WRITE, COMPENSATION_READ/WRITE, LABOR_COST_READ/WRITE, APPRAISAL_READ/WRITE/REVIEW/RELEASE, APPRAISAL_MODEL_WRITE/APPROVE, APPRAISAL_CONTRIBUTION_APPROVE를 각각 분리한다. ORG는 현재와 조회 기간 모두 유효한 grant·그 기간 전체에 유효한 하위 조직·직원 소속을 교집합으로 필터한다. SELF/ASSIGNED는 LIVE 경계의 명시 검증 ACCOUNT 원천 PK 매핑이 있어야 하며 합성 직원을 실제 계정과 동일인 처리하지 않는다. SELF는 미공개 타인/확정 대기 평가를 열람하지 못하고, ASSIGNED 평가자는 배정/기간이 맞는 평가 자료만 조회한다. 복수 시점의 소속 합집합으로 범위를 넓히지 않으며 한 구간이 전체 요청 기간을 덮지 않으면 보수적으로 거절/제외한다. 이동이 있는 대상은 승인된 더 짧은 기간을 요청한다.

보수·인건비는 별도 capability, 경제 점수/trace는 대상 직원의 급여/원가 범위도 요구한다. 일반 관측 목록은 ECONOMIC 원천을 제외하고 승인된 preview/economics로 제공한다. 계산 결과 목록도 급여/원가 범위 교집합을 요구한다. 평가자/승인자·증빙 포인터·개별 raterlevel·입력 hash는 일반 목록에서 제거하며 보고선 관리자ID도 같은 범위 안에서만 제공한다. SOURCE_MAP·ACCESS_GRANT·계산 CLOB 원문을 조회 DTO로 직렬화하지 않는다. 인가 전에 앱/AI로 전 행을 보내 마스킹하지 않는다.

현재 어떤 실제 계정도 EMP3 권한을 자동으로 갖지 않는다. 운영자가 허용 대상/업무/조직/기간을 정한 뒤 별도 검토로 신규 ACCESS_GRANT만 등록해야 한다. 이번 검증의 실제 DB 테스트 권한은 동일 트랜잭션 안에 삽입 후 rollback했고 실제 세션에 공개하지 않았다. 실제 긍정 HTTP 인수는 테스트 전용 mock HR scope로 수행하며 일반 역할 거절/CSRF·기존 기능 읽기는 실제 내장 서버로 확인한다. 민감 조회의 내구 감사·업무 SSE 확장은9-14이며 기존 best-effort 감사만으로 무손실을 주장하지 않는다. 외부 LLM 전송/실제 챗봇은 미구현/미승인이다.

## 연구 설정·임시/확정·계산 정확성

EXPERIMENTS 권고를 초기 계산에 적용한다. 원본 합성 CSV/model_item cap150을 덮어쓰지 않고8개 생성 모델에는 연구 fallback cap120을 적용한다. 이후 새 모델 버전은 항목별 설정을 명시 저장한다. 글로벌 설정은 Spring 외부 설정(`--erp.emp3.cap=...`, 환경변수 또는 별도 config import)으로 변경 가능하며 소스에 비밀값을 넣지 않는다.

|설정|초기 값|
|---|---|
|erp.emp3.cap / floor|120 / 0 (초기 모델 및 항목 fallback)|
|erp.emp3.alpha|0 (증가/감소에서만 c=alpha×target, 항목 c>0이면 해당 단위의 명시 c 우선)|
|erp.emp3.min-actual|0.9 (원가중치 실제 비중, 기본값/추정은 실제로 세지 않음)|
|erp.emp3.default-score|60 (항목 기본값이 없을 때 fallback)|
|erp.emp3.allow-estimated|false|
|erp.emp3.tolerance|10 (근접형 허용 폭)|
|erp.emp3.ordinal-points|0,25,50,75,100 (단계0~4/정성1~5의 수정 가능한5점 루브릭)|
|erp.emp3.scale|2 (HALF_UP 최종 자리수)|

가중치/EXCLUDE·DEFAULT·REQUIRED/기본값/절대 c/상하한은 모델 항목의 NUMBER24,8로 버전 관리한다. 글로벌/항목 설정·원천·알고리즘·hash·raw/clipped/원가중치/실제·기본값·추정·누락 비중은 계산 실행의 TRACE_JSON에 스냅샷 보존한다. hash는 JSON 키 정렬로 JVM 재시작/Map 순서에 독립적이다. 백분율 기준100·5단계 코드 범위·Decimal34/HALF_EVEN 중간 정밀도·HALF_UP 최종 반올림은 계산 계약이다. 업무 정책 상수와 구분하며 정밀도 변경은 알고리즘 버전을 올려 재검증한다.

임시 평가는 minActual을 충족하지 않아도 계산 가능한 부분의 provisionalScore를 표시한다. 공식 score는 CALCULATED일 때만 존재하며 required/비용 오류/충족 미달은 null이다. defaultUsed·actualShare/defaultShare/estimatedShare/missingShare·metric trace를 항상 표시한다. 전항목 누락은 점수를 만들어내지 않는다. 실제0은 누락이 아니다. REVIEW는 확정 대기, FINALIZED/RELEASED는 독립 매핑 검토자·승인 모델·완료 결과·동일 원천/설정 hash가 필요하다. 확정 실행만 OFFICIAL이며 기존 확정 기록을 일반 저장으로 수정하지 못한다. 합성 자료를 실제 인사 처분/급여 결정에 사용하지 않는다.

금액 귀속은 승인 SHARE로만 원천 성과를 한 번 배부하며 최대 잔여 방식·SHA 동점 순서로 양/음수 센트를 보존한다. 직접/간접/전략 합계는 동일 원천 가치와 일치한다. AFTER_LABOR 값에서 인건비를 다시 빼지 않고0/누락 비용은 효율 미산출, 통화/가치 기준 혼합은 거절한다. 비용 월이 누락되면 부분 합을 완전 비용으로 간주하지 않는다.

재현: `python -m emp3_lab.java_vectors ../data/emp3/full ../data/emp3/java-parity`는 기존 Python 계산을 참조해2509평가/결측 사례·19식 경계·8경제 사례·482귀속 사례와 SHA manifest를 만든다. 기존 기업 데이터를 재생성하지 않는다. Java 테스트는 최종 점수/상태/비중과 전체 귀속 센트를 정확히 비교하며 raw 나눗셈은1e-28 오차 이내를 검사한다. 권한/행/기간/회수·합성 매핑·CSRF·긍정 HTTP·동시 잠금·초안/확정·실패 rollback·기존 회귀는 단계 검증보고서를 따른다.

## 2026-12-06 EMP3 9-13~9-14

React17업무 구분/두 조직도·현재/과거시점·공통 테마와既存 API를 연결하고 서버 행/필드/기간·민감 조회 fail-closed 감사·기존 SSE 무효화를 통합했다. 상세 사용/재사용 의존성과 권한·테스트 경계는 [EMP3 UI 및 보안](UI_SECURITY.md)을 기준으로 한다. `/Emp3View`는 인증 화면이며 HR 권한을 자동 부여하지 않는다. 테스트 전용 신원은 WAR에 포함하지 않는다. 기존 DB 객체/실제 계정/V1 변경 없음.9-15 이후 미착수.

## 9-17 구현 갱신

기존 service/policy/workspace/evaluation/analysis를 확장하고 SELECT 전용 `Emp3Insights`를 추가했다. Entity/Repository/계산 엔진을 복제하거나 물리 모듈을 분리하지 않았다. React는 기존 Bootstrap/차트/API 파일·SSE 무효화와 공통 `Explanation`을 사용한다. 일반 이름 기반 표, 행 범위 관리 상세, 단일 관측 요약, 기여 원장 경로, 계층 맨파워/책임13관점, 비영속 민감도 구현 및 영향/실제 검증을 완료했다. 추가 DB/실계정 grant/감사 쓰기는 없다. [이용 안내](USER_GUIDE.md),[전체 검증](../ERPModuleV2/stage9-17-2026-12-07/통합검증보고서.md).
