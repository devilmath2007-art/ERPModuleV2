# 1단계 Java↔Python 응답 계약 — 2026-12-17

## 1. 원인 확인·결론
- Java 설정/AnalyticsClient 기본값/기존실행기록은8000. 현재 source erp_interpret.py97~98은직원조회의도(EMP_LIST/EMP_REPORT 등)에employee_query를반환하고Java512~518도동일의도에만문자열을요구한다. UNSUPPORTED라는status만으로필드필수여부를판정하지않으며그때의intent가직원조회이면필수다. 조직명단요청의빈검색어는정상조건이며가짜직원식별자를삽입하지않았다.
- 실제8000/8001에동일4질문을전송(총8회):COUNT READY/EMP_COUNT/검색어필드없음,LIST READY/EMP_LIST/검색어빈문자열,상세 READY/EMP_REPORT/검색어SYN-E00001,직원명단FTE UNSUPPORTED/EMP_LIST/검색어빈문자열. 누락/계약오류재현없음.12월15일실패의정확한과거원인은확정불가.12월16일갱신이후의현재실행환경은정상으로판정,소스수정·재시작불필요.

## 2. 실행 경로
-8000 listener30504/launcher28864/run ID035c9484a15146df8bd72ba582cbb56d/worker26936(2026-12-16 15:12:19).8001 listener17872/launcher20864/worker20436(12월14일).둘다서버실행-m app.server,ERP python/.venv launcher와C:/Python312/python.exe,연구worker는condamin/python.exe -B C:/PythonStudy/Condamin/ERPChatbotResearch/erp_interpret.py --serve.
- 서버working directory는기존Analytics.ps1의ERP/python,worker는research_worker.py의root(cwd=self.root) 계약을재사용확인.프로세스명령줄로는cwd자체를독립계측하지않았다. ERP_CHATBOT_RESEARCH_ROOT와실제worker명령경로일치.기존8001을임의종료하지않았다.
-8088 PID27436/기존분리WAR·설정유지,8089 PID30176 유지.이단계종료·재시작·WAR교체없음.

## 3. 검증
- 기존Python tests.test_erp_interpret:25 PASS/FAIL0/ERROR0/SKIP0.기존Java EmpCountChatbotTest:44 PASS/FAIL0/ERROR0/SKIP0.조직·기간·명시직원/계약검증·권한거부·회수/감사실패·세션회귀포함.새테스트추가없음.프런트/전체프로젝트빌드없이해당Java test만실행,Gradle관련로그.runtime/contract-verify-20261217.log.
- 실제8088의devil2026 DEVELOPER로그인후같은대화:
  1.2025-12-31 기준 영업 (가상) 직접 소속 직원 수 알려줘→영업(가상)1명/직접주소속/합성자료.
  2.2025-12-31 기준 영업 (가상) 직원 명단→직원목록1명,김민수/SYN-E00031/영업(가상).
  3.2025-12-31 기준 직원 SYN-E00031 상세 정보→김민수직원종합보고/재직/직급6/HEAD·MANAGER/2025-01-01~2026-01-01미만평가·성과.기존MANAGER v1/임시점수66.98/결측구분등정상표시.
  4.2025-12-31 기준 영업 (가상) 직원 명단 FTE→미지원안내,추가결과실행없음.기존COUNT/LIST/REPORT카드각1개유지.안내의'직접 주 소속 직접 소속 인원만 지원합니다'중복표현은기존문구변환결과로이번계약범위에서수정하지않았다.
- Python단독HTTP와Java모의테스트,실제브라우저통합성공을구분해기록했다.실제일반계정차단/SSE회수재현/감사행별DB대조는NOT TESTED.인가·필수감사경로는무수정유지,실조회는기존서버를통해수행했다.

- 추가 새 대화의 SYN-E00001 직접 상세 브라우저 검증은 완료 확인을 하지 못해 NOT TESTED. 위 상세 성공은 직원 목록 조회 후 이어진 질문이며, 독립 EMP_REPORT 계약은 Python HTTP에서 확인했다.

## 4. 보존·변경
- 변경파일은ERP docs/STATUS.md/본체크포인트뿐.테스트로그·통상테스트산출물갱신외운영소스/연구소스·문서수정없음.Oracle업무데이터·계정·권한·스키마DML없음,기존감사수정·삭제없음.실조회에서기존필수감사기록만발생.V1접근없음,기존미커밋/미추적보존.Gitstage/commit/push없음.

## 5. 종료
- 현재실제8000의응답계약과직원수·명단·상세·미지원응답정상확인으로1단계완료.백그라운드/하위에이전트/예약작업없음.다음기본날짜·인원기준개선은사용자승인전착수하지않는다.
