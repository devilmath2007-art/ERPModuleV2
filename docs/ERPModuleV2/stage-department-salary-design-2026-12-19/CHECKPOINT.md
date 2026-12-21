# 4/6단계 부서별 평균 연봉 비교 — 사전 조사

## 범위와 상태

- 읽기 전용 소스 조사와 Oracle SELECT 완료. 구현·테스트·빌드·HTTP/브라우저 조회·서버 변경 없음. 사용자 승인 범위의 이 문서와 STATUS만 기록한다. 기존 미커밋 소스·백업 보존, commit/push 없음.
- 데이터셋 SYN-full-009a46312bca, 기준일 2025-12-31. 개인 식별자·개인별 금액·접속 비밀정보는 기록하지 않는다.

## 실제 구조와 계산 근거

- Oracle ALL_TAB_COLUMNS로 E3_COMPENSATION의 EMPLOYEE_ID/COMPONENT/AMOUNT/CURRENCY/FREQUENCY/STATE/VALID_FROM/VALID_TO/SUPERSEDES_ID를 확인했다. 소스 db/migrations/011_emp3.sql과 Emp3Catalog.java:16 일치. ANNUAL/MONTHLY, KNOWN/ZERO/MISSING 구분. 대체 이력 제외·유효일 적용이 필요하다.
- 기준일 유효 보수는 ANNUAL_BASE/ANNUAL/KRW/KNOWN 100행·직원100명. 동일 조건 재직100명 모두 자료 보유, 중복 직원·구성요소0. 금액 자체는 출력하지 않았다. 2025년 계약 구간은1200행/100명, 구간28~31일로 연봉 금액이 월별 유효구간마다 기록된다. 원시행 평균이나 연봉의 월별 합산은 부적절하다.
- E3_LABOR_COST의 SALARY_ACCRUAL/TOTAL_COST/STATE/CURRENCY와 E3_PERIOD의 KIND/START_ON/END_ON 확인. 2025년 MONTH/KNOWN/KRW 1200행·100명·12기간, SALARY_ACCRUAL NULL0. 이는 발생 보수이지 실제 지급 거래 증거가 아니다. 조사한 EMP3 지급 관련 테이블 이름은 COMPENSATION/LABOR_COST/PERIOD뿐이며 전체 Oracle에 지급 자료가 없다고 단정하지 않는다.
- Emp3EvaluationService.java:49~60 economics는 완전한 월 구간의 SALARY_ACCRUAL과 TOTAL_COST를 합산하고 누락·기간 불완전 시 값을 확정하지 않는다. APPRAISAL_READ/COMPENSATION_READ/LABOR_COST_READ를 모두 요구한다. Emp3Insights.java:34 및 EconomicPanel.jsx:12는 계약 금액·빈도·유효구간과 발생 보수를 구분한다.
- python/emp3_lab/generator.py:156~174는 합성 계약 기본연봉과 달력 일수/연간일수(365/366) 및 반올림에 따른 월별 발생 보수를 생성한다. 실제 지급액으로 표시할 근거가 없다. 현재 평균연봉 집계 메서드는 확인되지 않았다.

## 집계와 보안 설계 제안 — 미구현

- 3단계 직접 소속 부서8개 합20명과 전체 조직 직접 소속100명은 다르다. 유효 조직 계층의 가장 가까운 DEPARTMENT에 한 번만 귀속하는 독립 SELECT 결과 FIN6/HR5/PLAN4/PROD30/QA10/RD15/SALES20/SUPPLY10, 총100명·미분류0. 팀80명을 포함하며 부모·자식 중복 합산하지 않는다. 기존 직원 수 표의 직접 소속 기준은 변경하지 않는다.
- 권장 A: 기준일 현재 재직자의 유효 ANNUAL_BASE/ANNUAL 계약액 합 ÷ 유효 보수 인원. ZERO는 포함, MISSING은 제외하고 전체인원/보수인원/누락인원을 함께 표시한다. 중복 유효 계약은 임의 선택하지 않는다. 중도 입사자는 기준일 유효 계약 연봉을 사용하고 퇴사자는 기존 재직 판정으로 제외한다. 근속기간 비례 지급액으로 해석하지 않는다.
- B 최근12개월 실제 지급 평균은 실제 지급 원천이 확인되지 않아 지원 근거 부족. C 기존 SALARY_ACCRUAL 기간합 재사용은 가능하지만 계약 연봉 평균과 다른 지표이며 기존 economics의 추가 권한·완전월 조건이 따른다. 부서 평균을 단순 재평균하지 않고 전체 평균은 직원별 합/인원으로 계산해야 한다.
- A에는 CHATBOT_USE와 HR_PROFILE_READ/COMPENSATION_READ의 직원·조직·기준일 교집합이 필요하다. 계약 조회에 LABOR_COST_READ나 APPRAISAL_READ를 불필요하게 섞지 않는다. 현재 인증된 DEVELOPER 업무 자동 허용과 별도 CHATBOT_USE 정책, OPERATOR 범위 정책은 유지한다.
- 허용 하위 조직 조회가 상위 비허용 부서의 존재·이름을 노출하지 않도록 해야 한다. 부분 허용 결과는 전체회사라고 표시하지 않는다. 최종 권한 재확인/감사 실패 차단/SSE 문맥 무효화를 재사용한다. 소수 집단의 개인 급여 역추론 방지 최소인원 기준은 현재 구현 근거가 없으며 사용자 결정 사항이다.

## Python·Java·React 재사용 및 부족한 연결

- 실제 기존 모델을 읽기 전용으로 호출한 결과 목표 문장은 COMPARISON/AVERAGE+COMPARISON/ANALYSIS_READY, 날짜·범위 없음. '전체 부서의 평균 연봉을 보여줘'와 '부서별 평균 연봉'은 SALARY_AVG/AVERAGE/READY. nlu.py:79~99 비교 우선순위, :583 기본 기준일 대상은 기존 COUNT 의도에 한정. erp_interpret.py:85~90에서 현재 실행 허용 의도가 아니므로 UNSUPPORTED가 된다.
- Dialogue의 기존 상태 병합을 재사용하되 평균 연봉 대상·집계 범위·기준일 계약을 명시적으로 추가해야 한다. 후속 질문 실제 Dialogue 실행은 NOT TESTED. 모델 재학습은 필요하지 않다. 일반 비교·추세·직원 질문을 이 분기로 덮어쓰면 안 된다.
- Java Emp3Workspace.chart의 유효 조직/직접 소속과 Emp3Service.list/listEmployee의 보수 권한·유효일·대체 이력·감사·조회 후 재검사를 재사용한다. 기존 /api/emp3/{dataset}/records/compensation, /chart, 직원 economics/contribution-trace API 존재. 기존 economics를 그대로 평균 연봉으로 부르지 않는다.
- React의 DEPT_COUNT_RESULT 표와 메시지별 결과/보안 무효화를 재사용할 수 있으나 평균 연봉 전용 응답 계약과 금액·통화·산정인원·누락·범위 표시가 필요하다. Java BigDecimal/정확한 소수 문자열을 유지하고 표시 단계에서만 반올림한다. 개인별 급여는 집계 응답에 포함하지 않는다.

## 다음 결정과 미검증

- 사용자 결정: A 계약 기본연봉 기준 채택 여부, 팀 포함 최근접 상위 부서 집계 여부, 누락·중복 계약 처리/소수 집단 공개 기준, 월급·수당·다중통화 확장 여부. 1차는 현재 ANNUAL_BASE/ANNUAL/KRW만 권장한다.
- 승인 후 최소 구현 순서: 산정·보안 기준 확정 → Python 집계 의도/기준일·범위 계약 → Java 기존 조회 재사용 집계와 최종 인가/감사 → React 표 → 관련 단위/회귀 → 별도 승인된 실제 통합 검증.
- 이번 조사에서 실제 평균 금액 계산·챗봇 신규 응답·제한 계정 급여 조회·급여 권한 회수·감사 장애·브라우저 표시·추가 테스트는 NOT TESTED. Oracle는 SELECT만 실행, 기존 데이터·스키마·계정·권한·감사 기록 변경 없음. V1 접근 및 연구 소스/모델 변경 없음. 구현 대기 상태로 종료한다.
