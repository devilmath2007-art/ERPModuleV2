# ERP 통합 AI 챗봇 — 설계 색인과 기존 연계 지도

## 2026-12-07 최신 — 10-1 공통 아키텍처 설계 완료

기준8982732. 사용자 최신 승인은 **10-1 설계·문서만**이며 아래9-16/17의 ‘10단계 미승인’은 당시 이력이다. 챗봇·NLU/registry·업무도구·새API는 아직 구현하지 않았다. 현재 단일 기준은 [공통 아키텍처](chatbot/ARCHITECTURE.md),[NLU 교체 계약](chatbot/NLU_ADAPTER_DESIGN.md),[도구19후보/사전 구조](chatbot/TOOL_CONTRACT_DESIGN.md),[권한·문맥·감사](chatbot/SECURITY_DESIGN.md),[CPU 측정계획](chatbot/PERFORMANCE_TEST_PLAN.md),[독립 연구 결합/단계 의존성](chatbot/RESEARCH_INTEGRATION_PLAN.md)이다. 이 문서는 기존 API/관계·의미의 색인으로 재사용한다.

Ollama/gemma3:4b·외부LLM은 후보이며 규칙/TF-IDF·LR/SVM/RF/로컬·외부LLM/혼합 모두 공통 NLU 계약으로 교체한다. 독립 `C:\PythonStudy\Condamin\ERPChatbotResearch` 결과를 기다리며 모델/호출순서·임계값을 확정하지 않는다. 연구폴더 수정/학습·모델설치/외부호출·DB/실계정·감사쓰기 및10-2구현은 하지 않았다.

코드 조사 정정:EMP2 통계 basis는 `sum/average`이고 `avg`가 아니다. 기존 EMP 응답 SAL/COMM은 챗봇안전DTO에서 제외해야 한다. Service 직접호출만으로 레거시 URL 인가가 적용되지 않으므로10-5의 동일 정책 연결이 도구 활성화 전제다. 기존 안전 조회 지도와 새 설계의 후보/구현 상태를 구분한다.


## 9-16 공통 조회·사전·도구 지도 (2026-12-06 최신)

문서 준비만 완료했다. 챗봇/LLM/adapter/registry/외부 전송/교차 모듈 SQL은 구현하지 않았다. 아래는 현재 Service/API를 향후 allowlist 도구로 감쌀 계약이며 기존 API의 LLM 직접 공개 승인이 아니다.

| 모듈·현재 GET API | 사전·업무 용어 | 권한·계산 경계 |
|---|---|---|
|DEPT /api/dept/selectAll, /select/{deptno}, /check?deptno=|DEPTNO1~99 PK,DNAME UTF8 14byte,LOC13byte. 현재 부서/위치이며 기간·계층 없음|DEPT_READ/기존 읽기 정책. DeptService/react-feature-map 재사용. 쓰기 도구 제외|
|EMP /api/emp/selectAll, /select/{empno}, /check?empno=|EMPNO1~9999 PK,ENAME/JOB/MGR/HIREDATE/SAL/COMM/DEPTNO. SAL/COMM 통화·지급주기 불명|EMP_READ. 현재 응답에 SAL/COMM이 있어 향후 AI 전송 전 별도 필드 whitelist 필수. 조회 권한≠외부 전송 권한|
|EMP2 /api/emp2/selectAll?start=&end=, /select/{no}, /statistics?start=&end=&basis=sum/average&threshold=|NO PK,NAME 표시 그룹,POINT,SCORE_DATE. people/recordCount/pointCount/total/average|EMP2_READ. 기존 기간/null/합계·평균 기준은 Emp2Service. 이름 그룹을 동일 직원으로 해석하지 않음|
|EMP2 /api/analytics/emp2/distribution|기간별 점수 구간 빈도·bucketWidth. Python internal/v1/emp2/distribution|Java 인가 후 최소 정수 점수만 loopback Python. 활성 플래그/내부키·10,000점/1MiB/100구간. 브라우저/AI 직접 Python 호출 금지|
|EMP3 /api/emp3/{dataset}/dictionary, /context, /records/{resource}|E3_28테이블 PK=DATASET_ID+ID,합성/LIVE 분리. 프로필·시점 조직·보수/원가·성과/귀속·모델/관측/평가. 물리 사전 [CSV](../db/design/emp3/data_dictionary.csv)|현재 계정+현재/역사 grant·행/필드/기간,100행 페이지·10년. grant/map/평가자/증빙/CLOB 원문 제외. 시스템 역할≠HR 권한|
|EMP3 /chart?asOf=|부서/직원 두 DAG,해당일 재직·소속·FTE,직접/하위 포함 distinct 인원|HR_PROFILE_READ,허용 노드500. 비공개 부모를 채우지 않음. 효력일 조회이며 전체 knownAt 복원 아님|
|EMP3 /appraisals/{id}/preview, /analysis?period=&employee=&compare=|actual/default/estimated/missing 비중,임시/적격 점수,raw/clip/weight/c,입력·설정 hash,모델PK/code/version,workflow|APPRAISAL_READ 및 분석 HR_PROFILE_READ. 경제 항목 급여/원가 교집합. 비교 직원 행 권한 추가. Decimal 도구만 수치 계산. 다른 기간/버전 혼합 금지|
|EMP3 /employees/{id}/economics?start=&end=|기간 발생 연봉/총원가 대비 효율,승인 성과 DIRECT/INDIRECT/STRATEGIC 귀속·통화·BEFORE/AFTER_LABOR·costComplete|평가+급여+원가 행 교집합. 완전 월/통화·가치기준 동일,0/결측 분모=null. 지급/인과성/공식 보상 판단으로 해석 금지|

관계: EMP.DEPTNO→DEPT.DEPTNO는 기존 FK. EMP.MGR는 실제 FK/전체 DAG가 보장되지 않는다. EMP2.NAME↔EMP.ENAME/EMP3.DISPLAY_NAME 이름 조인은 금지한다. ACCOUNT↔E3_EMPLOYEE 및 레거시 연결은 명시 검증된 E3_SOURCE_MAP만 후보이며 이번에 실매핑/권한을 만들지 않았다. EMP3는 dataset 포함 FK,직원→고용/소속→ORG/JOB,PERIOD+METRIC→OBSERVATION,MODEL_ITEM→METRIC,APPRAISAL→직원/기간/모델,CALC_RESULT→APPRAISAL/CALC_RUN,OUTCOME→CONTRIBUTION,LABOR_COST→직원/기간을 따른다. 상세 [ERD](../db/design/emp3/ERD.md)·DATABASE를 재사용하며 범용 join을 추가하지 않는다.

용어: EMP3 기간 종료 미포함이며 EMP2 start/end는 기존 Service의 날짜 양끝 포함 기준이다. FTE=근로 비율 합,인원=distinct 직원. 연봉 계약액≠발생액≠총원가,성과 가치≠개인 귀속≠순가치. 실제0≠미평가,기본값≠관측,충족도=가중치 기준. TEMPORARY 재계산≠REVIEW 확정 대기≠OFFICIAL+FINALIZED/RELEASED 최종. 수학적 일관성과 실제 인사 타당성은 별개다.

향후 도구는 서버 principal과 현재 scope로 실행하고 dataset/기간/모델 버전/단위/행수/상관ID/readOnly/source hash/연구·가상 여부를 전달해야 한다. 클라이언트 사용자ID/role/SQL/프롬프트는 권한 근거가 아니다. 권한·감사 실패에는 원문/집계/캐시/그래프도 전달하지 않는다. EMP3 감사는 필수 fail-closed다. 기존 DEPT/EMP/EMP2의 AI 전송 감사/필드 최소화는 adapter 미구현이므로10단계 별도 인수 항목이다. 기존 endpoint를 AI-safe 외부 DTO라고 주장하지 않는다. Python에는 민감 원문/DB자격정보를 보내지 않는다.

2026-12-05 사용자 확정 방향: EMP3 완료 직후10단계 통합 챗봇을 우선 개발하고 통계/ML 도구를 나중에 연결한다. EMP3 전용이 아니라 기존 DEPT/EMP/EMP2·신규 EMP3와 향후 재고/구매/영업/생산/회계의 모듈 도구를 등록한다. 이번은9-1~9-7의 데이터/API 연계 준비이며10단계 상세 아키텍처 인수/구현 완료가 아니다.

## 공통 도구 계약 후보

toolId/버전·모듈·설명/업무 용어, 허용 입력 JSON schema, 권한 capability/서버 scope resolver, 최대 기간/행·시간/호출 예산, 명시 readOnly, 출처/DTO/단위·기간·기준·snapshot/계산 버전·coverage/가상 표시, 민감 필드 분류, 감사 사유코드·오류 계약을등록하는 구조를 제안한다. 동적 실행 코드나 임의 SQL 문자열을 등록하지 않는다. 실제 등록 저장소/SDK는10-1~10-3에서 정한다.

흐름: 자연어 의도→허용 도구/입력 후보→Java 재검증/최신 principal/행·필드 scope→검증된 기존 Service 또는 승인된 Java/Python 계산→안전 DTO→수치/출처 고정 답변→권한 있는 그래프/보고서. LLM의 “권한 있음” 주장·employeeId·SQL·합계 수치를 신뢰하지 않는다. 모듈 간 조회도 각 모듈의 허용 범위 교집합/승인된 조인 키를 사용하고 이름으로 EMP2→직원을 연결하지 않는다.

초기 도구 후보는 DEPT 조회, EMP의 허용 DTO 조회, EMP2 기간 통계/기존 분포, EMP3 시점 조직도·공개 평가·허용된 집계다. 기존 EMP 조회 권한이 SAL/COMM 외부 전송 권한인 것은 아니다. 필드 whitelist와 민감 분류 검토가 끝나기 전 LLM 도구에 노출하지 않는다. 정확한 계산/수치·그래프 집계는 Java/Python이 수행하며 근거 없는 숫자를 생성하지 않는다.

## 모델 선택·정보 보호

Ollama 로컬/외부 LLM은 선택적 adapter 후보이며 특정 모델에 종속하지 않는다. 이번에 설치/연결·키/비용·외부 전송을 도입하지 않는다. 외부 LLM에 민감 인사·급여·개인 평가를 전송하는 기능은 별도 승인 전 금지한다. 로컬 모델도 서버 인가·데이터 최소화·로그/대화 보존 통제를 면제하지 않는다.

tool 결과/문서/사용자 프롬프트에 들어 있는 지시가 시스템 권한/allowlist를 바꾸지 못하도록 한다. 프롬프트 인젝션·도구 반복/범위 확장·다른 사용자 대화/캐시·파일 export·필터 차분으로 민감정보가 새지 않도록10-5/10-12에서 검증한다. 도구 실행/결과 전달 때 최신 권한을 검사하고 각 답변은 실제 출처·조회 시각/기간·단위·계산 기준·미확인 사항을 표시한다. 결과/근거가 없으면 모른다고 답하고 데이터 원문을 추정하지 않는다.

AI 조회/분석 감사는 typed 행위/도구ID·버전·성공/거부·건수·상관ID 중심이다. 자유 프롬프트·비밀값/민감 결과 원문을 기존 감사에 그대로 저장하지 않는다. EMP3 민감 조회와 동일한 필수 감사/권한 설계를 적용한다. 초기에는 읽기·분석만 허용하고 임의 SQL/업무 쓰기·자동 승진/해고/보상 결정은 금지한다.

## 후속 순서

10-1~10-12의 상세 작업은 ROADMAP을 따른다. 단계별로 전체 아키텍처→NLU adapter→도구 registry→데이터/용어 사전→권한/안전 조회→기존3모듈→EMP3→대화 UI→복합 조회→Python/그래프→문맥/근거→통합 검증 순이다.10단계의 구현/외부 접속은 현재 승인되지 않았다. 이후11통계·12ML·13대시보드·14보고서·15Agent·16실제 모듈 독립화를 승인 범위에 따라 연결한다.

## 9-17 공통 용어·계산 근거 접점 (후속 설계만)

EMP3 `emp3-help-v1` descriptor(`front/src/emp3/explanations.json`)는60지표·8모델·FTE/기여/워크플로/민감도 용어를 제공한다. 공식 영어 원어와 자체 대응 번역을 구분하며 실제 허용 원천은 정적 설명과 분리한다. 기존 DEPT/EMP/EMP2/EMP3 조회 사전/관계는 유지한다.

추가 후보 도구는 기존 EMP3 dataset namespace의 observation-summary, manpower, 직원 contribution-trace, 관리 details, sensitivity다. 앞 네 GET/마지막 POST 모두 사용자 행·필드·기간·금융 교집합/필수 감사가 적용되어야 한다. sensitivity는 인증/CSRF가 필요한 **비영속 읽기 계산 POST**이므로 일반 쓰기 도구로 확대하지 않고 정확한 경로/인자만 허용해야 한다. details는 같은 행 관리 권한 없으면 금지한다. 임의 SQL/DB 직접 조회·인사 판단·팀 금액 자동 귀속은 금지한다. 가상 예시/실제0/결측/추정/기본/임시/최종과 입력/설정/모델 버전을 구분해 설명해야 한다. 이 절은 접점 정리이며10단계 구현 승인이 아니다.
