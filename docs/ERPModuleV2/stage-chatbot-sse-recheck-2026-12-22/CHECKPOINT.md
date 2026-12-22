# 독립 챗봇 SSE 재확인 회귀

- 원인: 전송 연결 open/error의 onChatbotChecking이 실제 보안 무효화처럼 대화를 삭제. 최초 mount가 authChecking 중이면 자동 reset이 영구 생략. 직전 Mock은 동일 권한 연결/재연결 및 최초 초기화3 FAIL, 보안3 PASS.
- 제품: authState.js는 committed permissions-changed에 명시 EMP3 invalidation. App.jsx는 역할도 독립 챗봇 key에 포함. EmpCountChatbot.jsx는 임시 확인 중 입력을 막고 완료 응답을 보류하며 같은 인증 확인 후 복원. 실제 invalidate/dispose는 기존 abort/epoch로 보류 응답까지 폐기. 최초 reset은 인증 완료 후1회만 수행하며 hard invalidation/실패 뒤 자동 재시도하지 않음. countConversation.js·서버 정책 무변경.
- 테스트: 앞선 공통 Mock 도구와6개 통합 회귀 보존. 추가2개는 재확인 중 도착 응답 보류/신규 요청 차단과503 확인 실패 시 보류 응답 폐기. 기존 잠금 유지 기대1개만 일시 중지 후 입력 재개/입력 내용 보존으로 변경. 기존 패널2개는 응답 보류 wrapper의 비동기 처리가 끝나도록 setImmediate 대기, 결과 기대값 무변경.
- 실행: node --test --test-reporter=dot front/src/chatbot-sse-regression.test.cjs front/src/emp3/countChatbot.test.cjs front/src/chatbot-permission.test.cjs front/src/live-permissions.test.cjs front/src/emp3/countConversation.test.cjs. 통합8+컴포넌트24+챗봇권한6+실시간권한10+대화25=73 PASS, FAIL/SKIP0. diff whitespace 검사 PASS. 최초 확장 실행의 Event 없는 구 Mock/고정 microtask 대기 실패는 원인 확인 후 호환 guard/완료 대기 조정으로 해결.
- NOT TESTED: 실제 브라우저·SSE 패킷 타이밍·React 개발 StrictMode/동시 렌더·실제403/감사 장애. 실제 최초 경고 이벤트는 브라우저 Network 근거 없어 미확정이며 Mock 재현과 구분. 서버/세션/Oracle/Java/Python/WAR·기존 미추적 보존, 빌드·배포·commit/push 없음. 승인 전 후속 작업 중단.
