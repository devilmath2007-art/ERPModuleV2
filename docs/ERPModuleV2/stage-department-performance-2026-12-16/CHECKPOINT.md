# 자연어 부서 성과 연결 — 2026-12-16

## 1. 목적·원인
- 영업부 성과 분석 요청을 기존 EMP3 조회·계산으로 연결.기존 NLU는 공식명/부분 유사검색 위주로 별칭 충돌 처리가 부족했고 성과 전용 ERP 의도가 없었다.현재8088은 사용자 수동 실행된 화면확대WAR/PID34000으로 시작한 상태였음.

## 2. 최소 연결
- 연구 nlu.py: 허용 후보 내 이름의(가상)/부 접미사 정규화와조직ID alias,중복 후보확인 유지.일치범위 중복추출 방지.명시 성과는DEPT_PERFORMANCE/LIST,명시년period지원.명시COUNT우선보존.모델/학습자료 변경 없음.
- dialogue.py/erp_interpret.py: 의도병합·독립질문·employee_query/query_period 계약에 새의도만 추가.
- Java EmpCountChatbot: 기존 조직/기준일/기간/인가·세션 계약 경로에 새의도 연결.Emp3EmployeeReport: 기존 analysisWindow 재사용,선택조직의 평가원천만 포함.기존모델/산식 결과 그대로,최대6개 같은종류기간.기존 Insights.manpower 성과가치는4개capability의동일scope가 충족될 때만 재사용.권한 없는보수/원가를 우회하지 않음.
- React EmpCountChatbot: 성과요약/목표·실적·기존적용점수 표 및details근거.금액자료부족·임시계산·실제매출과차이 명시.countConversation은기존분석결과보관 계약과선택적performance필드타입 검증 유지.CSS확대규칙 유지.

## 3. 검증
- Python113 PASS/FAIL0:tests.test_erp_interpret/tests.test_contract.신규2개테스트는4개질문/연도/별칭충돌,기존COUNT·FTE·독립질문/기간/무의도READY회귀 포함.
- Java78 PASS/FAIL0:EmpCountChatbotTest44,Emp3EmployeeReportTest14,security.ChatbotPermissionTest20.신규3개테스트는성과실행계약/권한밖조직차단/선택조직원천필터·감사실패.최초실행에서권한테스트의패키지를잘못지정해해당20개가선택되지않아정확한패키지로별도실행했다.
- React23 PASS/FAIL0:기존22+성과표/자료/세부근거신규1.기존민감대화삭제/이력/늦은응답차단 유지.React/WAR build PASS,기존청크500KB경고 남음.
- 실제8000 HTTP4개질문 모두READY/DEPT_PERFORMANCE/SALES,2025년기간2025-01-01/2026-01-01.추가인원수질문은EMP_COUNT(필수확인대기),무단의도전환 없음.

## 4. 적용·보존
-8000 기존Analytics정상Stop/Start,launcher28864/listener30504.8001 PID17872/8089 PID30176유지.
-8088 PID34000/run ID/경로/시각/hash 검증,정상stop신호로종료.새WAR .runtime/chatbot-layout-d7ea419ff7dc4f66a808e45e265f2a47/ERPModuleV2.war(hashFEE8DDF94F0F6BE9E33953DE1FA7CB8377DDCC9D2186387AAEF384DCDF81972D),새PID3064/시작2026-12-16T06:13:14.1728830Z.기존수동시작용Start-ChatbotLayout.ps1의검증된고정절차 재사용,login200.실행중WAR덮어쓰기없음,이전아카이브보존.
- Oracle업무데이터·스키마·계정·권한/V1/기존산식·감사·SSE변경 없음.Gitstage/commit/push없음.기존미커밋/백업보존.분리배포경로는기존Project.Common고정경로와비호환이므로별도runtime기록으로신원검증 필요.

## 5. 미완료·다음 한 동작
- 사용자 재로그인 후브라우저4질문실제결과·수치/권한·자료부족/화면확대·COUNT회귀확인.아직완료아님.권한이없으면grant추가없이차단상태를보고한다.실제감사행별대조·권한회수·감사장애주입은미실행.

### 실제 로그인 후 결과 — 평가 권한 부족으로 미완료

- devil2026 로그인/EMP3 조직도23노드 정상.영업부 성과 분석해 줘 실제전송2회(초기조직조회동시무효화가능성을배제하고새대화로재시도),두번모두민감대화무효화로끝났으며성과수치미표시.새서버로그Python통신200/NONE,276/183ms.요청 ID92867eae-c4ef-4bb3-9dad-1d40c9fe590f,47c54176-4cf8-41b1-88e1-15af6b28189f.
- 기존로그인세션으로기존context API를브라우저에서조회:dataset SYN-full-009a46312bca,start2025-01-01,end2026-01-01,capabilities=[HR_PROFILE_READ].APPRAISAL_READ가없고appraisal/observation원천리소스도없음.기존analysisWindow의APPRAISAL_READ요구와일치한다.공통security.js는챗봇401/403에서erp-auth-changed를발생시켜대화무효화문구가표시된다.원래POST의정확한HTTPstatus/body는브라우저도구로별도캡처하지못했으므로HTTP403실측이라고과장하지않는다.서버capability부족및권한검사경로는확인했다.
- 같은권한으로다른3표현의성과POST를반복하지않았다:그3개는Python실HTTP/계약PASS,Java실데이터결과NOT TESTED.권한없는수치를추정하거나보수/평가API를우회하지않았다.Oraclegrant/계정/권한변경없음.성과완료기준미충족이며APPRAISAL_READ가해당SALES조직·기간에이미있는승인계정으로실검증해야한다.
- 별도새대화COUNT:2025-12-31 기준 영업부 직접 소속 직원 수 알려줘→실제영업(가상)1명,기준일2025-12-31,직접주소속/중복제외/합성자료 PASS.로그인·기존EMP3·챗봇COUNT정상유지.
- 실제데스크톱1600x1000에서panel1536x904/history1470.67x477.26/input1470.67px,body1160px/조직도viewport850px확인.앞단계before1096px→1536px(+440),부모폭제한탈출/주변폭보존PASS.입력과별도대화스크롤및스크린샷확인.임시viewportoverride복원.성과표·금액·기간별변화브라우저는권한부족으로NOT TESTED.자료없음·추정표시는자동테스트만PASS.
- 최종서버8088PID3064/8000listener30504,8089PID30176/8001PID17872유지.새stderr0bytes.성과권한부여·Oracle업무/스키마변경/commit·push없음.현재상태보존하고보고후중단한다.

### 후속 승인 정책 적용 후 완료

- 사용자가 DEVELOPER 전체 업무 접근 정책을 별도로 승인하여 기존 grant 필수 정책을 변경했다. 해당 단계에서 실제 브라우저 네 질문 모두 SALES/2025년 성과 결과 표시 PASS. 합성 승인 성과 가치2,317,456,143.88 KRW 및 직접 소속 분기 목표/실적 확인, COUNT1명 유지. 감사5요청1,835개 성공행 읽기 전용 대조 PASS. 역할/일반계정 보안 회귀 및 배포 정보는 ../stage-developer-business-access-2026-12-16/CHECKPOINT.md의 최종 실제 검증을 따른다. 과거 권한 부족 기록은 당시 사실로 보존한다.
