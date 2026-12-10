# I01 — SYNTHETIC 최소 HR grant 적용·회수 검토안

2026-12-10(Asia/Seoul). **준비만 완료, SQL 실행/권한 변경/감사 쓰기/민감 조회/연결 구현은 미승인·미실행.** 기존 I01-P 결과를 재사용하고 DB를 다시 조회하지 않았다. 기준 commit 2a5b9ca192be8cf1a3b86f923610086834f2be36. 과거 점검·중단 이력은 [CHECKPOINT](CHECKPOINT.md)에 보존한다.

## 1. 대상과 실제 허용 범위

|항목|검토안|
|---|---|
|계정|ACCOUNT.ID=1, 활성·승인 DEVELOPER(적용 전 동일 조건 재확인)|
|dataset|SYN-full-009a46312bca / SYNTHETIC|
|조직|SALES_T1 / 영업 가상 팀1|
|권한|HR_PROFILE_READ / SCOPE_KIND=ORG|
|grant 고유 키|(DATASET_ID, ID=I01P_A1_SALES_T1_HR_20261210)|
|업무 기준일|2025-12-31, 요청 [2025-12-31,2026-01-01)|
|grant 효력|[2025-12-31,2026-12-11), 종료일 제외|
|적용 예정일|Oracle TRUNC(SYSDATE)=2026-12-10일 때만. 날짜가 달라지면 자동 연장하지 않고 재검토|

스키마 근거는 db/migrations/011_emp3.sql의 E3_ACCESS_GRANT 8컬럼/복합PK/조직FK다. ACTOR_ACCOUNT_ID는 해당 스키마에 ACCOUNT FK가 없으므로 적용 SQL이 ACCOUNT의 ID/역할/활성/승인을 직접 검증한다. 기존 dataset·조직 식별값은 I01-P 실제 조회 근거를 사용한다.

**하루 전용·직원 수 전용 권한이 아니다.** Emp3Policy.require는 grant가 현재 DB 날짜와 요청 start/end를 모두 덮어야 한다. 따라서 과거 하루만 부여하면 현재 실행이 차단된다. 위 구간은 정책상 요청기간이 그 안에 들어오는 더 넓은 HR 조회를 허용한다. 합성 자료의 선언 기간은 [2021-01-01,2026-01-01)이지만 기존 서비스가 모든 요청을 dataset END_ON으로 자동 제한한다고 볼 수 없다. 2026년 요청도 grant 범위에 들어가며 자료 존재/행·기간 조건에 따라 결과가 달라진다. 2025-12-31 이외의 **모든 날짜가 거절될 것이라고 검증하거나 승인받지 않는다.** 하루 전용 강제가 필요하면 이 안으로는 충족하지 못하며 별도 설계가 필요하다.

ORG는 기존 정책대로 요청기간 전체에 유효한 하위 조직까지 확장된다. I01-P에서 SALES_T1은 leaf이며 SQL도 grant 구간에 겹치는 유효 child 관계가 있으면 중단한다. 이후 hierarchy 변경이 있으면 범위가 넓어질 수 있으므로 검증 중 다른 grant/조직관리 작업을 금지하고 범위 변경 시 중단한다. 부모 SALES/다른 조직·dataset/SELF/ASSIGNED는 부여하지 않는다.

허용 데이터는 조직 자체 및 해당 기간 그 조직 소속인 직원의 기존 HR_PROFILE_READ 자원이다. 기존 records/chart 경로의 직원 식별·이름, 고용/소속·직무/직급/FTE·보고선, 프로젝트/시간·역량 이력 등이 포함될 수 있다. job/period/metric/model/model_item 등 META 자원은 ORG grant가 비어 있지 않으면 dataset 공통 메타에 접근할 수 있다. **숫자 하나만 노출하는 권한이 아니다.** 추가 보수/원가/평가 READ/WRITE capability는 부여하지 않는다. 다른 capability가 필요한 업무는 계속 차단된다.

이 grant는 기존 EMP3 API에 적용되고 역할을 grant 조건으로 고정하지 않는다. DEVELOPER만 허용하는 챗봇 연결은 아직 없으며, 향후 Java 진입점에서 별도 DEVELOPER 검사와 기존 HR scope를 모두 유지해야 한다. 계정이 다른 역할로 바뀌어도 grant만으로 기존 EMP3 인증경로에 영향이 남을 수 있으므로 역할 변경을 회수 수단으로 쓰지 않는다.

## 2. 적용·회수 방법(후속 별도 승인 후)

- 적용 SQL: [i01_sales_t1_grant_apply.sql](../../../db/design/i01_sales_t1_grant_apply.sql). 회수 SQL: [i01_sales_t1_grant_revoke.sql](../../../db/design/i01_sales_t1_grant_revoke.sql). 자동 migration/시작 스크립트에 연결하지 않는다.
- 전용 SQL*Plus/SQLcl 세션·AUTOCOMMIT OFF·다른 미커밋 작업 없음으로 실행한다. 비밀은 기존 외부 설정만 사용하고 명령행/기록에 남기지 않는다. schema/데이터/기존 grant의 관련 표적 상태를 확인하며 전체 데이터를 재조회하지 않는다. 다른 grant/hierarchy 관리와 동시 실행하지 않는다.
- 적용은 dataset 행 잠금(NOWAIT) 뒤 SYNTHETIC/자료기간/계정/정확한 조직/leaf를 검증한다. 지정ID가 있으면 동일 내용이어도 **중단**한다. 같은 계정·dataset의 기존 HR_PROFILE_READ grant가 있어도 중단하며 기존 행을 수정·삭제·재사용하지 않는다. 중복 재실행은 추가 INSERT 없이 실패한다. 외부 관리자가 dataset 잠금을 무시하고 동시 변경하면 안전성을 보장하지 못하므로 운영 상호배제를 전제로 한다.
- 승인된 신규8컬럼1행만 INSERT하고 SQL%ROWCOUNT=1·정확한8컬럼 일치1건을 확인한다. 출력 `INSERTED=1; EXACT_MATCH=1; NOT COMMITTED`와 승인자/실행일/키/전후 건수만 안전하게 보존한다. 적용 전 ID 부재·적용 후1건·이 적용이 성공했다는 영수증이 회수의 소유 근거다. 모르는 기존 동일ID를 임의로 회수하지 않는다.
- SQL에는 자동 COMMIT이 없다. 같은 세션에서 해당 행과 관련 기존 grant가 보존됐음을 확인한 뒤 승인된 **COMMIT**을 명시 수행한다. 오류는 ROLLBACK/실패 종료다. 정상이라도 검토 실패 시 ROLLBACK한다. 열린 트랜잭션을 남긴 채 종료하면 도구가 commit할 수 있으므로 반드시 명시 종료한다.
- 회수는 위 영수증에 해당하는 **신규 복합키+계정+capability+scope+조직+시작/종료 전체 일치** 행1건만 DELETE한다. ID는 있는데 내용이 다르면 보존·중단, 없으면0건으로 보고한다. 삭제1/잔여ID0을 확인한 후 승인된 COMMIT. 회수일이 지났어도 실행할 수 있다. 기존 grant/ACCOUNT/HR 원본·감사기록/시퀀스를 변경·초기화하지 않는다.

## 3. 후속 검증 계획

|검사|방법·기대 결과|
|---|---|
|실제 신원|브라우저 정상 로그인 후 /api/auth/me와 서버 principal/ACCOUNT.ID=1·DEVELOPER·활성/승인 일치 확인. 비밀번호/쿠키/토큰 출력 금지. 테스트 신원을 실제 계정으로 대체하지 않음|
|부여 전|같은 세션의 /api/emp3/SYN-full-009a46312bca/chart?asOf=2025-12-31은 HR grant 부족으로 거절. 운영 화면/응답에 직원 노출 없음|
|부여 후|적용 COMMIT 후 같은 요청으로 기존 Java Workspace→Policy/Service→Audit 재사용. 응답은 SALES_T1 허용 scope만, 숨겨진 부모/관리자 원문 미포함. 직접값은 headcount, 하위포함 distinct는 totalHeadcount; leaf이므로 두 값 일치. 소속·고용 유효 조건과 기존 UI/scoped rows 결과를 대조(새 집계 SQL 금지)|
|다른 조직|다른 실제 조직 FIN/SALES 등의 상세를 요청해 거절 또는 비노출 확인. 목록/차트는200+허용행만일 수 있어 일률403을 요구하지 않음. 임의 외부ID를 보내 허용 범위를 넓힐 수 없어야 함|
|다른 dataset|별도 인가 없는 dataset은 거절/자료 비노출. 현재 다른 실제 dataset은 없으므로 부재ID 응답과 타dataset 실재 교차인가 검증을 구분; 실재 타dataset 검증은 NOT TESTED로 남길 수 있음|
|기간|2025-12-30과2026-12-11 asOf는 grant 밖으로 거절. end는 요청[asOf,다음날)를 모두 포함해야 함. 구간 내부의 다른 날짜는 허용 가능함을 별도 명시. DB현재일의 grant 만료도 적용됨|
|감사 성공|승인된 창에서 요청 전후 ERP_AUDIT_LOG의 actor1/domain EMP3/action READ/requestId/건수만 최소 확인. chart는 여러 list·페이지로 여러 append가 가능하므로1요청=1행으로 단정하지 않음. 부분처리 후 차단되어도 이미 기록된 감사는 보존|
|감사 실패|기존 Mock 기반 Emp3Audit/AuditStore 실패·서비스 응답503 테스트를 우선 재사용. 필요하면 격리된 테스트 실행기에서만 AuditStore를 실패시키고 실제 정책 결과와 구분. 운영DB/감사테이블·권한·데이터·설정을 훼손/비활성화하지 않음. 모의503을 실감사 장애 재현 PASS로 표현하지 않음|
|회수|정확 행 DELETE·COMMIT 후 로그아웃하지 않은 **기존 로그인 세션**으로 같은 chart 요청 거절. LatestPermissionFilter/Emp3Policy 현재 DB 재조회 확인. SSE는 무효화 신호로만 사용하고 이전응답/문맥으로 인가하지 않음|

현재 챗봇 미구현이므로 이 준비안은 EMP3 기존 경로 검증 계획이다. OPERATOR/USER 챗봇 차단·Python 직접호출·대화재사용 테스트를 지금 통과한 것으로 주장하지 않는다.

## 4. 필요한 후속 승인·비변경 범위

별도 승인할 정확한 DB 변경: E3_ACCESS_GRANT의 위 고유키 **INSERT1행, 검증 후 같은 신규행 DELETE1행 및 각각 COMMIT**. 실제 승인 날짜가2026-12-10이 아니면 날짜/키/SQL을 함께 재검토한다. 계정·기존 grant·원본·schema·시퀀스/다른 권한 변경은 제외한다.

별도 승인할 감사 쓰기: 정상 인증·로그인/로그아웃·인가 거절의 기존 감사 정책 및 지정 합성 조직의 기존 민감 READ가 만드는 ERP_AUDIT_LOG INSERT(기존 ERP_AUDIT_LOG_SEQ 채번 포함). 정확한 총행수는 요청·페이지·거절 경로에 따라 달라지므로 실행 전 요청 목록/창을 기록한다. 감사 DELETE/UPDATE/초기화·의도적 실DB 장애는 제외한다. 실제 민감 조회·필요 서버 시작/종료·권한 적용/회수는 모두 이번 작업에서 실행하지 않았다. I01 연결 구현은 별도 범위다.

## 5. 이번 검토·재개 지점

SOURCE REVIEW 및 정적 점검 PASS(6파일): 스키마 컬럼/고정값·키/조건·INSERT/DELETE1곳·중복/다른기존권한 보존·날짜/자원 영향/감사 실패 방법·링크·변경 보안 점검. 비밀정보 패턴 검출0·허용6파일만 검토, GitHub metadata의 visibility=private 확인. Oracle SQL 구문 컴파일/실행·DML/민감조회/감사 INSERT·서버/실제로그인/모의·전체테스트/전체SHA는 **NOT TESTED/미실행**. 실제 DB를 조회해 최신 상태를 재확인하지 않았으며 적용 전 표적 precondition으로 확인한다.

최신 승인으로 이전 I01 준비 문서와 이번 SQL/절차/STATUS/ROADMAP 등 ERP 문서·SQL만 검토 후 commit/push한다. 연구 저장소의 기존 로컬 문서는 보존하고 이 작업에서 수정·stage·commit하지 않는다. 다음 한 동작은 사용자가 위 실제 범위·기간 영향을 검토하고 후속 DB/감사 쓰기 실행을 승인하는 것이다. 승인 전 SQL 실행·권한변경·민감조회·연결 자동 착수 금지.
