# EMP3 챗봇 전용 화면 — 2026-12-18

## 1. 원인·확인 범위
- /Emp3ChatbotView의 기존 Java Controller는 챗봇 사용권한 검사 후 공통react.html을 page=chatbot으로 반환한다. App.jsx가 standalone EmpCountChatbot으로 분기하지만 공통body max-width1160px/padding0 32px 56px/navigation 하단36px와 패널 일반고정높이 규칙이 적용됐다. Java/HTML은 읽기만 했다.
- standalone=true는 open 상태만 true로 만들고 reset은 하지 않았다. 초기 needsReset=true 때문에 새 대화 클릭 전 입력이 잠겼다. Enter requestSubmit 및 일부 IME 보호는 이미 존재했다. 팝업은 고정1100x850 크기를 요청했다.

## 2. 최소 변경
- App.jsx: 전용 챗봇에 checking/chatbotChecking 전달. 기존 역할·chatbotAllowed·계정/revision/context key 유지.
- Emp3.jsx: screen 사용 가능 폭·높이·시작좌표로 팝업 요청. 이름창 재사용/차단 안내/문맥URL 유지. 브라우저가 요청 크기를 제한할 수 있으므로 강제 최대화는 주장하지 않는다.
- EmpCountChatbot.jsx: 전용 mount의 기존 reset 호출/초기화 성공 후 포커스/실패 재시도. 권한 재확인·무효화는 문맥과 입력을 비우며 자동 reset을 유발하지 않는다. 입력/전송/직원선택은 확인 중 비활성화. 기존 Enter에 합성 이벤트·native IME/isComposing/229·키 반복 보호 추가, Shift+Enter 유지.
- countChatbot.css: root[data-page=chatbot]인 문서에만 공통부모 여백과 메뉴 제거. standalone은 전체높이/너비, 헤더·입력창 비축소, 이력은 잔여공간 스크롤. 일반ERP 규칙/표·그래프의 내부 가로스크롤/모달 CSS 보존. 공통 body 또는 일반페이지를 무조건 재정의하지 않았다.
- const shown 이후의 카드·순서저장·분석·성과·ExpandableVisual 코드는 백업과 동일함을 대조했다. countConversation.js의 요청 직렬화·abort·epoch·권한오류 처리를 그대로 재사용, API/서버 보안/계산식 변경 없음.

## 3. 테스트 코드·검증 상태
- countChatbot.test.cjs 신규6개: standalone 초기reset1회/성공포커스, 실패잠금·수동재시도, 401/403·3종이벤트 무효화/늦은응답 차단, 권한확인중 차단 및 자동재초기화 금지, Enter/Shift/IME/229/반복키, 전송버튼·동시중복요청 억제.
- countConversation.test.cjs 신규1개: 최초reset 도중 무효화 후 늦은 성공으로 입력을 해제하지 않음.
- countChatbotLayout.test.cjs 신규2개: 전용부모/이력/모달스크롤 범위, App 권한확인 prop 전달. emp3-state.test.cjs 신규1개: 작업영역 크기와 좌표·같은 이름창 재사용/문맥URL. 기존 테스트 harness에 URLSearchParams와 선택적window fixture만 보완.
- 요청에 따라 테스트·Vite/WAR 빌드·실제 브라우저는 모두 NOT TESTED. source review/새 테스트 escape 검토/git diff --check만 수행했다. 이전 테스트 PASS를 이번 변경의 PASS로 전용하지 않는다.

## 4. 파일·백업·보존
- 변경 업무파일4개: front/src/App.jsx, front/src/emp3/Emp3.jsx, EmpCountChatbot.jsx, countChatbot.css.
- 변경 테스트4개: front/src/emp3/countChatbot.test.cjs, countConversation.test.cjs, countChatbotLayout.test.cjs, front/src/emp3-state.test.cjs. STATUS와 본 체크포인트 기록.
- 백업 C:/ERPModuleV2/.runtime/chatbot-standalone-before-20261218-153657 (위8개/STATUS/git-before.txt). 기존 미커밋·미추적·이전백업 보존. 서버/Oracle/V1/Java/Python/연구·라이브러리/실행WAR/배포기록/commit·push 변경 없음.

## 5. 남은 위험·종료
- 실제 팝업 크기/모니터별 위치/브라우저 확대율/터치키보드·IME/모달 포커스/React StrictMode 초기 효과 및 abort 처리는 실브라우저 미검증. CSS :has와100dvh를 지원하는 현재 브라우저가 필요하다.
- 권한 무효화 뒤에는 명시적인 새 대화/재시도가 필요하며 서버가 권한을 최종 검사한다. 같은 로그인 세션의 여러 창은 기존 서버 대화 세션을 공유할 수 있으므로 새 창 reset의 영향도 실제 검증해야 한다. 이번에 서버 세션 모델을 변경하지 않았다.
- 구현과 테스트 코드 작성에서 종료. 테스트·빌드·배포·재시작·추가 개발은 자동 수행하지 않는다.
