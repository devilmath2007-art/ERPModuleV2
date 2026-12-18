# 간결 대화·그래프/표 확대 UI — 2026-12-16

## 1. 범위·재사용
- 사용자 요구:간결한 말풍선 대화/작은 카드/2그래프/클릭 확대/하단 입력.첨부 참고 이미지는 현재 대화에서 확인되지 않아 문장 요구사항으로 진행했다.
- 기존 Explanation/help.css B형 도움말,react-bootstrap Modal/ProgressBar,새 대화/이력/인가결과를 재사용.최근질문영속저장 등 신규기능은 추가하지 않았다.부모EMP3·조직도·집계·자연어·Python·Java·권한·감사·SSE 변경없음.

## 2. 최소 변경
- EmpCountChatbot.jsx:긴설명을도움말로이동.그래프/표를ExpandableVisual로감싸클릭/Enter/Space로기존Modal을연다.동일children을preview/modal에서표시해데이터동일성유지,추가조회없음.닫기/ESC/초점복귀는기존Modal사용.원본평가표는접기유지하며분기요약표를작게표시하고둘다확대지원.분기내부ID는연도/분기로표시,가로축범위/범례·숫자표시보강.
- countChatbot.css:chat전용고정범위높이(min780px/viewport-32px),min-height0의이력flexscroll,하단composer sticky/grid.작은카드·2열그래프(max310px),800px이하1열(max260px),모달최대1400px/작은화면fullscreen.대화말풍선/원본표내스크롤/주변EMP3 CSS보존.
- 기존 countChatbot.test.cjs/countChatbotLayout.test.cjs:모달열기·닫기/동일자식객체/키보드/요약표한개+접힌원본표/좁은화면·composer 계약검증.원본표전체접힘기대는새요약표구분으로구체화하고기존원본표검증유지.

## 3. 검증
- node --test countChatbotLayout.test.cjs/countChatbot.test.cjs/countConversation.test.cjs/help-ui.test.cjs:30 PASS/FAIL0/SKIP0(챗봇25+공통도움말5).초기모의Modal비교테스트는String객체/문자열비교문제를수정했고프로덕션기대완화없음.
- React build/WAR build PASS.기존500KB청크경고유지.기존유효Java115 PASS재사용,새Java수정/전체테스트없음.실제브라우저는사용자로그인후검증대기,완료로표시하지않는다.

## 4. 배포·보존
- 기존PID25364/경로/run ID/UTCticks/실행WAR해시검증후정상stop신호로종료,새WAR는별도경로에복사.기존WAR그대로보존,실행중파일덮어쓰기없음.
- 새PID27436/시작2026-12-16T07:12:58.8077080Z/run ID6bfc411e391347f59db55f33aee63bf8/WarPath .runtime/chatbot-layout-6bfc411e391347f59db55f33aee63bf8/ERPModuleV2.war/hash4EDEA31A40A14292CF7D9DDE653815DB15B307187717DE190D8C1AD82571530B.기존runtime시작절차로ready/login200.8089PID30176/8000PID30504/8001PID17872유지.
- 소스2개/관련테스트2개/STATUS·본기록、빌드·runtime산출물만변경.Oracle업무데이터·스키마·계정·권한/Java·Python/모델/V1변경없음.Gitstage/commit/push없음.

## 5. 다음 한 동작
- 실제8088로그인후성과질문→작은카드/그래프2개/모달확대/닫기·표확대/하단입력/좁은화면nooverflow/COUNT회귀를확인하고스크린샷기록.모달의실제동일값과대화복귀도확인해야완료다.

### 최종 실제 브라우저 검증 — PASS

- 사용자직접로그인후실제8088/Emp3View에서영업부성과분석질문성공.SALES/2025년/합성성과가치2,317,456,143.88KRW/최근목표284·실적314.37·기존적용점수110.69 유지.과거확인값과일치,이번UI가수치를생성하지않음.
-1600x1000 기본패널1536x780px,그래프두개각704.33px/동일y317.41px로2열확인.미리보기높이310px/299.78px,큰그래프의크기는기본에서제한.입력창bottom671.95/전송bottom671.95로viewport안에표시.주변body1160px/조직도850px유지.질문오른쪽말풍선/답변왼쪽전체분석말풍선확인.
- 목표실적확대:실제모달의각분기목표/실적·가로축0~465·범례확인. preview와modal의그래프innerText동일(true).추세확대:실적459.59/270.73/400.53/314.37,2025 1~4분기 축표시.확대닫기후기존대화보존/입력활성.
- 분기표확대의preview/table와modal/table의innerText동일(true):목표465/259/420/284,실적459.59/270.73/400.53/314.37,기존점수98.84/104.53/95.37/110.69.닫으면이전확대버튼으로초점복귀,대화메시지2개유지.기존B형도움말을Enter로열어이동한긴설명전문확인,ESC닫기PASS.
-390x844 폭:문서scrollWidth375<=390,그래프한열/동일x,질문입력top773.39/bottom834.72로항상표시되는composer확인.좁은폭추세확대시dialog375px/document390px<=viewport390,큰그래프는모달내부스크롤이며페이지가로넘침아님.닫기/대화복귀PASS.실제물리터치기기검증은NOT TESTED.
- 기존COUNT실제회귀:2025-12-31 기준 영업부 직접 소속 직원 수 알려줘→영업(가상)직접주소속1명/합성자료.이후새대화초기화없이성과질문을추가해COUNT카드1개+성과카드1개모두보존PASS.새대화의명시적초기화는COUNT검증시사용해정상확인.
- 기본compact/목표실적모달/추세모달/분기표모달/좁은화면·모바일폭모달/최종대화화면실제스크린샷을도구출력으로확인.임시viewportoverride복원,모달은닫고사용자대화탭유지.
- 최종8088PID27436/별도WAR4EDEA31A…/stderr0bytes,8089PID30176/8000PID30504/8001PID17872유지.새프로덕션소스는React2개/관련테스트2개만변경,STATUS/본기록및빌드·runtime산출물갱신.Oracle직접접속·업무DML/스키마/권한·계산/Java·Python/SSE·감사/V1변경·Gitstage/commit/push없음.기존필수감사경로로실조회만수행.목표완료후추가개발없이종료.
