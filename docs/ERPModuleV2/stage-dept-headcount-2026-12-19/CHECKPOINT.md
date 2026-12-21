# 부서별 직원 수 챗봇 연결 — 2026-12-19

## 1. 기준·원인
- ERP main be4434a / 연구 main 3acbbc6. 시작 시 양쪽 추적 파일 변경 없음, 기존 미추적 백업·CSV·검토 파일은 보존했다.
- 실제 저장 모델로 질문을 분석한 기존 결과: EMP_COUNT / COUNT / HEADCOUNT / missing scope,as_of / CLARIFICATION_REQUIRED. Python이 단일 조직 조회와 구분하지 않았고 Java COUNT는 조직1개만 허용했다. 기존 React도 부서별 인원 응답 계약이 없었다.

## 2. 최소 연결
- 연구 nlu.py: 명시적인 부서별 직원 수 문장만 DEPT_HEADCOUNT로 보정, COUNT/HEADCOUNT/organizations=[] 유지. scope 필수 슬롯은 해당 의도에서만 생략하고 날짜·기본 날짜는 기존 계약 재사용. Dialogue의 의도 전환·병합에 새 의도만 추가. erp_interpret.py는 기존 COUNT 전달 계약으로 동작해 변경하지 않았다.
- 최초 안전성 회귀에서 인식되지 않은 미등록부서 접두어도 집계로 분류되는 문제를 확인했다. 새 집계 규칙만 날짜+명시 집계 문장 전체 일치로 제한했다. 기존 조직 검색·모델·다른 업무 기능은 변경하지 않았다.
- Java EmpCountChatbot의 별도 분기는 기존 policy.require와 workspace.chart를 호출한다. 기준일/dataset 일치, 현재·질문일 권한 교집합 및 기존 후보 ID, DEPARTMENT 유형만 필터한다. 각 node.headcount만 사용하고 totalHeadcount/직원 원문/비허용 조직은 반환하지 않는다. 조회 뒤 양쪽 날짜 인가 재확인, 기존 감사 예외와 챗봇 사용권한 최종 검사 유지.
- DEPT_COUNT_RESULT: dataset/asOf/organizations(id,name,headcount)/organizationScope=AUTHORIZED/includeDescendants=false/complete/countBasis/synthetic. 완전성은 허용 범위 내이며 전체회사 인원 합계라고 표시하지 않는다. 하위 팀 인원은 포함하지 않는다.
- React는 기존 메시지별 결과 저장·무효화에 새 결과만 추가하고 기존 table-responsive/table로 표를 그린다. 표에 날짜/허용 범위/직접 주소속 기준/합성 여부 및0건을 표시한다. 새 SQL/Entity/집계 계산식/스타일·라이브러리 없음. 단일 EMP_COUNT 분기 보존.

## 3. 검증
- 연구 Python tests.test_erp_interpret + tests.test_contract:123 PASS/FAIL0/SKIP0. Java EmpCountChatbot/EmployeeQuery/Audit/PolicyUnit:61 PASS/FAIL0/SKIP0. React countConversation/countChatbot:40 PASS/FAIL0/SKIP0.
- 새 테스트: 명시·화면 날짜/날짜 후속/단일조회 전환/미등록·다른지표 확대 방지, 허용 부서만·팀 제외·직접값7 대 하위합99 구분·0명, 기간 거부·회수·감사 실패·dataset 차단, 표 렌더/이전카드 보존·회수 삭제·잘못된 결과 계약 차단. 테스트 수치는 합성 Mock 값이다.
- model intent-v1.joblib 해시 전후 동일. 모델 재학습·평균연봉 기능 변경 없음. git diff --check 확인. React/Vite/WAR 빌드·서버·Oracle·실브라우저는 NOT TESTED/미실행. 테스트 결과를 실제 ERP 화면 성공으로 보고하지 않는다.

## 4. 파일·보존
- ERP 변경: src/main/java/jin/boot/erp/emp3/EmpCountChatbot.java, src/test/java/jin/boot/erp/emp3/EmpCountChatbotTest.java, front/src/emp3/EmpCountChatbot.jsx, countConversation.js, countChatbot.test.cjs, countConversation.test.cjs, docs/STATUS.md, 본 기록.
- 연구 변경: nlu.py, dialogue.py, tests/test_erp_interpret.py, docs/STATUS.md. Workspace/erp_interpret/Java·Python API 연결 설정/평균연봉 관련 코드·기존 업무 산식 보존.
- 백업 C:/Users/User/AppData/Local/Temp/erp-dept-headcount-before-4zdbtmil. 기존 미추적 파일 수정/삭제/이동, Oracle 접속·DML·DDL·감사 INSERT, 서버 조작, V1 접근, commit/push 없음.

## 5. 미검증·종료
- 실행 엔진과 WAR에 아직 반영하지 않았다. 실제 Java↔Python HTTP·Oracle 조회·감사 행·브라우저 표·실계정 권한 검증은 NOT TESTED. 현행 chart의500노드/페이지 제한과 권한 범위를 유지하며 범위 초과 시 임의 축약하지 않는다.
- 승인된 적용·실브라우저 검증은 별도 단계다. 이번 연결·단위 회귀 작업에서 종료하고 평균연봉 비교나 다른 기능으로 확장하지 않는다.

## 6. 실제 통합 검증 — 2026-12-19 3/6단계
- 사용자 명시 승인: Oracle SELECT, 정상 질문의 필수 감사 INSERT, 기존 계정 로그인. 금지된 소스/모델/권한/스키마/업무데이터/서버/WAR/GitHub 변경은 수행하지 않았다. 애플리케이션 및 연구 소스의 기존 미커밋 상태 보존, 검증 기록 문서만 추가.
- 실제 SCOTT 컬럼을 ALL_TAB_COLUMNS로 확인했다. 읽기 전용 SQLPlus 세션에서 SELECT만 실행하고 종료 시 ROLLBACK을 지정하여 자동 COMMIT하지 않았다. 접속정보는 기존 로컬 설정을 메모리에서 읽고 stdin으로 전달, 출력·파일에 저장하지 않았다. 최초 보조 접속의 따옴표 소문자 사용자 표기 오류를 일반 Oracle 식별자 방식으로 맞췄으며 계정/비밀번호 설정 변경은 없었다.
- 독립 집계: 유효 조직, 비대체 employment/assignment, 기존 Service의 소속 존재 조건(VALID_FROM<=at/VALID_TO>=at+1)과 temporal 조건(VALID_FROM<at+1/VALID_TO>at), employee 재직 교집합, ID 오름차순 Map.put의 마지막 소속을 ROW_NUMBER ID DESC로 대응했다. 실제 중복 유효 발령0. 하위 조직 누적합 없이 직접 인원만 계산했다.
- 실제 부서 직접 인원(2025/2024): FIN6/6,HR5/5,PLAN4/4,PROD1/1,QA1/1,RD1/1,SALES1/2,SUPPLY1/1. 부서합20/21, 전체 유효 조직의 직접합100/100. DEVELOPER 브라우저의 두 표가 각각8행 모두일치, 같은 대화의 두 표 유지. 후속 단일SALES2025-12-31 결과1명 및 기준일 일치.
- 기존 제한계정의 현재 CHATBOT_USE 연결과 FIN/ORG/HR_PROFILE_READ(2022-01-01~2028-12-01)를 SELECT로 확인했다. 직접 로그인한 OPERATOR 표는 FIN6명만, 전체회사로 표시하지 않음. SALES 질문은 후보 미확인 안내/새 결과 없음(존재 여부를 확정하지 않음). 2020-12-31 표 질문은 서버403/권한 무효화·입력 잠금. 실제 권한 부여/회수/생성/비밀번호변경 없음.
- 계정 전환 후 첫 전용 화면409: ChatbotSessions.bind의 기존 revision 불일치 clear/409 분기와 일치. 정상 새로고침 후 현재 계정 재인가·초기화 성공. 검증 종료 시 명시적 새 대화로 빈 상태로 정리했으며 제한계정 로그인은 유지했다.
- 로그 audit_request_id=DB REQUEST_ID 실제 대조:
  - 2025표7992c292-7fc4-4981-bb1b-c5e9091e6c19: READ7건/ID13278~13284.
  - 2024표3fb411fd-7ec1-4ea3-bd69-b34df2bd672a: READ7건/13285~13291.
  - 단일영업03efbedd-9402-483f-acfe-087e54f68ce4: READ7건/13292~13298.
  - 제한표6cbc3d15-140a-4e67-84de-9d1b08828f59: READ7건/13300~13306.
  - 제한밖조직8da457f8-e90a-4706-a596-e945d7c77875: 사전조직 READ1건/13307, 새 직원수 결과 없음.
  - 기간거부cbd29de0-2864-4a62-8305-47fd81c69139: 사전조직 READ1건/13308 + SECURITY/ACCESS/DENIED/AUTHORIZATION1건/13309. READ/SUCCESS만으로 최종 조회 성공을 판단하지 않았다.
- 감사 확인 구간13278~13309는 총32건(EMP3 READ30/권한거부1/정상로그인1). SUMMARY count는 리소스 조회행 수이며 headcount가 아니다. 기존 감사기록 수정/삭제 없음.
- 실제 환경: Java8088 PID2820,Python8000 PID16700 유지. 실행 WAR 수정2026-12-19 20:55:20/63,757,417bytes,시작20:58:06. 기존 단위224 PASS 및 관련 로그 재사용, 이번 테스트·빌드 없음.
- 3/6 승인 범위는 실제 PASS. 실제 권한 회수/감사 실패 장애 유도는 미실행으로 유지하고 Mock 결과와 구분한다. 4/6 평균 연봉 비교 개발은 별도 지시 전 착수하지 않는다.
