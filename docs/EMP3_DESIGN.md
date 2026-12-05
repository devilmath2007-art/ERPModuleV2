# EMP3 인사·조직·성과평가 설계

2026-12-05. 사용자 확정은 요구/범위이며 구체 데이터 구조·수치·권한명은 아래 설계 후보로 구분한다. 이번은9-1~9-7 상세 설계만 완료 대상으로 하고 ERD/물리 테이블/실제 코드/데이터 생성은 착수하지 않는다. 기준388b8ea의 기존1~8단계와 원본을 보존한다.

2026-12-06 갱신: 위 문장은9-7 종료 당시 범위다. 최신 승인으로9-8 물리 설계·9-9 합성 생성/검증·9-10 계산 실험을 수행했다. 실제 Oracle/기존 업무 소스/V1 변경은 여전히 금지다. 신규 연구 기준/확정 제안과 인사 운영 승인을 구분한다.

## 확정 요구와 문서 지도

직원·계층 조직·직무/직급/직책·관리 책임·시점 이력·보수/인건비·투입시간·역량·두 조직도·20영역 확장 사전·여러 모델/누락 정책·워크플로/권한·읽기 전용 ERP 통합 챗봇 연계가 사용자 확정 요구다. 직원100·8부서·5년은 사용자 **초기 후보**이며 다음 문서에서 재현 가능한 설계 시나리오로 구체화한다.

| 단계 | 상세 결과 | 인수 기준 |
| --- | --- | --- |
|9-1|[BENCHMARK](BENCHMARK.md) 및 아래 기존 구조 조사|공식13영역/자체 확장 구분·현재 소스/Oracle 근거·개선 영향|
|9-2|[조직/가상 기업](emp3/ORGANIZATION.md)|100명/8부서 합계·5년 관계·시점/조직도 불변식|
|9-3|[항목/직무 사전](emp3/METRICS.md)|20영역 세부 항목·단위/근거/적용·공통 등록 계약|
|9-4|[계산 모델](emp3/CALCULATION.md)|8유형·평활화·상태/누락/가중치·재현/경계 사례|
|9-5|[보수/경제 기여](emp3/COST.md)|기간/금액/원가/공동 성과 중복 방지·분모 결측|
|9-6|[맨파워](emp3/MANPOWER.md)|실제 책임 기반·조직 기여·인과/직접 실적 분리|
|9-7|[모델/절차/권한](emp3/WORKFLOW_SECURITY.md)|모델 후보·상태 전이·행/필드 인가·보안/감사/SSE·검토 과제|
|9-8|[물리 DB/이행/복구](emp3/DATABASE.md), [ERD](../db/design/emp3/ERD.md)|28테이블/240컬럼/77FK 설계·정적 검증, Oracle 적용 NOT TESTED|
|9-9|[생성기](../python/emp3_lab/README.md), [샘플/전체 자료](../data/emp3/README.md)|작은 샘플→전체·무결성/원가/기여·동일 seed 바이트 재현|
|9-10|[실험/권고](emp3/EXPERIMENTS.md), [제안 설정](../data/emp3/experiments/v1/proposed_settings.json)|고정 원천 비교·소수/순위/결측 경계·통화 보존·설정 후보·재현|

## 9-1 실제 기존 구조·데이터 의미 조사

2026-12-05 Oracle SCOTT에서 트랜잭션 READ ONLY 후 USER_TAB_COLUMNS/CONSTRAINTS/SEQUENCES와 집계 SELECT만 수행하고 rollback했다. 실제 행 이름/급여/인증정보를 출력하지 않았다. 근거는 로컬 `docs/ERPModuleV2/stage9-1-7-2026-12-05/evidence/oracle-readonly.txt`다. 아래 건수는 그 시점 관찰이며 일반 불변식이 아니다.

| 대상 | 실제 DB와 소스 | 의미/제약·개선 후보 |
| --- | --- | --- |
|DEPT|20행. DEPTNO NUMBER(2,0) PK, DNAME VARCHAR2(14 BYTE), LOC VARCHAR2(13 BYTE). 실제 DB는 두 문자열 NULL 허용|단순 현재 부서·위치. 상위/하위·유효기간 없음. EMP3 긴 이름·본부/팀·개편 이력은 신규 논리 조직 모델 후보. 기존1~99/바이트 검증과 삭제 제한은 보존|
|EMP|14행. EMPNO NUMBER(4,0) PK, ENAME10 BYTE/JOB9 BYTE, MGR NUMBER(4,0), HIREDATE DATE, SAL/COMM NUMBER(7,2), DEPTNO NUMBER(2,0) FK|MGR는 실제 FK 없음. Service는 범위만 확인하고 존재/순환/자기 참조를 강제하지 않음. 현재 자기/미존재 관리자0건이 모든 기간 순환 부재를 증명하지 않음. SAL NULL1건. 단위·주기·통화 불명으로 연봉 변환 금지|
|EMP2|274행. NO NUMBER(10,0) PK, NAME50 BYTE, POINT NUMBER(10,0), SCORE_DATE DATE, CK_EMP2_POINT 존재. 점수 NULL0건. EMP2_SEQ increment1|독립 이름별 점수 이력. Emp2Service.summarize는 NAME로 그룹화. 이름 그룹96개 모두 EMP.ENAME과 정확 일치하지 않음. HR 성과 데이터로 자동 편입하거나 동명이인을 동일인 처리하지 않음|
|계정/권한|기존 ACCOUNT/권한 Store·세부 권한·LatestPermissionFilter·SSE·감사 재사용 후보|로그인 계정과 직원 동일성/고용 이력은 현재 보장되지 않음. ACCOUNT↔EMP3 명시적 매핑/검증 필요. DEVELOPER 전체 인사정보 자동 허용 금지|
|분석/감사|Java 인가/읽기→loopback Python·최소 값, 감사 enum은 EMP3/AI 도메인 없음|통신/검증/실행 지원을 재사용하되 기존 EMP2 전용 권한/DTO/점수 상한을 EMP3에 강제하지 않음. 감사 도메인·행/필드 통제는9-14에서 명시 확장 필요|

소스 기준: src/main/java/jin/boot/erp/entity/{Dept,Emp,Emp2}.java, service/EmpService.java·Emp2Service.java, security/SecurityConfig.java·LatestPermissionFilter.java, audit/AuditEntry.java, analytics/*.java. 실제 Oracle DATE는 시간 초 단위이며 유효일/시각 개념을 구분해야 한다. CHAR 대신 BYTE 길이이므로 한글 인사 이름에 현재 ENAME10바이트를 재사용하면 부적합하다.

## 기존 모듈 개선 대안·호환/복구 검토

**제안 우선안:** 기존 DEPT/EMP/EMP2의 계약/데이터는 그대로 두고 EMP3의 독립 안정ID·이력 모델과 검토된 레거시 매핑을 추가한다. 새 물리 테이블을 확정한 것이 아니다. DEPT를 현재 조직의 마스터로 확장하는 안은 V1 고정 검증·화면·열 타입 영향이 크므로9-8에서 비교하고 필요 시 별도 승인받는다.

| 개선 후보 | 필요한 이유·이행/검증 | 복구/중단 조건 |
| --- | --- | --- |
|직원/조직 매핑|레거시 번호와 새 안정ID의 유일성·기간·출처를 명시. 수동 검토 후 선택적 연결. 이름 일치 자동 매핑 금지|미검증은 UNMAPPED 유지. EMP2 원본/이름별 통계는 그대로 제공|
|관리자/조직 정합성|EMP3에서 시점별 존재·자기참조/순환·동시 변경 잠금·관리 범위를 검증. 기존 EMP MGR도 향후 입력 개선 후보|현재 데이터 강제 수정/추정 금지. 과거 관계 불명은 UNKNOWN, 소급 생성 금지|
|보수/직무 확장|통화·주기·발생/지급·직급/직책/책임·기간 필요. SAL×12 등 추정 금지|기존 값 의미가 승인되지 않으면 이관하지 않음. 원본 급여 열은 유지|
|권한/DTO|기존 EMP 응답 SAL/COMM 노출 경계와 USER 기본 조회를 소스 기준 재검토. EMP3는 별도 보수 권한/필드 DTO|기존 endpoint 변경 전 기존 사용자/테스트 영향 분석·승인. 기존 화면/권한을 이번에 수정하지 않음|

9-8에서 실제 DDL 영향·이름 충돌·ERD·인덱스·유일성/기간 중복 제약을 결정하고9-11 적용 전 승인/백업/리허설을 요구한다. 마이그레이션은 원본 보존·건수/매핑 검증·재실행 식별·실패 중단·버전 기록·기능 비활성 복구를 기본 후보로 한다. 신규 데이터 삭제나 기존 열 복원 DDL을 자동 롤백으로 실행하지 않는다. V1 소스 수정은 금지다.

9-1 결과: 실제 소스/Oracle 읽기 조사 PASS·대안/위험 기록 PASS. 실제 변경·마이그레이션·기능 구현 NOT APPLICABLE(승인 범위 밖). 현재 실데이터의 업무 의미(EMP 급여 통화/주기, EMP2 HR 관계)는 미확정이며 이후 설계가 추정에 의존하지 않도록 분리했다.
