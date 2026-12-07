# 업무 도구 등록·후보 및 사전 계약

10-1 설계 전용. 아래19개는 기존 기능의 **후보 descriptor**이며 handler/registry/schema 코드 또는 챗봇 API가 구현된 것이 아니다. 기존 경로 원본은 [AI 지도](../AI_CHATBOT_DESIGN.md),새 공통 흐름은 [ARCHITECTURE](ARCHITECTURE.md)다. 등록을 이유로 기존 서비스를 복제하지 않는다.

## 공통 descriptor v1

필수 필드:toolId(모듈 namespace의 고유 ID),contractVersion,handlerRef(빌드 시 고정 코드 참조),module,businessName,description,inputSchema(required/optional/type/range/enum/additionalProperties=false),outputSchema,readOnly=true,sideEffects(businessWrite=false/auditRequired 별도),permissionResolverRef,sensitiveFields/dataClassification,fieldWhitelist,limits(rows/pages/period/calls/deadline/size),units,sourceRefs,errorMapping,dictionaryVersion,enabled/readiness.

resolverRef/handlerRef는 서버가 사전에 검토한 참조이며 모델이 클래스명/URL/SQL을 지정하지 않는다. 초기등록은 코드와 함께 리뷰/버전관리하는 고정 목록을 권고한다. 동적업로드/실행코드플러그인·DBregistry·관리UI는 만들지 않는다. 도구의 인가/DTO/감사/한도 계약이 준비되지 않으면 disabled로 두고 모델에 후보로도 내보내지 않는다. 실제 활성화/구현은10-3/5/6/7 인수 후다.

모든 결과는 R(data,provenance,warnings,limits,status) envelope를 사용한다. 개인정보·급여·평가는 내부표시조차 인가된 경우만 허용하고 NLU 입력으로 자동재전송하지 않는다. 원문DB객체/전체현재API응답을 그대로 tool output으로 쓰지 않는다. errors는 [SECURITY](SECURITY_DESIGN.md)의401/403/400/409/422/502/503/504·추가질문/미지원을 공통 적용한다. 아래 권한은 현재 policy를 유지하는 요약이며 EMP3 resource별 정확한 capability는 Emp3Catalog/Policy/현재Service가 최종 기준이다.

### 입력 약어와 한도

D=dataset:string(검증된 DATASET_ID),E=employee:string(그D의안정ID),P=period:string(PERIOD PK),M=model:string(동일D 모델 PK/버전 참조),A=appraisal:string(정확한평가ID),R3=start/end:ISO date의 `[start,end)`(10년 이내),L=start/end:ISO date의 양끝포함(기존1~9999년/순서검증),Page=after:string?/limit:int?≤100. `?`만선택이며 나머지는필수다. ID형식/길이는기존 Emp3Service.id/PK 계약을따르고새정규식을추정하지않는다. optional employee/compare 누락은기존의허용전체/비교없음이며명의상전체회사가아니다. period로날짜가정해지는평가도구에다른임의R3를덮어씌우지않는다.

L은기존API에서선택입력이지만챗봇에서는명시범위또는사용자가확인한기본기간을필수로하는보수적설계다. 레거시 selectAll은현재DB한도/페이지가없는경로다. registry의limit를DTO뒤에서자르는것만으로DB조회상한이보장되지않으므로10-6에서기존서비스를최소범위로활용하는bounded조회방법/전체통계조건을검토하고그전대량도구를활성화하지않는다. 임의필터/쿼리/그룹식은받지않는다.

## 기존19개 도구 후보

모든 항목은읽기/비영속계산이며 등록/수정/삭제·권한/평가확정·DB계산저장 도구가아니다. 표의반환필드는목표최소DTO이며현재API전체와같다고주장하지않는다. 모든행에공통오류/인가재검사/예산·출처계약을적용한다.

| toolId (version 1 후보) / 명칭·목적 | 필수; 선택 입력 | data 반환 구조·단위/출처 | 권한·민감/상한·준비 조건 |
| --- | --- | --- | --- |
|dept.list / 현재 부서 목록|없음; deptno:int?1~99,limit:int?|rows[{deptno:int,dname:string,loc:string}],현재명칭/지역;DeptService.findAll·GET /api/dept/selectAll|기존 DEPT 읽기정책.일반업무,과거/계층조회없음.전체조회상한/필터후보는wrapper검증후|
|dept.get / 부서 상세|deptno:int1~99; 없음|{deptno,dname,loc};DeptService.findById·GET /api/dept/select/{deptno}|DEPT읽기·단건.없는자료/미허용존재추론방지|
|emp.list / 현재 사원 목록|없음; deptno:int?,limit:int?|rows[{empno:int,ename:string,job:string,mgr:int?,hiredate:datetime?,deptno:int?}];EmpService.findAll·GET /api/emp/selectAll|EMP읽기정책/개인식별분류·SAL/COMM제외.현재목록,부서필터/상한은wrapper후속;현재API는이필터를받지않음|
|emp.get / 사원 기본 상세|empno:int1~9999; 없음|같은기본DTO단건;EmpService.findById·GET /api/emp/select/{empno}|EMP읽기,급여/수당제외.행관계 밖mgr명칭을자동확장하지않음|
|emp2.records / 기간 점수 기록|L; no:int64?,limit:int?|rows[{no:int64,name:string,point:int64?,scoreDate:datetime}],점수;Emp2Service.findAll(start,end)·GET /api/emp2/selectAll|EMP2읽기·이름/점수개인정보가능.범위/전체건수·결측표시,상한준비필수.점수입력범위0~1e9|
|emp2.get / 단일 점수 기록|no:int64; 없음|{no,name,point,scoreDate};Emp2Service.findById·GET /api/emp2/select/{no}|EMP2읽기·단건,실직원ID로해석금지|
|emp2.statistics / 이름 그룹 점수 통계|L; basis:enum(sum,average)?기본sum,threshold:Decimal?≥0|{people:[{name,recordCount,pointCount,total:Decimal,average:Decimal?}],recordCount,pointCount,total,average};GET /api/emp2/statistics·Emp2Service.statistics|EMP2읽기·점수합계/평균,이름그룹개인정보가능.임계값미만(`<`)그룹필터,평균은관측분모.전체집계와필터그룹을구분|
|emp2.distribution / 점수 구간 빈도|L; bucketWidth:int64?기본100000000|기존AnalyticsService/Client의빈도구간·건수/결측메타;GET /api/analytics/emp2/distribution→Python internal/v1/emp2/distribution|EMP2읽기/analytics활성·내부키/loopback.점수≤10000/본문≤1MiB/구간≤100,너비·상한검증;비식별점수만전달|
|emp3.dictionary / 현재 허용 사전|D,R3; 없음|허용resource/field/기간·단위·capability의최소metadata;GET /api/emp3/{dataset}/dictionary·Emp3Service.dictionary|현재capability로이미필터된것만.전체물리구조/보안객체를NLU에배포하지않음|
|emp3.records / 허용 업무 자원 목록|D,R3,resource:등록enum; Page|{rows:[허용필드DTO],next:string?};GET /records/{resource}·Emp3Service.list|resource별capability/행·필드·기간/필수감사.≤100행.일반관측ECONOMIC제외·급여/원가교집합유지.SOURCE_MAP/ACCESS_GRANT등직접조회금지|
|emp3.chart / 시점 조직도|D,asOf:date; 없음|부서/직원허용nodes/edges,distinct인원/FTE;GET /chart·Emp3Workspace.chart|HR_PROFILE_READ/시점행권한·감사,≤500노드.허용밖부모/직원채우지않음.full knownAt복원아님|
|emp3.preview / 연구 평가 미리보기|D,A; 없음|임시/적격점수·actual/default/estimated/missing·raw/clip/weight·근거;GET /appraisals/{appraisal}/preview·Emp3EvaluationService|APPRAISAL_READ+정확한appraisal/배정;경제항목보수/원가교집합·감사.저장/공식전이없음|
|emp3.analysis / 개인·허용 부서 평가 분석|D,P; E?,compare:M?|허용rows/부서집계·설정/모델버전/상태/coverage;GET /analysis·Emp3Analysis.report|APPRAISAL_READ+HR_PROFILE_READ·대상행/비교권한·필수감사.경제필드교집합.원천/도구상한초과제약유지|
|emp3.economics / 연봉·원가 대비 귀속|D,E,R3; 없음|발생연봉/총원가·DIRECT/INDIRECT/STRATEGIC·효율/순기여/완전성/통화·BEFORE/AFTER_LABOR;GET /employees/{employee}/economics|평가+급여+원가행기간교집합·감사.완전월/같은통화·가치기준,0/결측분모null.경제원천≤1000 |
|emp3.observations / 단일 관측 달성 점수|D,R3; after:string?|{rows:[항목명/단위/target/actual/state/attainment/CALC_BASIS],next};GET /observation-summary·Emp3Insights.observations|APPRAISAL_READ·서비스행필드/감사.50행페이지.단일지표점수≠모델종합평가|
|emp3.manpower / 시점 인력·책임 분석|D,asOf:date,R3; 없음|허용계층distinct인원/FTE·시간/책임·관련경제/부족원천보류;GET /manpower·Emp3Insights.manpower|각원천 HR/평가·보수/원가교집합·감사.조직도상한/서비스경계유지,상하위단순재합산금지|
|emp3.contribution / 승인 귀속 계산 추적|D,E,R3; 없음|성과/승인배분율·귀속·원가/효율trace·단위/상태;GET /employees/{employee}/contribution-trace|관련평가/급여/원가행기간·감사·기존원천상한.성과전체를개인성과로간주금지|
|emp3.sensitivity / 임시 가중치 비교|D,P,M,weights:map(metricCode,Decimal); 없음|기준/변경점수·동일집단순위/항목영향·settings/temporary=true;POST /sensitivity·Emp3Insights.Scenario(period,model,weights)|인가/CSRF·원천별scope/감사·모델버전/일관성검사,항목≤1000/가중치0~1e6/유효합양수.명시허용비영속계산POST이며DB쓰기POST로확장금지|
|emp3.detail / 관리 원본 상세(조건부)|D,R3,resource:허용enum,record:string; 없음|권한이있는원본DTO만;GET /details/{resource}/{record}·Emp3Service.detail/Emp3Analysis.exact|관리inspect+정확한행/필드·기간+감사.일반대화기본disabled.원천CLOB/증빙/내부식별자일괄제공금지,필드정책확정후별도활성검토|

## 조사에서 확인한 차이/비지원

EmpRestController.Employee 응답은현재 sal/comm을포함하므로그대로챗봇DTO로재사용하면안된다. Emp2Service.statistics의실제basis는 **sum/average**다. 예전AI지도에있던sum/avg는코드와달라수정한다. 필요시NLU의‘avg’표현은서버정규화로average에대응시키되현재API가avg를지원한다고문서화하지않는다. Emp2RestController의쿼리는선택start/end지만챗봇후보는확인된범위를요구한다.

쓰기/CSV업로드/중복확인(check)/계산결과저장/calculate·모델승인/평가전이·권한관리/임의SQL은후보등록에서제외한다. check는CRUD입력보조이지질문분석도구가아니다. 공통context는서버준비/인가용이며모델이사용자권한을확정하는도구가아니다. 표준편차/상관/회귀/범용산점도등은현재검증된챗봇도구가없으므로NOT_SUPPORTED로표시하고새개발을가정하지않는다.

## 사전/업무 용어 구조와 관리

전체새사전은10-4에서작성한다. 이번에는다음구조만설계하고기존정의/CSV/JSON을참조한다.

- DictionaryEntry:namespace(module),businessTermId,ko/en,englishBasis(공식/설명용대응),definition,purpose,aliases[{term,context,intentHints,ambiguousWith}],fieldRefs,unit/currency/payPeriod,temporalSemantics/aggregation/missingPolicy,sensitivity,dataKind,allowedToolRefs,relationRefs,sourceRef/version/owner/reviewedAt/status.
- FieldRef:module/resource/column의업무의미·형/NULL·기밀분류.물리컬럼명은서버전용과공개설명용을구분한다.SQL생성용카탈로그가아니다.
- RelationRef:from/to복합키,cardinality,유효기간,명시검증/승인상태,필요교집합권한/금지조인,근거/버전.관계가없으면관계를추정하지않는다.

소유:각업무모듈이정의/단위/권한을검토하고,공통사전은ID/형/alias충돌/버전만조정한다. DB사전는 [data_dictionary.csv](../../db/design/emp3/data_dictionary.csv),관계는 [ERD](../../db/design/emp3/ERD.md),현재노출은Emp3Service.dictionary/Emp3Catalog,[IMPLEMENTATION](../emp3/IMPLEMENTATION.md)이다.60항목/8모델·FTE/기여/워크플로/민감도설명은기존`front/src/emp3/explanations.json`과[COMMON_UI](../COMMON_UI.md)를원본으로삼고복제수정하지않는다. alias변경은schema/용어버전과함께PR리뷰·충돌예제검증후반영하며연구분류라벨매핑도동시에검토한다.

‘직원/사원/구성원’은EMP/EMP3문맥후모듈ID를선택하고,‘재직인원’은asOf의distinct이고FTE합과다르다. EMP.DEPTNO→DEPT.DEPTNO만기존FK로확인되었다. EMP.MGR는전체FK/DAG보장이아니며,EMP2.NAME와EMP.ENAME/EMP3.DISPLAY_NAME은자동join하지않는다. ACCOUNT와직원도동일하지않고검증된LIVE source-map/기간이필요하다. EMP SAL/COMM의통화/지급주기는미확정이라연봉으로변환하지않는다. EMP3연봉계약/기간발생액/총인건비,성과가치/승인개인귀속/순기여,실제0/결측/기본/추정은별개다. 기간은EMP2양끝포함/EMP3종료미포함을각각명시한다.합성/LIVE/UNKNOWN을혼합해실적사실로답하지않는다.

## 인수/확장 규칙

10-3에서고유ID/버전·필수입력/알수없는필드/순환호출/비영속POST분류/handler누락/인가미준비활성화를계약시험한다.10-4에서동의어충돌·ID/기간·단위/금지관계예제를검증한다. 신규모듈도같은descriptor/사전/권한/오류·근거계약과정답셋을추가하며새챗봇을만들지않는다. 보안/성능예산미정값을임의기본값으로채워실행하지않는다.
