# ERPModuleV2

EMP3 9-1~9-16 개발을 완료했다. Oracle 합성 자료·Java 관리/연구 평가·React 조직/인사/평가·통계·보안/Audit/SSE를 통합했다. 실제 검증/미검증은 [STATUS](docs/STATUS.md)와 [통합보고서](docs/ERPModuleV2/stage9-15-16-2026-12-06/통합검증보고서.md),직접 실행·읽기 전용 화면 확인은 [EMP3 이용 안내](docs/emp3/USER_GUIDE.md)를 따른다. 실제 계정에 HR 권한을 자동 부여하지 않는다.10단계 AI 챗봇은 시작하지 않았다. 아래 과거 단계 메모는 당시 상태이며 최신 계약을 우선한다.

Java 21 / Spring Boot / Spring Security / React / Vite / Oracle 기반 관리 시스템이다. Thymeleaf 공통 메뉴에 React 업무 화면을 통합하며 Spring Boot WAR 한 개로 실행한다.

## 처음 설치

1. 비공개 저장소 접근 권한을 확보하고 Clone 또는 다운로드한다. 저장소의 실제 연결 상태는 [현재 상태](docs/STATUS.md)를 확인한다.
2. Windows, JDK 21, Node.js(현재 검증 24.22.2), npm(11.19.1), Git을 준비한다. Gradle은 포함된 Wrapper 9.6.0을 사용한다. Oracle JDBC 의존성은 Gradle에서 해결한다.
3. Oracle 연결을 준비한다. 기존 서버를 사용하는 경우 기존 SCOTT/FREEPDB1 및 업무·계정 테이블 접근 권한이 필요하다. 새 Oracle 환경은 동일 스키마·시퀀스·권한·초기 데이터 준비가 별도이며 이 프로젝트 스크립트는 Oracle 설치·DDL·데이터 초기화를 하지 않는다. V1과 공유하는 로컬 DB를 변경하지 않는다.
4. 프로젝트 루트에서 `setup.bat` 실행. `.env`가 없으면 템플릿을 만들고 DB 정보를 입력받는다. 비밀번호는 숨김 입력한다. 기존 `.env`는 덮어쓰지 않는다. 프런트 의존성이 없을 때만 `npm ci`를 실행하며 버전을 업그레이드하지 않는다.
5. `check-env.bat`로 환경과 Oracle 읽기 전용 연결, 포트를 점검한다.
6. 최초 설치·소스 변경 후에는 `build.bat`로 React 포함 통합 WAR를 명시적으로 빌드한다. 이후 `start.bat`은 빌드 없이 검증된 WAR를 시작한다. 표시된 주소(기본 [localhost:8088](http://localhost:8088))를 연다. React 개발 서버는 필요 없다.
7. `stop.bat`로 해당 스크립트가 시작한 V2만 정상 종료한다. 다른 서버나 IntelliJ 실행은 해당 실행 도구에서 종료한다.

설치 위치는 달라도 된다. `.bat`는 자신의 위치를 기준으로 동작한다. 인터넷 의존성 다운로드 및 Oracle 네트워크 접근은 별도로 필요하다. 실제 다른 PC 검증 여부는 STATUS를 확인한다.

## 공통 환경설정

`.env.example`을 기준으로 `.env`에 `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `SERVER_PORT`를 설정한다. 실제 값은 Git·문서·명령행에 넣지 않는다. `.env`는 Java properties 문법이며 따옴표를 붙이지 않는다. setup은 공백·역슬래시·유니코드를 안전하게 이스케이프한다. 임의의 shell dotenv 도구로 읽지 않는다. 수정 시 Java properties 규칙을 지키고 비밀번호를 화면 공유·도구 출력에 노출하지 않는다.

Spring Boot의 `spring.config.import=optional:file:./.env[.properties]`가 파일을 읽는다. 작업 디렉터리는 저장소 루트여야 한다. OS 환경변수가 `.env`보다 우선하며 명령행/Spring 표준 설정 우선순위가 적용된다. 스크립트도 동일한 파일과 OS 우선순위를 사용한다. 필수 DB 설정이 없으면 값 대신 누락된 이름만 오류로 표시한다. SERVER_PORT 기본값은 8088이다.

`.env`와 `.runtime`은 현재 사용자·SYSTEM·Administrators 접근으로 제한한다. 기존 별도 사용자에게 부여한 명시적 ACL이 있다면 소유자가 추가 검토해야 한다. 평문 파일이므로 사용자 계정 자체의 보안과 백업 제외도 필요하다. 실행 로그·프로세스 식별 기록은 `.runtime`에 두고 Git에서 제외한다.

IntelliJ: 기존 ERPModuleV2 실행 구성을 사용하고 Working directory를 `$PROJECT_DIR$`로 둔다. 모듈 ERPModuleV2.main, 메인 jin.boot.erp.ErpModuleV1Application을 유지한다. 플러그인 없이 같은 `.env`가 로딩된다. 선택적으로 VM 옵션 `-Derp.browser.enabled=false`를 지정하면 기존 브라우저 열기를 생략한다. IntelliJ 실행은 IDE Stop으로 종료한다.

직접 실행(저장소 루트):

```bat
gradlew.bat bootRun --args="--erp.browser.enabled=false --erp.bootstrap.enabled=false"
gradlew.bat bootWar
java -Derp.browser.enabled=false -Derp.bootstrap.enabled=false -jar build\libs\ERPModuleV2-0.0.1-SNAPSHOT.war
```

직접 실행의 정상 종료는 해당 콘솔 Ctrl+C를 사용한다. `stop.bat`는 자신이 관리한 Java/Python만 제어한다. 일반 운영은 `build.bat` → `start.bat`, 종료는 `stop.bat`, 재시작은 정상 종료 성공을 확인한 뒤 `start.bat`이다. `start.bat -SkipBuild`도 호환되지만 이제 기본 시작 역시 빌드를 수행하지 않는다. `bootRun`/직접 Java 실행은 별도 개발 경로이며 관리 스크립트로 종료하지 않는다.

`build.bat`는 기존 WAR를 `.runtime/builds/<id>/previous.war`로 보존하고 빌드 로그를 같은 디렉터리에 기록한다. 기본 제한600초는 `build.bat -BuildTimeoutSeconds 900`처럼 조절할 수 있다. 시간 초과 시 관련 없는 프로세스나 Gradle Daemon을 종료하지 않고 빌드 신원/로그를 남긴다. 해당 명령이 실제 종료되기 전에는 새 빌드·시작을 거부한다. 시작은 `.runtime/war-build.json`의 소스 지문·WAR SHA256을 확인하므로 파일만 존재하는 오래된 WAR를 최신으로 간주하지 않는다. 기록이 없거나 소스가 달라지면 `build.bat`가 필요하다.

시작 단계와 로그 경로를 콘솔에 표시한다. Python 준비20초, Java HTTP 준비90초, Java 정상 종료45초/Python15초 제한을 사용하며 Oracle 연결은 기존 JDBC connect/read 제한5초/10초를 유지한다. 점유 포트·중복 V2가 있으면 종료하지 않고 시작을 거절한다. 종료 시 신원 확인 후 고정 프로세스 핸들로 기다리고 PID 소멸·포트 반환을 별도로 확인하며, 시간 초과 시 강제 종료하지 않는다. 기존 실행 WAR는 새 run 디렉터리로 분리하여 보존한다.

공유 DB의 최초 계정 생성용 `scripts/Initialize-Developer.ps1`는 일반 설치/점검/시작에 사용하지 않는다. 별도 승인 없는 계정 생성은 금지한다. 기존 [보안 초기 설정 기록](SECURITY-SETUP.md)은 초기화의 역사적 참고다.

## 테스트와 구조

```bat
gradlew.bat test
gradlew.bat build
cd front
npm test
npm run build
```

전체 Java 테스트는 접근 가능한 기존 Oracle와 `.env`가 필요하다. 기존 업무 쓰기는 Mock, 실제 Oracle 업무 테이블은 읽기 전용으로 검증한다. `AuditReadIntegrationTest`만 승인된 신규 감사 테이블에 감사 기록을 쓴다. DB 구조·계정 초기화를 테스트 준비로 실행하지 않는다. 환경을 확보할 수 없으면 해당 통합 테스트를 NOT TESTED로 기록한다. `npm run lint`는 현재 의존성/생성물도 검사하여 경고가 많다. 성공 종료 코드와 경고 없는 상태를 혼동하지 않는다.

| 경로 | 역할 |
| --- | --- |
| src/main/java/jin/boot/erp | 업무·인증·권한·설정 |
| src/main/resources/templates | Thymeleaf 메인·공통 메뉴·비교용 기존 화면 |
| front/src | React 화면·API·검증·공통 UI |
| scripts, 루트 *.bat | 설치·환경점검·통합 시작/정상 종료 |
| src/test, front/src/*test*, test-data | 기존 자동 회귀 테스트·CSV fixture |
| docs | 설계·계획·상태·모듈 후보·단계별 기록 |

GitHub 업로드 전 `powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts\Test-RepositorySafety.ps1`를 실행한다. 검사 범위·결과와 Git 협업 절차는 [협업 문서](docs/COLLABORATION.md)를 따른다. 개발 작업 전에는 [AGENTS.md](AGENTS.md), [STATUS](docs/STATUS.md), 관련 [ROADMAP](docs/ROADMAP.md)을 확인한다.

## 감사 로그와 선택적 Python 분석

감사 저장은 기본 활성이다. 별도 승인된 DB 적용 절차와 비파괴 복구는 [db/README.md](db/README.md)를 따른다. 기존 DB를 자동 초기화하지 않는다. 감사 저장 실패는 업무 커밋을 되돌리지 않으며 안전한 경고·실패 카운터로 표시한다. 관리자 권한 화면의 감사 조회는 DEVELOPER만 사용할 수 있다.

분석 기본값은 비활성(`ERP_ANALYTICS_ENABLED=false`)이다. 활성화할 경우 Python 3.12와 `.env`의 `ERP_ANALYTICS_ENABLED=true`, `FASTAPI_URL=http://127.0.0.1:8000`, `FASTAPI_PORT=8000`, 서버 전용 `INTERNAL_API_KEY`(32자 이상 무작위 값)가 필요하다. 키는 안전한 로컬 도구로 생성하여 보호된 `.env`에만 저장하고 화면·명령행·소스에 출력하지 않는다. 기존 DB 설정을 덮어쓰지 않는다. `.env.example`에는 실제 키를 넣지 않는다.

`setup.bat`는 분석 활성 시 `python/.venv`와 고정 requirements.lock을 설치/점검한다. `check-env.bat`는 내부 인증 health를 점검하며, `start.bat`는 Python 준비 후 Java를 시작한다. Java 시작 실패 시 이번에 새로 시작한 Python만 정상 종료한다. `stop.bat`는 실행 ID·PID·생성시각·실행 경로가 일치하는 양쪽 프로세스만 정상 종료한다. IDE/직접 Java 실행에서는 `powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts\Analytics.ps1 -Action Start`로 Python을 따로 실행하고 같은 명령의 `-Action Stop`으로 종료한다. 분석 비활성에서는 Python 설치·실행이 필수가 아니다.

EMP2 화면의 “점수 구간 분포 분석”은 기존 기간 검증·EMP2_READ를 재사용한다. Java가 Oracle를 읽고 비식별 점수만 loopback FastAPI에 전달한다. Python에는 DB 자격정보를 전달하지 않는다. 분석 장애는 분석 요청만 실패시키며 기존 통계·업무 API는 유지한다. Python 계약·테스트는 [python/README.md](python/README.md)를 참고한다.

## 2026-12-06 EMP3 9-11~9-12

신규 Oracle 적용·복구/재개·안전 조회/관리 API·변경 가능한 연구 계산 설정은 [EMP3 구현 계약](docs/emp3/IMPLEMENTATION.md)을 따른다. 기존 데이터·시퀀스·V1은 보존하고 신규 E3_28테이블 및 검증 합성 full 경계만 적용했다. 현재 실제 계정에 인사/급여/평가 권한을 자동 부여하지 않으며, 신규 API는 명시한 행/필드/기간 grant가 없으면403이다. 백엔드만 구현했으며 React 화면/통합 챗봇은 이번 범위 밖이다.

초기 연구 설정은 외부 Spring 속성 `erp.emp3.cap=120`, `floor=0`, `alpha=0`, `min-actual=.9`, `default-score=60`, `allow-estimated=false`, `tolerance=10`, `ordinal-points=0,25,50,75,100`, `scale=2`를 쓴다. 설정 prefix는 모두 `erp.emp3.`이며 OS 환경변수(예: ERP_EMP3_MIN_ACTUAL), 별도 외부 properties 또는 실행 인수로 바꾼다. 모델 항목의 가중치/정책/기본값/c/상한은 새 버전으로 관리한다. 키/비밀번호는 인수로 전달하지 않는다. `ERP_EMP3_ENABLED=false`로 신규 HTTP 경로를 비활성화할 수 있다.

## 2026-12-06 EMP3 9-13~9-14

React17업무 구분/두 조직도·현재/과거시점·공통 테마와既存 API를 연결하고 서버 행/필드/기간·민감 조회 fail-closed 감사·기존 SSE 무효화를 통합했다. 상세 사용/재사용 의존성과 권한·테스트 경계는 [EMP3 UI 및 보안](docs/emp3/UI_SECURITY.md)을 기준으로 한다. `/Emp3View`는 인증 화면이며 HR 권한을 자동 부여하지 않는다. 테스트 전용 신원은 WAR에 포함하지 않는다. 기존 DB 객체/실제 계정/V1 변경 없음.9-15 이후 미착수.

## EMP3 9-17 사용자 검토 반영

이름 중심 목표·실적, 공통 설명, 기여 계산 경로, 계층 맨파워와 임시 가중치 민감도 이용은 [EMP3 이용 안내](docs/emp3/USER_GUIDE.md)를 따른다. 안전한 미리보기는 기존 승인 리허설/localhost·테스트 신원만 사용한다. 기본 포트 점유 시 `./scripts/Emp3-Preview.ps1 Start -Port 18091` 및 동일 포트 Stop을 사용한다. 기존 데이터를 생성/수정하거나 실제 계정 권한을 부여하지 않는다. [9-17 검증보고서](docs/ERPModuleV2/stage9-17-2026-12-07/통합검증보고서.md), [현재 상태](docs/STATUS.md).

## EMP3 내부망 미리보기 (9-18)

현재 PC만: `preview-local.bat`, 같은 신뢰 내부망: `preview-lan.bat`, 정상 종료: `preview-stop.bat`. LAN은 Windows Private 프로필 및 UAC가 필요하고 선택 IPv4/인터페이스·로컬 서브넷으로 제한한다.18089 점유 시 기존 프로세스를 보존하고 빈 포트를 출력한다. READY 콘솔의 URL·합성 계정으로 접속한다. [실행·계정·방화벽·종료 안내](docs/emp3/USER_GUIDE.md),[9-18 검증](docs/ERPModuleV2/stage9-18-2026-12-07/검증보고서.md).
