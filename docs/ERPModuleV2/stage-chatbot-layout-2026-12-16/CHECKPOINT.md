# 챗봇 화면 확대 — 2026-12-16

- 원인: static/css/style.css body max-width1160px/좌우32px padding을 상속한 패널width100%,countChatbot.css 대화max-height55vh·최소240px·양측 메시지8% 여백. App.css의.App1100px 규칙은 실제 Emp3 반환 루트에 적용되는 원인으로 확정하지 않았다.
- 최소 수정: front/src/emp3/countChatbot.css에 챗봇 전용 확장 규칙 추가. 데스크톱 패널 viewport-64px,중앙 정렬,높이viewport-96px/최소720px,flex 대화 스크롤과 하단 입력 분리. 사용자 메시지4%/assistant 여백0,표 wrapper 가로 스크롤/표min-width640px,svg/canvas max-width100%.800px 이하에서는width100%/자연 높이/대화55dvh로 전환. 고정 overlay를 사용하지 않아 기존 헤더와 문서 흐름을 유지한다.
- 기존 JSX/대화 상태/API/권한·감사·SSE/직원 보고 항목·접기 구조를 수정하지 않았다. 주변 EMP3 컨테이너 폭을 변경하는 전역 선택자 없음.
- node --test front/src/emp3/countChatbotLayout.test.cjs front/src/emp3/countChatbot.test.cjs front/src/emp3/countConversation.test.cjs:22 PASS/FAIL0/SKIP0. 기존20개는 결과 이력·직원 선택·보고·초기화·권한 무효화·늦은 응답 차단 포함. 신규2개는 CSS 범위/반응형/스크롤 계약 확인이며 실제 브라우저 레이아웃 검증을 대신하지 않는다.
- front npm run build PASS. dist 생성,500KB 청크 경고는 남겼으며 관련 없는 코드 분할은 수행하지 않았다. static 동기화/WAR 빌드·교체/서버 재시작 없음.
- 실제 브라우저 데스크톱·모바일/표·그래프·입력창·스크롤/기존 ERP 레이아웃 회귀 NOT TESTED. 실행8088 종료 문제와 변경 미배포 상태를 유지하며 임의 서버 기동이나 실행 페이지 CSS 주입을 하지 않았다.
- 변경:CSS1개,신규테스트1개,STATUS/본체크포인트. front/dist 빌드 산출물 생성.Oracle/Java/Python/V1/권한·감사·SSE/기존 서버 상태 변경·commit·push 없음. 이번 단계 종료,후속 배포·브라우저는 별도 승인 범위다.

## 실제 적용 재개 — 시작 도구 차단으로 대기

- 최신 사용자 승인에 따라 실제 반영 작업 재개. 기존8088 WAR의 index-Bki2hmRL.css에는 확대 규칙 미포함,front/dist index-BAZu-uFp.css에는 포함.브라우저1600x1000 변경 전 body1160/panel1096/history1030.67x240/form1030.67/조직도viewport850px 측정 및 스크린샷 표시.실제 브라우저 기본645px 폭과 데스크톱1600px override를 구분했다.
- React 빌드 PASS,bootWar -x buildReact PASS(syncReact/processResources 실행).현재 실행 아카이브와 분리된 build/libs 파일만 빌드,새 artifact를 .runtime/chatbot-layout-516bf45d056e46758fdc768e1c853ed0/ERPModuleV2.war에 복사.해시A0509B69DAA2772CB8B7B321D6CFF51ACE488B60C082621F3F0901BB6E24B674,기존 실행 파일 미변경 확인.
- PID35508/java경로/WAR/run ID/시작ticks/실행파일hash 확인 후 기존Java stop 파일 신호로 정상 종료,8088 해제 PASS.이후 신규JVM 시작 명령은 도구 실행 전 자동 검토가 blocked by policy로 거부,세부 이유 미제공.반복·우회하지 않았다.현재8088 미실행,8089/8000/8001은30176/31192/17872 유지.
- 기존 시작 옵션·환경 재사용,포트 충돌/배포경로/hash 검사와runtime 등록을 갖춘 수동 .runtime/Start-ChatbotLayout.ps1 작성,PowerShell 파싱오류0.코드 자동 실행은 하지 않았다.사용자 로컬 실행 후 기동 상태/로그인/확대후치수/스크린샷/대화·스크롤/EMP3 폭 비교를 이어가야 한다.완료로 보고하지 않는다.
