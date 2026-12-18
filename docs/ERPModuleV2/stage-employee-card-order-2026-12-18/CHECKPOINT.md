# 2단계-11 직원 보고 카드 통합·순서 변경 — 2026-12-18

## 1. 범위·구현
- React 최소 수정. 기존 profile/quality/observations/stored/compensation/economics 6개 영역을 공통2열 그리드와 기존 ExpandableVisual로 통합했다. 기존800px 이하1열, 자동 행 확장, 내용 스크롤·확대 기능을 재사용한다.
- 위·아래 버튼은 숨겨진 카드를 건너뛴다. 고정 key로 카드 식별을 유지하며 이동 손잡이에서만 native drag를 시작한다. drag payload는 카드ID만, 외부/취소 drag는 무시한다. 확대 컨트롤과 이동 버튼은 형제 영역이다.

## 2. 저장·권한
- localStorage 키 emp3.employee-report.card-order.v1, 값은 고정 카드ID6개의 순서 배열뿐이다. 중복·누락·알 수 없는ID·잘못된 JSON은 기본 순서, 저장소 getter/setter 차단은 메모리 동작. 복원 버튼도 기본 순서를 저장한다.
- EmployeeReport에는 확인된 계정 식별자가 없어 계정별 키를 추정하지 않았다. 같은 브라우저의 계정들이 순서 설정을 공유한다. 기존에 열린 다른 보고서 카드의 즉시 동기화는 이번 범위에 포함하지 않았다.
- 기존 권한·자료 구분·계약/발생 보수·기여도·효율 표시를 유지했다. 저장 평가는 APPRAISAL_READ 및 자료 존재 조건으로 제한했다. Java/Python/서버 보안 정책·계산식 변경 없음. 클라이언트 표시 조건은 서버 인가를 대체하지 않는다.

## 3. 테스트 코드·미검증
- countChatbot.test.cjs에 동작8개: 6카드 단일 그리드, 버튼 이동/ID만 저장, 재마운트 복원·기본 복원, 잘못된 저장값, 저장소 차단, 권한별 숨김·보이는 카드 이동, native drag/외부·취소 무시, 기존 내용·확대 자식 보존.
- countChatbotLayout.test.cjs에 반응형2열/자동 행/컨트롤 줄바꿈 검사1개. 기존 직원보고 렌더 테스트에 useState/useRef fixture를 보완했다. 기존 ExpandableVisual 열기/닫기 테스트는 그대로 재사용한다.
- 사용자 지시에 따라 테스트/Vite 빌드/WAR/브라우저 실행 없음: NOT TESTED. PASS로 보고하지 않는다. source review로 챗봇 대화 및 AnalysisResult부터 파일 끝까지 변경 전 동일, 새 테스트 escape 검토, git diff --check만 확인했다.

## 4. 파일·보존
- 업무파일4개: front/src/emp3/EmpCountChatbot.jsx, countChatbot.css, countChatbot.test.cjs, countChatbotLayout.test.cjs. 상태 문서와 본 기록을 추가했다.
- 백업: C:/ERPModuleV2/.runtime/employee-card-order-before-20261218-150726. 위4파일/기존 STATUS/git-before.txt 보존. 기존 미커밋·미추적·이전 백업을 되돌리거나 정리하지 않았다.
- V1/Oracle/연구 프로젝트/서버 접근·변경 없음. Java/Python/보안 설정·외부 의존성/배포/commit·push 변경 없음.

## 5. 종료·다음 한 동작
- 구현과 테스트 코드 작성까지 종료. 사용자 ChatGPT 질문방의 PowerShell 명령으로 관련 테스트·Vite 빌드를 검증할 예정이며 이번에는 실행하지 않는다. 실제 브라우저의 키보드 이동/drag/모달 초점·반응형/재접속 저장 복원도 후속 검증 사항이다.
