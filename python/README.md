# 내부 점수 분포 서비스

Python 3.12.10 / FastAPI 0.165.1 / Uvicorn 0.55.0을 검증했다. 직접 의존성은 requirements.in, 전체 고정 버전은 requirements.lock이다. 프로젝트 루트 공통 스크립트가 가상환경을 관리한다. 다른 PC 실제 설치는 별도 검증 대상이다.

브라우저 공개 endpoint·CORS·Oracle 드라이버·외부 API·ML/LLM 의존성은 없다. 127.0.0.1에만 bind하고 `X-Internal-Key`를 일정 시간 비교한다. 내부 health도 인증한다. Java가 유일한 업무 인가/DB 진입점이다.

POST `/internal/v1/emp2/distribution`: requestId, points, bucketWidth만 허용한다. 정수 점수 0~1,000,000,000, 최대10,000개, 본문1MiB, 구간100개를 검증한다. bool/float/string/null·추가 필드는 거절한다. `[lower, upper)`이며 마지막 구간만 최댓값을 포함한다. 빈 입력은 같은 경계와0건이다. 검증 오류에 입력 내용이나 인증 키를 되돌려주지 않는다.

환경은 스크립트의 allowlist로 격리한다. DB_*·OPENAI_API_KEY가 상속되면 실행을 거절한다. 로그/정상 종료 marker는 보호된 `.runtime/python/<실행ID>`에 있고 가상환경·로그·키는 Git에서 제외한다. 프로세스 식별 실패나 점유 포트는 강제 종료하지 않는다.

테스트(루트에서 시작):

```powershell
Push-Location python
./.venv/Scripts/python.exe -m unittest discover -s tests
Pop-Location
$env:ERP_ANALYTICS_INTEGRATION='true'
./gradlew.bat test --tests '*Analytics*'
```

Java 실제 연결 테스트는 관리 Python이 실행 중이어야 한다. 환경 변수 opt-in이 없으면 해당1개 테스트는 NOT TESTED/skip이다. 운영 스크립트 장애 검증은 별도 서버가 없는 상태에서 `scripts/Test-AnalyticsScripts.ps1`로 수행한다. 실제 연결 테스트 도중 Python 종료 시험을 동시에 실행하지 않는다.

기본 계약 참고: [FastAPI 보안](https://fastapi.tiangolo.com/tutorial/security/first-steps/), [Pydantic strict mode](https://docs.pydantic.dev/latest/concepts/strict_mode/).
