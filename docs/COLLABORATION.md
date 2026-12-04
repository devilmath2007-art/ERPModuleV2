# 비공개 GitHub 협업

사용자는 목표·요구·주요 설계·필요한 인증/외부 접근을 결정하고 최종 결과를 확인한다. ChatGPT는 방향·분석·기술 검토·작업 지시·결과 검토·재사용 전략을 지원한다. Codex는 로컬 분석·구현·검증·기록 및 승인된 Git 작업을 수행한다. GitHub는 공통 소스·안전한 개발 기록의 기준이다.

## 시작과 전달

AGENTS → STATUS → PROJECT_CONTEXT 및 요청 단계 ROADMAP → 관련 설계/모듈만 확인한다. 과거 일지를 모두 읽을 필요는 없다. 작업 종료 시 STATUS와 해당 단계 기록을 갱신하고 범위·검증·다음 작업을 전달한다. 설치/실행은 README로 통일한다.

저장소·브랜치·현재 SHA는 STATUS의 GitHub 항목 및 실제 `git remote -v`, `git branch --show-current`, `git rev-parse HEAD`가 기준이다. 문서 안에 자기 자신을 포함한 커밋의 SHA를 고정해 순환 갱신하지 않는다. 최종 전달 메시지에 실제 최신 SHA를 제공한다.

## Git 작업과 보안

- 사용자 승인 범위에서만 commit/push/branch 변경을 수행한다. 2026-12-04 초기 승인에는 V2 독립 Private 저장소·초기 업로드와 2~4단계 문서가 포함되었고, 추가 지시로 4단계 접근 PASS·5단계 설계·6~8단계 계획/기록의 commit/push가 승인되었다. V1 remote/이력은 변경하지 않는다.
- 업로드 전 `scripts/Test-RepositorySafety.ps1`로 후보·index·도달 가능한 Git 이력을 검사한다. .env, 개인 설정, 캐시, build/dist, 로그, 프로세스 상태, 원본 manifest CSV는 제외한다. 실제 비밀번호·토큰 값은 출력하지 않는다.
- `.env.example`, Gradle Wrapper, lockfile, 코드·테스트·필요 fixture·공통 스크립트·검토된 문서는 포함한다. .gitignore는 과거 이력을 지우지 않는다. 이력에 비밀정보가 있으면 업로드를 중단하고 보존 가능한 정리 방안을 사용자에게 보고한다.
- 저장소 충돌은 덮어쓰지 않는다. force push·이력 삭제·외부 배포는 별도 승인 없이는 하지 않는다. Private 업로드도 실제 데이터베이스 변경 승인이 아니다.

## ChatGPT 연결 확인

GitHub 커넥터가 제공하는 접근 가능 저장소 범위와 로컬 Git 인증은 별개다. 현재 연결 계정의 읽기 확인만으로 다른 ChatGPT 대화의 접근 성공을 선언하지 않는다. 이 작업에서 저장소 읽기가 성공해도 그 범위를 명시한다.

**2026-12-04 접근 검증 PASS:** 사용자가 ChatGPT에서 ERPModuleV2 Private 저장소의 AGENTS.md, docs/STATUS.md, ROADMAP.md, PROJECT_CONTEXT.md, MODULE_CATALOG.md를 실제 읽고 원격 main `2eac2c0`을 확인했다고 보고했다. 근거는 사용자 측 실제 확인이며 Codex가 그 별도 대화를 대신 조작한 것은 아니다. 이 결과는 해당 계정/대화·확인 커밋의 범위로 남기고 모든 미래 연결 성공으로 확대하지 않는다.

다른 계정/대화에서 연결할 때는 GitHub 앱 연결·필요 저장소 허용 후 실제 파일 읽기를 확인한다. 서비스 UI의 인증·권한 승인이 필요하면 사용자가 직접 처리한다. 비밀번호·PAT·토큰을 프롬프트로 전달하지 않는다. 기존 확인 이후 다른 PC 설치 등 무관한 NOT TESTED 항목은 그대로다.

짧은 요청 예: “현재 상태 확인해”, “다음 단계 진행해”, “6단계 진행해”, “6~7단계 연속 진행해”, “기존 모듈을 재사용해”. 5단계 설계 완료 후 다음 단계는 Audit Log이며, 상세 정의와 DB 승인 조건은 ROADMAP을 따른다. 설계 문서의 존재는 6~8단계 구현 승인이 아니다.
