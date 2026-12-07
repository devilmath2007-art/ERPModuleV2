# 10-1 통합 챗봇 공통 아키텍처

기준:8982732 / 2026-12-07. **설계 완료, 챗봇 구현 없음.** 10-2 이후는 별도 착수 지시가 필요하다. 기존 API/데이터 지도의 원본은 [AI_CHATBOT_DESIGN](../AI_CHATBOT_DESIGN.md),재사용 결합은 [MODULE_REUSE_DESIGN](../MODULE_REUSE_DESIGN.md)이다.

## 확정 원칙과 배치

React→기존 세션/CSRF를 사용하는 Java 단일 WAR→기존 업무 Service→Oracle 흐름을 유지한다. Python은 기존 loopback 내부 분석 경계만 재사용한다. 아래9계층은 코드 책임이며9개 서버/마이크로서비스를 뜻하지 않는다. 독립 gateway·브로커·벡터DB·새 인증·범용 SQL 엔진·모듈 물리 분리는 도입하지 않는다. 자연어 이해와 업무 실행의 인터페이스를 분리하고 규칙/ML/로컬LLM/외부LLM/혼합 처리를 같은 해석 계약으로 교체한다. 모델·라우팅 순서·임계값·성능 목표는 미정이다.

```mermaid
flowchart TD
 UI[React 통합 대화 UI] --> RM[Java 요청·문맥 관리]
 RM --> NLU[교체 가능한 NLU 해석기]
 NLU --> PLAN[형식 검증·명시적 실행 계획]
 PLAN --> REG[고정 업무 도구 목록·입력 검증]
 REG --> AUTH[최신 인증·행·필드·기간 인가]
 AUTH --> SVC[기존 Java 업무 서비스]
 SVC --> DB[(Oracle 기존 데이터)]
 SVC --> PY[내부 Python 검증 계산]
 SVC --> RESULT[결과·출처·단위·버전 검증]
 RESULT --> RECHECK[최신 권한 재확인·필수 감사]
 RECHECK --> UI
 RM -. 최소 메타정보 .-> OPS[감사·오류·성능 관리]
 AUTH -. 거절·취소 .-> OPS
```

| 논리 계층 | 책임·기존 재사용 | 경계/실패 |
| --- | --- | --- |
|1 UI|기존 React/Bootstrap·표/막대·테마·API 파일·B형 Explanation|LLM/Oracle/Python 직접 호출 금지,취소·추가 질문·출처·결측/가상 표시|
|2 요청 관리|현재 세션/LatestPermissionFilter·서버 생성 requestId,세션 소유 conversationId,turnId|타인 문맥 참조 금지,최신 권한 epoch와 취소 신호 전파|
|3 NLU|[NLU 계약](NLU_ADAPTER_DESIGN.md)의5처리 방식|원문은 비신뢰/민감 가능.도구 실행·SQL·권한 결정 불가|
|4 계획|의도·모듈·도구/조건·기간·변수·비교·집계·표현·추가확인/OOS 정규화|필수 슬롯/동명이인/기간 의미 부족이면질문.무지원은실행하지 않음|
|5 도구 관리|[도구 계약](TOOL_CONTRACT_DESIGN.md),빌드 시 검토된 목록/버전|임의 URL/코드/SQL 등록 없음,활성·준비 상태/예산 먼저 검사|
|6 보안|[SECURITY](SECURITY_DESIGN.md),기존 Spring Security·Emp3Policy·서비스후 재확인|모든 단계/재시도/페이지/결과 전달 전에 재검사.기존API를무조건안전DTO로보지않음|
|7 업무/계산|Dept/Emp/Emp2Service,Emp3 Workspace/Service/Evaluation/Analysis/Insights,AnalyticsClient|계산 복제 금지.기존 DB 한도/필드/감사 보존.새 통계는 미지원|
|8 결과 검증|typed 결과 envelope,서버 계산값·근거를 고정,허용된 표/그래프 구성|단위·기간·권한·모델 버전 불일치면병합 금지.수치 추측 없음|
|9 운영|기존 AuditRequestFilter 상관ID·AuditStore/Emp3Audit 및 [성능계획](PERFORMANCE_TEST_PLAN.md)|본문 미기록,오류 범위 격리.기존 감사에 없는 toolId 컬럼이 있다고 주장하지 않음|

## 요청/계획의 생명주기

RECEIVED→INTERPRETING→NEEDS_CLARIFICATION 또는 UNSUPPORTED 또는 VALIDATING→AUTHORIZING→EXECUTING→VERIFYING→COMPLETED. 모든 진행 상태에서 CANCELLED/FAILED/DENIED로 종료 가능하다. 상태는 설계상 enum 후보이며 새 DB 테이블이 아니다. 취소 시 Java/Python 작업에 전파하고 늦은 응답은 requestId+turnId+권한epoch 일치 검사로 폐기한다. 타임아웃 후 민감자료를 포함한 부분 답변을 계속 스트리밍하지 않는다.

NLU가 제안한 계획은 승인된 실행 계획이 아니다. 서버가 도구/버전·허용 슬롯·자료형·실제 ID·단위·기간을 해석하고 최신 principal의 허용 범위 안에서만 실행한다. 이름 검색 결과도 같은 범위에서만 제시한다. 모호한 ‘직원’은 EMP 현재사원인지 EMP3 기준일 재직자인지 확인한다. ‘올해’는 서버의 업무 날짜/시간대에서 정확한 날짜로 해석해 표시하며 임의 회계연도는 추정하지 않는다.

복합 계획은 순환 없는 명시 단계/의존 결과 참조만 허용하고,각 단계에 호출·행·시간 상한을 적용한다. 새로운 무한 도구 추론 loop는 없다. 한 단계의 민감 인가/감사 실패면 해당 파생 결과 전체를 폐기한다. 무관한 안전 부분 답변 허용 여부는 원천 의존성을 검증한 경우에만 PARTIAL로 명시한다. 공유 Oracle라도 여러 HTTP/서비스 호출이 같은 DB snapshot이라고 주장하지 않는다. cross-module 일관 snapshot이 필요하면후속에서 동일 transaction 가능성/비용을 검토하고,불가능하면조회시각차·원천버전과비교제약을표시한다.

## 결과 envelope와 설명의 정확성

공통 필드:requestId/turnId/toolId/toolVersion/status,authorizedScopeRef(서버 내부),data,provenance,warnings,limits. provenance에는 module,datasetKind(SYNTHETIC/LIVE/UNKNOWN),sourceRef/조회시각,기간시작·종료포함규칙·asOf,단위/통화/지급주기,정렬/집계,표본수·전체건수/관측건수·결측수,계산코드/방법버전,평가모델PK/code/version·설정/입력지문(허용 시만),coverage·actual/default/estimated/missing,state를 둔다. UNKNOWN은 실제/가상으로 추정하지 않는다. 전체 행수와 반환 표본수를 혼동하지 않는다.

Decimal은 문자열로 유지하고 기존 Java/Python 방식의 정밀도·반올림을 따른다. 응답 문장은 결과의 evidenceRef를 참조한다. 모델이 생성한 숫자/단위/기간이 실제 evidence와 다르면 재서술 또는 정형 템플릿으로 대체하며,재계산하지 않은 회귀선·상관·표준편차를 생성하지 않는다. 기간/모델·권한 범위가 다른 표/그래프를 하나의 합계로 합치지 않는다. 결측/0·기본/추정/실측·임시/확정대기/최종과 연구적 한계를 유지한다.

## 문맥·화면·확장

초기 보수적 설계는 현재 사용자/세션 내 일시 문맥과 결과 참조만이다. 장기 대화 DB·브라우저 localStorage 원문 저장·벡터 저장은 승인하지 않는다. 각 문맥 조각은 원천/허용필드/기간/권한epoch를 가진다. 과거 답변을 다시 보여주거나 후속 질문에서 재사용할 때도 재인가한다. SSE 회수는 화면·표/그래프·열린 도움말·캐시/문맥의 금지 부분을 제거한다. 동일 권한/heartbeat/정상재연결은9-19처럼 무관한 메뉴·스크롤·도움말을 초기화하지 않는다. 세션 종료 시 모두 폐기한다.

새 UI는 [COMMON_UI](../COMMON_UI.md)의 파란 무밑줄 도움말/hover·touch·키보드,동일색 실선 숫자 상세를 재사용한다. 필수 경고는 상시 표시한다. 기존 고정막대/EMP2분포 범위는 [GRAPH_STATUS](../emp3/GRAPH_STATUS.md)를 따른다. 범용 상자그림/회귀/새그래프가이미있다고가정하지 않는다.

신규 재고/구매/판매/생산/회계 모듈은 고유 namespace 도구 descriptor+인가 resolver+검증된 업무 서비스+사전/단위·관계+안전 DTO+정답/부정권한 테스트를 등록한다. 챗봇/인증/모델 어댑터를 다시 만들지 않는다. 신규 모듈이나 관계를 자동 탐색해 실행하지 않는다.

## 설계 결정/보류 및 인수

확정:단일WAR 책임분리,모델중립 계약,서버 allowlist,읽기/비영속분석,권한 전후검증,결과근거/수치분리,기존서비스·B형 재사용. 미확정:모델/호출순서/점수임계값·새 성능목표/모델호스팅·상한값,대화보존/감사추가저장,외부전송 정책. 기존 상한은 그대로 유지하고 새 상한값은 후속 측정/검토 후 확정한다. [연구/단계 의존성](RESEARCH_INTEGRATION_PLAN.md)에서 별도 승인을 구분한다. 이 문서 인수는 설계 일관성 확인이며 실환경 보안·성능 통과가 아니다.
