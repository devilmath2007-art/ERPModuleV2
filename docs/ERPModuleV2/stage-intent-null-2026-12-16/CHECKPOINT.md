# intent 누락 수정 1단계 — 소스·Oracle 비접속 검증 완료

## 1. 재현과 원인

- 승인 범위는 보고된 3단계 COUNT 의도 누락 수정이다. 부분 검색/조건 누적/화면 재설계/새 데이터 기능은 제외한다.
- `영업 (가상) (SALES)` → `직접 소속 인원` → `2025-12-31`을 실제 Nlu/Dialogue/erp_interpret로 재현했다. 분류기 없음은 최종 ANALYSIS_READY/intent=null, 기존 저장 모델은 최초 예측 TREND가 그대로 남아 최종 ANALYSIS_READY/intent=TREND였다. 기존 어댑터는 이 잘못된 의도를 그대로 전달했다.
- Nlu의 슬롯용 OPERATION_RULES와 동결 legacy second_stage의 표현 범위가 다르다. 직접 소속 인원은 COUNT/HEADCOUNT 슬롯이지만 legacy 의도 판정에서는 근거 없음으로 남았다. Dialogue._merge는 EMP_COUNT 의도를 병합하지 않았고 required_slots/refresh는 의도 누락을 READY의 차단 조건으로 검사하지 않았다.
- Java의 단일조직/EMP_COUNT/COUNT/HEADCOUNT/기준일 검사는 그대로이며 잘못된 null READY도 기존에는 UNSUPPORTED로 내려갔다. 사전 회귀 테스트가 이 동작을 실패로 재현했다.

## 2. 최소 수정

- 연구 nlu.py: legacy 함수 원문을 변경하지 않고, 실제 직원 대상과 명시적 단일 COUNT/LIST 슬롯이 있을 때만 의도 판정을 정렬한다. 분석/평균 등 기존 우선 판정은 유지한다. 그 밖의 슬롯이 완성돼도 의도가 없으면 intent 확인으로 보류한다. 의도나 조회 동작을 기본값으로 만들지 않는다.
- 연구 dialogue.py: 명시적 COUNT 입력으로 미확정 초안의 의도를 병합하고 이후 날짜 입력에서도 보존한다. 기존 COUNT 버튼을 사용자가 직접 선택한 근거도 반영한다. intent 확인 라벨만 추가했으며 예산3회/조직 선택/전환·충돌 정책은 유지한다.
- ERP EmpCountChatbot.java: ANALYSIS_READY의 intent가 null/빈 문자열/문자열 아님이면 기존 계약 검증에서 HTTP502로 거부한다. 실제 미지원 업무 응답과 구분하며 업무 조회를 호출하지 않는다. 유효하지 않은 의도를 EMP_COUNT로 대신 설정하지 않는다.
- 테스트는 연구 tests/test_erp_interpret.py의2개, ERP EmpCountChatbotTest.java의2개 회귀만 추가했다. erp_interpret.py/Java 업무 서비스/React/인가/감사/SSE 계산 코드는 변경하지 않았다.

## 3. 검증 결과

- Python111 PASS/FAIL0/ERROR0/SKIP0: `python -B -m unittest -q tests.test_erp_interpret tests.test_contract`. 마지막 무명시 COUNT 방지 assertion 추가 후 해당1개만 재검증 PASS, 나머지110개의 유효 결과 재사용. 저장 모델은 로드만 했으며 fit/모델 저장/동결 holdout 예측 재평가 없음.
- Java63 PASS/FAIL0/ERROR0/SKIP0: EmpCountChatbotTest43(최종 재검증), ChatbotPermissionTest20(영향 없는 유효 PASS 재사용). `gradlew.bat test --tests ... -x buildReact -x syncReact -x processResources --console=plain`. 전체 테스트/React 빌드/WAR 실행 없음.
- 새3단계 Python 회귀: 모델 없음/저장 모델 모두 두 번째 입력에서 EMP_COUNT, 마지막 날짜 후 ANALYSIS_READY/EMP_COUNT/COUNT/HEADCOUNT/SALES/2025-12-31, 누락 없음, gate=false. 직원 수를 명시하지 않은 조직+날짜 입력에서는 COUNT 생성/READY 실행 없음.
- 새 Java 계약 회귀: 첫/둘째 CLARIFICATION_REQUIRED와 chart 호출0회, 셋째 COUNT_RESULT/77명과 chart1회. 77은 합성 Mock 응답이며 Oracle 인원수가 아니다. null/빈 intent READY는502 및 chart0회. 기존 FTE/실제 미지원/조직·기간·직원/권한 거부·회수/감사/이력 관련 회귀 유지.
- 초기 Python 회귀에서 기존 FTE·버튼 선택·명시 직원 목록의 누락 의도도 드러났다. 기존 기대를 완화하지 않고 동일한 명시 근거 처리로 해결했으며 최종111개 통과했다.

## 4. 보존·미검증

- 실제 Oracle 접속·DDL/DML/계정/권한·감사 쓰기 없음. 8088/8089/8000/8001 조작·배포·브라우저 실검증 없음. V1 접근/변경 없음. 기존 미커밋/미추적/백업 보존.
- 실제 Python→HTTP→Java 서버 전체 통합 및 실제 브라우저는 NOT TESTED. Python 실모듈 회귀와 Java 모의 해석 응답 검증은 별도 수행했으며 실제 서버 통합 PASS로 표현하지 않는다.
- 기존8000과8001의 직원 목록 계약 차이는 이번 수정/적용 대상이 아니며 남아 있다. 이번 소스는 실행 중 서버에 적용하지 않았다.

## 5. 저장 상태·다음 한 동작

- 업무 소스5개(연구 nlu.py/dialogue.py/test_erp_interpret.py, ERP EmpCountChatbot.java/EmpCountChatbotTest.java)와 두 STATUS/본 체크포인트만 이번 단계에서 변경했다.
- ERP main HEAD64296d7, 연구 main HEAD0088b70 유지. stage/commit/push 없음. ERP git diff --check PASS. 연구 원본3개가 HEAD부터 CRLF이므로 같은 줄바꿈을 보존하고 `git -c core.whitespace=cr-at-eol diff --check` PASS(설정 저장/줄바꿈 전체 변환 없음).
- 다음은 사용자 보고 확인 후 승인된 적용·통합 검증 범위를 확정하는 단계다. 서버 갱신이나 부분 검색/연속 조건 구현을 자동으로 시작하지 않는다.

## 6. 실제 통합 사전 검증 — 2026-12-16, 계약 불일치로 중단

- 실제 listener: 8088 Java33624(기존 표준 WAR),8089 Java30176(기존 natural-v3 검증 WAR),8000 Python28976,8001 Python17872. 기록의 Python24216/20864는 listener 부모 launcher이고 run ID와 일치한다. 포트 충돌 없음. 기존 설정은 유지했다.
- 두 Python `/internal/health`는 ready/apiVersion1. 기존 내부 인증 헤더로 `/internal/v1/chatbot/interpret`에 지정 대화의 누적 prefix를 전송했다. dataset SYN-full-009a46312bca, businessDate2026-12-16, 조직 후보 SALES/영업(가상). 비밀정보 출력 없음. HTTP 어댑터의 intent가 내부 intent_candidate에 해당한다.

|입력 단계|8000 및8001 실제 응답|판정|
|---|---|---|
|영업 (가상) (SALES)|CLARIFICATION_REQUIRED, intent TREND, operations 비어 있음, missing operations|관찰|
|직접 소속 인원 추가|CLARIFICATION_REQUIRED, intent TREND, COUNT/HEADCOUNT, missing as_of|의도 병합 기대 불일치|
|2025-12-31 추가|ANALYSIS_READY, intent TREND, COUNT/HEADCOUNT, SALES,2025-12-31, missing 없음,gate=false|FAIL: EMP_COUNT 아님|

- 최종 requestId:8000 `72d42074-5bbc-47ad-86bb-e9d20987e529`,8001 `7ab174de-2125-45ce-ad83-13ec3f4b6418`。 총6개 HTTP 해석 응답을 확인했으며 정밀 응답시간은 NOT TESTED.
- 실행 연구 worker는 같은 연구 경로의 erp_interpret.py이다.8000 하위 PID18324는 오늘10:20,8001 하위 PID20436은12월14일16:14 시작이다. nlu.py/dialogue.py 최종 수정은 오늘13:40으로 두 worker 시작 이후다. 실제 응답도 수정 전 저장 모델의 TREND 잔존 동작과 일치한다. 장기 실행 worker의 이전 코드 유지가 원인 후보이며, 프로세스 메모리 자체를 검사하거나 재기동하여 해소 여부를 검증하지는 않았다.
- 8088 표준 WAR 수정시각은12월15일17:51, Java 수정 소스는 오늘13:39이므로 이번 Java 계약 수정도 해당 WAR에 포함되지 않았다. 두 포트의 지정 흐름은 동일하게 실패했으며, 과거 직원 목록 계약 차이를 이번에 재검증한 것은 아니다.
- 장애 발견 시 중단 지시에 따라 실제 Java 질문 API/브라우저/Oracle 조회는 실행하지 않았다. 최종 실제 인원수·Java 처리 결과·감사 기록·현 세션 권한 회수/SSE·화면 영향은 NOT TESTED. 기존 Python111/Java63 PASS와12월15일 실계정 보안 결과는 재사용하되 이번 실제 통합 PASS로 간주하지 않는다.
- 이번 Oracle 접속/감사 INSERT/DDL/DML/계정·권한 변경/서버 재시작·종료/설정·업무 소스 변경/V1 접근/commit·push 없음. 임시 권한·DB 상태를 만들지 않아 복원 대상 없음. 변경 파일은 STATUS와 본 체크포인트뿐이다.
- 다음 최소 작업은 별도 승인하에 실제 실행 worker와 WAR에 수정 코드를 안전하게 적용하고 같은 대화를 재검증하는 것이다. 포트 전환이나 권한 우회는 하지 않는다.

## 7. Python만 최신 코드 반영 및 HTTP 재검증 — PASS

- 사용자 승인 범위에서 표준 설정 FASTAPI_URL=http://127.0.0.1:8000/FASTAPI_PORT8000 확인.8001은 별도 검증 환경으로 변경하지 않았다. Analytics.ps1의 runtime ID·실행 파일·시작 시각 검증 후 Stop/Start 사용, 정상 종료와 포트 해제 PASS. Windows PowerShell 별도 호출은 실행 정책으로 거부되어 상태 변경 없이 끝났으며, 정책 변경 없이 현재 PowerShell에서 같은 스크립트를 실행했다.
-8000 launcher24216→35000, listener28976→31192, 연구 worker18324→12340. 새 launcher13:59:32/worker13:59:35 시작, RunId f3724d21ca36465b97e9794b8098e82e. 실행 경로는 전후 동일: ERP python/.venv launcher, C:/Python312/python.exe 서버, C:/Users/User/.conda/envs/condamin/python.exe 연구 worker, C:/PythonStudy/Condamin/ERPChatbotResearch/erp_interpret.py --serve. 수정시각13:40 이후 시작 및 실제 동작 변화로 반영을 확인했다. 모듈 메모리 해시 검사는 하지 않았다.
- health HTTP 응답 ready/apiVersion1. 새 candidateVersion5da72469-11b0-4e4c-aa3d-5cc8a996c819로 같은 dataset/조직 후보/기준 업무일을 사용하여 누적 대화3회를 전송했다.

|입력|HTTP|상태/의도|operation/measure|조직/날짜|
|---|---|---|---|---|
|영업 (가상) (SALES)|200|CLARIFICATION_REQUIRED/TREND|없음/없음|SALES/없음|
|직접 소속 인원 추가|200|CLARIFICATION_REQUIRED/EMP_COUNT|COUNT/HEADCOUNT|SALES/없음|
|2025-12-31 추가|200|ANALYSIS_READY/EMP_COUNT|COUNT/HEADCOUNT|SALES/2025-12-31|

- requestId 순서:07ca0280-a8b9-4747-bce9-33900782cf19,eabb77f2-400e-495c-96e6-9eb143ec61f6,a0737b77-c2b5-4c1e-a37c-6c095b73aaf3. HTTP intent는 내부 intent_candidate 직렬화 필드다. 최종 missing_required=[],budget_used2/max3,gate_allowed=false(실제 ERP 조회는 Java 검증 대기). 오류 응답 없음. 첫 단계의 TREND 후보는 실행되지 않으며 명시 COUNT 후 교정·유지되어 이번 재현의 잘못된 TREND/null READY는 재발하지 않았다. 별도의 무의도 READY 자동 테스트는 기존 Python111/Java63 PASS를 재사용했다.
-8001 listener17872/worker20436,Java8088 PID33624/8089 PID30176 유지. 실제 Oracle 조회·감사·권한 변경/Java WAR·React·SSE 수정 없음. 소스/모델/설정 변경·commit/push 없음. 실행 관리 runtime 파일은 기존 절차로 갱신했고 STATUS와 본 기록을 추가했다.
- 이번 Python HTTP 검증 PASS로 종료.8001 구코드 및 Java WAR 미적용은 그대로이며 Java 전체 통합/브라우저/실제 인원수 NOT TESTED. 후속 작업 자동 착수 없음.

## 8. Java 최신 WAR 빌드 및 적용 시도 — 신원 검사 차단으로 중단

- 기존8088 PID33624/표준 WAR/runtime e18cf6ee557a403f8e495969b18bbe02/시작2026-12-15T08:52:53.1246650Z 확인. Java 소스는12월16일13:39, 기존 WAR는12월15일17:51로 수정 미반영이었다.
- 기존 빌드 절차의 bootWar만 실행하고 React 빌드·동기화 제외. BUILD SUCCESSFUL,compileJava/processResources UP-TO-DATE,bootWar 실행. 새 WAR SHA256 4D56BEFDDFC8CA19F6305A64AD6DF95147E3DE226B0B54498D54F8898A347DFB. 기존111 Python/63 Java 검증 재사용,불필요한 전체 테스트 없음.
- 기존 Project.ps1 Stop은 Python까지 종료하므로 사용하지 않고 동일 관리 체계의 Java 전용 stop 신호를 준비했다. 신호 생성 전 기존 Project.Common.ps1 Get-ManagedProcess가 Process identity mismatch를 발생시켜 종료 신호는 생성되지 않았다. 실패 시 중단 원칙에 따라 재시작·실제 챗봇 조회로 진행하지 않았다.
- 읽기 전용 원인 확인: PID33624/java.exe/WAR 경로/run ID 모두 일치. 실제 UTC 시작시각과 JSON의 DateTime 값을 정규화하면 동일하다. PowerShell7 JSON 자동 날짜 변환으로 CreatedUtc가 System.DateTime이지만 Get-ManagedProcess111행은 ISO 문자열과 직접 비교하여 오판한다. Analytics.ps1은 이미 날짜 정규화 처리하지만 Java 공통 함수에는 없다. 이 작업에서는 함수 수정/검사 우회/설정 변경 없음.
- 최종8088 PID33624/login HTTP200,8089 PID30176,8000 PID31192,8001 PID17872 유지. 실행 중 Java 최신 코드 적용은 NOT TESTED/미완료. 디스크 WAR는 새 빌드로 교체되었으나 정상 재기동 전이므로 실행 버전 반영을 주장하지 않는다.
- 실제3단계 Java↔Python↔Oracle/최종 인원/권한·감사/SSE/EMP3 업무 화면은 NOT TESTED. 무의도 READY 차단 등은 기존 Java Mock63 PASS 근거만 유지. 실제 Oracle 접속·감사 INSERT·권한 변경/React 소스·Python·V1·8089 변경/commit·push 없음. 생성물은 Gradle WAR/관련 빌드 산출물,문서 변경은 STATUS와 본 체크포인트다.
- 다음 최소 작업: 실행 관리 날짜 비교 호환성 문제를 승인된 범위에서 해결한 뒤8088만 안전하게 재기동하고 기존 권한으로 통합 검증한다. 이번 단계는 여기서 중단한다.

## 9. 실행 관리 날짜 비교 최소 수정 — 비파괴 검증 PASS

- 사용자 승인으로 scripts/Project.Common.ps1 Get-ManagedProcess만 수정. PS7 JSON DateTime/기존5.1 ISO 문자열을 검증하여 UTC ticks로 비교한다. 문자열은 명시적 Z/offset과 최대7자리 소수초만 허용하고 invariant culture로 파싱,실패 시 거부한다. DateTime Unspecified/빈 값/null도 거부. 시차가 있는 같은 시각은 같고1 tick(100ns) 차이는 거부한다.
- 기존 PID 조회·java.exe 이름·WAR 경로·run ID·시작시각 검증은 유지하고 실제 반환 PID도 요청 PID와 비교한다. Project.ps1의 Stop/Start/시작대기 호출부는 변경하지 않았다. 기존 전체 Test-ProjectScripts.ps1은 실제 runtime 기록/포트/stop 호출을 포함하므로 실행하지 않았다.
- 신규 scripts/tests/Test-JavaProcessIdentity.ps1은 AST로 해당 함수만 로드하고 Get-CimInstance를 모의 구현한다. 실제 종료 신호/서버/Oracle 접근 없음. 정상 문자열·UTC/Local DateTime·+09:00·JSON 역직렬화,±1tick·잘못된 날짜·빈/null·시간대 누락·Unspecified·다른 PID/반환PID·경로·run ID·프로세스 이름 총18건을 PowerShell7.7.0 및 Windows PowerShell5.1.26100.10248에서 각각 PASS(FAIL0)했다.
- 실제 기존 runtime 기록을 통한 읽기 전용 Get-ManagedProcess 호출도 PID33624 정상 판정 PASS.8088/8089/8000/8001 PID33624/30176/31192/17872 유지. 재시작·종료/Oracle/Java·Python·React·권한·감사·SSE 변경/Git commit·push 없음.
- 변경 파일은 실행 관리 스크립트1개/신규 모의 테스트1개/STATUS 및 본 체크포인트. 다음 승인 단계에서8088 재시작을 진행할 신원 검사 문제는 해결됐으나 실제 정상 종료·재시작 및 통합 결과는 NOT TESTED이며 이번 단계에서 수행하지 않는다.

## 10. 8088 최신 WAR 안전 적용 시도 — 정상 종료 FAIL로 중단

- 신원 확인 PASS PID33624/run ID e18cf6ee557a403f8e495969b18bbe02. WAR 경로 C:/ERPModuleV2/build/libs/ERPModuleV2-0.0.1-SNAPSHOT.war,빌드시각2026-12-16 14:05:28,크기63747484 bytes,SHA256 4D56BEFDDFC8CA19F6305A64AD6DF95147E3DE226B0B54498D54F8898A347DFB 일치. 재빌드 없음. 기존 전체 Stop은 Python까지 종료하므로 동일 관리 체계의 Java stop 파일 신호만 사용했다.
- 신호 후 기존45초 기한까지 Get-ManagedProcess로 대기했으나 PID33624 종료 실패. 강제 종료/신규 프로세스 시작/임의 복구 없음. 디스크 WAR는 최신이지만 실행 버전은 기존 상태이며 새 WAR 적용 미완료다.
- stderr의 종료 호출 경로 ManagedShutdown.lambda$ready$0→AbstractApplicationContext.close/doClose에서 ClassNotFoundException:ch.qos.logback.classic.spi.ThrowableProxy 관찰. 실행 중 WAR가 앞 단계에서 교체된 사실은 있으나 교체와 종료 예외의 인과관계 및 다른 종료 지연 원인은 이번에 확정하지 않았다. 로그 근거를 보존하고 추가 변경 없이 중단했다.
- 최종8088 PID33624 listener 유지/login HTTP200. 종료 중 예외가 있어 기본 화면 응답만으로 서버 전체 정상 판정 불가.8089 PID30176,8000 PID31192,8001 PID17872 유지. 새 서버 시작/새 실행 버전 검증/업무 API·챗봇·Oracle 통합은 NOT TESTED.
- 이번 변경은 .runtime/e18cf6ee557a403f8e495969b18bbe02/stop 신호와 STATUS/본 기록. stop 신호는 삭제하지 않았다. 서버 자체 종료 로그 외 소스·설정/Oracle/권한·감사·SSE/Java·Python·React/V1 변경·commit·push 없음. 다음은 종료 예외의 읽기 전용 원인 조사와 승인된 복구 절차 확정이 필요하다.

## 11. 종료 예외·스레드·WAR 대조 — 안전 복구 불명확으로 중단

- 기존 ManagedShutdown36행 context.close는 IOException/InterruptedException만 처리한다. stderr의 NoClassDefFoundError는 처리되지 않아 erp-local-stop 스레드 종료로 이어졌다. doClose1202행 경고 기록 중 LoggingEvent→ThrowableProxy 로딩 실패가 발생했다. 최초 경고 원인은 이 실패에 가려져 확인 불가다.
- jcmd33624 Thread.print -l을 .runtime/8088-shutdown-thread-diagnostic.txt에 기록했다. erp-local-stop 없음,Tomcat container-0는 StandardServer.await에서 생존하고 다른 웹 스레드도 남아 있다. 감시 스레드의 교착 대기가 아니라 종료 중 예외로 감시 스레드가 사라진 상태다. 재신호를 처리할 스레드가 없으며 새 소스 수정은 현 JVM에 적용되지 않는다.
- 현재 WAR ZIP 및 내부 logback-classic1.5.38.jar CRC 무결성 PASS,ThrowableProxy.class 존재. 배포 당시 보존 아카이브 .runtime/chatbot-use-deploy-20261215/ERPModuleV2-chatbot-use-20261215.war hash A42B4F5FB5CF605E83956F963A9AFF1D78837EA804CE678175FFD49005E5E16D는 당시 체크포인트와 일치한다. 현재 WAR4D56BEFD…와 내부 logback CRC/크기는 같으나 ZIP header offset은55886697→55886723으로26바이트 이동했다.
- 앞 단계에서 실행 중 아카이브를 bootWar로 덮어쓴 것은 보존상 실수이며 지연 클래스 로딩 실패의 유력 원인이다. 다만 실행 JVM 캐시의 실제 읽기 위치나 최초 context.close 실패 예외는 확인하지 못했으므로 원인 전체를 확정하지 않는다. 향후 빌드는 실행 중 아카이브와 별도 경로로 준비하고 정상 종료 후 교체해야 한다(이번 구현 없음).
- 기존 ManagedShutdownTest는 올바른 run ID 파일만 context.close를 호출하는 Mock 검증이며 현 JVM 복구나 클래스 로더 정상 여부를 보장하지 않는다. 소스 원인이 확정되지 않아 수정·불필요한 테스트 재실행 없음. 안전한 정상 복구 수단이 확인되지 않아 강제 종료/agent 주입/실행 아카이브 복원/재신호/새 프로세스 시작 없이 중단했다.
- 최종 포트/PID8088:33624,8089:30176,8000:31192,8001:17872 유지. 새 WAR 실행·실제3단계 대화·Oracle 조회/감사·업무 화면 검증 NOT TESTED. Oracle·권한·감사·SSE·모델/업무 소스 변경·V1 접근·commit·push 없음. 생성 파일은 위 runtime 진단1개와 STATUS/본 기록뿐이다.

## 12. 명시 승인된 장애 JVM 종료·분리 WAR 복구·브라우저 검증 PASS

- PID33624 실제 경로/run ID/시작시각을 기존 신원 함수로 재검증했다. .runtime/8088-recovery-before-threads.txt에서 종료 감시 스레드 소실,실행 중 SQL/업무 요청 스택 미관찰 확인(모든 순간의 무작업을 보장하는 것은 아님). 기존 배포 WAR와 최신 WAR 보존 확인 후 사용자 명시 승인에 따라 검증된 Process handle 하나만 Kill/WaitForExit,8088 포트 해제 확인. 다른 서비스 종료 없음.
- 최신 WAR를 .runtime/recovery-8088-a6445861a55f438bad1ac546d28663bd/ERPModuleV2.war로 복사,해시4D56BEFDDFC8CA19F6305A64AD6DF95147E3DE226B0B54498D54F8898A347DFB 검증. 실행 중 파일과 빌드 경로 분리. 기존 실행 환경과 시작 옵션을 재사용하고 새PID35508/시작2026-12-16T05:40:01.8931160Z/run ID a6445861a55f438bad1ac546d28663bd로 실행.14:40:13 Tomcat8088 시작,ready/login200/CSRF 생성 PASS.
- runtime process.json 및8088-recovery-process.json에 WarPath/RuntimeDirectory/해시/시각 기록. 기존 공통 함수는 표준 WAR 경로 고정 검사하므로 분리 경로 자동 관리 호환성은 아직 해결하지 않았다. 신규 소스 수정 금지 범위를 지켰으며 기존 start/stop 재사용 전 새 경로 검증 지원이 필요하다. 임의 일반 stop.bat 사용 금지.
- 사용자 직접 로그인 완료 후 브라우저 메인 devil2026/DEVELOPER 확인 PASS.EMP3 조직도 기준일2025-12-31/23개 허용 노드 표시 PASS. 기존 권한에 챗봇 버튼 표시/초기화 PASS,권한 부여·회수·계정 변경 없이 수행했다.
- 실제3대화: 영업(가상)(SALES)→조회 동작 확인(1/3),직접 소속 인원→기준일 확인(2/3),2025-12-31→직원 수 조회 완료/영업(가상)1명/허용 범위 내 기준일 재직자·직접 주 소속 중복 제외/합성 자료. 조직도 SALES 직접1명·하위 포함20명과 구분하여 일치 확인. 이전 질문·확인 응답도 유지. 기존 코드에서 EMP_COUNT 검증 후에만 COUNT_RESULT를 반환하며 실제 서버 결과까지 완료했다. Python raw HTTP 의도는 앞 단계에서 이미 확인했고 이번 브라우저에서 raw JSON은 별도 수집하지 않았다.
- 새 로그 Python 내부 통신3회200/NONE,208/37/80ms. request IDs e2e1f01e-8f4c-43d2-97e2-30854bd21df2,60c21e34-3300-4bae-90a3-d2f618747b69,402b87fb-568a-428b-a5a7-6798b46ab6ad. 최종audit_request_id6e926a09-fe17-46ad-97d3-1cc0cf094bfa는 상관 ID이며 Oracle 감사 INSERT 행 ID 증거로 간주하지 않는다. 새stderr0bytes.
- 최종 PID8088:35508/8089:30176/8000:31192/8001:17872. 브라우저 정상 로그인과 EMP3·챗봇 조회로 실행 복구 PASS. Oracle 감사행별 건수/SQL tracing/권한 회수·감사 장애·SSE 정밀 검증 NOT TESTED. 로그인·조회 시 기존 필수 감사 경로를 유지했고 수동 Oracle DML/권한·계정·업무 데이터·스키마 변경 없음. 현재 계정 권한은 이전 예상과 달리 사용 가능 상태였으나 이번 작업에서 변경하지 않았다.
- 생성·갱신: runtime 진단/분리WAR/프로세스 기록·로그,STATUS/본 기록. Java·Python·React 신규 소스 변경/V1 접근·commit·push 없음. 앞서 수정한 화면 확대 CSS는 이14:05 WAR 이후 작업이므로 이번 실행 WAR에 미포함. 복구 후 추가 개발 없이 종료한다.
