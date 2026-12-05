# 9-8 — Oracle 물리 설계·이행·복구

2026-12-06.9-1 조사/공식 벤치마크를 재사용했다. 이번은 **설계 SQL 파일 작성과 정적 검토만**이며 Oracle 접속/DDL/DML/시퀀스 호출을 하지 않는다. 실제 적용은9-11의 명시 승인·별도 환경 리허설이 선행한다.

## 범위와 단순화 결정

현재 DEPT는 부서/위치, EMP는 단순 현재 사원/급여, EMP2는96개 이름별 점수 그룹이다. 이번에 기존 엔티티를 HR의 다년 원가/평가 이력으로 간주할 수 없다. 기존 보존 자체를 이유로3개 미러/트리거/양방향 동기화/범용 ERP 프레임워크를 추가하지 않는다. 조직·사람·공통 평가 사전·금액/시간 원천·결과만 필요한 경계로 나눈28개 테이블을 단일 스키마에 제안한다. 항목60개마다 테이블을 만드는 구조는 아니다.

기존 구조 개선 대안 비교:

| 대안 | 판단/후속 |
| --- | --- |
|DEPT/EMP 문자열 폭만 확대|한글 길이 문제는 완화하나 고용/조직/보수 이력을 해결하지 못함. V1 UI의 고정 바이트 검증과도 불일치. 데이터 의미 확정 후 독립 개선 가능|
|EMP2.NAME을 직원 FK로 강제|현재 전 그룹 이름이 EMP와 불일치하고 의미도 불명. 자동 이관/이름 조인 금지. 기존 점수 도메인 유지|
|DEPT/EMP에 기간/직급/평가/원가 열 계속 추가|현재 행과 과거 행의 PK/API 의미가 충돌하고 NULL 열이 크게 늘어남. 불필요한 V1 호환 adapter 비용 발생|
|EMP3 최소 독립 이력+선택 매핑(채택)|EMP3만 안정ID/유효기간·공통 모델. 기존 데이터 복사/동기화 없이 SOURCE_MAP을 검토 후 선택적으로 등록. 기존 모듈도 동일 Java 도구 경계에서 읽음|

MGR 존재/자기참조/순환·API 급여 필드 노출은 기존 개선 필요 항목으로 유지한다. 현재 데이터를 수정하거나 과거 관계/연봉 단위를 추정하지 않는다. 후속9-11/12에서 실제 영향·단위가 확정되면 공통 이름 폭/관리자 검증 개선을 별도 승인 범위로 묶을 수 있다.

## 물리 산출물·키/정밀도

- [전체 ERD](../../db/design/emp3/ERD.md), [컬럼 사전](../../db/design/emp3/data_dictionary.csv), [Oracle 설계 DDL](../../db/design/emp3/009_emp3_design.sql).
- 단일 계약은 python/emp3_lab/schema.py이며 위3산출물을 결정적으로 재생성한다.28테이블·240컬럼·77FK. 모든 기본키는 DATASET_ID와 ID(단 DATASET만 DATASET_ID). 합성/LIVE 경계를 모든 FK에 포함하여 다른 경계 ID 참조를 막는다.
- ID는 응용에서 생성하는 불변 VARCHAR2(64 CHAR); 경계ID32 CHAR. UUID/접두 합성ID를 쓸 수 있고 새 Oracle 시퀀스는 필요 없다. 기존 EMP2_SEQ/ACCOUNT_SEQ는 사용/변경하지 않는다.
- 이름200 CHAR·코드40 CHAR, 금액 NUMBER(24,2), 점수/원천 NUMBER(24,8), 배분8자리, 분 단위 시간 NUMBER(9). 실적 소수 정밀도는 이 한도를 넘으면 입력 거절/명시 반올림하며 원문값을 몰래 절삭하지 않는다. 합성 KRW도 정밀 배부를 위해2자리를 사용한다.
- 날짜 구간은 자정 `[from,to)`, NULL 종료는 열린 구간. 기록/전이는 TIMESTAMP WITH TIME ZONE. 효력일과 기록일을 분리하고 정정은 SUPERSEDES_ID/REVISION으로 원값을 보존한다. 초기 구현은 전체 bitemporal 플랫폼이 아닌 명시 정정 체인/낙관적 버전이다. knownAt 조회는 체인과 기록시각을 기준으로 복원하며 원본 행 삭제/덮어쓰기 금지다.

## 테이블별 책임

| 묶음 | 테이블(모두 E3_ 접두) | 책임 |
| --- | --- | --- |
|경계/조직|DATASET,ORG,ORG_PARENT,JOB|합성/실제 구분·회사/본부/부서/팀·독립 기간 부모 관계·직무 분류|
|인사|EMPLOYEE,EMPLOYMENT,ASSIGNMENT,REPORTING,RESPONSIBILITY,COMPENSATION|불변 직원·고용·주 소속/직무/직급/보직·별도 보고선·관리 책임·구성별 보수 이력|
|원천 사실|PERIOD,PROJECT,TIME_ENTRY,LABOR_COST,OUTCOME,CONTRIBUTION|월/분기/연·작업·시간·원가·승인 가치·중복 없는 귀속|
|평가|METRIC,MODEL,MODEL_ITEM,OBSERVATION,APPRAISAL,APPRAISAL_ITEM|공통 항목/버전·모델/가중치·실적/목표·평가자·스냅샷|
|역량/이력|SKILL_RECORD,WORKFLOW_EVENT|관측/교육/자격 구분·단계/이의 등 승인 이벤트|
|연결/인가|SOURCE_MAP,ACCESS_GRANT|선택적 원천PK 매핑·기존 계정ID의 capability/범위/기간|
|계산|CALC_RUN,CALC_RESULT|실험/공식 실행 분리·설정/입력 hash·점수/충족도·허용 JSON trace|

## 제약·인덱스와 서비스 검증의 경계

PK/필수 NOT NULL·정의/모델 code+version 유일·원천 사건/업무/기여/관측/평가 키 유일·동일 경계 FK·허용 enum·구간 from<to·양의 revision·음이 아닌 원가/시간·실제0/결측 상태·원가=배부+잔여·자기 상사/승인 거절·trace IS JSON을 DDL에 넣었다. NULL 비교가 UNKNOWN이면 CHECK가 통과할 수 있어 금액/관측의 조건부 필수값은 IS NOT NULL도 명시한다.

모든 FK 선두를 PK/UNIQUE 또는 별도 인덱스로 커버한다. 필요한 경우 직원/조직+유효시작, 직원/프로젝트+기간/일자로 확장해 시점/기간 조회도 커버한다. 동일 선두의 중복 인덱스·전 컬럼 인덱스·미리 파티셔닝·물리 복제는 넣지 않는다. 실제 실행 계획/통계는9-11 리허설 후 조정한다.

CHECK만으로 다른 행/테이블을 조회하는 제약을 보장할 수 없다. **서비스/이관 검증 필수**: 기간 중복·시점별 DAG/관리자 재직·겹침 FTE합≤1·공동 귀속 합1·근로용량/일 합·원가/기간/통화 일치·관측/모델/평가 대상 일치·고용구간 포함·모델 가중치 합>0·필수 근거/공개 인가. DATASET 행 FOR UPDATE와 LOCK_VERSION을 초기 회사 규모의 그래프 변경 직렬화로 제안한다. 두 관계를 동시 수정할 때 같은 경계 잠금 뒤 모든 기간 경계를 검사하며 무거운 분산 잠금/그래프 DB는 도입하지 않는다. Python 검증은 합성 파일에 이 불변식을 구현하지만 실제 DB 동시성 검증을 대신하지 않는다.

기존 ACCOUNT/EMP/DEPT에 신규 FK를 걸지 않는다. 따라서 V1의 계정/업무 삭제를 새 FK가 막지 않는다. SOURCE_MAP과 ACCESS_GRANT의 기존 ID 유효성/최신 권한은 Java에서 확인해야 한다. 삭제/권한 회수 시 오래된 연결로 접근하지 못하게 하고 합성 경계는 실제 계정 연결을 허용하지 않는다. 이 논리 참조의 검증 책임을 누락하면 안 된다.

## 이행 계획(9-11 승인 후에만)

1. 실제 스키마/권한/버전·이름/기존 객체 충돌을 읽기 확인하고 기존 객체/데이터·시퀀스 지문/백업을 확보한다. 소유자/비밀번호/연결값은 SQL에 기록하지 않는다.
2. 별도 리허설 대상에서 DDL을 순서대로 적용하고 컬럼/FK/인덱스·제약 거절/동시성/Unicode·보수/기간 API 경계를 검증한다. 이번 Oracle 실행은 NOT TESTED다.
3. 승인된 신규 객체만 적용. 기존1~8단계 테스트와 V1 읽기 호환을 확인한다. 자동 schema.sql/data.sql·애플리케이션 자동 DDL은 사용하지 않는다.
4. 합성 CSV는 파일 staging이며 자동 Oracle loader를 만들지 않았다. 경계별 manifest/hash/참조/중복/기간/금액 검증 후 승인된 적재 단위로만 넣는다. 실제 업무 레거시 매핑은 이름이 아닌 승인된 원천 PK·의미 확인 후 별도 수행한다. 미확정 단위/행은 UNMAPPED로 남긴다.
5. 데이터 적재는 datasetId·원천키·입력 hash로 재시도 식별하고 반쯤 들어간 경계를 공개하지 않는다. 건수/원가/기여/기간·참조를 재검증한 뒤 경계 공개 전환한다. 실행 이력·승인·snapshot을 보존한다.

## 복구·AI 조회 경계

DDL은 암묵 COMMIT이 있어 트랜잭션 rollback으로 복구되지 않는다. 우선 EMP3 기능/도구/경계 공개를 중단하고 기존 V2/V1 경로를 유지한다. 실패 단계/신규 객체/적재 경계를 기록하고 신규 데이터도 증거/승인 없이 삭제하지 않는다. 데이터 rollback·신규 객체 drop은 백업/의존성 확인과 별도 승인 후 계획된 역순으로만 한다. 기존 객체는 이번 설계에 ALTER/DROP/동기화가 없으므로 복구 대상이 아니다. 파괴적 rollback SQL을 자동 실행 파일로 제공하지 않는다.

AI는 Java의 datasetKind·기간·행/필드 인가/안전 DTO·도구 allowlist로만 조회한다. 합성 파일/사전은 검색 가능한 메타정보지만 보수/개별 평가를 외부 LLM 전송하는 승인은 아니다. 시스템 DEVELOPER가 HR 전체 열람 권한인 것도 아니다. SOURCE_MAP은 승인 조인의 근거이며 이름/자유 SQL 조인은 금지한다. 현재 신규 서비스/API/권한 구현은 범위 밖이다.

공식 기준: [Oracle26 constraint](https://docs.oracle.com/en/database/oracle/oracle-database/26/sqlrf/constraint.html), [CREATE TABLE](https://docs.oracle.com/en/database/oracle/oracle-database/26/sqlrf/CREATE-TABLE.html), [DDL의 암묵 COMMIT](https://docs.oracle.com/en/database/oracle/oracle-database/26/tdddg/data-definition-language-ddl-statements.html). 설계는 정적 검토 PASS, Oracle 파싱/적용·실제 데이터 적재/복구·동시성은 NOT TESTED다.

9-9 구현 피드백: 비율을 단순 평균하지 않도록 OBSERVATION.NUMERATOR/DENOMINATOR, 시간 겹침을 실제 판정하도록 TIME_ENTRY.START_MINUTE/END_MINUTE를 추가했다. 따라서 최초236컬럼에서240컬럼으로 정밀화했다. 테이블/FK 수는 그대로이며 실제 Oracle 변경은 없다.

현 연구 자료의 ASSIGNMENT는 단일 주 소속 중심이다. 관리 겸직은 RESPONSIBILITY에 별도로 표현한다. 실제 복수 보조 고용/소속을 운영할 때는 주/보조 구분과 기간별 FTE/인원 집계 규칙을9-11 적용 전 설계 검토에 포함하고 검증해야 한다. 현 샘플이 모든 고용 형태를 검증했다고 해석하지 않는다.

## 9-11 실제 적용 갱신 (2026-12-06)

사용자 별도 DDL/합성 적재 승인으로 리허설 후 실제 SCOTT/FREEPDB1에 적용 완료했다. 위 설계 당시 NOT TESTED/미적용 표시는 그 시점 결과다. Oracle 예약어 SHARE의 인용만 반영한 배포SQL은 db/migrations/011_emp3.sql이다. 논리28테이블/240컬럼/77FK 유지, 실제86인덱스·FK 선두77/77 커버·활성/검증 제약·전체2,759,026셀 왕복 PASS. 리허설 전체 적재 rollback 및 재적재/commit·기존6테이블 지문/암호화 백업 복호 확인 PASS. [완료 체크포인트](../ERPModuleV2/stage9-11-12-2026-12-06/9-11-CHECKPOINT.md)와 [운영 계약](IMPLEMENTATION.md)을 우선한다. 원 설계 산출물은 역사적·논리 계약으로 보존한다. 기존 DEPT/EMP/EMP2의 구조는 변경하지 않았다.
