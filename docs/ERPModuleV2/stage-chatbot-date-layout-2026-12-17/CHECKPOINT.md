# 챗봇 기준일·레이아웃 최소 수정 — 2026-12-17

## 1. 기준·원인
- ERP main 64296d7231f566648120c1e9f86be501ee8dd21b, 연구 main 0088b7063661721b5ebb31546bc5609c7cc17f7b. 작업 전부터 양쪽에 다수 미커밋 변경이 있었으며 보존했다. 관련 원본은 ERP .runtime/date-layout-before-20261217-132257에 복사했다.
- React API에는 asOf가 있었지만 Java가 Python에 이를 전달하지 않고 businessDate(오늘)만 보냈다. NLU COUNT는 as_of를 필수로 요구했다. Java COUNT는 해석 날짜가 화면 날짜와 다르면 UNSUPPORTED로 처리했다.
- 8088 PID27436의 분리 WAR chatbot-layout-6bfc411e391347f59db55f33aee63bf8에는 viewport-64px 확장 및 compact CSS가 있다. 8089 PID30176의 employee-report-natural-v3.war에는 초기 width100% CSS만 있다. WAR 내 실제 CSS 자산 비교로 버전 차이를 확인했다. 브라우저 확대율은 이번에 측정하지 않았다.
- message article의 white-space:pre-wrap이 JSX 포맷 공백을 보존하고, max-width:none이 초광폭을 제한하지 않았다.

## 2. 변경·보안
- Java EmpCountChatbot: defaultAsOf를 별도 전달, 명시 기준일의 policy.require/조직 확인/기존 audited chart/조회 직후 재인가/응답 날짜를 동일 countAt으로 통일. 기존 화면 날짜의 세션 경계·권한 검사도 유지한다.
- ERP python/app/chatbot.py와 연구 erp_interpret.py: 선택적 defaultAsOf 계약. 이전 요청도 계속 허용한다. businessDate의 상대 날짜 기준은 변경하지 않았다.
- 연구 nlu.py: 명시 COUNT이고 날짜·기간·모호성이 없을 때만 화면 기본 날짜 적용. 명시 날짜/잘못된 날짜/기간 표현을 덮지 않는다. 기본 intent 강제 없음. 기본값이 없는 연구 호출의 동작도 유지한다.
- 날짜만 입력한 경우에는 기존 as_of 확인 대기일 때만 조건 보완을 허용한다. 확인이 종료된 뒤에는 TARGET_UNRESOLVED와 명확한 안내를 반환하고 조회하지 않는다. 기존 Dialogue 병합 로직은 수정하지 않았다.
- 챗봇 CSS/JSX: 데스크톱 최대1280px·좁은 화면 부모폭, 메시지 자체는 normal 공백/텍스트만 pre-wrap, 메시지 비확장/상단 정렬. 기존 표 내부 스크롤·그래프 확대·입력창·EMP3 외부 레이아웃 보존.
- 기존 latestAsOf 운영 코드는 변경하지 않았다. PolicyUnitTest의 오래된 무DB fixture만 latestAsOf SELECT 한 번을 명시 허용하고 verifyNoMoreInteractions로 다른 DB 접근을 계속 차단한다.

## 3. 검증
- Java 관련 Mock 회귀: 100 PASS/FAIL0/SKIP0. 처음 확장 실행은 기존 latestAsOf fixture 누락으로 99 PASS/1 FAIL, fixture 보완 후 전체 선택 범위 재검증 100 PASS. 챗봇 자체46개 포함.
- 연구 Python 어댑터+기존 NLU/Dialogue 계약: 116 PASS/FAIL0/SKIP0. 새 기간 표현 회귀 실패를 확인한 후 기본 날짜가 명시 연도 표현을 숨기지 않도록 수정했다.
- ERP Python API·worker:14 PASS/FAIL0/SKIP0. React 기존 전체158 PASS 및 추가 챗봇 권한·레이아웃9 PASS, 합계167 PASS/FAIL0/SKIP0. 앞선 관련35개는 중복이므로 합산하지 않았다.
- React Vite build PASS. 기존 500KB chunk 경고만 있음. WAR 빌드·정적 배포·실행 WAR 교체는 하지 않았다.
- 기본2024-10-28/명시2023-12-31 우선/대기중2024-12-01 보완/완료후 날짜만 입력 거부/새 질문 조직·날짜 오염 방지/기존 권한 거부·회수·세션·데이터셋 검증을 비영속 테스트로 확인했다. Java 명시 날짜 테스트의 3명은 Mock 값이며 실제 DB 인원수가 아니다.

## 4. 변경 파일·보존
- ERP: src/main/java/jin/boot/erp/emp3/EmpCountChatbot.java, python/app/chatbot.py, python/tests/test_chatbot.py, front/src/emp3/EmpCountChatbot.jsx, countChatbot.css, countChatbotLayout.test.cjs, src/test/java/jin/boot/erp/emp3/EmpCountChatbotTest.java, Emp3PolicyUnitTest.java, docs/STATUS.md, 본 체크포인트.
- 연구: nlu.py, erp_interpret.py, tests/test_erp_interpret.py, docs/STATUS.md. 기존 연구 변경·백업 및 CRLF 보존, 모델/학습/Dialogue 소스 변경 없음.
- Oracle 접속·DML·DDL·감사 INSERT·권한 변경 없음. V1 접근 없음. 8088/8089/8000/8001 PID27436/30176/30504/17872 유지. Git stage/commit/push·하위 에이전트·예약 작업 없음.

## 5. 미검증·다음 한 단계
- 새 소스의 실제 Java↔Python HTTP/Oracle 조회·감사·SSE 실계정 회수 및 새 CSS 실브라우저 치수는 NOT TESTED. Oracle 통합 전체 테스트는 실제 DB 접근 제약으로 실행하지 않았다. 이번 결과를 운영 적용 완료로 해석하면 안 된다.
- 적용 승인 후 선택적 계약을 먼저 지원하는 연구 worker·Python API를 함께 반영하고 Java를 적용해야 한다. Java만 먼저 배포하면 기존 Python의 엄격한 계약에 의해 거부된다. 실행 중 WAR 덮어쓰기 없이 기존 분리 배포 절차를 사용해야 한다. 8089 구버전 차이는 별도 적용 전까지 남는다.
- 배포 후 화면2024-10-28 기본 질문/명시2023-12-31/실제 허용 조직·기간/결과 날짜/모바일 가로 넘침·대화 간격·입력창을 수동 확인한다. 사용자 승인 전 서버 변경·추가 개발 없음.

## 2026-12-17 배포 1단계 — 새 WAR 준비 PASS, 미배포

- 기존 Gradle bootWar → buildReact → syncReact → processResources 절차 PASS. 새 WAR: `.runtime/chatbot-date-layout-prepared-5c11dcf2fbd644e68ce22580cd3afa98/ERPModuleV2.war`.
- SHA-256 `4D3AA253D5973CEAF7901A565C111A17FD5A7510B9A5E380D9D2A15C5ECC8592`, 63,754,084 bytes. 빌드 수정시각 2026-12-17 13:37:54 KST, 분리 파일 생성 13:38:22 KST.
- ZIP CRC/최신 Java class 일치/defaultAsOf·날짜별 인가·기존 latestAsOf/React JS·CSS·HTML의 dist 일치/1280px·메시지 텍스트 공백 CSS/빌드 전후 관련 소스 해시 일치 PASS. 기존 500KB 청크 경고 외 빌드 오류 없음. 자동 테스트는 직전 유효 결과를 재사용하고 반복하지 않았다.
- 8088 PID27436·8089 PID30176의 실제 WAR 해시·경로·시작 시각 유지, Python8000 PID30504/8001 PID17872 유지. 보존 확인용 임시 명령의 문자열/JSON DateTime 비교 오류는 실제 프로세스 변경이 아니며 UTC ticks 대조로 동일함을 읽기 전용 확인했다. 운영 실행 스크립트 변경 없음.
- artifact.json/build.log/active-before.json/sources-before.json/git-before.txt를 새 디렉터리에 기록. process.json/8088-recovery-process.json/chatbot-layout-pending.json/실행 중 WAR는 변경하지 않았다. 빌드 직후 Git 상태 항목 차이0. Oracle/V1/연구 소스/서버/권한/commit·push 변경 없음. STATUS와 본 체크포인트만 준비 이력을 추가했다.
- 실제 적용·HTTP·Oracle·브라우저는 NOT TESTED. Python 최신 계약 먼저 반영 후 새 분리 WAR 적용은 별도 승인 단계이며 이번에는 수행하지 않았다.
