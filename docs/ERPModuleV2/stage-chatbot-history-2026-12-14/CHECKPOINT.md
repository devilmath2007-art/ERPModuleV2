# EMP3 챗봇 이전 조회 결과 유지

- 승인 범위·완료: 같은 대화에서 성공한 COUNT·DEPT_LIST 응답을 assistant 메시지의 result에 연결하고 해당 메시지 안에서 기존 카드를 표시한다. 새 요청·확인 질문·UNSUPPORTED 응답이 이전 성공 카드를 덮어쓰지 않는다. 기존 단일 result 상태는 호환성을 위해 유지하며 표시에는 메시지별 결과를 사용한다.
- 수정 파일: front/src/emp3/countConversation.js, EmpCountChatbot.jsx, countConversation.test.cjs, countChatbot.test.cjs 및 docs/STATUS.md와 본 체크포인트. 기존 Entity/Service/API·계산식·CSS·권한 정책 변경 없음. 데이터는 메모리 내 기존 대화 상태에만 유지한다.
- 검증 PASS: front에서 `node --test src/emp3/countConversation.test.cjs src/emp3/countChatbot.test.cjs src/emp3-state.test.cjs` 최종 21 PASS / 0 FAIL / 0 SKIP. 직접 전이 COUNT→COUNT/DEPT_LIST/확인 질문/UNSUPPORTED, 복수 결과 순서·원본 보존, JSX 카드 표시, 누적 결과 초기화·401/403·erp-emp3-invalidated/erp-auth-changed/pagehide 삭제, 늦은 응답 무시, 기존 EMP3 상태/인가 재확인 회귀 확인. 모의 API·VM 기반 UI 자동 검증이며 실환경 보안 성공을 뜻하지 않는다.
- 보안 보존: 기존 dataset/asOf effect·부모 key/authChecking·무효화 이벤트/epoch/abort·reset 경로 유지. 권한 무효화 시 메시지별 민감 결과도 모두 삭제된다. Oracle 접속·감사 쓰기·서버 재시작·V1/EMP/EMP2 변경·영구 저장 없음. 실제 브라우저/실계정 로그아웃·권한 회수, 빌드는 NOT TESTED. DB 변경은 NOT APPLICABLE.
- 저장·다음 작업: 로컬 저장만 완료, 기준 HEAD 1c6c238. 기존 미추적 변경 보존, stage/commit/push 없음. 이번 단계 미완료 없음. 직원 명단·종합 보고는 시작하지 않으며 사용자 후속 승인 대기.
