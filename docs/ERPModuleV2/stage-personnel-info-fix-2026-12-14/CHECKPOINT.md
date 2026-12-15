# '인원 정보' 질문 처리 오류 수정

## 원인·최소 변경

- 수정 전에 저장 모델/NLU/Dialogue로 정확한 재현 문장을 실행했다. first_intent/intent=EMP_COUNT, operations=COUNT, as_of=2025-01-01, measures=[], missing_required=[measures]. 동일 문장을 반복하면 확인 예산1→2→3→한도 도달로 진행한다. 기존 report 정규식은 '직원 정보'만 지원해 '인원 정보'와 '직원 상세 정보'를 교정하지 못했다. Java는 이 해석을 그대로 전달받아 확인 응답을 반환하며 React는 받은 확인 문구를 표시한다. Java/React가 FTE를 임의 선택한 문제가 아니다.
- 연구 nlu.py의 기존 직원 보고 규칙에 인원/상세 동의 표현만 추가하고 명시 인원 수·직원 수·몇 명 또는 HEADCOUNT/FTE 측정 기준이 있으면 이 규칙을 적용하지 않는다. 기존 날짜 추출 결과를 쓰며 직원 이름 앞의 명시 날짜는 employee_query에서 제외한다. 모델/학습자료/Dialogue/erp_interpret.py는 이번에 수정하지 않았다.
- 별도로 Java EMP_REPORT 분기가 질문 날짜와 화면 날짜가 다르면 거부하는 것도 실패 테스트로 확인했다. EMP_COUNT/DEPT_LIST는 그대로 두고 직원 보고에만 reportAt을 적용한다. 목록/선택 대화에 employeeAsOf·employeeScope를 보관하고 후보 재조회·잘못된 선택의 재질문·선택 보고·반환 직전 모두 같은 역사 날짜와 최신 권한을 사용한다. 화면 데이터셋/기준일에 의한 기존 세션 무효화도 유지한다. 권한을 넓히거나 기존 인가 서비스를 바꾸지 않았다.

## 파일

- 운영 코드: C:/PythonStudy/Condamin/ERPChatbotResearch/nlu.py, src/main/java/jin/boot/erp/emp3/EmpCountChatbot.java.
- 회귀 보강: 연구 tests/test_erp_interpret.py(2개 테스트 추가), src/test/java/jin/boot/erp/emp3/EmpCountChatbotTest.java(1개 추가), front/src/emp3/countChatbot.test.cjs(기존 테스트에 날짜/선택/무효화 경로 보강).
- 기록: 양 저장소 docs/STATUS.md 및 본 체크포인트. 기존 미커밋 직원 보고/카드 유지/I02/미추적 백업은 보존했다. React 운영 코드, 보고 항목, 계산식, Entity/Repository, EMP/EMP2/V1 변경 없음.

## 검증

- 수정 전 Python 신규2개 테스트에서 오분류/불필요 슬롯 재현, Java 신규1개 테스트에서 다른 질문 날짜 거부 재현. 최종 Java40 PASS/FAIL0/ERROR0/SKIP0(EmpCountChatbot29, EmployeeReport7, EmployeeQuery1, Audit3), React23 PASS/FAIL0(countConversation/countChatbot/emp3-state), Python103 PASS/FAIL0(저장 모델 어댑터15+기존 대화 계약88).
- 직원/인원/직원 상세 정보, 날짜 전치/후치, 인원 수·몇 명 COUNT 유지, 명시 FTE 기존 UNSUPPORTED 유지, 모호한 조직은 조직만 확인하고 확정 후 예산1로 READY, 직원 선택 후 같은 날짜 보고, 해당일 권한 회수 시 세션/결과 차단, 이전 카드 유지·로그아웃/권한 이벤트 삭제를 검증했다. 실계정 권한/감사 장애 조작은 NOT TESTED, 모의 검증과 구분한다.
- 별도 WAR 빌드 PASS. Gradle test와 WAR에서 기존 프런트 자원 재빌드를 제외했으며 React 운영 코드 변경이 없어 기존 빌드 자원을 재사용했다. bootWar 출력은 .runtime/employee-report-fix-artifacts/employee-report-nlu-fix.war로 한정했다. 기존 build/libs WAR의 마지막 수정시각12:13:45/크기는 유지됨을 확인했다.

## 실제 브라우저·DB 경계

- 사용자 별도 승인: 이번 재현 검증의 기존 감사 INSERT만. 시작341/MAX ID341 → 종료378/MAX ID378, 신규37건(EMP3 READ SUCCESS34, AUTH LOGIN SUCCESS1, SECURITY ACCESS DENIED2). 집계는 기존 읽기 전용 Oracle probe를 사용했다. 업무/스키마/권한 변경 및 기존 감사 수정/삭제 없음.
- 기존8088 Java28724/8000 서버19656은 유지. 검증8089 Java1968와8001 런처9004/자식32488의 RunId·경로·포트 소유 관계를 대조 후 해당 검증 인스턴스만 정상 종료했다. 새8089 Java27716/8001 서버180, 실행 정보는 .runtime/employee-report-validation/state.json. 새 WAR는 기존 실행 경로와 다른 employee-report-nlu-fix.war다. 강제 종료 없음.
- 사용자 직접 로그인 후 정상 DEVELOPER/실제 Oracle SYN-full 자료로 재현 문장 그대로 검증했다. 화면 기준일2025-12-31인 상태에서도 질문의2025-01-01로 영업 가상 팀1 직원10명 목록 표시, 계산 기준/FTE 재질문 없음. 목록의 가상직원-E00032 버튼을 눌러 동일일 종합 보고 표시, 이전 질문/목록 유지 PASS. 실제 자료는 합성·연구용이다. UI 근거는 Git 제외 .runtime/employee-report-validation/personnel-info-proof.txt.

## 종료

- 로컬 저장·선택 검증·8089 적용 완료. stage/commit/push 없음. 기존8088의 종료 문제 복구/갱신, 부서 종합 보고 및 다른 기능 확장은 하지 않았다. 이번 문제에서 종료한다.
