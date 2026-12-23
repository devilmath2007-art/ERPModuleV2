# 현재 상태

## 2026-12-23 7/7단계 문서 상태 갱신 — 5·6단계 실행 완료, GitHub 반영 준비 READY

- 5단계 Oracle 롤백 통합 테스트: 2 PASS / 0 FAIL / 0 SKIP. 6단계 실제 Oracle COMMIT·SSE 통합 테스트: 1 PASS / 0 FAIL / 0 SKIP.
- 실제 HTTP SSE 수신 및 권한 회수 후 동일 시험 세션403 검증 PASS. 시험 데이터 정리 완료 표시 `.cleaned`와 대응 manifest 존재 확인.
- 기존 Oracle 데이터 보존은 테스트 내부 검증 결과에 근거한다. 별도 수동 Oracle 조회는 수행하지 않았으며, 이번 문서 갱신에서도 Oracle 접속·테스트 재실행 없음. 기존 main·운영 서버 변경 없음.
- 아래 NOT RUN/SKIP 기록은 준비 당시의 역사적 사실이다. 후속 실행 완료 결과는 각 체크포인트 상단의 2026-12-23 기록을 따른다. 최종 반영 후보는 테스트4개·문서3개 총7개이며 commit/push/merge는 아직 수행하지 않음.

## 6/7단계 커밋·SSE 검증 준비 READY — 실제 COMMIT NOT RUN

- 5단계 rollback2 PASS/기존 Java·React PASS는 사용자 결과 재사용. GitHub 기능 브랜치와 독립HEAD d755cd5 일치 확인. 기존 서버/main/세션 변경 없음.
- 신규 커밋시험과 소유 manifest 안전장치 작성. 실제 별도 loopback HTTP SSE, 커밋 전/후 분리, 합성 OPERATOR 동일 세션 회수403, 신규 감사2쌍, 정확한 ID·이미지 검증 후 소유 데이터만 정리·복구를 준비. 관련 활성 트리거 SELECT0건.
- 신규 컴파일/순수 안전장치4 PASS, 실제 커밋시험1 SKIP. Oracle 쓰기/COMMIT·서버 실행·기존 테스트 반복·배포·commit/push 없음. 준비READY이며 실제 성공 아님. [승인 범위·명령·제약](ERPModuleV2/stage6-7-grant-commit-sse-preparation/CHECKPOINT.md). 사용자 명시 승인 전 실행하지 않음.

## 12단계 EMP3 13종 권한 Oracle 통합검증 준비 — 실제 쓰기 NOT RUN

- 독립 GrantTest 폴더/지정 d755cd5 커밋에서 기본 비활성 Oracle JDBC/JPA 통합 테스트2개와 커밋 차단 Mock3개 작성. 실제 신규 컴파일/Mock3 PASS, Oracle 테스트2개는 명시 false로 SKIP. 기존 Java 두 클래스/React 빌드 PASS는 재사용.
- SELECT로 SCOTT/FREEPDB1·기존grant3/감사상세17·ACCOUNT 제약 확인. 임시계정3개와 GT12_ 자료만 외부 rollback-only에 넣고 기존 데이터 digest 보존/정리 검사를 준비. 실제 Oracle DML/DDL·계정·권한·감사 변경0, 원본 프로젝트/서버/브랜치/commit/push 변경 없음.
- 롤백형 시험은 준비됐으나 감사 시퀀스 번호 소비에 별도 승인 필요. 실제 commit 후 SSE 검증까지 포함한 전체 단계 판정은 BLOCKED이며 전용 시험 스키마 또는 시험 데이터 한정 정리 승인 필요. [범위·명령·안전 근거](ERPModuleV2/stage12-grant-oracle-preparation/CHECKPOINT.md). 실제 쓰기는 실행하지 않고 사용자 범위 결정 대기.

## 2026-12-23 실행 관리 개선 — 빌드/시작 분리 및 실제 반복 실행 PASS

- 기존 Gradle daemon-31188 로그14:06:07에 BUILD SUCCESSFUL/결과 반환 확인. Vite/Gradle 장애로 단정하지 않음. 당시 client 로그 중단/후속 시작 미진행의 정확 원인은 미확정. 기본 Start의 매번 빌드·숨긴 로그·빌드 무제한 대기를 개선.
- build.bat/Project Build는 기존WAR 백업·600초 제한·진행/로그·소스/WAR 검증 기록. Start는 재빌드 없이 기록 확인, SkipBuild 호환. Java Stop은 기존 신원 검사 후 핸들 대기/PID·포트 확인으로 종료 중 CIM 필드 소실 방지. 실패 시 자신이 시작한 Python만 정상 정리하며 기존 서비스는 보호.
- PS5.1/7.7 각각 lifecycle19/Java신원18/Python신원6=43, 두환경86개 Mock 검사 PASS. 실제 명시 빌드1회/기본Start/로그인200·Pythonhealth/중복Start거부/Stop·포트반환/SkipBuild재시작 PASS. 재시작 Java1816/Python26280, 두번의Start 동안 재빌드 없음, 기존WAR해시 유지. 문화권 정렬 차이는 ordinal 정렬로 수정하여 두 셸의 동일 지문 확인.
- 서버 로그인·업무 조회·Oracle DML/DDL·권한·Java/Python/React 업무코드·V1 변경/commit/push 없음. [근거·제약](ERPModuleV2/stage-runtime-lifecycle-2026-12-23/CHECKPOINT.md). 현재 서버 유지, 추가 작업 중단.

## 2026-12-22 독립 챗봇 SSE 재확인 회귀 수정 — Mock PASS, 미배포

- SSE open/error는 일시 조회 중지로 처리하고 동일 인증 재확인 후 대화·결과·입력을 유지. 실제 permissions-changed/EMP3 범위·계정/역할 변경은 결과 폐기·요청 취소 유지. 최초 인증 완료 뒤 초기화1회, 실패 시 명시 재시도 유지.
- 허용 제품3개(authState.js/App.jsx/EmpCountChatbot.jsx) 최소 수정. 앞선 실패3개 포함 회귀6개 PASS, 응답 보류/확인 실패 보안2개 추가, 기존 관련65개 포함 총73 PASS/FAIL0/SKIP0. 잠금 유지 기대1개는 단순 재확인 후 재개로 변경, 기존 UI2개는 비동기 완료 대기만 조정.
- 서버·브라우저 세션·WAR·Oracle·Java/Python·commit/push 변경 없음. 실제 브라우저/배포 NOT TESTED. [체크포인트](ERPModuleV2/stage-chatbot-sse-recheck-2026-12-22/CHECKPOINT.md). 다음은 별도 승인 후 안전한 빌드·배포 및 실제 SSE 재연결 검증.

## 2026-12-21 순위·동률 최종 실행 확인 및 작업 종료

- Java8088 PID25272: `.runtime/f484607c31ae432ca10b61c6f78f6782/app.war`, 빌드WAR와 SHA256 일치, 로그인200. Python8000 PID37480/worker37344로 공식 재시작 후 실제 HTTP ANALYSIS_READY/DEPT_HEADCOUNT_RANK/MIN/HEADCOUNT/2025-12-31 확인.
- 원본 브라우저 최소 인원 동률5부서 및 추가 질문5개는 사용자 검증 PASS. 자동 Java58/React49/Python40 PASS 재사용, 추가 테스트·빌드 없음. 격리18088/18000은 신원·run ID 확인 후 정상 종료, 원본8088/8000 및8001 유지.
- 개인별 연봉 순위·일반 TOP N/조건 분석은 미지원. Oracle 업무 데이터/권한·기존 미추적·백업 보존. GitHub 두 저장소가 Public으로 확인되어 사용자 요청의 Private 조건과 불일치, 푸시는 공개 범위 결정 전 보류.

## 2026-12-21 격리 검증 순위·동률 처리 원본 소스 반영 — 자동 회귀 PASS, 미배포

- 사용자 보고의 격리 브라우저 PASS를 기준으로 순위 MAX/MIN 필수 Java 연결·동률 전체 반환·React 계약/표시와 테스트 7개 파일만 이식. 격리 설정/포트/실행 경로 및 무관한 안내문 수정 제외.
- Java58/React49 PASS, FAIL/SKIP0. 원본 서버·Oracle·권한·Python·기존 미추적3개 보존. WAR 빌드/배포·commit/push 없음.
- 원본 Python에는 순위 의도가 없어 실제 서비스 완료로 판정하지 않음. 다음은 별도 승인 후 원본 Python 순위 계약 확인/반영 및 안전한 WAR 배포·브라우저 검증. [상세](ERPModuleV2/stage-rank-port-2026-12-21/CHECKPOINT.md).

## 2026-12-21 챗봇 5단계 화면 보완 — 세로 막대그래프 실제 반영 PASS

- React 직원 수/평균 계약 기본연봉 결과에 세로 막대+기존 표를 연결. 기존 ProgressBar/ExpandableVisual 재사용, 값은 정확한 API 문자열·막대 높이만 정수 비율. 부서명/기준일/단위/산정·제외·집계 기준 유지, 좁은 창은 그래프 내부 가로 스크롤. Java/Python/업무 계산·권한 무변경.
- 관련React52 PASS/FAIL0/SKIP0, 최종 Vite/WAR PASS. 실행8088 PID14848/`.runtime/87ff6a366dc641049d13d2e5b8c63d57/app.war`/63,762,136bytes/SHA256 BFAC3B0C9B84EC33AF06380133DABB8C3F4256D6ADE9BB3B98902D8FE5AAB4AB. 기존 WAR 보존·실행파일 덮어쓰기/강제 종료 없음. 8000 PID26460/8089 PID30176/8001 PID17872 유지.
- 실제 DEVELOPER 브라우저에서 두 질문 모두 세로 막대8개·표8행 수치 일치,2024기준일/이전 카드/853px 팝업 스크롤/로그아웃 삭제 PASS. 제한 OPERATOR는 FIN6명1개만 표시, 연봉 권한 거부/그래프·표 삭제 및 감사 대조 PASS. 기존 팝업은 새로고침 후 최신 세로 코드 검증.
- 종료 경계 신원 재검사 경고1회는 실제 PID종료/포트반환/정상종료 로그를 확인한 뒤 진행. 스크립트 미수정/정확 원인 미확정. 실제 권한 회수·감사 장애·600px 미만 실기기 등은 NOT TESTED. [상세·백업·감사ID](ERPModuleV2/stage-dept-salary-2026-12-19/CHECKPOINT.md). 기존 미커밋·백업·Oracle 업무 데이터/계정/권한·V1 보존, commit/push/공개 전환/6단계 미착수. 작업 종료.

## 2026-12-20 챗봇 5/6단계 계약 기본연봉 — 실제 배포·핵심 검증 PASS, 일부 시나리오 미검증

- 승인된 stop/start 정상 절차로8088/8000만 갱신. Java2820→30016, Python 리스너16700→32216(관리launcher23668). 8089/8001 유지. bootWar1회 PASS, 실행 WAR `.runtime/95ba9689cd834ba1847c437c65c10827/app.war`/63,761,230bytes/SHA256 B0074D0027DC54A4F5F3975DA78D991D73F07E2E65E2AD72806AD5A8F378096C. 기존 WAR 보존·실행파일 덮어쓰기 없음.
- Oracle 독립 SELECT와 실제 DEVELOPER 브라우저의2025/2024 각8부서 평균·산정/제외16행 전부 일치. 양년100명/제외·중복0, 전체평균55,897,967.36/54,269,871.22원. 기존 직접 소속 표20명·과거영업2명·카드이력 유지 PASS. 단일부서 평균연봉은 NOT SUPPORTED.
- 기존 제한 OPERATOR는 FIN6명만 표시, 영업 미실행·2020기간거부·보수권한없음 거부와 문맥 삭제 확인. 정상 감사 INSERT60건(ID13310~13369: READ55/AUTH3/DENIED2), 챗봇9요청의 Java 감사ID 대조. 소스·계정/권한·Oracle 업무 데이터·기존 감사행·모델·V1/commit·push·GitHub 공개 변경 없음.
- 제한계정 보수 허용/부분·SELF·실제1명/권한회수·감사장애 등은 NOT TESTED(기존 Mock248 PASS 재사용). 핵심5단계 검증 완료, 전체 시나리오 완료 판정은 보류. [표·감사ID·제약](ERPModuleV2/stage-dept-salary-2026-12-19/CHECKPOINT.md). 6단계는 진행하지 않고 사용자 검토 대기.

## 2026-12-19 챗봇 4/6단계 계약 기본연봉 비교 — 구현·단위 검증 완료, 미적용

- DEPT_SALARY_AVG/AVERAGE/ANNUAL_BASE와 화면일·명시일·연도말 기준일 계약 연결. 기존 chart/보수 조회를 재사용해 팀 포함 최근접 부서로1회 귀속, KNOWN 계약 합/산정인원과 가중 전체 조회 범위 평균을 계산한다. 최소1명 공개, 결측 제외/자료 없음, 중복 유효 계약은 오류 차단. 기존 직접 소속 인원 표는 무변경.
- HR/보수 직원별 교집합·SELF/팀 범위·최종 재인가·감사 실패 차단·기존 챗봇 권한/SSE 무효화 유지. 부분 범위를 전사라고 표시하지 않는다. React 표/금액/누락·이력 표시 연결.
- Python126/Java74/React48 PASS, FAIL/SKIP0. Gradle 의존 Vite build1회 PASS, 이후 반복 생략. 모델 blob HEAD와 동일. 기존 미커밋·백업 보존, Oracle 접속·실제 감사 쓰기/서버·WAR·V1/commit·push 변경 없음. 실제 Oracle·HTTP·브라우저는 NOT TESTED. [체크포인트](ERPModuleV2/stage-dept-salary-2026-12-19/CHECKPOINT.md). 다음은 승인 후5단계 실제 통합 검증이며 자동 진행하지 않는다.

## 2026-12-19 챗봇 4/6단계 평균 연봉 비교 — 사전 조사 완료, 구현 대기

- 소스·Oracle SELECT로 계약 보수와 발생 보수를 구분했다. 2025-12-31 유효 ANNUAL_BASE/ANNUAL/KRW/KNOWN 100명·중복0. 2025년 월별 발생 자료1200행/100명/12기간은 실제 지급 거래가 아니다. 개인 금액은 출력하지 않았다.
- 팀 포함 최근접 부서 귀속은8부서/100명·미분류0으로 확인. 기존 직접 소속 부서 합20명과 구분한다. 기준일 계약 기본연봉 평균(A), 기존 조회/인가/감사 재사용을 권장하며 계산·소수 집단 공개 기준은 사용자 결정 대기.
- 문서만 기록, 구현·테스트·빌드·서버·Oracle 쓰기·권한·모델·commit/push 변경 없음. 실제 평균/신규 API/브라우저는 NOT TESTED. [조사·근거·결정 사항](ERPModuleV2/stage-department-salary-design-2026-12-19/CHECKPOINT.md). 승인 전 구현하지 않는다.

## 2026-12-19 챗봇 3/6단계 실제 통합 검증 — 승인 범위 PASS

- 실행 Java PID2820(20:58:06), WAR 수정20:55:20/63,757,417bytes, Python8000 PID16700 유지. 정상 로그인한 DEVELOPER와 기존 FIN 제한 OPERATOR의 실제 브라우저 요청을 사용했다. 소스·빌드·서버·권한·GitHub 설정 변경 없음.
- SCOTT/FREEPDB1 실제 컬럼 확인 후 SELECT만 사용해 chart의 유효일·대체 이력·재직·직원별 마지막 소속 순서와 같은 조건으로 독립 집계. 2025-12-31 부서8개/직접20명,2024-12-31 부서8개/직접21명. 양년 전체조직 직접합100명/중복 유효 발령0. 실제 표8행씩 전부 일치, 영업부 단일2025년1명도 일치. 전체회사 합계와 부서 직접합을 구분했다.
- 기존 FIN 제한 OPERATOR는 표에 회계재무6명만 표시, 영업부 질문은 허용 후보 미확인 안내로 실행하지 않음. 2020-12-31 질문은 기간 권한으로403/문맥 삭제·입력 잠금, 동일 REQUEST_ID의 SECURITY/ACCESS/DENIED 확인. 계정 전환 직후 이전 revision 때문에409가1회 발생했고 기존 세션 정리 정책 확인 후 정상 새로고침으로 재진입했다. 검증 뒤 명시적 새 대화로 정리.
- 로그audit_request_id와 DB REQUEST_ID를6개 질문별 대조. ID13278~13309 확인 구간32건: EMP3/READ/SUCCESS30, SECURITY/ACCESS/DENIED1, AUTH/LOGIN/SUCCESS1. 질문당 READ7건 또는 사전조직조회1건이며 SUMMARY는 직원수가 아니다. 기존 감사행 수정/삭제·수동 DML/DDL 없음, 허용된 정상 감사 INSERT만 발생.
- 기존224 PASS 기록 재사용, 이번에 테스트/전체빌드 반복 없음. 실제 권한 회수·감사 장애 강제 유도는 제약상 미실행(기존 Mock 근거만). 3단계 범위 완료 가능,4단계 평균연봉 비교는 착수하지 않음. [실제 근거](ERPModuleV2/stage-dept-headcount-2026-12-19/CHECKPOINT.md).

## 2026-12-19 부서별 직원 수 챗봇 — 소스·단위 회귀 완료, 미적용

- DEPT_HEADCOUNT/COUNT/HEADCOUNT를 명시 집계 문장으로 구분, 기존 화면·명시 날짜/Dialogue 계약 재사용. Java는 기존 chart의 허용 DEPARTMENT/headcount만 반환하며 단일 EMP_COUNT와 분리. 기간·dataset·권한 재확인/기존 감사 실패 차단 유지. React는 날짜·허용 범위·직접 소속 기준을 표시하는 표와 기존 이력/무효화 재사용.
- Python123/Java61/React40 PASS, FAIL/SKIP0. 첫 미등록 접두어 안전성 실패는 집계 문장 전체 일치로 제한 후 재검증했다. 모델 해시 동일. 새SQL/Oracle/서버/기존 미추적 파일/평균연봉/commit·push 변경 없음.
- 실제 HTTP·Oracle·브라우저는 NOT TESTED, 실행 반영 없음. [체크포인트](ERPModuleV2/stage-dept-headcount-2026-12-19/CHECKPOINT.md). 본 단계 종료.

## 2026-12-18 EMP3 챗봇 전용 팝업 — 레이아웃·최초 초기화 수정, 실행 검증 대기

- 실제 경로 /Emp3ChatbotView는 공통react.html의 root[data-page=chatbot]로 App의 standalone 분기에 연결된다. 공통body 최대1160px/패딩·상단navigation 및 일반챗봇의 고정높이가 전용화면에도 남아 있었다. 전용root/body/standalone에만 전체너비·100dvh·무여백/메뉴숨김·남은공간 이력스크롤 규칙 적용, 일반 ERP 페이지의 CSS는 유지.
- 최초 standalone mount에서 기존 서버 reset을 자동 호출하고 성공 후 입력 활성화·포커스. 실패는 오류/수동 재시도. authChecking 전달로 권한 재확인 시 입력·이전 문맥 무효화, 권한/페이지 무효화에 자동 reset 없음. 기존 Enter requestSubmit에 Shift/IME/isComposing/229/반복키 차단 보완. 서버 API·CSRF·countConversation.js 변경 없음.
- 팝업은 고정1100x850 대신 screen.availWidth/availHeight/availLeft/availTop으로 새 창 크기 요청, 기존 이름창 재사용. 실제 최대화/크기는 브라우저 제한을 따름. 카드6개·순서저장·그래프·모달 코드는 변경 전과 동일함을 소스 대조.
- 회귀 테스트10개 작성(초기화/포커스·실패재시도·권한/늦은응답·키보드·중복전송·전용레이아웃·팝업). 요청에 따라 테스트/Vite/WAR/브라우저 실행·배포·재시작 없음: NOT TESTED. diff 공백 검사·소스 범위 검토만 수행. Java/Python/Oracle/V1/연구·외부의존성/commit·push 변경 없음.
- 백업 `.runtime/chatbot-standalone-before-20261218-153657`. [체크포인트](ERPModuleV2/stage-chatbot-standalone-2026-12-18/CHECKPOINT.md). 다음은 사용자 승인 범위의 테스트·빌드·실브라우저 검증이며 자동 착수하지 않는다.

## 2026-12-18 2단계-11 직원 보고 카드 통합·순서 저장 — 구현·테스트 작성, 실행 대기

- EmployeeReport의 기존6개 영역을 하나의 emp-result-grid/ExpandableVisual로 통합. 보이는 카드 기준 위·아래 버튼/손잡이 native drag, 기본 순서 복원. localStorage에는 고정ID6개의 순서만 저장하고 잘못된 값·접근 차단 시 기본/메모리 동작 유지. 확인된 계정 식별자 전달이 없어 브라우저 공용 키 사용.
- 기존 평가·관측·보수·경제성 표시/자료 구분·원천·산식 보존. 저장 평가에는 APPRAISAL_READ와 자료 존재 조건을 함께 적용. 챗봇 대화 및 AnalysisResult 이후의 모든 렌더러·ExpandableVisual 코드는 변경 전과 동일함을 소스로 대조.
- 신규 동작8개/레이아웃1개 테스트 작성, 기존 직원보고 테스트 hook fixture 보완. 사용자 요청으로 테스트/Vite/WAR 빌드·실제 브라우저는 전부 NOT TESTED. diff 공백 검사와 소스 범위 대조만 수행. Java/Python/Oracle/서버/라이브러리/commit·push 변경 없음.
- 백업 `.runtime/employee-card-order-before-20261218-150726`. 다음은 사용자 측 관련 테스트·Vite 빌드 검증이며 자동 실행하지 않는다. [체크포인트](ERPModuleV2/stage-employee-card-order-2026-12-18/CHECKPOINT.md).

## 2026-12-17 배포 1단계 — 최신 WAR 준비·내부 검증 PASS, 미배포

- `gradlew bootWar`의 기존 React 빌드·동기화 포함 절차 PASS. 새 분리 WAR `.runtime/chatbot-date-layout-prepared-5c11dcf2fbd644e68ce22580cd3afa98/ERPModuleV2.war`, SHA-256 `4D3AA253D5973CEAF7901A565C111A17FD5A7510B9A5E380D9D2A15C5ECC8592`, 63,754,084 bytes. 생성2026-12-17 13:38:22 KST.
- Java 기본 기준일/명시 날짜 인가/기존 latestAsOf 및 React 최신 JS·CSS·HTML 포함·CRC·컴파일 class 일치 PASS. 8088/8089 실행 WAR 해시와 PID·시각 유지,8000/8001 유지. 기존 배포 기록·소스·Oracle·권한·V1 변경·재시작·commit·push 없음. 실제 배포/브라우저 검증은 하지 않음. [상세 기록](ERPModuleV2/stage-chatbot-date-layout-2026-12-17/CHECKPOINT.md).

## 2026-12-17 챗봇 기준일·레이아웃 수정 — 소스·비영속 회귀 완료, 미배포

- 화면 asOf가 Java 이후 전달되지 않던 경로를 선택적 defaultAsOf로 보완했다. 명시 날짜는 해당 날짜의 서버 권한·기존 chart·응답에 일치시킨다. 상대 날짜용 businessDate/기존 세션·데이터셋·감사·SSE 경계 유지. 날짜만 입력은 기존 날짜 확인 대기에서만 보완, 종료 뒤 재실행 금지. 기존 latestAsOf 운영 코드 그대로.
- 8088/8089 WAR CSS 버전 차이 확인. 챗봇 최대1280px/반응형 폭, JSX 공백 보존 제거·텍스트 줄바꿈 유지·메시지 비확장. EMP3 외부 화면 수정 없음.
- Java100/연구Python116/ERP Python14/React전체158+추가9 PASS, FAIL/SKIP0. React build PASS. 기존 latestAsOf 미반영 테스트 fixture만 SELECT1회 허용/추가 DB접근 금지로 정정했다.
- 서버·Oracle·권한 변경/commit·push 없음. 실제 새 코드의 HTTP·Oracle·브라우저 레이아웃은 NOT TESTED. Python 선택적 계약 반영 후 Java 분리 배포가 필요하며 이번에는 배포하지 않았다. [근거·변경·제한](ERPModuleV2/stage-chatbot-date-layout-2026-12-17/CHECKPOINT.md).

## 2026-12-17 1단계 응답 계약·실제 직원 조회 검증 완료 — 운영 수정 불필요

- 현재 Java 연결은8000. 실제8000/8001의 COUNT/LIST/REPORT/목록형UNSUPPORTED 8응답을 비교해 계약 일치 확인. LIST·REPORT 및 intent=EMP_LIST인UNSUPPORTED에는 employee_query 문자열이 있고,COUNT에는 없어도 정상이다(erp_interpret.py97~98/EmpCountChatbot.java512~518).8000 worker는12월16일15:12 갱신 후 실행 중.12월15일 필드누락은 현재재현되지 않으며 당시정확한코드·메모리원인은현재증거로확정하지 않는다.
- 기존 Python 어댑터25 PASS/Java 챗봇44 PASS,FAIL/ERROR/SKIP0. 새테스트·운영소스수정·React/WAR빌드·서버재시작없음. 실제8088 기존계정로그인후 같은대화에서COUNT1명→SALES직원명단1명(김민수/SYN-E00031)→코드 자연어상세보고→목록FTE UNSUPPORTED안내 PASS. 기준일2025-12-31/합성자료,기존결과카드3개유지.
- 기존권한·감사·세션·SSE코드그대로.실제일반계정거부·SSE회수·감사행별대조는이번에미실행,자동회귀와구분.8088 PID27436/8089 PID30176/8000 PID30504/8001 PID17872 유지.Oracle업무·스키마·계정·권한변경/V1접근/commit·push/하위에이전트·백그라운드작업없음. [체크포인트](ERPModuleV2/stage-chatbot-contract-2026-12-17/CHECKPOINT.md).1단계종료,기본날짜·인원기준개선은승인전착수안함.

## 2026-12-16 간결 대화·그래프/표 확대 UI — 실제 8088 완료

- 실제 영업부 성과 분석해 줘→작은4카드/2열그래프/분기표/요약·접힌원본표 확인 PASS. 데스크톱1600x1000에서그래프각704px폭/같은y좌표,미리보기최대310px. 목표실적·추세·분기표 확대/닫기 및 동일 데이터 비교 PASS,닫으면원래대화·초점복귀.긴설명은기존B형도움말에서그대로열림.
-390x844 폭에서1열그래프,문서폭375px로가로넘침없음.입력창top773.39/bottom834.72로viewport안에유지,전송가능.모바일폭확대창375px/문서390px,그래프내부스크롤로큰축·숫자확인/닫기정상.물리휴대폰터치는미검증.기존COUNT영업부직접소속1명/2025-12-31 PASS,COUNT이후성과질문에서도두결과카드모두유지.
- 실제기본/막대모달/추세모달/표모달/좁은화면스크린샷확인,임시viewport복원. React30 PASS/React·WAR build PASS.8088 PID27436/새stderr0bytes,8089 PID30176/8000 PID30504/8001 PID17872유지. Python/Java·권한·감사·SSE·집계·Oracle업무데이터/V1변경·commit·push없음. [완료기록](ERPModuleV2/stage-chatbot-compact-ui-2026-12-16/CHECKPOINT.md).이번UI범위완료후종료.

## 2026-12-16 간결 대화·그래프/표 확대 UI — 배포 완료, 실제 검증 대기

- 참고 이미지는 대화에서 확인되지 않아 사용자가 적은 요구사항 기준으로 진행. 긴 설명은 기존 Explanation B형 도움말로 이동, 새 대화·기존 대화 이력 재사용. 신규 최근 질문 저장 기능 없음. 작은 성과 카드/나란한2그래프/높이제한 미리보기/클릭·키보드 확대 Modal/간결 분기표 및 원본표 확대를 추가. 확대는 같은 children을 사용하고 재조회하지 않는다.
- 패널 높이를 viewport내로 제한,이력만스크롤/하단입력·전송영역분리,대화말풍선과모바일1열그래프 적용.기존조직도·EMP3부모 CSS/Java/Python/권한·감사·SSE/계산식 변경없음.React30 PASS(챗봇25+공통도움말5),React/WAR build PASS.
-8088 PID25364 정상종료→27436/시작2026-12-16T07:12:58.8077080Z,분리WAR .runtime/chatbot-layout-6bfc411e391347f59db55f33aee63bf8/ERPModuleV2.war(hash4EDEA31A40A14292CF7D9DDE653815DB15B307187717DE190D8C1AD82571530B),login200.8089 PID30176/8000 PID30504/8001 PID17872유지.그래프·표확대/닫기/좁은화면/COUNT실제검증은재로그인후수행예정,완료아님.기존미커밋·원본WAR보존/commit·push없음. [체크포인트](ERPModuleV2/stage-chatbot-compact-ui-2026-12-16/CHECKPOINT.md).

## 2026-12-16 그래프 중심 챗봇 보고서 — 실제 8088 검증 완료

- 사용자 로그인 후 `영업부 성과 분석해 줘` 실제 조회 PASS. 영업(가상)/SALES·2025년 제목·기간→핵심 카드→목표/실적8막대→4분기 실적추세→한국어 요약→접힌 원본표 순서 확인. 원본표 기본숨김/펼치기/재접기 PASS,결과와 입력 영역의 독립스크롤/패널1536px 유지. 카드·막대·추세·요약 스크린샷 확인,임시viewport복원.
- 실제 카드:합성 승인 성과가치2,317,456,143.88 KRW(하위포함),최근직접소속 목표284/실적314.37/기존산식점수110.69.추세459.59→270.73→400.53→314.37은동일지표관측실적만표시.한국어요약은최근실적이목표를상회했다고설명.금액·평가범위혼합없음,원본표세부값보존.
- React24 PASS/React·WAR build PASS,새Java/Python로직·권한·집계·산식변경없음.기존Java115 PASS재사용.실제데이터부족시나리오는자동테스트PASS이며실DB조작재현은하지않음.8088 PID25364/새stderr0bytes,8089 PID30176/8000 PID30504/8001 PID17872 유지.업무DB/권한/V1변경·commit·push없음. [완료 기록](ERPModuleV2/stage-chatbot-performance-graphs-2026-12-16/CHECKPOINT.md).이번단계종료.

## 2026-12-16 그래프 중심 챗봇 결과 — 구현·분리 배포 완료, 브라우저 로그인 대기

- EmpCountChatbot.jsx/전용CSS/기존렌더테스트만 수정. 결과 순서: 조직·기간→핵심수치4카드→목표/실적막대→동일원천 관측 실적추세→한국어수치요약→접힌원본표·근거. 기존 EMP3의 react-bootstrap ProgressBar 재사용,추세는 가벼운 SVG,새의존성 없음. 지표13.1 부서목표달성의 관측값만 비교,결측/추정/중복은 제외. 지표·모델버전·대상이 다르면 추세보류. 금액과 평가값을 같은그래프에 혼합하지 않음.
- React24 PASS/FAIL0,React/WAR build PASS. Java/Python/권한/Oracle계산·데이터 변경 없음. 성과 응답의 표시용 크기/소수자리/비교문장만 작성,기존 원본표 그대로 접힘. 성과 결과 도착 시 보고서 시작으로 스크롤해 원본표 끝부터 보이는 현상 방지.
-8088 PID2080 정상종료→25364,분리WAR .runtime/chatbot-layout-582792863b984e76b80d710e467dc8ec/ERPModuleV2.war(hashD9770AD70EFE0FB1BE5002D0CDB41CCC9BAFB5A940864CC91573A4815602AAA1),시작2026-12-16T06:49:35.3536290Z/login200.8089 PID30176/8000 PID30504/8001 PID17872유지. 실제그래프·스크린샷은 사용자재로그인대기 NOT TESTED,완료아님.기존미커밋보존/commit·push없음. [체크포인트](ERPModuleV2/stage-chatbot-performance-graphs-2026-12-16/CHECKPOINT.md).

## 2026-12-16 DEVELOPER 전체 업무 정책·실제 성과 조회 완료

- 서버에서 인증된 devil2026의 현재 Oracle 계정 ROLE=DEVELOPER를 읽기 전용으로 재확인했다. EMP3 평가·보수·원가·관리 메뉴 표시 및 실제 성과 조회 성공, APPRAISAL_READ 부족 문제 해소. USER/OPERATOR는 기존 grant·기간·조직·필드 제한 유지(자동 보안 회귀 PASS, 실계정 권한 변경 없음). CHATBOT_USE는 별도 사용 권한으로 유지했다.
- 실제 브라우저 4개 질문 모두 PASS: 영업부 성과 분석해 줘 / 영업 성과 보여줘 / SALES 성과 분석 / 2025년 영업부 성과 분석해 줘. SALES·2025-01-01 이상~2026-01-01 미만, 합성 승인 업무 성과 가치 2,317,456,143.88 KRW(하위 조직 프로젝트 포함, 실제 매출 아님). 직접 소속 MANAGER v1의 분기별 목표/실적: Q1 465/459.59282762, Q2 259/270.72588008, Q3 420/400.53318857, Q4 284/314.36941222. 임시 평균66.98/67.99/74.55/72.32점, 결측·추정 구분 및 근거 펼치기 확인.
- 기존 COUNT 실제 PASS: 영업부 직접 주 소속1명/2025-12-31/합성자료. 감사 SELECT 대조 PASS: 성과4요청 각457행+COUNT7행=1,835행, EMP3/READ/SUCCESS/actor devil2026 및 각 request ID 일치. 감사 원자성 장애 주입·일반 실계정 로그인 회귀·SSE 지연 정밀 측정은 NOT TESTED.
- Java115 PASS, WAR build PASS, 브라우저 로그인·EMP3·성과·COUNT PASS. 8088 PID2080 정상/새 stderr0bytes,8089 PID30176/8000 PID30504/8001 PID17872 유지. 업무·스키마·계정·권한 DML 없음, 기존 필수 감사 INSERT만 발생. 소스2개/테스트3개·문서 및 runtime 분리배포/감사조회 도구 기록, commit·push 없음. [완료 체크포인트](ERPModuleV2/stage-developer-business-access-2026-12-16/CHECKPOINT.md). 추가 개발 없이 종료.

## 2026-12-16 DEVELOPER 전체 업무 정책 적용 — 자동 검증 PASS, 실제 로그인 대기

- 최신 사용자 지시로 기존 DEVELOPER도 EMP3 grant 필요 정책을 변경.기존 DEPT/EMP/EMP2의hasRole(DEVELOPER) 전체업무허용은재사용.EMP3는인증된ROLE_DEVELOPER와현재enabled/nonpending DB계정ROLE=DEVELOPER를모두확인한경우에만현재dataset의전체조직scope를반환,현재/미래업무capability에적용.임의권한코드DB삽입·grant추가없음.일반계정은기존grant/조직/기간/필드검사유지,업무데이터시간필터·계산·검증도유지.CHATBOT_USE는별도사용권한으로그대로유지.
- LatestPermissionFilter의현재DB재검증대상에DEVELOPER추가하여강등·비활성·DB조회실패시과거역할로업무접근하지못하게했다.기존CSRF/감사/SSE설정변경없음.
- 관련Java115 PASS/FAIL0(정책8/EMP3관리20/계정권한7/챗봇권한20,추가필터2/챗봇44/보고서14).기존정책테스트는현재DB역할미확인경우로이름만정정,새테스트로실제DB확인DEVELOPER 전체조직/기간/권한·강등·오래된역할차단검증.별도WAR build PASS.
-8088 PID3064 정상종료→2080/시작2026-12-16T06:27:51.6685020Z,분리WAR .runtime/chatbot-layout-8af7a0f841184e35bce81b550f62f4a9/ERPModuleV2.war(hashBC2E6818327E0173D3EC6B80A0DF7F50271D2DB2C774F83D9D332615FC878080),login200.8089 PID30176/8000 PID30504/8001 PID17872유지.실제성과·COUNT·감사확인은사용자재로그인대기NOT TESTED.기존미커밋보존/Oracle업무·스키마·계정·권한DML없음/commit·push없음. [체크포인트](ERPModuleV2/stage-developer-business-access-2026-12-16/CHECKPOINT.md).

## 2026-12-16 부서 성과 브라우저 검증 — 기존 평가 권한 부족으로 미완료

- devil2026 직접 로그인 및 EMP3 조직도23노드 표시 정상. 실제 영업부 성과 분석 요청은 PythonHTTP200 후 보안무효화. 기존서버context(2025-01-01~2026-01-01) capabilities는HR_PROFILE_READ만이며APPRAISAL_READ 없음.성과API의기존평가권한검사를유지해차단됐고수치를노출하지않았다.권한추가/우회없음,동일권한의나머지3표현은반복차단조회하지않고PythonHTTP PASS만유지.
- COUNT 실제회귀 PASS:2025-12-31 기준 영업부 직접 소속 직원 수 알려줘→영업(가상)1명/직접주소속/합성자료.확대화면도1600x1000에서패널1536x904/대화폭1470.67/입력폭1470.67 실측,body1160/조직도850px유지.확대전패널1096px 대비440px증가,스크린샷확인.임시viewport복원.
- 완료기준인실제성과수치표시는미충족.해당기간·조직APPRAISAL_READ가이미있는승인계정검증이필요하다.현계정의보수/원가권한도없어금액결과미검증.자동Python113/Java78/React23 PASS와실제COUNT/화면PASS를성과완료로혼동하지않는다.서버/Oracle/권한·감사정책변경·commit·push없이이단계종료.

## 2026-12-16 자연어 부서 성과 연결 — 소스·자동/HTTP PASS, 실제 로그인 대기

- 기존 조직 후보만 이용한 영업/영업부/영업(가상)/SALES 별칭 및 DEPT_PERFORMANCE 최소 계약 추가.충돌 시 선택 보류,기존 COUNT 유지.기간 없으면 기존 Java 기준일 연초~기준일 다음날 기본을 표시,명시2025년은2025-01-01~2026-01-01미만.
- Emp3EmployeeReport가 기존 Emp3Analysis/EvaluationService 결과를 조직별로 필터해 최대6개 동일 종류 평가 기간의 목표·실적·기존 적용 점수를 반환.보수/원가/평가/인사 동일범위 조건이 모두 있을 때만 기존 Insights.manpower 조직 성과 가치 재사용.계산식 변경 없음.자료 없음/임시 평가/합성 성과와 실제 매출 구분,세부근거 details 표시.
- Python113 PASS,Java78 PASS(챗봇44/보고서14/권한20),React23 PASS,React/WAR build PASS.실제 PythonHTTP 지정4질문 모두DEPT_PERFORMANCE/SALES/READY,2025년기간 일치.8000 정상Stop/Start로 최신반영(listener30504/launcher28864),8001 PID17872 유지.
-8088 PID34000 정상 종료 후 실행 파일과 분리된 새WAR FEE8DDF9…로PID3064/15:13:14 기동,login200.8089 PID30176 유지.기존WAR 보존,새 실행파일 덮어쓰기 없음.브라우저 성과수치·권한 확인·확대화면은 사용자 재로그인 대기 NOT TESTED.계정·권한·Oracle업무/스키마 변경·commit·push 없음. [체크포인트](ERPModuleV2/stage-department-performance-2026-12-16/CHECKPOINT.md).

## 2026-12-16 챗봇 확대 실제 적용 진행 — 새 JVM 시작 자동 검토 차단으로 대기

- 사용자 직접 로그인 후1600x1000 실제 변경 전 측정:챗봇1096px/대화1030.67px,body1160px/조직도850px.스크린샷 확인. 기존 실행 WAR에 확대 CSS 미포함 확인.
- React build/Gradle bootWar(-x buildReact) PASS,확대 CSS static 동기화. 새 WAR를 .runtime/chatbot-layout-516bf45d056e46758fdc768e1c853ed0/ERPModuleV2.war에 분리 보존(hashA0509B69DAA2772CB8B7B321D6CFF51ACE488B60C082621F3F0901BB6E24B674).실행 중이던 분리WAR4D56BEFD…그대로 보존.
- PID35508 신원/경로/run ID/UTC 시작시각/기존 파일 hash 재검증 후 정상 stop 신호로 종료 PASS,8088 해제. 강제 종료 없음. 이후 새 JVM 시작 도구 호출이 자동 승인 검토에서 blocked by policy로 실행 전 거부됐다. 현재8088 미실행,8089 PID30176/8000 PID31192/8001 PID17872 유지.
- 우회/재시도 없이 수동 실행용 .runtime/Start-ChatbotLayout.ps1 준비(파싱오류0).사용자 로컬 실행 필요. .runtime/chatbot-layout-pending.json에 준비 경로·해시 기록.실제 확대후/로그인·기능 회귀는 아직 NOT TESTED,완료 아님.Oracle/계정·권한/Java·Python 처리 로직 변경·commit·push 없음.

## 2026-12-16 8088 로그인·EMP3·챗봇 복구 실제 확인 PASS

- 사용자 직접 로그인 후 devil2026 메인 진입 PASS.EMP3 조직도23노드/기준일2025-12-31 표시 PASS. 기존 권한 그대로 챗봇 초기화 후 지정3대화 실행: 조회 동작 확인→기준일 확인→영업(가상) 직접 주 소속1명 COUNT 결과 PASS,이전 대화 유지. 조직도 SALES 직접1명/하위 포함20명과 구분하여 일치 확인.
- 새8088 PID35508/별도 WAR4D56BEFD…유지,Python 실제 통신3회 internal_status200/errorNONE,elapsed208/37/80ms(내부 Python 구간만). 새 stderr0bytes로 종료 이전 클래스 로딩 오류 재발 없음.8089 PID30176/8000 PID31192/8001 PID17872 유지.
- 기존 로그인·조회 필수 감사 경로는 유지했으나 Oracle 감사행 ID/건수 별도 조회는 하지 않아 NOT TESTED. 실제 SQL 추적/권한 회수·감사 장애/SSE 정밀 검증은 미실행. 계정·권한·업무 데이터 변경 없이 기존 정책으로 브라우저 조회했다. 소스 변경·commit·push 없음.
- 주의: 새 별도 배포 경로는 기존 Get-ManagedProcess의 고정 build/libs 경로와 달라 기존 start/stop 자동 관리 호환성은 미해결이다. .runtime/8088-recovery-process.json의 WarPath/RuntimeDirectory/run ID/시각을 보존하고 일반 stop.bat 임의 사용 금지. 이번 복구 검증 종료.

## 2026-12-16 8088 JVM 복구·최신 WAR 시작 PASS — 로그인 확인 대기

- 명시 승인에 따라 PID33624의 신원/실행 작업/감시 스레드 소실/양쪽 WAR 보존 재확인 후 해당 Process handle만 종료,8088 해제 확인. 다른 서비스 조작 없음.
- 새 PID35508,RunId a6445861a55f438bad1ac546d28663bd,별도 .runtime/recovery-8088-a6445861a55f438bad1ac546d28663bd/ERPModuleV2.war(hash4D56BEFD…)로14:40:01 시작/14:40:13 Tomcat8088 시작. GET login200/CSRF 필드 있음. 기존·최신 빌드 WAR 모두 보존,실행 아카이브 덮어쓰기 없음.
- process.json 및8088-recovery-process.json에 별도 WarPath/RuntimeDirectory/시작시각 기록. 기존 공통 신원 함수는 표준 build/libs 경로를 고정 검사하므로 이 분리 배포에 대한 기존 stop/start 자동 사용은 금지(현재 소스 수정 없음). 다음 관리 시 기록된 새 경로와run ID/시각으로 신원을 검증해야 한다.
- 로그인 POST/EMP3/챗봇은 사용자 직접 로그인 대기.8089 PID30176/8000 PID31192/8001 PID17872 유지. 업무 데이터·스키마·계정·권한/소스 변경·commit·push 없음.

## 2026-12-16 챗봇 화면 확대 — 소스·자동 검증 PASS, 브라우저 미검증

- countChatbot.css만 업무 화면 소스로 수정. 공통 body max-width1160px 안에 갇힌 챗봇 패널만 데스크톱 viewport-64px로 확장하고 높이100dvh-96px/최소720px,대화 flex 스크롤·입력 영역 분리·표 가로 스크롤을 적용했다.800px 이하에서는 부모100%/자연 높이/대화55dvh로 전환한다. 다른 EMP3 컨테이너·질문 처리·권한 로직 변경 없음.
- 관련 기존20+레이아웃 계약2=22 PASS/FAIL0,React Vite 빌드 PASS(기존500KB 청크 경고). 실제 레이아웃·표/그래프·스크롤·ERP 화면 회귀 브라우저 NOT TESTED. dist만 빌드했고 static 동기화/WAR 교체/서버 조작 없음.
-8088/8089/8000/8001 유지,Oracle/Java/Python/V1/권한·감사·SSE 변경·commit·push 없음. [체크포인트](ERPModuleV2/stage-chatbot-layout-2026-12-16/CHECKPOINT.md).

## 2026-12-16 8088 종료 오류 추가 진단 — 안전 복구 경로 미확인으로 중단

- jcmd Thread.print 비파괴 진단에서 erp-local-stop 소멸,Tomcat container-0 비데몬 스레드 잔존 확인. 종료 로그의 ThrowableProxy NoClassDefFoundError가 감시 스레드를 종료시켜 정상 종료 완료를 막았다. 최초 doClose 경고를 유발한 예외는 로그 실패로 확인 불가.
- 현재 WAR 및 logback-classic ZIP 무결성 정상/ThrowableProxy 존재. 배포 당시 보존 WAR hash A42B4F5F…와 현재4D56BEFD…는 다르며 동일 logback 라이브러리 위치가55886697→55886723으로 변경됐다. 앞 단계 실행 중 WAR 덮어쓰기가 클래스 로딩 실패의 유력 원인이지만 JVM 내부 캐시와의 인과는 미확정. 실행 중 아카이브 교체를 재발 방지 대상으로 기록한다.
- 감시 스레드가 이미 종료돼 파일 신호 재전송/소스 수정만으로 현 JVM을 복구할 수 없다. 강제 종료/런타임 코드 주입/미확인 WAR 복원은 하지 않았다.8088 PID33624/8089 PID30176/8000 PID31192/8001 PID17872 유지. 최신 WAR 적용·챗봇 실제 통합 NOT TESTED. 이번 변경은 runtime 스레드 진단 파일 및 STATUS/체크포인트뿐,Oracle·소스·권한·서버 재시작·commit·push 없음. [상세](ERPModuleV2/stage-intent-null-2026-12-16/CHECKPOINT.md).

## 2026-12-16 8088 안전 적용 시도 — 정상 종료 시간 초과로 중단

- 신원 검사 PASS(PID33624),승인된 WAR(2026-12-16 14:05:28,63747484 bytes,SHA256 4D56BEFDDFC8CA19F6305A64AD6DF95147E3DE226B0B54498D54F8898A347DFB) 확인. 기존 관리 체계의 Java stop 파일 신호를 기록했으나45초 내 프로세스 종료 실패. 강제 종료/신규 서버 시작/임의 복구 없음.
- PID33624와8088 listener 유지,login HTTP200. 종료 경로 ManagedShutdown→AbstractApplicationContext.close 로그에 ClassNotFoundException:ch.qos.logback.classic.spi.ThrowableProxy 확인. 종료가 완결되지 않았으므로 HTTP200만으로 정상 상태를 확정하지 않는다. 새 WAR 실행은 미완료.
-8089 PID30176/8000 PID31192/8001 PID17872 유지. Oracle/권한/감사/업무 소스/설정 변경·commit·push 없음. runtime stop 신호 및 STATUS/체크포인트만 이번에 변경. 실패 시 중단 지시에 따라 종료. [상세](ERPModuleV2/stage-intent-null-2026-12-16/CHECKPOINT.md).

## 2026-12-16 Java 프로세스 날짜 비교 최소 수정 — 비파괴 검증 PASS

- Project.Common.ps1 Get-ManagedProcess의 JSON 시작 시각을 명시적 시간대가 있는 문자열 또는 DateTime으로 검증 후 UTC ticks로 정규화했다.100ns 정밀도 유지,잘못된 날짜/빈 값/시간대 없는 값은 거부. PID·java.exe·WAR 경로·run ID·시작 시각 검사 유지,반환 PID 일치도 확인한다.
- 신규 scripts/tests/Test-JavaProcessIdentity.ps1은 실제 CIM/종료 없이 모의 객체로 검증한다. PowerShell7.7/Windows PowerShell5.1 각각18 PASS. 실제8088 PID33624 신원 읽기 전용 확인 PASS.8089 PID30176/8000 PID31192/8001 PID17872 유지.
- 서비스 종료·재시작/Oracle/Java·Python·React·권한·감사·SSE 변경/commit·push 없음. 다음은 별도 승인 후8088 재시작 및 실제 통합 검증이다. [체크포인트](ERPModuleV2/stage-intent-null-2026-12-16/CHECKPOINT.md).

## 2026-12-16 Java 반영 준비 — WAR 빌드 PASS, 신원 검사 오류로 적용 중단

- `gradlew.bat bootWar -x buildReact -x syncReact --console=plain` PASS. 기존 React 산출물 유지, 새 WAR SHA256 4D56BEFDDFC8CA19F6305A64AD6DF95147E3DE226B0B54498D54F8898A347DFB. 기존 Python111/Java63 PASS 재사용.
- Java만 정상 종료하기 전 Get-ManagedProcess가 Process identity mismatch로 거부하여 종료 신호/재시작/배포 실행 없이 중단했다. PID33624/경로/run ID/정규화 UTC 시작시각은 일치한다. PowerShell7 ConvertFrom-Json이 CreatedUtc를 DateTime으로 변환하지만 기존 함수는 문자열과 직접 비교하여 오판한다. 이번에는 실행 관리 소스를 수정하거나 검사를 우회하지 않았다.
- 8088 PID33624 및 login HTTP200 유지,8089 PID30176/8000 PID31192/8001 PID17872 유지. 디스크 WAR만 새 빌드이며 실행 중 Java는 기존 프로세스다. 실제3단계 Java↔Python↔Oracle·인원수·감사·SSE는 NOT TESTED. Oracle 접속/감사 쓰기/계정·권한 변경/React·Python·V1 변경/commit·push 없음. 다음은 실행 관리 날짜 비교 호환성 문제 해결 승인 후 적용 재개다. [상세](ERPModuleV2/stage-intent-null-2026-12-16/CHECKPOINT.md).

## 2026-12-16 Python 최신 코드 반영·HTTP 재검증 PASS

- 표준 ERPModuleV2 FASTAPI_URL은127.0.0.1:8000임을 확인하고 기존 Analytics.ps1 Stop/Start로8000만 정상 재기동했다. listener28976→31192, launcher24216→35000, 연구 worker18324→12340.8001/8088/8089 PID는 유지했다.
- 새 worker는13:59:35 시작으로13:40 수정 이후이며 같은 연구 경로/condamin Python을 사용한다. health ready/apiVersion1. 새 대화의 지정3단계 HTTP200: CLARIFICATION_REQUIRED/TREND(동작 미입력)→CLARIFICATION_REQUIRED/EMP_COUNT/COUNT/HEADCOUNT→ANALYSIS_READY/EMP_COUNT/COUNT/HEADCOUNT/SALES/2025-12-31. 최종 null/TREND 재발 없음, PASS.
- 소스·모델·설정/Oracle/권한/감사/Java WAR/React/SSE 변경 없음. Java 전체 통합·브라우저·실제 인원수는 이번 범위 밖 NOT TESTED. STATUS/체크포인트 및 실행 관리 runtime 기록만 갱신, Git commit/push 없음.8001의 이전 코드 상태는 그대로 유지했다. [상세](ERPModuleV2/stage-intent-null-2026-12-16/CHECKPOINT.md).

## 2026-12-16 실제 통합 사전 검증 — 실행 중 Python 계약 불일치로 중단

- 8088 PID33624/8089 PID30176, Python8000 PID28976/8001 PID17872 확인. Python 기록 PID24216/20864는 각 listener의 부모 launcher와 일치하며 포트 충돌 없음. 두 Python health는 ready/apiVersion1.
- 실제 HTTP 해석 API에서 지정3대화의 누적 입력을 각 포트에 전송(총6회). 양쪽 모두 첫째 CLARIFICATION_REQUIRED/TREND, 둘째 CLARIFICATION_REQUIRED/TREND/COUNT/HEADCOUNT, 셋째 ANALYSIS_READY/TREND/COUNT/HEADCOUNT/SALES/2025-12-31. 기대 EMP_COUNT와 달라 FAIL. 내부 intent_candidate는 HTTP의 intent로 확인했다.
- 연구 worker PID18324(8000)/20436(8001)는 각각 오늘10:20/12월14일16:14 시작으로 오늘13:40 소스 수정 이전이다. 8088 WAR도12월15일 빌드로 최신 Java 수정 미포함. 실행 환경이 수정 결과를 반영하지 못했으며 설정 변경·재시작 없이 지시된 장애 중단 조건을 적용했다.
- 실제 Java↔Python 전체 통합·브라우저·Oracle 인원 조회·감사·실제 권한 회수/SSE는 NOT TESTED. 기존 Python111/Java63 PASS 및 과거 보안 검증은 재사용 근거이며 이번 실통합 PASS가 아니다. Oracle 접속/감사 INSERT/권한 변경/서버 조작/소스 변경/Git stage·commit·push 없음. 이번 변경은 STATUS와 해당 체크포인트 기록뿐이다.
- 다음은 별도 승인된 안전한 실행 코드 갱신 후 동일 대화 재검증이다. 자동 재시작·포트 변경·권한 부여·후속 기능 개발은 하지 않는다. [상세](ERPModuleV2/stage-intent-null-2026-12-16/CHECKPOINT.md).

## 2026-12-16 intent 누락 수정 1단계 — 소스·비접속 회귀 완료, 서버 미적용

- 지정3대화 재현: 분류기 없음은 ANALYSIS_READY/intent=null, 저장 모델은 초반 TREND 예측이 남아 ANALYSIS_READY/intent=TREND. 슬롯/legacy 의도 규칙 차이·COUNT 의도 병합 누락·READY의 의도 검사 누락을 확인했다.
- 연구 nlu.py/dialogue.py에서 명시 직원 대상 COUNT/LIST 및 사용자 확인 COUNT 근거만 의도로 연결하고 후속 날짜에도 보존한다. 근거 없는 EMP_COUNT 기본값 없음. 기타 슬롯 완성 후 의도 없으면 보류. ERP EmpCountChatbot은 null/빈 intent READY를502 계약 오류로 거부하고 업무 미지원과 구분한다. erp_interpret.py/React/기존 인가·감사·SSE·계산은 수정하지 않았다.
- Python111 PASS, Java63 PASS(챗봇43 최종/권한20 유효 PASS 재사용), FAIL/ERROR/SKIP0. 회귀는 기존 Python2개/Java2개 추가. 지정3단계→의도 EMP_COUNT 보존·Java COUNT_RESULT(합성77)/최종에만 조회, 무명시 COUNT 방지, 실제 미지원/FTE·권한·조직/기간/직원 보존 포함.
- Oracle 접속/실감사/데이터·권한 변경, 서버/브라우저/WAR 적용·재학습·holdout 예측 재평가·V1 변경·Git stage/commit/push 없음. 기존 미커밋·미추적·백업 보존. 서버 전체 통합/실브라우저 NOT TESTED, 기존8000 계약 차이는 미해결. [체크포인트](ERPModuleV2/stage-intent-null-2026-12-16/CHECKPOINT.md).
- 이번 단계 종료. 사용자 승인 전 부분 검색/연속 조건 기능·서버 적용에 착수하지 않는다.

## 2026-12-15 CHATBOT_USE 적용·실계정 검증·원상복원 완료 — 기존8000 명단 계약 문제 잔존

- 013 적용·COMMIT: CHATBOT_USE ID301 신규1행, 기존12개 마스터/9개 계정 연결 보존. React/WAR 빌드 및 관련 Java99 PASS, 이전 관련 React97 PASS 재사용. 새8088 PID33624 정상 유지,8089/8000/8001 그대로.
- 승인된 devil2026(ID1)/test1204(ID6) 각각 부여→회수→재부여→최종 회수 완료. 실제 관리자 UI, 무권한 버튼 숨김, 로그인 유지 권한 반영, 회수 후 대화/결과 삭제, 재부여 시 빈 대화 PASS. 최종 Oracle CHATBOT_USE 연결0건, 기존 연결9행 ID/계정/권한 기준과 일치. EMP3 grant·역할·기간 권한은 변경하지 않았다.
- 실제 질문 PASS: DEVELOPER 영업 가상 팀1 직원 수10명, OPERATOR 회계재무(가상) 직원 수6명(2025-12-31). OPERATOR 조직 범위1개 유지, DEVELOPER 최종 회수 후 조직도110% 유지. 회수 OPERATOR 직접 GET emp-count HTTP403, 익명 POST emp-count/reset HTTP401. reset 역할별 POST는 Mock PASS, OPERATOR reset 직접 GET 실제 결과는 도구 중단으로 NOT TESTED.
- 감사1388→1436(+48), 그중 권한 변경8건(actor1/target1·6/모두SUCCESS)과 실제 부여·회수 결과 대조. 기존 ID<=1388의1388건 존재 유지, 기존 감사 수정·삭제 없음. 상세8개 ID/구성/제한은 [체크포인트 최종 결과](ERPModuleV2/stage-chatbot-use-2026-12-15/CHECKPOINT.md).
- 남은 문제: 기존8000은 EMP_LIST/UNSUPPORTED 응답에서 employee_query를 누락하며8001은 정상 계약. 명단/상세 전체 정상 완료로 표시하지 않는다. 이번8000 재시작·연결 설정 변경·Java 검증 완화·연구 변경 없음. 실제 통계 조작/픽셀 스크롤 정밀 대조·SSE 순수 지연·감사 장애/동시 경합은 미검증이다.
- Git main/HEAD64296d7, staged/commit/push 없음. 기존 미커밋/미추적/백업·V1 보존. 이번 단계 종료. 별도 승인 없이8000 조치나 후속 개발을 시작하지 않는다. 아래 로그인 대기/진행 기록은 당시 기록으로 보존한다.

## 2026-12-15 CHATBOT_USE 실제 적용 — DB·8088 배포 완료, OPERATOR 로그인 대기

- 사용자 승인 범위에서 013만 적용·COMMIT: CHATBOT_USE ID301 신규1행, 기존201~212 마스터12행 및 계정 연결9행 보존, 자동 부여0건. 실제 IDENTITY/UNIQUE 전제 확인. 기존 백업 ERPMODULEV2_SCOTT_20261215_150119.DMP 완료는 사용자 기록 참조, 012 재적용/백업 반복 없음.
- React·별도 WAR 빌드 PASS, 관련 Java99 PASS/FAIL0/ERROR0/SKIP0. 실행 중 WAR 보존 후 실제8088 PID9780 신원·정상 종료 스레드 확인→정상 종료→새 WAR 적용. 새8088 PID33624/RunId e18cf6ee557a403f8e495969b18bbe02 ready 및 login HTTP200. 오래된 process.json PID28724는 종료하지 않고 새 정상 프로세스 기록으로 갱신했다. 기존8089/8000/8001 유지.
- 실제 익명 emp-count/reset 요청(유효 CSRF 포함) HTTP401. 사용자 추가 승인 대상은 devil2026(ID1)/test1204(ID6)의 CHATBOT_USE만 부여·회수·재부여 검증 후 최초 권한 없음으로 복원. 아직 실계정 변경0건이며 현재 Edge의 새8088 직접 로그인 대기 중이다.
- 다음 미완료: 관리자 화면/무권한 차단·계정별 사용·회수/재부여·SSE·상태 유지·감사 대조와 원상복원. 상세/미검증은 [체크포인트 실제 적용 단계](ERPModuleV2/stage-chatbot-use-2026-12-15/CHECKPOINT.md). 최종 전체 검증 완료로 표시하지 않는다. Oracle 업무 데이터·기존 권한·감사 삭제/V1/연구/설정 비밀/Git commit·push 변경 없음.
- 후속: devil2026 로그인 후 무권한 버튼 숨김/독립 관리 영역/승인된 ID1 사용 권한 저장/기존 EMP3 탭의 재로그인 없는 버튼 반영 PASS. 현재 ID1은 검증 중 부여 상태이며 ID6은 아직 없음. Brave에서 test1204 직접 로그인 대기. 두 계정의 회수·재부여 및 최초 상태 복원은 미완료다.
- 실제 질문에서 기존8000 해석 계약 차이를 확인: 직원 명단은 EMP_LIST/UNSUPPORTED이며 employee_query 누락, 8001은 동일 입력에 정상 EMP_LIST/ANALYSIS_READY 계약. 직원 명단 실제 실행은 FAIL로 기록하며 Python 재시작/연구 변경/Java 계약 완화는 하지 않았다. 기존 `직원 수` 표현의8000 해석은 정상이며 다음 UI 검증에 사용한다.

## 2026-12-15 CHATBOT_USE 통합 구현 — 소스·비접속 검증 완료, Oracle/서버 미적용

- CHATBOT_USE를 기존 PERMISSIONS/ACCOUNT_PERMISSION에 분리 관리하는 GET/PUT /api/admin/accounts/{id}/chatbot-permission 구현. 최신 활성·승인 DEVELOPER가 자기 자신/다른 DEVELOPER/OPERATOR를 관리하며 USER 불가, DEVELOPER 사용 자동 허용 없음, 유효기간 없음. 기존 12개 replace는 해당 코드만 변경하여 CHATBOT_USE를 보존한다. 강등 시 엄격 감사와 함께 회수하며 승급으로 복원하지 않는다.
- /api/chatbot/** Security 필터 + Controller 직접 호출/질문 시작/reset/결과 직전 최신 DB 사용 권한 검사. 기존 EMP3 조직·기간·정보별 인가·조회 감사 유지. 계정 잠금·revision/UUID 요청 영수증·단일 트랜잭션 권한/감사·AFTER_COMMIT 세션 무효화와 기존 permissions-changed SSE 재사용. 기존 AuditStore/EMP3 전용 감사 상세 테이블 의미 변경 없음.
- 관리자 화면에 독립 챗봇 권한 영역 추가. auth/me의 chatbotAllowed/chatbotRevision으로 역할과 함께 표시. 회수·연결 재검사 시 챗봇만 제거하고 abort/늦은 응답 폐기. EMP3 부모/조직도/참조/평가 key·상태 유지. SSE 누락/권한 revision 변경/사용 권한 DB 장애도 CHATBOT_ACCESS_INVALIDATED 응답으로 과거 카드 제거. 일반 질문 이력/COUNT/FTE 계약 보존.
- 미적용 db/migrations/013_chatbot_use.sql: 소스 IDENTITY 기준, 실제 생성 규칙·UNIQUE·기존201~212 사전 검사 후 ID 생략 삽입, 기존 행 보호/중복 실행/전후 대조/수동 복구 안내. 새 테이블·컬럼/계정 자동 부여 없음. 실제 Oracle 스키마 확인·실행 없음.
- 최종 Java161 PASS/FAIL0/ERROR0/SKIP0(관련20+41 최종 재검증·기존100 유효 PASS 재사용), React97 PASS/FAIL0/SKIP0(마지막 authState 관련25 재검증 포함). 실제 Security/Controller/트랜잭션 proxy+모의 저장소, 모의 JDBC 단일 연결 commit/rollback, 역할/직접 URL/reset/중복·충돌/감사 실패/회계부 제한/회수·재부여/기존12개·EMP3·SSE/카드 회귀 포함. git diff --check PASS.
- NOT TESTED: Oracle 실제 스키마·마이그레이션·잠금/JPA-JDBC 실제 참여·감사 집계 실행 계획·실브라우저 SSE·픽셀 스크롤/도움말/가중치 조작·실계정. 최종 검사 직후 commit/HTTP 전송 경쟁까지 절대 무지연 차단을 주장하지 않는다.
- 기존 EMP3 grant 관리 미커밋 및 CSV/백업/검토 사본 보존. V1/연구/업무 데이터·계산식 변경, Oracle 접속·실감사 쓰기, 서버/포트 조작·WAR 배포, git stage/commit/push 없음. HEAD64296d7 유지. 상세 변경 파일/API/검증/위험: [체크포인트](ERPModuleV2/stage-chatbot-use-2026-12-15/CHECKPOINT.md).
- 다음은 별도 승인 후 실제 스키마/백업 확인·SQL 적용·서버 적용·실계정 부여/회수·감사/SSE/동시성·브라우저 검증. 이번 소스·Mock 단계에서 종료한다.

## 2026-12-15 EMP3 권한 관리 2차 — 소스·Oracle 비접속 Mock 검증 완료, 미적용

- 확정 정책 반영: Emp3Policy의 DEVELOPER 업무 자동 허용 제거. 관리자 판단은 별도 Emp3GrantAdminPolicy이며 최신 활성·승인 DEVELOPER가 자기 자신/OPERATOR만 관리한다. 기존 12개 권한 API·테이블은 유지한다. 신규 /api/admin/emp3/grant-options 및 계정별 emp3-grants GET/POST/revoke POST, HR_PROFILE_READ/ORG만 변경. 다른 capability/SELF/ASSIGNED 목록·자료는 보존한다.
- 기존 계정 ID 정렬 잠금 후 자격 재확인, 목록 revision/동일 의미 중복/요청 ID 재전송 처리. UUID·조직·기간·필수 사유를 검증하고 정확한 grant 스냅샷만 회수한다. grant와 기본/상세 감사는 같은 JdbcTemplate·호출자 트랜잭션이며 감사 오류는 rollback한다. 기존 AuditStore.append REQUIRES_NEW/AuditTrail 의미는 변경하지 않았다.
- 미적용 SQL db/migrations/012_emp3_grant_audit.sql에 신규 ERP_EMP3_GRANT_AUDIT와 기존 ERP_AUDIT_LOG PK 연결/요청 UNIQUE/전후 JSON·사유·시각 정의. 기존 감사 SUMMARY·테이블/시퀀스 변경 없음. Oracle 접속·DDL/DML 없음. 상세 구조 미적용 상태의 실사용/Oracle 원자성 검증 완료를 주장하지 않는다.
- 기존 관리자 화면에 EMP3 전용 영역을 연결했다. 업무 context 없이 dataset/조직 선택, 부여·정확 회수·409/오류·재조회. commit 후 기존 emp3-changed로 최초 부여 사용자도 갱신, scope 없는 재연결 상태 재조회, 기존 화면·챗봇 삭제/늦은 응답 방지 재사용. SSE 실패는 확정 DB 변경을 취소하지 않는다.
- 최종 관련 Java122 PASS/FAIL0/ERROR0/SKIP0(신규23 재검증 + 영향 없는 기존99 PASS 재사용), React50 PASS/FAIL0/SKIP0. 실제 SecurityFilter/Controller/Service/트랜잭션 proxy+모의 저장소, 단일 JDBC 연결 commit/rollback(모의 Connection), 기존 12개 관리자·인가 및 챗봇/감사 회귀 포함. 중간 fixture 격리/rollback-only/JDBC 메타데이터 실패는 원인 확인 후 수정했다. 상세 파일·명령·보안/제한은 [체크포인트](ERPModuleV2/stage-emp3-grant-admin-2026-12-15/CHECKPOINT.md).
- NOT TESTED: 실제 Oracle 마이그레이션/잠금/영속 grant·감사/JPA와 JDBC 실제 연결·실브라우저/실제 SSE·운영 적용. 기존8088/8089/8000/8001 조작·WAR/React 정적 자원 갱신·V1/연구/계산식 변경·학습·git add/commit/push 없음. 기존 CSV·백업·미추적 보존, HEAD64296d7 유지.
- 다음은 별도 승인 후 Oracle 스키마 사전 확인·신규 상세 테이블 영향/복구 검토, 이후 승인된 마이그레이션·서버 적용·실계정 부여/회수·감사 대조 단계다. 이번 소스·Mock 범위에서 종료하며 자동 운영 적용 없음.

## 2026-12-14 자연어 직원·부서 조회 3단계 — 8089 적용·실브라우저 검증 완료(제한 명시)

- 격리 새 WAR bootWar(React build/sync/resources 포함) PASS, 8089 소유 서버만 정상 재시작. Java30176,검증Python17872(launcher20864)/8001. 기존8088 PID28724·8000 PID19656 그대로. 실행 WAR natural-v3, ddl-auto=none/sql.init=never·인증/Oracle 설정 유지. 원래 WAR 덮어쓰기/강제 종료 없음.
- 실제 Edge 지정 직원3질문과 부서 단독/명단/통계·직원 후속추세 PASS. 기획실은 실제 미등록으로 안전 안내, 부서3건은 경영기획 (가상)/PLAN 대체 검증. E00032 정확 식별·전체 확대 없음, 명단4명→선택E00097 보고, E00001 MANAGER v1 네 분기 추세 표/연구·임시 구분. 카드 이력/새 대화 삭제/로그아웃·뒤로가기 비노출 PASS. 그래프 없음(표 제공).
- 실검증 중 안내 '직접 소속 인원' 미인식과 FTE 제한이 새 질문 전환 확인을 가리는 원인 확인. 연구 nlu.py/erp_interpret.py 각1조건 보완, adapter 회귀2개 추가. Python 최종109 PASS/FAIL0/SKIP0(88+21). Java53·React26 기존 유효 PASS 재사용, 추가 Java/React 수정 없음. 새 대화 COUNT4명/재질문0·FTE 미지원·FTE→명단 전환/선택 보고 PASS.
- Oracle 감사463→845(+382: EMP3 READ/SUCCESS379, AUTH로그인실패1/성공1/로그아웃1), 지정 요청 ID 대조·기존ID<=463의463건 보존. 승인된 기존 감사 INSERT 외 업무/스키마/권한 쓰기 없음. V1/기존 계산/학습자료·미커밋/미추적 보존. Git stage/commit/push 없음. 브라우저 최종 로그아웃/서버 정상 유지.
- 내부 NLU31~277ms(지정 질문), UI 관측 상한7.1~15.3초는 도구·대기 포함이며 전체 HTTP 정확 지연 아님. 실제 제한 계정/기간·권한 회수·감사 장애·동명이인·전체 HTTP 정밀 계측 NOT TESTED(관련 Mock PASS 유지). 상세 결과/요청별 감사/수정/제한: docs/ERPModuleV2/stage-chatbot-natural-lookup-2026-12-14/CHECKPOINT.md 3단계.
- 다음: 별도 승인 후 챗봇 달력 기간 UI에 기존 날짜 입력·query_period/인가·무효화 정책 재사용 가능. 이번 UI 추가 착수 없음, 적용·검증 후 중단.

## 2026-12-14 자연어 직원·부서 조회 2단계 — 소스·비영속 검증 완료

- 사번 단독/한글 조사·공백/이름 앞뒤 표현, 명시 직원 명단, 부서명 단독, 부서 평가 통계·직원 후속 추세를 기존 NLU/Dialogue/Java 서비스에 연결했다. 식별 실패는 비어 있지 않은 검색어로 유지해 전체 목록 확대를 막고, 동명이인은 기존 선택 정책을 유지한다. Dialogue 직원·의도 변경은 기존 전환 확인/예산을 사용한다. Java 선택 대기 중 새 질문은 NLU로 보내고, 확정 ID·조직·기준일·기간은 서버 세션에서만 유지/재인가하며 새 대상·초기화·로그아웃 시 오래된 문맥을 제거한다.
- EMP_REPORT/EMP_LIST/EMP_TREND/DEPT_STATS 및 선택적 query_period 계약. 직원 평가는 기존 보고서 평가 영역, 명단은 한 명이어도 목록→선택 보고, 부서 통계/추세는 기존 Emp3Analysis.report만 조합한다. 원래 계산식·인가·감사·SSE는 변경하지 않았다. 지정 범위의 최신 평가 기간, 추세는 동일 종류 최근 최대6기간이며 연구용 임시/공식 평가를 구분한다.
- 최종 선택 테스트: Java53 PASS/FAIL0/ERROR0/SKIP0(챗봇37/직원 보고12/직원 조건1/감사3), React26 PASS/FAIL0/SKIP0, Python107 PASS/FAIL0/SKIP0(기존 계약88/저장 모델 어댑터19). React 빌드 PASS(기존 chunk 경고). 지정7개 질문, 조사/이름/무효 식별자·전환·문맥·계약/빈 결과·권한/감사 차단·실제 Spring LogoutHandler의 Mock 세션 무효화·카드 보존/삭제 포함. 초기 회귀 실패는 원인 확인 후 수정했으며 최종 통과 결과만 집계했다.
- 실제 브라우저/Oracle 데이터/실계정 권한 회수/실제 감사 장애는 NOT TESTED. 이번 Oracle 접속·실감사 INSERT·서버 시작/종료/재시작·WAR 교체·재학습·Git stage/commit/push 없음. 기존8088/8089/8000/8001에 새 소스를 적용하지 않았다. 기존 미커밋·미추적/백업 보존. [체크포인트](ERPModuleV2/stage-chatbot-natural-lookup-2026-12-14/CHECKPOINT.md). 다음은 별도 승인 후 격리된 빌드 적용 및 필요한 기존 감사 INSERT 승인을 받아 실브라우저 검증한다.

## 2026-12-14 챗봇 '인원 정보' 오분류 수정 완료

- 원인 재현 후 최소 수정: 저장 모델은 '인원 정보'를 EMP_COUNT로 분류했고 기존 직원 보고 규칙은 '직원 정보'만 교정했다. NLU에 인원 정보/직원 상세 정보 동의 표현을 보완하되 명시 COUNT·FTE는 제외했다. Java 직원 조회에만 질문의 명시 기준일을 유지하고, 선택/재질문/결과 반환 시 해당 날짜 권한 Scope를 재검사한다. COUNT·DEPT_LIST 날짜 계약, 보고 항목·계산식·React 운영 코드·모델/Dialogue/어댑터는 이번에 변경하지 않았다.
- 선택 검증 최종 Java40·React23·Python103 PASS/FAIL0. 실패 테스트로 오분류 및 화면/질문 날짜 불일치 거부를 먼저 재현했다. 모호 조직 확인·FTE 기존 미지원·COUNT 유지·직원 선택·역사 권한 회수 차단·이전 카드 유지/인증 무효화 포함. 실제 권한 변경/감사 장애 주입은 NOT TESTED(Mock PASS).
- 실제8089에서 '영업 가상 팀1 인원 정보, 2025-01-01' → 계산 기준 확인 없이 해당일 직원10명 목록 → 버튼으로 E00032 선택 → 같은 날짜 종합 보고 PASS. 화면 기준일2025-12-31은 유지됐으며 기존 질문/목록도 보존됐다. 기존8088/8000은 그대로, 소유·실행ID·경로·포트 대조 후 검증8089/8001만 정상 갱신했다. 빌드도 .runtime의 별도 WAR로 수행해 실행 중인 기존 WAR를 덮어쓰지 않았다.
- 사용자 별도 승인된 기존 감사 INSERT만 사용:341→378건(+37), EMP3 READ SUCCESS34/AUTH LOGIN SUCCESS1/SECURITY ACCESS DENIED2. 업무·스키마·권한·기존 감사 UPDATE/DELETE 없음. 기존 미커밋/미추적 보존, stage/commit/push 없음. 이번 문제에서 종료, 부서 종합 보고 미착수. [체크포인트](ERPModuleV2/stage-personnel-info-fix-2026-12-14/CHECKPOINT.md).

## 2026-12-14 EMP3 직원 종합 보고 1차 구현·실브라우저 확인 완료

- 직원 이름/코드 해석→허용된 기준일 직접 소속 직원 후보→동명이인/복수 직원 목록·선택→직원 종합 보고를 연결했다. 기존 Python NLU/Dialogue·저장 모델, Java Workspace/Service/Analysis/Evaluation/Insights와 기존 결과 이력을 재사용. 새 Entity/Repository·계산식/권한 정책 변경·재학습 없음. 연도 시작~기준일까지의 평가/성과, 완결 월 보수 효율 기간을 명시하고 임시/확정·실제/기본/추정/누락을 구분한다.
- 자동 선택 검증: Java 39 PASS/0 FAIL/0 ERROR/0 SKIP, React 23 PASS/0 FAIL(이전 21 포함), 연구 어댑터13·기존 대화 계약88 PASS. WAR/React 빌드 PASS(기존 chunk 경고). 권한 없는 섹션/금융 모델 차단·직원 조건 바인딩·감사 실패/후보 변경/권한 회수/원천 변경·확인 예산3·COUNT/DEPT_LIST·결과 이력 확인. 실제 권한 변경/감사 장애 주입은 NOT TESTED, Mock 검증과 구분.
- 실제 정상 계정·Oracle EMP3 합성 데이터로 E00001/E00051/E00002 보고와 직원 목록→코드 선택을 확인. 최종 빌드에서 이름으로 E00001 보고·관측 원천 및 COUNT→DEPT_LIST 카드 누적 PASS. 원래 8088 관리 정상 종료 시간 초과/종료 스레드 부재로 강제 종료하지 않고 직접 만든 종료 요청을 철회. 원래8088/8000 보존, 별도 loopback8089/8001·별도 세션 쿠키/실제 기존 권한·감사로 검증. 8089 최종 인스턴스는 사용자 재확인용 실행 중.
- 사용자가 이번 실브라우저 검증에 필요한 기존 감사 INSERT만 명시 승인. 읽기 전용 전후 집계185→334(+149): EMP3 READ SUCCESS145, AUTH LOGIN SUCCESS2, SECURITY ACCESS DENIED2. 기존 감사 수정/삭제·업무 데이터/스키마/권한 변경 없음. 실제 권한 회수/인증 변경은 자동 모의 검증이며 실계정 변경 없음.
- 로컬 저장만, commit/push 없음. 기존 미커밋·미추적 보존. 부서 종합 보고 미착수. 다음 최소 작업은 별도 승인 하에 원래8088의 정상 종료 문제를 확인한 뒤 같은 빌드로 안전하게 갱신하는 것. [체크포인트](ERPModuleV2/stage-employee-report-2026-12-14/CHECKPOINT.md).

## 2026-12-14 EMP3 챗봇 이전 조회 결과 유지 완료

- 승인 범위: 같은 대화의 COUNT·DEPT_LIST 성공 결과를 assistant 메시지에 연결해 시간순으로 표시. front/src/emp3/countConversation.js·EmpCountChatbot.jsx 최소 변경, 기존 두 대화 테스트 파일에 회귀 보강. 서버 API/계산/권한 정책 변경 없음, 영구 저장 없음.
- 선택 자동 검증: countConversation.test.cjs·countChatbot.test.cjs·emp3-state.test.cjs 최종 21 PASS / 0 FAIL / 0 SKIP. COUNT→COUNT/DEPT_LIST/확인 질문/UNSUPPORTED, 누적 카드 순서·보존, 초기화·401/403·권한/인증 이벤트 삭제, 늦은 응답 차단 확인. 실제 브라우저/실계정 로그아웃·권한 회수는 NOT TESTED. 빌드/전체 테스트/Oracle 접속/서버 재시작 없음.
- 로컬 저장만 완료. 기존 미추적 파일 보존, stage/commit/push 없음(기준 HEAD 1c6c238). 이번 단계 종료. 직원 명단·종합 보고는 미착수이며 별도 승인 필요. [체크포인트](ERPModuleV2/stage-chatbot-history-2026-12-14/CHECKPOINT.md).

## 2026-12-11 I02-17 EMP3 DEPT_LIST 계약 구현·선택 검증 PASS

- 기준ERP0b8ab00/연구5b54600의현재작업트리. 사용자의미커밋AGENTS/OPERATOR접근·DEVELOPER조회정책/실행관리·진단·테스트/백업·zip등을보존하고정책파일은수정하지않음. 기존공통진입·HR_PROFILE_READ/asOf·후보버전/revision/예산3/재인가·감사경로재사용. 기존/api/dept·DeptService연결없음.
- Python organizations는선택ID만유지: DEPT_LIST READY의빈선택은현재권한범위전체,1개선택은그ID만. Java가workspace.rows(org,asOf)를재조회/재인가하여ID·이름만반환. DEPT_LIST_RESULT(dataset/asOf/revision/organizations/organizationScope AUTHORIZED또는SELECTED/includeDescendants=false/complete=true). 기존100행페이지/500건상한을모두읽되초과는기존422로차단·부분목록을전체로표시하지않음;기존worker본문상한유지. 하위자동확장없음(권한정책의기존허용범위는그대로),EMPTY후보의기존거부도유지.
- bare목록은추가조직확인/임의기준일없음. asOf누락은기존확인응답,명시된다른일자는거부. 동명은기존ID확인. 잘못된선택ID/dataset/후보버전/목록해석·권한회수/조회중scope변경/후보변경/감사실패·상한오류는결과반환전차단. EMP_COUNT의COUNT/HEADCOUNT/단일조직·응답은불변.
- 실제저장모델에서'영업부 목록 보여줘'가EMP_LIST로분류되는실패테스트를먼저확인하여,사전공지후nlu.py의조직단독대상+LIST결합4행만수정. 명시직원LIST는EMP_LIST그대로. 신규파일0/코드·테스트5개(연구3·Java2)+기존상태문서4개. Dialogue/worker/UI/서비스/권한/모델/학습자료변경없음.
- 이번선택실행: Java EmpCountChatbotTest22 PASS/FAIL0/ERROR0/SKIP0(기존15+신규7);Python108 PASS(어댑터10/모델7/공통NLU·대화계약88/serve3). 초기회귀노출및테스트컴파일문제수정후최종통과. 실제ERP계정권한·Oracle·감사INSERT/회수/서버·실브라우저·목록UI는NOT TESTED/미실행. Java감사실패/권한회수는Mock검증이며실환경성공으로표현하지않음.
- 로컬저장만완료,이번 stage/commit/push없음(별도승인대기). 기존미커밋·미추적보존. 다음은별도승인후목록응답UI연결·실브라우저검증. I02-17계약단계에서종료하고다음단계자동착수없음.

## 2026-12-11 준비된 연구 worker 재사용 구현·로컬 검증

- FastAPI lifespan에서신뢰된기존연구Python/저장모델worker1개를기동·READY확인후요청처리. 준비한도15초/요청전체4초, JavaHTTP5초/전체7초불변. EMP2전용환경은기존대로선택적, 연구설정이있는경우준비실패시기동실패. 운영handler는재사용경로만사용하며단발fallback없음; 기존app.chatbot.interpret는호환용으로보존·미커밋진단변경미혼입.
- subprocess소유핸들·세션별최대1응답큐·요청ID/dataset/candidateVersion/gatefalse대조. 요청대기열0(동시진입즉시503/BUSY),4초는쓰기/읽기/검증을포함. 실패worker분리·폐기후최대1회자동복구(1초대기/준비15초),그동안즉시503;무한재시도없음. 종료EOF우선·필요시자기Popen만정리,미종료확인시소유기록보존. 기존Uvicorn stderr 고정UUID/상태/경과/오류로그 및HTTP503/504계약유지,내부키/DB환경child제외.
- 실제저장모델로컬측정: 준비2199.545ms/준비후5요청35.510,7.243,8.325,9.684,8.468ms/종료165.375ms. A확인예산1→독립B예산0/다른조직→A확인완료예산1→반복일치→A초기질문재생예산1,동일process/반복응답일치/소유잔존0 PASS. 최초상태cold보장/최악지연분포아님. 모델만공유하며연구Dialogue/NLU·조직후보는매요청새로생성·라인종료시참조제거/조직정규식캐시정리.
- 선택검증: ERP Python20 PASS(재사용/복구8·기존호환5·공통EMP2분포7),연구8 PASS(serve3·기존어댑터5). 자원정리수정후재사용8만추가PASS(중복합산안함). 합성fixture로동시BUSY/응답대응·timeout/늦은응답폐기·종료/잘못된응답·READYtimeout/복구상한/수명종료/child비밀제외확인. ERP서버/DB/grant/실제민감조회/학습/전체회귀/실브라우저없음; 실제브라우저해결판정보류.
- 이번ERP파일: python/app/main.py, app/research_worker.py, tests/test_research_worker.py, tools/measure_reusable_worker.py 및기존STATUS/CHECKPOINT. 연구별도worker/serve선택테스트/기존문서변경. 기존ERP9·연구2로컬변경보존,이번변경만저장소별분리commit/push. Java인가/감사/revision/gate변경없음. 다음은별도승인후현재유효권한·정상로그인하에서실제패널질문/카드·회수/서버종료를통합검증. 과거CONFIG_ERROR·로그이전미확정502구분유지.

## 2026-12-11 Python worker TIMEOUT 원인 격리 측정 완료

- 기준ERP2102db7/연구ee2d7a7 및기존로컬변경보존. 이번에는기존미커밋python/app/chatbot.py의실행파일/cwd/argv/환경allowlist를참조하여동일한로컬child호출을재현했으며FastAPI/Java/실행관리코드를실행하지않음. DB·grant·ERP서버·민감조회없음. 기존실로그의동일UUID TIMEOUT→내부504→Java502와CONFIG_ERROR를구분했다.
- 신규 python/tools/measure_chatbot_worker.py + 연구erp_interpret.py 선택stderr진단. 실제설정의condamin Python3.12.16·기존root·저장모델·합성질문/최소조직1개·기존JSON계약. 새프로세스3회(진단2/비진단대조1), 격리실행만명시15초상한/종료보장, 운영worker4초·HTTP5초·future7초/연결2초는변경없음. 진단출력은고정stage/수치만, 질문/환경비밀/모델응답미출력. .runtime/worker-timing-20261211.jsonl에집계보존.
- 실측ms(1회/2회): 시작~entry47.305/45.838, stdlib16.933/16.485, Dialogue/NLU import91.992/71.100, sklearn계열import합5035.091/2007.619, 모델검증/역직렬화잔여7.468/5.693, NLU/Dialogue157.704/35.127, 입력JSON0.068/0.037, 직렬화0.021/0.022, stdoutflush0.014/0.013, 출력후종료·수집204.659/192.424. 모델load전체5042.559/2013.312는import포함이므로중복합산금지. 총5561.875/2374.525, 비진단대조2115.081. 최초는이번측정의첫실행이며OS cold보장없음. 진단오버헤드별도정량화안함.
- 검증: 세실행exit0/stdoutJSON완전일치/gatefalse PASS, 연구기존어댑터선택5 PASS(1.743초), 진단소스구문PASS. 최초import만4초초과, 새프로세스/모델load매요청반복확인. 실제화면timeout의정확한미완료단계는당시내부stage로그가없어추적불가하나현재동일경로에서import병목재현. 백신/디스크/개별하위라이브러리원인·정상/최악지연분포·16턴최대부하미확정. 모델정확도실험아님, 전체테스트/재학습/과거실험재실행없음.
- 최소해결안(제안만): 신뢰된연구Python관리형단일worker를기동시준비·저장모델1회로드후기존interpret재사용. ERP Python환경으로모델을옮기거나라이브러리를설치하지않음. 변경예상은연구worker입출력루프·FastAPI child수명관리/준비완료/종료·실패시폐기와재준비·동시요청상한및해당선택테스트. 현재처럼요청마다새프로세스를만들면함수캐시만추가해도효과없음. worker제한만증가하면첫총5.562초가JavaHTTP5초도넘으므로단독조정은충분하지않다. 제안효과는아직미검증, 이번에는실행방식/운영제한을변경하지않음.
- 이번변경만저장소별분리commit/push, 기존ERP9개/연구2개변경은보존·혼입없음. 다음은관리형worker최소구현범위승인후준비/반복/동시/timeout/종료·gate/JSON계약검증. 실제ERP권한/브라우저재검증은별도단계.

## 2026-12-11 EMP3 챗봇 실제 화면 검증 부분 완료·정확 회수/종료

- 실행기준21a2ed9 + 기존미커밋4개(AnalyticsClient/EmpCountChatbot 진단로그, python/app/chatbot.py 진단로그, scripts/Analytics.ps1 관리수정). 커밋단독결과아님. 기존ERP9개/연구2개변경보존. 이번소스수정/테스트재실행/모델학습없음. 기존 Project Start의 WindowsPowerShell 빌드경고출력 RemoteException(line113)은 스크립트변경없이 기존gradlew bootWar 성공 후 Project Start -SkipBuild로분리기동했다.
- 정상계정1 DEVELOPER 로그인 후 실제 /Emp3View 메뉴·챗봇진입/넓은패널/질문입력 확인. 부여전질문 HTTP403·숫자비노출 PASS. 원본업무화면의기본시작일2025-01-01은grant밖이어서, UI에서2025-12-31로맞춘후허용조직도만표시됨. 기존조직도직접10명·하위10명은관찰했지만 챗봇결과카드성공을대신하지않는다.
- Oracle현재일2026-12-11/계정·SYNdataset·SALES_T1·leaf·기존HRgrant부재등기존SQL사전조건확인. 원본SQL보존, .runtime의날짜검토사본사용: dayguard2026-12-11/키I01P_A1_SALES_T1_HR_20261211/account1/HR_PROFILE_READ/ORG SALES_T1/[2025-12-31,2026-12-12). 기존HR상세등더넓은권한영향유지. 로그인준비/부여전차단후신규1행·8컬럼일치·COMMIT영수증저장, 검증중1회적용/1회회수만수행.
- 실제질문 '2025년 12월 31일 영업 가상 팀1 직원 수는?' 및화면재전송1회 모두 HTTP502. request_id a4d2f175-cb1b-465d-94f1-dd73627ed8bb: Java INTERNAL_HTTP/internal504/4484ms, Python TIMEOUT/internal504/4250ms. b6d85f14-6e46-4b8d-9708-7c55638ab48e: Java504/4056ms, PythonTIMEOUT/4047ms. 이번원인은기존4초worker제한초과이며설정누락CONFIG_ERROR와다름. 느린실행의세부원인은미확인, timeout임의증가/환경·모델변경없음. 로그추가전모든502해결주장없음.
- 실제화면처리중전송disabled·오류/재시도안내·숫자비노출 PASS. 새대화초기화후입력재활성화확인. 실제COUNT_RESULT/계산기준확인/성공후연속질문·결과카드·초기화후늦은성공응답·별도허용조직/기간밖챗봇질문은 NOT TESTED(정상해석이TIMEOUT으로차단). 과거49/Java13 PASS를이번실검증으로세지않음.
- 실패후정확회수우선: 이번신규행전체8컬럼일치후검토revoke블록 DELETE1/COMMIT CONFIRMED. 별도연결final 및감사확인연결에서grant0 PASS. 영수증 .runtime/I01PanelExecution.properties REVOKE_COMMITTED/remaining_grant0. 원본6테이블대상행수는적용전과동일(셀전체해시검증아님), 새EMP3 READ/SUCCESS8행전후보존·과거기록된감사ID이하건수보존true. 이8행은조직도/후보등의감사이며챗봇COUNT_RESULT성공감사로해석하지않음. 감사장애유발/감사삭제없음.
- 로그아웃/재로그인없이같은브라우저세션에서회수후동일질문 HTTP403·민감정보/대화정리 PASS, auth/me HTTP200 DEVELOPER. 실제패널resourceTiming관찰순서403→502→502→403, 반환숫자없음. 권한회수뒤기존조직도도비노출. 초기화/권한변경효과를로그인만료와혼동하지않음.
- 이번Java4908/run47cbde147cc245bdacb6253eece96440·Python관리26464/run148aa3b41ec34abda66bda7fafa47618는 기존 Project Stop으로Python/V2 graceful shutdown/port release PASS. 두관리PID없음·8000/8088리스너0확인, 타프로젝트/V1조작없음.
- 이번최종변경은STATUS/기존CHECKPOINT2개결과기록만분리commit/push. 중간로그인대기·적용메모는본항목으로통합, 기존로컬기록/코드보존. 다음한작업은별도범위에서신뢰된연구worker의4초초과원인을측정하고최소대응을정한후실제카드검증재개. 추가grant/서버/후속Intent자동착수없음.


## 2026-12-11 EMP3 EMP_COUNT 사용자 패널 구현

- DEVELOPER의 기존 EMP3 화면에 넓은 대화 패널 추가. 기존 Axios/세션/CSRF·EMP_COUNT API 재사용, 대화이력/확인문자응답/로딩·중복차단/서버 결과카드/오류·재시도·새대화 제공. 없는 구조화 선택지 계약을 만들지 않음. 서버 조직·기준일·인원정의·합성표시만 사용.
- POST /api/chatbot/emp-count/reset 최소 추가: 기존 DEVELOPER/CSRF 정책 아래 세션 대화만 synchronized 초기화, 조회/DB/grant 변경 없음. 기존 COUNT 실행·행/기간/필드·필수감사 경로 불변. 새 요청·오류에서 과거 숫자 숨김, 권한변경/401·403/화면이탈/컨텍스트변경·초기화 후 늦은응답 무시.
- 이번 실행: 프런트 선택49 PASS, Java EmpCountChatbotTest12 PASS + 추가 reset CSRF1 PASS(서버/DB 없는 MockMvc), 대상 oxlint PASS, Vite build PASS(기존500kB chunk 경고). 테스트용 토큰은 기본 XOR 발급 방식으로 검증했고 제품 CSRF 설정은 변경하지 않음. 전체 회귀/모델/실제서버·DB/민감조회/감사쓰기/권한변경 실행 없음.
- 확인된 12월10일 CONFIG_ERROR는 실행경로 설정 누락 근거와 과거 수정·재검증 기록으로 구분. 로그 추가 전 다른502 원인은 미확정 유지. 이번에는 502 원인 재현/시간제한 변경 없음.
- 이번13파일만 분리 stage/commit/push 대상으로 하며 이전 ERP9개·연구2개 로컬변경 보존. EmpCountChatbot.java는 reset 추가만, STATUS/체크포인트는 본 항목만 stage하여 기존 로그보완·과거기록 미혼입. 실행관리/연구모델/기존자료 변경없음.
- 다음 한 작업: 별도 승인 후 실제 DEVELOPER 로그인·현재 유효한 EMP3 조회권한을 준비하여 EMP3 패널의 질문→확인→결과→새대화/회수차단을 브라우저 검증. 현재 권한/서버 상태는 이번에 확인하지 않음. 실제 로그인·Oracle·감사·회수는 NOT TESTED. 자동 후속업무 없음.

## 2026-12-10 I01 최종 권한 회수·단계 종료 PASS

- 최신 사용자 승인에 따라 기존 GRANT_PLAN/회수SQL 및 이번 APPLY_COMMITTED 영수증(apply_time_utc=2026-12-10T07:21:22.472481100Z)을 대조했다. 지정 복합키 I01P_A1_SALES_T1_HR_20261210/SYN-full-009a46312bca, account1/HR_PROFILE_READ/ORG SALES_T1/[2025-12-31,2026-12-11)의 전체8컬럼 정확일치1행 확인. 과거 영수증의 남은 필드가 아닌 최신 phase/적용시각·실제 행을 기준으로 했다.
- 기존 .runtime/I01Execution.java revoke가 검토된 i01_sales_t1_grant_revoke.sql 블록을 전용 트랜잭션으로 실행: 정확 DELETE1/잔여키0/COMMIT CONFIRMED. 이후 별도 연결의 final 및 별도 읽기 전용 감사 확인 연결에서 지정grant0 확인 PASS. 영수증 phase REVOKE_COMMITTED/remaining_grant0 저장.
- 로그아웃/재로그인/서버재시작 없이 같은 Edge 인증 세션과 기존 CSRF를 사용하여 동일 dataset/asOf/원질문/revision2 POST → HTTP403/I01_DENIED PASS. 이어 auth/me HTTP200/같은 DEVELOPER 신원 유지 PASS. 만료로 차단된 것이 아니라 실제 DELETE/COMMIT 후 최신인가 재조회 결과다.
- 데이터 보호: 최초 적용 전 기록과 비교해 대상 dataset의 ORG23/EMPLOYEE105/EMPLOYMENT105/ASSIGNMENT400/REPORTING396/ORG_PARENT23 행수 불변 PASS. 셀 전체 SHA 검증은 수행하지 않았으며 전체 내용 불변 증명으로 확대하지 않는다. 이번 DB 쓰기는 지정grant1행 DELETE·COMMIT와 기존 거절감사 정책뿐, 다른계정/권한/원본/스키마 변경 없음.
- 감사 보존: 회수 직전 ERP_AUDIT_LOG 최대ID/건수를 읽기 전용 기준으로 저장하고 회수 후 그 ID이하 건수가 동일함을 확인. 실제 최종 COUNT_RESULT 성공 두 요청의 EMP3/READ/SUCCESS8행도 전후 동일 보존 PASS. 감사 DELETE/UPDATE/비활성화 없음. 근거 .runtime/I01FinalAudit.properties(비밀/직원상세 없음). 감사 모든 컬럼의 해시검증은 하지 않음.
- I01 최종 결과는 실제 HTTP200 COUNT_RESULT/영업 가상 팀1/2025-12-31/headcount10/직접 주 소속 재직자·중복제외/합성자료, 회수후같은세션403까지 PASS. 이번 종료단계 소스수정/재빌드/테스트재실행/모델재학습/서버재시작 없음. Java PID28756/Python관리PID15524 실행 유지. 이번 변경 STATUS/기존 CHECKPOINT, commit/push 없음; 기존 로컬변경 보존.
- I01 종료. 남은 임시grant0. 후속 챗봇 개발은 별도 결정하며 자동 착수·권한재부여·추가 검증 없음.

## 2026-12-10 I01 활성화 후 실제 COUNT_RESULT PASS

- 사용자 재로그인 완료 후 Edge의 정상 DEVELOPER 세션·기존 /api/csrf 헤더를 사용했다. 질문 '2025년 12월 31일 영업 가상 팀1의 재직 인원수는?'(dataset SYN-full-009a46312bca/asOf2025-12-31/revision0) → HTTP200 CLARIFICATION_REQUIRED/measures/revision1/budget_used1/max3. 이어 '실제직원수'/revision1 → HTTP200 COUNT_RESULT/revision2/organization 영업 가상 팀1/asOf2025-12-31/headcount10/synthetictrue/countBasis 허용 범위 내 기준일 재직자·직접 주 소속 인원(중복 제외). 실제 새 API 응답이며 과거 10명 값을 대체/하드코딩하지 않음.
- Java 내부로그 두 요청 모두 internal_status200/error_type NONE, elapsed_ms2919 및2557. request_id c470cdc1-c24a-471b-8b91-15f4435f8344 및4903ba61-f900-4516-ad4b-33797da9f1af. 설정 누락 CONFIG_ERROR·비활성503을 해소한 실제 Python 해석→Java 집계 응답 성공 확인. 이번 감사 DB 행의 별도 재조회는 수행하지 않았으며 기존 필수 감사 경로는 유지했다.
- 기존 .env 활성화키1개/로더true 및 정상종료·-SkipBuild 재시작 PASS 결과 재사용. 이번 재개는 추가 소스/설정/모델/업무데이터 변경·빌드·학습·자동테스트 재실행 없음. 이번 변경 STATUS/기존 CHECKPOINT만, commit/push 없음. 설정은 .env 로컬 비공개 유지.
- 임시 HR grant는 최신 지시대로 유지하며 회수/재부여하지 않음. 최종 테스트 종료 후 별도 회수·동일 세션 차단 확인이 남음. Java PID28756/run0f1a03db760047b2be1c836fe6beb425, Python 관리PID15524/runcf3cabf14ca846a9bcb89ba8bec985c2는 실행 유지. 추가 작업/후속 기능/반복 검증 없음.

## 2026-12-10 I01 활성화 외부설정 반영·정상 재시작 PASS (재로그인 대기)

- 최신 승인으로 .env ERP_CHATBOT_ENABLED=true를1개만 저장(기존0개), 기존 Get-ProjectSettings의 유효값 true PASS. 다른 설정·소스·모델 변경 없음.
- 기존 Windows PowerShell Project.ps1 Stop 정상종료/포트해제 PASS, Start -SkipBuild -NonInteractive 정상기동 PASS. 기존 통합관리 절차가 Python도 함께 정리/시작하며 강제종료·재빌드·신규스크립트 없음. Python·Java ready 확인, 관리 PID/Run-ID는 .runtime의 최신 process.json/python-process.json 참조.
- Java 재시작 후 Edge 정상 로그인 화면 확인. 사용자에게 재로그인 요청, 인증/CSRF 우회하지 않음. COUNT_RESULT/실제 직원 수는 재로그인 후 검증 대기. 기존 미로그인401·비활성503 요청을 반복하지 않음.
- 임시 HR grant 유지, 적용/회수/변경 없음. EMP3원본/V1/연구모델/소스 불변. 이번 변경 .env(비공개 로컬설정)/STATUS/기존 CHECKPOINT, commit/push 없음. 다음 동작은 로그인 완료 후 원질문 revision0→필요시 실제직원수 확인답변→COUNT_RESULT 및 로그 확인뿐.

## 2026-12-10 재로그인 후 실제 요청 HTTP503 — Java opt-in 미설정

- 사용자 재로그인 완료 후 Edge 메인 화면의 동일 DEVELOPER 로그인 확인. 기존 /api/csrf 발급/헤더 사용하여 POST /api/chatbot/emp-count, dataset SYN-full-009a46312bca/asOf2025-12-31/원질문/revision0을 실행. 실제 응답 HTTP503/I01_REJECTED. 비밀번호/쿠키/CSRF 값 미기록.
- 기존 Get-ProjectSettings에서 ERP_ANALYTICS_ENABLED=true, ERP_CHATBOT_ENABLED 미설정 확인. EmpCountChatbot의 기존 기본값 false 및 process 첫 enabled 검사에 따라 Python 호출 전 Java 비활성 분기에서 차단. 새 Run-ID의 Java i01_internal 및 Python i01_worker 오류 기록 없음. 기존 CONFIG_ERROR 재발이나 결과검증 실패로 보고하지 않음.
- 마지막 성공 지점: Python 신원검사 최소수정/격리6검사×두PowerShell환경/Python 정상종료/Java·Python -SkipBuild 재시작 PASS. 현재 COUNT_RESULT 미완료. 실패 시 범위 확대 금지 지시에 따라 ERP_CHATBOT_ENABLED 활성화 설정 추가·추가 재시작·반복요청은 수행하지 않음. 후속은 기존 opt-in ERP_CHATBOT_ENABLED=true의 외부설정 복원 및 Java 정상 재시작 승인 후 정상 로그인·동일 API 검증.
- 임시grant는 회수/재부여하지 않고 유지, 기존 서버 PID25944/Python관리28920 유지. 이번 재개는 소스/설정 변경·빌드·테스트 재실행 없음. 변경 파일 STATUS 및 기존 CHECKPOINT만, commit/push 없음.

## 2026-12-10 Python identity mismatch 최소 수정·재시작 PASS (실로그인 대기)

- 실제 기존 관리 PID30632(venv launcher)/자식28796(base Python, parent30632)의 Run-ID·실행경로·생성시각 대조. PID/경로/Run-ID 일치, PowerShell7 ConvertFrom-Json의 CreatedUtc 타입 System.DateTime으로 기존 ISO문자열 비교만 False, UTC 정규화 비교 True. 부모/자식 경로 차이가 이 최초 실패의 원인은 아님.
- scripts/Analytics.ps1: DateTime인 저장 생성시각을 ISO UTC로 정규화하여 문자열일 때와 같은 정확도 비교. PID 조회/Run-ID/실행경로/생성시각 검사 유지. 초기 실제 Stop은 정상 종료 신호 후 종료 중 CIM 필드 조회 경합으로 오류를 반환했으나 기존 Java29836/Python30632·28796 종료/포트해제 확인. 추가 최소 보완으로 프로세스 핸들을 고정한 뒤 동일 신원을 다시 검증하고 기존 stop 파일 신호/최대15초 WaitForExit만 사용. 강제종료/신원검사 제거/다른 프로세스 종료 없음.
- 새 scripts/tests/Test-PythonProcessIdentity.ps1는 기존 함수 AST를 재사용한 격리 fixture. 문자열/DateTime 일치·Run-ID 불일치·1tick 생성시각 불일치·무관실행경로 거절·종료된PID의6검사, PowerShell7 및 Windows PowerShell 각각6 PASS. 실제 DB/종료신호 없는 테스트이며 기존 전체 Test-AnalyticsScripts의 파괴적 서버 사이클은 재실행하지 않음.
- 수정 후 기존 Analytics Start→Stop에서 Python ready/정상종료/포트해제 PASS. 이후 Windows PowerShell 기존 Project.ps1 Start -SkipBuild -NonInteractive로 Python 및 Java 정상 재시작 PASS, 빌드없음. 새 Java PID25944/run1e673a7526ff4cd98a78ac50b0370062, Python 관리PID28920/실리스너24292/run4d2f783cf0404acabd949ff8c9b1908e. 기존 .env의 신뢰된 연구경로/Python설정 상속.
- 실제 Edge에서 기존 CSRF 발급 후 auth/me 및 I01 POST를 호출했으나 재시작으로 기존 세션 만료 HTTP401. 로그인 우회하지 않고 정상 로그인 페이지 준비·사용자 재로그인 요청. COUNT_RESULT 아직 NOT TESTED. 다음 한 동작은 재로그인 후 원질문(revision0)→기존 계산기준 확인→COUNT_RESULT 검증.
- 지정 임시grant는 읽기 전용 재확인 EXACT=1 유지, 권한 적용/회수/변경 없음. 원본업무데이터/V1/모델/연구파일 변경없음. 테스트 종료 시 회수는 별도 사용자 지시대로 남음.
- 이번 변경은 scripts/Analytics.ps1·격리 테스트1개·기존 STATUS/CHECKPOINT. 이전 로그보완 코드/테스트·.env·연구 로컬변경 보존, commit/push 없음. 로그는 새 Run-ID의 기존 stdout/stderr 사용. 재검증: powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/tests/Test-PythonProcessIdentity.ps1.

## 2026-12-10 I01 CONFIG_ERROR 설정 보완·재시작 차단

- 사용자 승인 범위에서 기존 .env에 ERP_CHATBOT_RESEARCH_ROOT=C:\PythonStudy\Condamin\ERPChatbotResearch, ERP_CHATBOT_PYTHON=C:\Users\User\.conda\envs\condamin\python.exe를 기존 Java properties 이스케이프 함수로 저장. 기존 Get-ProjectSettings 재로딩 값 일치 PASS. 다른 설정/비밀값 출력·소스수정·재빌드·학습 없음.
- 연구 root/erp_interpret.py/models/intent-v1.joblib 및 실행 Python 경로 존재 PASS. 기존 load_model()을 신뢰된 연구 경로에서 실행하여 Python3.12.16/scikit-learn1.9.1/저장모델 로드 PASS. 연구 파일 수정/학습/평가 재실행 없음.
- 필요한 Python만 기존 scripts/Analytics.ps1 -Action Stop으로 재시작 시도했으나 'Python identity mismatch; unrelated processes protected.'로 종료코드1. 보호 검사 우회·강제종료·스크립트수정·Java 재시작 없음. Start 미실행. 기존 서버 환경에는 새 경로가 반영되지 않았으며 실제 COUNT_RESULT 재검증 미완료. 반복 요청으로 같은 설정 오류를 재현하지 않음.
- 임시 HR grant는 사용자 최신 지시대로 유지, INSERT/DELETE/회수/기간 변경 없음. 최종 테스트 종료 시 기존 SQL로 정확 회수·동일 세션 차단 확인 필요. 오늘 이전 확인된 기간 [2025-12-31,2026-12-11) 및 넓은 기존 HR 범위 영향 유지.
- 변경 파일은 로컬 .env 및 기존 STATUS/CHECKPOINT. .env는 업로드 금지이며 commit/push 없음. 기존 미커밋 소스/테스트/연구 문서 보존. 다음 시작점은 관리 절차의 프로세스 신원 불일치 확인 및 승인된 정상 Python 재시작; 이 문제의 소스 개선/우회는 수행하지 않음.

## 2026-12-10 I01 임시 권한 유지·실제 502 확인

- 최신 사용자 승인: 테스트 종료까지 이번 신규 grant 유지, 최종 회수는 후속 테스트 종료 시 기존 SQL로 수행. 이번 단계에서는 반복 부여/회수·소스/설정 변경·빌드·서버 재시작 없음.
- 실제 Edge 로그인 DEVELOPER와 ACCOUNT.ID=1 활성/승인 일치. Oracle 현재일 2026-12-10, 지정 키 부재 확인 후 기존 적용 SQL 사전조건 통과·신규1행/8컬럼 일치·COMMIT. 별도 읽기 전용 DB 세션에서 EXACT_GRANT=1/TARGET_HR_GRANTS=1 확인. 영수증 .runtime/I01Execution.properties의 APPLY_COMMITTED 상태 유지.
- 기존 /api/csrf 발급을 사용한 같은 로그인 세션 POST: 부여 전 HTTP403/I01_DENIED → 부여 후 HTTP502/I01_REJECTED. CSRF 값/쿠키/비밀번호 미기록. 부여 전 결과는 CSRF 누락 요청과 구분한다.
- 실제 오류 연결: request_id=24329234-0c65-4c5b-80fa-eb5fc7d48d91. Java i01_internal internal_status=503/elapsed_ms=137/INTERNAL_HTTP; FastAPI i01_worker internal_status=503/elapsed_ms=0/CONFIG_ERROR/returncode=none. 연구 프로세스 실행 전 신뢰 경로/환경설정 단계 실패이며 Java 결과 계약 검사나 시간 초과가 아님.
- 기존 Get-ProjectSettings 읽기 확인에서 ERP_CHATBOT_RESEARCH_ROOT 및 ERP_CHATBOT_PYTHON 모두 configured=False. 알려진 연구 erp_interpret.py는 존재. 실행 프로세스 환경 메모리를 직접 읽지는 않았으므로 누락된 개별 런타임 변수의 직접 덤프 증거와 구분한다. 실제 요청 실패 지점은 위 동시 로그로 확정. 후속은 신뢰된 연구 경로·모델 호환 Python 외부 설정과 재시작 별도 승인 후 같은 세션 경로 재검증.
- 실제 감사: 이번 기준 이후 actor1 EMP3/READ/SUCCESS 1행(조직 후보 단계). 직원 수/chart 성공 감사로 간주하지 않음. 직원 수 결과 NOT TESTED/미반환, Java 결과 검증 단계 미도달. 운영 감사 장애 재현 없음.
- 신규 grant 최종 유지1행: I01P_A1_SALES_T1_HR_20261210, account1/SYN-full-009a46312bca/ORG SALES_T1/HR_PROFILE_READ, [2025-12-31,2026-12-11). 인원수/하루 전용이 아닌 기존 HR 자원 범위 영향은 GRANT_PLAN 그대로. 최종 테스트 종료 시 기존 회수 SQL로 정확 DELETE1/COMMIT 및 동일 로그인 세션 차단 검증 필요. 만료만으로 회수 검증 대체 금지.
- 사용자 기존 Java PID29836/Python PID30632 유지. 로그: .runtime/3487c07c7e154ada8c3d1b2fc445393c/stdout.log 및 .runtime/2f86555f57254c40b14554fe49649890/stderr.log. 이번 시작/종료 프로세스 없음. 기존 로컬 변경 보존, 문서만 추가 저장·commit/push 없음.

## 2026-12-10 I01 HTTP 502 진단 로그 최소 보완 (로컬 저장)

- 기존 SLF4J/Uvicorn 로그에 내부 상태·경과시간·고정 오류유형·UUID 요청번호만 추가. Java 감사 요청번호와 연결 가능. 입력/직원정보/키/세션/원시 오류내용은 기록하지 않음.
- 선택 Java 6 / Python 5 PASS, FAIL/ERROR/SKIP 0. 전체 테스트·실서버·DB·grant 검증 재실행 없음. 기존 응답/권한/감사/모델/환경/시간제한 유지.
- 과거 502 원인은 미확정. 다음 발생 시 기존 CHECKPOINT의 로그 확인 절차 사용. 변경은 코드 3·테스트 2·기존 문서 2개, 로컬 저장이며 commit/push 미수행.

## 2026-12-10 I01 EMP_COUNT 최소 연결 완료

- 실제경로: 기존로그인/CSRF·DEVELOPER→최신HRscope/조직후보→내부키/loopback FastAPI→실저장TF-IDF+LinearSVC/NLU/Dialogue→Java해석검증/재인가→기존chart/필수감사→최소응답. 신규집계SQL/학습/운영UI/다른의도없음·gatefalse.
- 실제질문'2025년12월31일영업가상팀1의재직인원수는?'→EMP_COUNT·measures확인(budget1)→'실제직원수'→새POST HTTP200/영업가상팀1/2025-12-31/headcount10/직접주소속재직자·중복제외/synthetictrue PASS.
- 새경로부여전403→부여후실응답→정확회수/COMMIT후같은로그인세션403·auth/me유지 PASS. 실감사성공사이클READ8/[1,7]·원본6테이블행수불변·grant최종0 PASS. 중간요청/502실패2사이클은회수우선/잔존0으로별도기록, 원인추가분석은범위밖으로종료.
- 선택결과 Java23/ERP Python11/연구신규5 PASS, 기존연구95결과재사용·전체재실행없음. 실제내부무키401/범위밖차단확인. 감사실패·타역할등은모의/격리, 실재타dataset/실감사장애/전체보안인수 NOT TESTED. bootWar·수정PS구문 PASS.
- 이번서버기존Stop절차Python/V2정상종료 PASS·8088/8000리스너0, 남은grant/worker/자동작업없음. 종료스크립트문제별도개선없음. opt-in외부ERP_CHATBOT_ENABLED/연구root·모델호환Python설정, 기본비활성. 다음시작은이완료결과부터확인하며후속기능자동착수없음.
- 변경은승인된연결/관련테스트·최소문서만각저장소별도검토/commit/push. 연구기존STATUS/I01_checkpoint미커밋2개보존·혼입없음. 세부근거/실패는기존I01체크포인트에누적, 최종SHA는실제Git/완료보고확인.

## 2026-12-10 임시 HR grant 실제 적용·검증·회수 완료

- 승인범위: bf8921f의지정신규grant INSERT1/COMMIT·실인증/민감READ감사·정확DELETE1/COMMIT·기존세션차단·이번서버정리. Oracle현재일2026-12-10·SQL일치확인, 업무소스/계정/기존grant/원본/schema/연구기존변경보존.
- 실제계정1정상로그인/principal·부여전EMP3_DENIED → 적용commit → SALES_T1/asOf2025-12-31 headcount10/totalHeadcount10·기존소속/재직10대조 → 정확회수commit → 같은로그인세션auth/me유지상태에서동일조회EMP3_DENIED PASS.
- 조직범위비노출·기간밖거절·부재dataset거절 PASS. 실제감사READ9행/요청그룹[1,1,1,6] PASS. 모의감사실패는기존Emp3AuditTest3 PASS/FAIL0/ERROR0/SKIP0(2.335초)와구분. 실재타dataset/실감사장애/챗봇연결 NOT TESTED.
- 최종grant잔존0·대상원본6테이블행수불변 PASS. 기존절차Stop에서Python식별오류(종료코드1)는기록하되이후이번PID12552/29660없음·8088/8000리스너0확인. 강제kill/타프로세스종료없음. 오류원인은미확정·별도후속가능.
- 상세/영수증범위는기존[체크포인트](ERPModuleV2/stageI01-2026-12-10/CHECKPOINT.md)에누적. 결과3문서만저장·검토후commit/push. 다음은결과검토후별도I01연결범위승인대기, 자동권한재부여/구현없음. 챗봇완료/전체보안인수로표현하지않는다.

## 2026-12-10 I01 최소 grant 적용·회수안 준비 완료

- 최신 승인: 기존 조사 재사용·권한 적용/회수 SQL2개와 [짧은 절차](ERPModuleV2/stageI01-2026-12-10/GRANT_PLAN.md) 준비·문서/SQL만 commit/push. DB조회/SQL실행/권한변경/감사쓰기/민감조회/서버·연결·테스트 변경/재실행 없음.
- 고정 대상: 계정1/dataset SYN-full-009a46312bca/ORG SALES_T1/HR_PROFILE_READ, 신규키 I01P_A1_SALES_T1_HR_20261210. 기간[2025-12-31,2026-12-11), Oracle적용일2026-12-10만 허용. 하루/숫자전용이 아니며 기간내 HR행·공통메타 조회 및 기존 하위포함 정책 적용. leaf조건 변경 시중단.
- 적용은 기존ID/기존HR grant 발견 시중단·신규1행, 회수는 영수증으로 확인된 정확한8컬럼 신규행만1삭제. 자동COMMIT없음·기존grant/감사 보존. 실제 SQL 컴파일/실행 및 보안/감사는 NOT TESTED.
- 다음: 사용자의 기간/실허용범위 검토·후속 신규grant INSERT1/동일행 DELETE1·각COMMIT·기존 정상인증/READ감사 INSERT 승인 대기. 실제 적용일이 달라지면 SQL 날짜/키 재검토. 준비물 전달 후 I01/DB실행 자동 시작 금지.


## 2026-12-10 I01-P 완료 — SYNTHETIC 준비 점검만

- 최신 범위: SYNTHETIC 조직·기간·기존계정/HR grant READ ONLY 조사, 모든Oracle쓰기/권한변경/챗봇연결 금지. 이전 LIVE/영업부 부재는 합성 검증의 차단 조건이 아니다.
- 확인: SYN-full-009a46312bca(가온제조유통 — 합성 연구 전용), [2021-01-01,2026-01-01),23조직. 추천 영업 가상 팀1/SALES_T1, asOf2025-12-31, 유효고용·소속 존재/하위 없음. headcount=직접 주 소속 재직자, totalHeadcount=하위포함 distinct. 실제 숫자는 chart 미호출로 NOT TESTED.
- 권한: 활성·승인 DEVELOPER ID1 존재, HR_PROFILE_READ grant0. 최소 필요는 해당계정+dataset+HR_PROFILE_READ+ORG SALES_T1. 현재/조회일 모두 유효해야 하며 점검일 적용 예시는 [2025-12-31,2026-12-11). 실제 부여/회수 절차는 별도 승인 필요, 적용하지 않았다.
- 기존 [I01 체크포인트](ERPModuleV2/stageI01-2026-12-10/CHECKPOINT.md)에 조직/권한·관리절차·감사근거 누적. READ ONLY 진단 PASS, 업무코드/데이터/권한/감사쓰기/서버실행/테스트재실행 없음. 기존5문서/로컬진단 재사용, commit/push 미수행.
- 다음: 준비 결과 보고 후 대기. 추천 조건·최소 grant의 별도 부여/회수·감사 검증 범위 승인 없이 I01 구현/권한변경을 시작하지 않는다.


## 2026-12-10 I01-B 재개 — 실제 조직·기존 grant 부재로 중단

- 최신 확정: EMP3 기존 집계/DEVELOPER만+기존HR scope/필수감사 INSERT·서버실행 허용. 역할·감사 결정 대기는 해소됐으며 기존 전역 ERP 권한은 유지한다.
- 의미 확인: chart의 headcount는 asOf 허용 범위 재직자·직접 주 소속 수, totalHeadcount는 하위포함 distinct. 평가 대상 수 아님. 정확한 의미/제외조건은 [기존 I01 체크포인트](ERPModuleV2/stageI01-2026-12-10/CHECKPOINT.md)5항 재개 결과에 저장.
- 실제 READ ONLY 준비점검 PASS: SYNTHETIC dataset1/LIVE0, 영업부 정확명 조직0, HR_PROFILE_READ grant 전체0·유효 grant 보유 DEVELOPER0. 비밀/개인 원문 출력·데이터/권한/감사 쓰기 없음.
- 중단: 실제 대상·기존 grant가 없어 업무 조회/연결 구현 불가. Python/Java 코드 변경·서버실행·실 chart 조회 없음. 업무 수치/보안·감사·회수/모의 통합 NOT TESTED. 연구95개·ERP 회귀 재실행 없음.
- 저장: 기존5문서 갱신 및 Git 제외 .runtime/I01Readiness.java1개. 정상 완료 아님·commit/push 미수행. 다음은 원본/grant 변경 없이 사용할 준비된 실제 대상 환경/dataset/조직·기존 HR grant 확인. 다른 업무 확장 금지.


## 2026-12-10 I01-A — 사전 조사 후 중단

- 최신 사용자 승인: EMP_COUNT1개 최소 ERP 연결 사전 조사/가능 시 구현. 과거10-2미승인을 이 범위만 대체하며 전체10단계/UI 확장 승인이 아니다.
- 확인: 레거시 EMP에는 부서·기준일 count 서비스 없음. EMP3 chart에는 dataset/asOf/HR grant 기반 headcount가 있으나 대상 조직·직접/하위포함·'관리자 이상' 역할 교집합 미확정. 기존 내부 Python은 EMP2 분포 전용, NLU 연결 없음.
- 중단: 신규 집계/SQL 금지·권한/계산 불명확 시 중단 지시 준수. 구현/DB조회/서버실행/실제 감사쓰기/테스트 재실행 없음. 실제 직원 수·ERP 보안/모의 통합 NOT TESTED.
- 저장: [I01 체크포인트](ERPModuleV2/stageI01-2026-12-10/CHECKPOINT.md), 이 STATUS·ROADMAP만 변경. 연구는 자체 STATUS/체크포인트만 저장. 정상 완료 아님, commit/push 미수행.
- 다음: EMP3 chart 또는 별도 승인할 레거시 집계 대상 선택, 정확한 기존 역할·행권한·필수 감사 검증 허용 범위 결정 후 재개. 안전 경계/기존 권한 유지.


## 2026-12-07 최신 승인 — 10-1 설계

- 기준8982732. 완료:모델중립9계층/NLU·도구19후보/사전·보안/근거/CPU측정·독립연구인계6문서 및기존색인/로드맵갱신.
- 완료:설계/소스대조·10시나리오검토,문서107링크/JSON예시1/고유19후보·소스사실5·소스/설정변경0·동일LAN READY.
- 진행 중/승인범위미완료:없음.10-1설계종료.내용f99f054 비공개main push/SHA일치·16변경/신규이력blob보안PASS.종료기록별도전달. [10-1 체크포인트](ERPModuleV2/stage10-1-2026-12-07/CHECKPOINT.md),[검증보고서](ERPModuleV2/stage10-1-2026-12-07/검증보고서.md).
- 미검증/미정:실제챗봇/모델/성능/연구결과·모델선정/라우팅/threshold·외부정책/보존/감사저장. 설계통과와구분.
- 경계:10-2이후구현/설치·학습/외부API/DB·실계정·감사쓰기/V1·연구폴더변경없음.LAN재시작없음.10-1에서종료.

## 이전 상태(보존)

## 2026-12-07 최신 승인 — 9-20

- 완료:공통B형17곳/78내용단위·원문/숫자드릴다운보존,133자동·WAR·실제테마대비/hover/표/키보드PASS。
- 완료:실제299.472초도움말·선택/결과,191.652초안정스크롤·SSE재연결/동일권한·메모리회수PASS. DB/V1/권한정책/모델불변。
- 완료:Private3규칙·수정LAN http://192.168.45.159:18089/Emp3View READY,실제감사쓰기0. 이전172.30주소는현재URL아님。
- 진행 중/승인범위미완료:없음.9-20종료.내용커밋07344c5 비공개main push/SHA일치·신규이력23blob보안PASS.종료기록은별도전달。[체크포인트](ERPModuleV2/stage9-20-2026-12-07/CHECKPOINT.md)부터첫미완료만재개。
- NOT TESTED:물리터치/다른PC·EMP2실제화면·전체Tab순회。[검증보고서](ERPModuleV2/stage9-20-2026-12-07/검증보고서.md)에서자동/재사용과구분。9-20에서종료,10단계미착수。

## 이전 상태(보존)

## 2026-12-07 최신 승인 — 9-19

- 완료:세 기준커밋 비교·실제LAN91초 초기화 재현·원인 확인·최소 수정·프런트128 PASS/Java영향 PASS.
- 완료:실제Local/LAN181.423초·스크롤/선택·가중치/도움말·SSE재연결·동일권한/회수·세션/로그아웃/테마,Oracle/V1/WAR분리·Java27 PASS. 그래프현황 저장(신규개발없음)。
- 완료:문서61링크/JSON5·변경27blob/신규이력27blob 비밀정보0. 내용 커밋 b89fd56a7f22b1bc4dddecc41fdce5f7bf874061 private main push·SHA 일치 PASS。
- 진행 중/승인 범위 미완료:없음.9-19 종료, http://172.30.1.17:18090/Emp3View READY/Private3규칙 유지,Local18091종료/18089보존。
- 재개:[9-19 체크포인트](ERPModuleV2/stage9-19-2026-12-07/CHECKPOINT.md),runtime·검증결과의 첫미완료부터 확인.
- 경계:18089보존·DDL/DML/실계정·감사쓰기/모델변경 없음.신규통계/10단계 미착수.최종LAN유지 예정.

## 이전 상태(보존)
## 2026-12-07 최신 승인 — 9-18

- 완료:배치3개·읽기 전용 LAN 실행/정상 종료·보안 경계 구현, 자동 모의36/Java7·실제 로컬 접속/조회/권한·정상 종료 PASS. 기존18089 서버 보존.
- 완료:Private/UAC·실제 방화벽3규칙/내부IP·정상 종료/정리·최종 LAN 재시작 PASS. 현재 http://172.30.1.17:18090/Emp3View READY 유지。
- 완료:보안 변경23blob/신규이력23blob 검출0·문서82링크/JSON4 PASS. 내용 커밋 62702e13c41d98564d37a98fc61f1a5669c395ca private origin/main push·SHA 일치 PASS。
- 진행 중/승인 범위 미완료:없음.9-18 종료·LAN 서버 유지. 다른 물리기기 실제접속만 사용자 확인 예정。
- 재개:[9-18 체크포인트](ERPModuleV2/stage9-18-2026-12-07/CHECKPOINT.md)와runtime active/host 상태의 첫 미완료부터 계속. 다른 물리 기기 확인은 사용자 인수로구분.
- 경계:DB DDL/DML·실계정/감사 쓰기·V1 변경 없음.10단계 미착수. LAN 완료 후 실행 상태 유지.

## 이전 상태(보존)
## 2026-12-07 최신 승인 — 9-17

- 기준 b876869/9-16 결과 재사용.9-17-1~5 완료·세부 체크포인트 저장.
- 9-17-6 실제 브라우저/권한·회수·계산·맨파워·민감도·Oracle/V1 보호·WAR/문서 저장 완료. Java 영향54 PASS·프런트121 PASS.
- 완료:변경57blob/신규이력57blob 비밀정보 검출0. 내용 커밋 04c6bac7c3d6247c11f869748623f258d3548c7f 비공개 origin/main push·원격 SHA 일치 PASS. 종료 기록 별도 반영。
- 진행 중 작업/이번 승인 범위 미완료:없음.9-17에서 종료. 실제 경과 54.46 분(종료 기록 시각 기준)。
- 결과:[통합검증보고서](ERPModuleV2/stage9-17-2026-12-07/통합검증보고서.md),[이용 안내](emp3/USER_GUIDE.md),[종료 체크포인트](ERPModuleV2/stage9-17-2026-12-07/9-17-6-CHECKPOINT.md).
- 금지:Oracle DDL/DML·실계정/영속 grant·실제 감사 쓰기·V1/기존 모델 변경. 미실행 유지。
- 다음:최종 Git 전달 후9-17 종료.10단계는 별도 지시 전 시작하지 않는다. 재개는 이번 저장 결과/Git 상태의 첫 미완료부터 진행。

## 이전 상태(보존)

## 2026-12-06 최신 승인 — 9-15~9-16

- 기준:6b0655a,9-13/14 완료 결과 재사용.
- 완료:9-15 평가·통계·비교 화면 및 영향/실제 브라우저 PASS。[체크포인트](ERPModuleV2/stage9-15-16-2026-12-06/9-15-CHECKPOINT.md).
- 완료:9-16 통합 영향 회귀 Java95 PASS/프런트117 PASS,실제 브라우저/회수·WAR·Oracle/V1 보호·조회 사전/실행 안내 저장。[보고서](ERPModuleV2/stage9-15-16-2026-12-06/통합검증보고서.md),[체크포인트](ERPModuleV2/stage9-15-16-2026-12-06/9-16-CHECKPOINT.md),[사용법](emp3/USER_GUIDE.md).
- 완료:변경35blob/신규이력35blob 비밀정보검출0·문서97링크/JSON PASS. 내용 커밋e956a6b67f55d2d582f72fe9ffe2180a3324bfa9 비공개 origin/main push·원격 SHA 일치 PASS.
- 진행 중 작업/승인 범위 미완료:없음. 종료 기록 반영 후9-16에서 EMP3 개발 종료.10단계 챗봇은 미착수이며 별도 사용자 지시 필요.
- 경계:실제 감사 쓰기·실계정/영속grant·DB변경·기존데이터/V1변경 금지.10단계 미착수.
- 재개:stage9-15-16-2026-12-06 결과와 Git 상태를 확인하여 첫 미완료부터 진행.

## 이전 상태(보존)

## 2026-12-06 최신 승인 — 9-13~9-14

- 완료 기준:0eb47e9의9-11/12. Oracle 생성/적재·수치 실험/동등성은 불변 결과를 재사용한다.
- 완료:9-13 업무 화면/API·두 조직도/과거시점·접근성·권한별 실제브라우저·114프런트 테스트 PASS. [체크포인트](ERPModuleV2/stage9-13-14-2026-12-06/9-13-CHECKPOINT.md) 저장.
- 완료:9-14 행·필드·기간/직접API·회수/SSE·감사 실패 차단,Java248 PASS/18 SKIP・WAR・DB/V1 보호。[검증보고서](ERPModuleV2/stage9-13-14-2026-12-06/검증보고서.md),[체크포인트](ERPModuleV2/stage9-13-14-2026-12-06/9-14-CHECKPOINT.md).
- 완료:문서73링크/JSON·변경53blob 및 신규 이력 보안 PASS(검출0). 내용 커밋d64398c8d132b99ce0f6f7613973ffb88a955120 비공개 origin/main push·원격 SHA 일치 PASS. 진행 중 작업/이번 승인 범위 미완료 없음. 종료 기록 커밋 후9-14에서 종료하며9-15는 미착수.
- 경계:실제 계정 권한 변경·영속 grant·추가 DB 객체·실제 감사 쓰기 테스트·기존 데이터 삭제/덮어쓰기·V1 변경 금지.9-15 미착수.
- 재개:[이번 기록](ERPModuleV2/stage9-13-14-2026-12-06/개발기록.md)과 단계 결과/검증·Git 상태를 확인하고 첫 미완료부터 계속한다.
## 이전 상태 (보존)

## 2026-12-06 최신 승인 — 9-11~9-12

9-11 신규 E3_ 28테이블·제약/인덱스·검증 합성 데이터 적재를 별도 Oracle 리허설 후 실제 프로젝트 DB에 적용한다.9-12 Java 관리/안전 조회·설정 가능한 연구 계산/임시·확정 상태·Python 동등성·행/필드 인가를 구현한다. 기존 업무 데이터 삭제/덮어쓰기·파괴적 DDL·V1 변경 금지.9-13 이후 미승인.

- 완료:9-8~9-10 내용/종료 커밋90c1673 확인. 기존 결과를 재사용한다.
- 완료:9-11 리허설·실제28테이블/70DDL·full 적재·2,759,026셀 왕복·제약 부정·기존DB 지문 보존 PASS. [별도 체크포인트](ERPModuleV2/stage9-11-12-2026-12-06/9-11-CHECKPOINT.md) 저장. create/load를 반복하지 않는다.
- 완료:9-12 Java 관리/안전 조회·설정·임시/확정·Decimal 동등성·권한/리허설/HTTP·전체 회귀253건(252 PASS/1 SKIP)·WAR/정상 종료. 최종 문서/데이터/신규 변경 보안 PASS. 내용 commit/push·원격 SHA 일치 PASS(4150623a05212ff66c675b8cf3feca805f1b4f2b). 진행 중 작업 없음·이번 승인 범위 미완료 없음.
- 다음:9-12에서 종료.9-13 이후는 새 사용자 지시 전까지 시작하지 않는다. 재개 시9-11 체크포인트·이번 검증보고서/Git HEAD·원격 및 로컬 evidence/final-delivery.json을 확인하고 완료 검증·DDL/적재를 반복하지 않는다. 기존6테이블/업무 시퀀스는 보존; 기존 감사 회귀의 로그 append/감사 시퀀스48→57 예외 및 opt-in 재발 방지는 이번 검증보고서/개발기록에 명시했다.
- 이번 기록: [개발기록](ERPModuleV2/stage9-11-12-2026-12-06/개발기록.md). 중단 시 해당 결과/증거와 Git/DB 적용 상태부터 확인하며 완료 작업은 반복하지 않는다.
## 이전 상태 (보존)

## 이전9-8~9-10 승인/결과 (보존)

9-8 Oracle 물리 설계/DDL·이행·복구 계획,9-9 재사용 Python 합성 생성기(작은 샘플→검증→전체),9-10 계산 실험/권고안을 연속 수행한다. 실제 Oracle DDL/DML·기존 업무 소스·V1 변경 금지. 이전9-7 종료 경계를 이번 지시가 갱신한다.

| 단계 | 상태 | 결과/재개 위치 |
| --- | --- | --- |
|9-8|설계 완료·저장/정적 검증 PASS|docs/emp3/DATABASE.md, db/design/emp3/의 ERD·사전·DDL. Oracle 적용 NOT TESTED|
|9-9|완료·샘플/전체 검증 PASS|python/emp3_lab, data/emp3/sample/full, sample/full-validation.json, reproducibility.json|
|9-10|완료·실험/재현 PASS|docs/emp3/EXPERIMENTS.md, data/emp3/experiments/v1. 제안 설정·부분 초안/확정 구분·23테스트|

완료: 기존9-1~9-7 결과 확인·기준c8b2839·깨끗한 작업 트리. 9-8 설계 완료(28테이블·240컬럼·77FK/정적 검증2개). 9-9 완료(샘플202,182·전체8,161,450 검증/동일 seed 전체 재생성 동일). 9-10 완료(2,500평가/6,000직원-월·통제300사례·기여4시나리오 보존·별도 재현). 문서/데이터/보안 PASS(기존 이력291blob·후보/추적346 검사, 최종 staged113 검출0·추적347개). 진행 중 작업: 없음. 이번 승인 범위 미완료: 없음. 내용 커밋7aeb1664830cf3a0ae91b206ed6596a1e871ca86의 비공개 origin main push 및 원격 SHA 일치 PASS. 종료 기록 반영 후9-10에서 종료한다. 다음9-11은 별도 사용자 지시 및 실제 Oracle DDL/DML 승인·사전 복구 검토 후에만 진행한다. 재개 시 [이번 기록](ERPModuleV2/stage9-8-10-2026-12-06/개발기록.md)과 Git HEAD/원격 및 evidence/final-delivery.json을 먼저 확인하고 완료된 작업을 반복하지 않는다.

## 이전9-1~9-7 승인·재개 체크포인트 (2026-12-05)

승인:9-1~9-7 상세 설계·실제 코드/Oracle 읽기 전용 조사·문서/보안 검증·Private V2 commit/push. 기존 업무 소스·DDL/DML·V1 변경·9-8 이후 실행 금지. 아래1~8단계는 과거 기록이다.

| 단계 | 상태 | 결과 파일 |
| --- | --- | --- |
|9-1|설계 완료·파일 저장|BENCHMARK.md / EMP3_DESIGN.md|
|9-2|설계 완료·파일 저장|emp3/ORGANIZATION.md|
|9-3|설계 완료·파일 저장|emp3/METRICS.md|
|9-4|설계 완료·파일 저장|emp3/CALCULATION.md|
|9-5|설계 완료·파일 저장|emp3/COST.md|
|9-6|설계 완료·파일 저장|emp3/MANPOWER.md|
|9-7|설계 완료·파일 저장|emp3/WORKFLOW_SECURITY.md|

- 완료 단계:9-1~9-7. 저장 결과의 설계 인수 확인 PASS; 실제 구현 검증을 뜻하지 않는다.
- 진행 중 작업: 없음. 9-7까지 완료하고 종료(종료 기록 반영 포함).
- 미완료 항목: 이번9-1~9-7 승인 범위 없음. 후속9-8~9-16·10단계 이후는 미착수이며 현재 구현/DDL 승인이 아니다. 다른 PC·장기 부하 등 기존 미검증은 유지.
- 다음 작업: 사용자 후속 지시 시9-8 ERD/테이블 설계부터. 9-9/9-10은 지정된 경우만 이어가며 실제 DDL/DML은 별도 승인 gate를 따른다.
- 최신 저장: 2026-12-05T19:22:05.6945108+09:00.
- Git 반영: 내용 커밋1d8b887224ab385ae410e1827eec958b3e422160의 origin main push·원격 SHA 일치 PASS. 최종 종료 기록 커밋은 git HEAD/원격 main 기준이며 원시 확인은 이번 evidence/final-delivery.json에 로컬 저장한다.
- 2026-12-06 재개 확인: 기존 종료 기록1cdbbfddc6158c3ed412c82fb4e62a374e856fa9도 원격 main과 일치하고 작업 트리가 깨끗했다. 단계 설계/기존 검증은 반복하지 않았다. 마지막 로컬 전달 JSON의 시간 차이 자료형 오류만 DateTimeOffset끼리 계산하도록 고쳐 확인 기록을 저장한다.9-7 완료 상태를 유지하며9-8은 시작하지 않는다.
- 재개: 이 표→[개발기록](ERPModuleV2/stage9-1-7-2026-12-05/개발기록.md)→해당 결과와 Git 상태를 확인한다. 완료된 작업/유효한 검증을 반복하지 않고 첫 미완료부터 계속한다. 저장·설계 검토·실제 검증·commit·push 상태를 구분한다.

## 보존된1~8단계 현황

갱신: 2026-12-05. 작업 경로 `C:\ERPModuleV2`. 최신 EMP3 기록은 위 재개 체크포인트를 따른다. 이전 실행 검증은 [6~8단계 통합 검증](ERPModuleV2/stage6-8-2026-12-05/검증보고서.md),5단계 설계와1~4단계 기록/생략 결정도 보존한다.

| 단계 | 진행 상태 | 근거/남은 작업 |
| --- | --- | --- |
| 1 | 사용자 결정으로 종료 | 자동 테스트 310개·빌드·WAR/Oracle 연결 성공, V1 해시 차이 0. 추가 실제 브라우저 검증 생략. NOT TESTED는 유지 |
| 2 | 완료（검증 제한 명시） | 외부화·공통 스크립트, Java 209/React·JS 105, 스크립트 6검증 통과. IntelliJ·Gradle·WAR 실행, 정상 종료·포트 반환 확인 |
| 3 | 완료 | 독립 Private 저장소 생성·초기 commit/push·로컬/원격 SHA 일치 확인. V1 미변경 |
| 4 | 완료·ChatGPT 접근 PASS | 사용자 실제 확인: Private 저장소와 AGENTS/STATUS/ROADMAP/PROJECT_CONTEXT/MODULE_CATALOG 읽기, 원격 main 2eac2c0 확인 성공 |
| 5 | 설계 완료 | [재사용 구조 설계](MODULE_REUSE_DESIGN.md)에 논리적 경계·결합·계약·DB·이식 순서·검증 매핑 기록. 실제 모듈 분리/대규모 구조 변경 없음 |
| 6 | 구현·검증 완료 | 승인된 신규 감사 테이블/시퀀스·인덱스만 적용. 커밋 후 best-effort·최소 정보·DEVELOPER 조회·기존 객체 불변·회귀/실제 조회 검증 |
| 7 | 구현·검증 완료 | 제한된 비동기 송신·수신 자격·종료 경합·프런트 재동기화. 실제 모의 계정2탭 재연결/권한 변경/로그아웃 검증 |
| 8 | 구현·검증 완료 | Java→내부 FastAPI 점수 분포·최소 데이터·오류 격리. Java230/React111/Python7 PASS 및 추가 감사 CSRF 회귀. 실제 분석274건/빈 값/장애 격리·활성/비활성 실행·정상 종료 확인 |

6~8단계 당시 승인: 연속 구현·검증, Audit Log 신규 Oracle 테이블·시퀀스 생성, 문서/보안 검증 후 commit/push. 388b8ea로 반영 완료했다. 이 과거 승인을 이번 EMP3 DDL/DML 승인으로 사용하지 않는다. 현재 승인 범위는 맨 위 EMP3 체크포인트를 따른다.

## 미해결·미검증

- 실제 다른 PC 설치, 신규 사용자 숨김 입력·의존성 최초 설치는 기존 NOT TESTED다. IntelliJ 실행 버튼은 2~4단계에서 실제 확인했다. 별도 ChatGPT 접근만 이번 사용자 확인 근거로 PASS로 갱신했다.
- 1단계 실제 계정 브라우저 업무·다중 브라우저 SSE·DevTools 미검증의 생략 결정은 당시 결과로 유지한다. 이번 모의 계정2탭/SSE/감사/분석 브라우저 검증은 별도 현재 근거이며 실제 계정 쓰기 검증으로 바꾸지 않는다.
- 기존 lint는 생성물·의존성을 포함한 경고가 많다. 업무 소스 재작성으로 범위를 확대하지 않는다.
- 브라우저 자동 입력 비밀번호의 출력 위험이 과거 확인되었으므로 이번에는 비밀번호·브라우저 자동 입력을 읽지 않는다.

## 1~8단계 종료 당시 다음 작업(과거 기록)

8단계까지 구현·검증·문서 갱신 완료했다. 후보/추적 파일228개·이력 blob199개 보안 검사와 산출물29개 실제 비밀값 검출0, 종료 후8088/8000 포트 반환을 확인했다. 승인된 origin main commit/push까지 수행하고 종료한다. 이후 “다음 단계”는9단계 후보의 새 범위/완료 조건 확인이며, ML·외부 API·Agent·운영 데이터 이용을 임의로 구현하지 않는다. 실제 모듈 분리도 자동 포함되지 않는다.

## GitHub

- 저장소: https://github.com/devilmath2007-art/ERPModuleV2
- 공개 범위: Private (REST 응답 및 연결 GitHub 도구로 확인)
- 로컬 브랜치: main. 최신 SHA는 `git rev-parse HEAD` 및 최종 전달 결과 기준이다.
- 현재 연결 GitHub 도구의 metadata 및 AGENTS.md 원격 파일 읽기는 기존 PASS. ChatGPT 별도 대화의 위5개 문서 읽기·main 2eac2c0 확인도 2026-12-04 사용자 실제 확인에 따라 PASS다(이번 Codex가 대신 실행한 결과로 표시하지 않음).
- 초기 업로드 SHA: f436b7420c3ee3b5f8c691bacd2f55d542effa81. 이후 최종 기록 커밋은 `git rev-parse HEAD`/원격 main 기준이다.
- 최초 Push는 이메일 보호 정책 GH007로 거절되었다. 로컬 V2 작성자만 noreply 주소로 바꾸고 미게시 원본 커밋은 `refs/local-backup/email-privacy-initial`에 보존한 뒤 새 초기 커밋 업로드에 성공했다. 보호 설정·전역 Git·V1은 변경하지 않았다. 로컬 보존 참조는 업로드하지 않는다.
- V1 보존 최근 실행 근거: 2026-12-05에도1단계 최종 기준13,557파일의 경로·크기·SHA-256 일치, 실제 파일 수13,557·차이0. 기존 Oracle 여섯 테이블 데이터/컬럼·기존 시퀀스 지문 불변 PASS. 신규 감사 기록은 승인 범위로 별도 저장한다.

## 현재 검증의 한계

감사는 커밋 후 best-effort로 무손실 보장이 없고 자동 삭제/보존기간 운영은 도입하지 않았다. Python은 선택 기능이며 현재 로컬 .env에서 활성화했다. 다른 PC 실제 설치·장기 부하·실제 업무 쓰기는 NOT TESTED다. 상세 재현 명령과 실패/수정 이력은 최신 통합 기록을 따른다.
