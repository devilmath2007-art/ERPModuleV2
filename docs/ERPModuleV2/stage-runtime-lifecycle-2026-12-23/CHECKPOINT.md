# 실행 관리 개선

## 원인과 범위

- 기준 HEAD c8bb506. 기존 미추적 CSV/I02_code_review.txt/check-server.bat/docs/AGENTS 이전.md 보존.
- .runtime/start-build.log는2026-12-23 14:06:06 Vite 산출물에서 끝나지만 사용자 Gradle daemon-31188.out.log는14:06:07 BUILD SUCCESSFUL in18s/Success결과 반환/idle을 기록. Gradle·Vite 빌드 실패 아님. wrapper/client 흐름 중단의 정확 사유는 기존 자료로 확정 불가. launch.lock은 점유되지 않았으며8088/8000은 시작 전 비어 있었음.
- 확인된 구조 문제: 매 Start bootWar와 React 빌드·출력 전체 파일 리디렉션·빌드 대기 제한 없음. 종료 중 Get-ManagedProcess 반복 CIM 조회는 exit 경계에서 필드 소실로 신원 오류를 낼 수 있음(기존 정상 종료 로그와 PID 소멸 후에도 오류 보고 사례).

## 최소 변경

- Project.ps1: Build 액션, Start는 검증된 WAR만 사용/SkipBuild 호환, 단계·준비 로그, 정상 Stop 핸들/PID/포트 검사, Python을 이번 명령이 시작한 경우에만 시작 실패 정리. 별도 실행 WAR 복사 유지.
- Project.Common.ps1: SHA256/소스 지문과 WAR 기록 검사, 빌드 전 기존WAR 백업, 소유 빌드 기록과600초 제한/진행 출력, 정상 종료 헬퍼. 타임아웃은 강제 종료하지 않고 소유 기록과 로그를 남기며 살아 있는 빌드가 있으면 다음 작업 거부.
- build.bat 및 Mock Test-ProjectLifecycle.ps1 신규, README 갱신. Analytics.ps1·기존 신원 검사·build.gradle 및 React 포함 의존성·보안/업무코드 무변경.

## 검증

- PS5.1/PS7.7 각각 lifecycle19/기존Java신원18/Python신원6 PASS(총86개 검사). 구문 검사 PASS. 결측/변경 소스·WAR 기록·중복 활성 빌드·다른 프로세스 신원·stop timeout/포트점유·빌드실패/timeout·백업보존·고정 정렬 Mock 포함. 최종교차검사에서 PS5/PS7 문화권 정렬 차이를 발견하여 ordinal 정렬로 수정, 실제 두 셸 동일 소스 지문과 기록 검사 PASS. 기존 PS5 지문과 WAR가 유효함을 먼저 확인한 후 이 작업의 로컬 검증 기록만 고정 정렬로 갱신, 추가 빌드 없음.
- 명시 Build1회 성공. 실행디렉터리 .runtime/builds/934affb18bcd4425ad11b23f8159938a, previous.war 보존, 실제 WAR SHA256 8BC39B1A0E9A495A86749DF1EB757912A8FAF51E8EC351A1E6E9E6177EEF9942 그대로. 초기 새 헬퍼의 Get-FileHash 자동 로딩 실패는 빌드 실행 전 발견, .NET SHA256으로 의존성을 제거하여 해결.
- 기본 Start: Java16532/Python리스너31680·launcher21364, /login200/인증 health PASS. 중복Start는 exit1로 안전 거부하고 기존 서비스 유지. Stop은 두 프로세스 정상 종료/PID 소멸/8088·8000 반환, CIM 경계 오류 없음.
- SkipBuild 재시작: Java1816/Python리스너26280/새 Java run c6cb6e963c7c42498279aece0723ea0d, 기동·login200/Python인증health PASS. 기존WAR/실행WAR/백업 해시 유지, .env는 이전 검증 기준 해시와 일치. launch.lock OS 잠금 해제 확인. Start 두번 모두 빌드 없이 실행.
- Oracle는 기존 공식 시작 절차의 SELECT1만 수행. 로그인·실계정/업무 조회·감사/권한 변경·Oracle DML/DDL·모델 학습·WAR 실행파일 덮어쓰기·commit/push 없음. 기존 정상 WAR/사용자 파일 보존.

## 미검증·종료

- 당시 client 중단의 최초 OS/콘솔 원인, 실제 네트워크 장애·DB down·Java90초/Python20초 timeout·빌드600초 timeout은 실제 장애 주입하지 않음. 빌드/정상종료 timeout은 Mock 검증이며 실제 강제 종료 없음. 다른 PC·사용자 로그인·EMP3 업무는 NOT TESTED.
- 기본 Start에는 최초/소스 변경 후 명시 build.bat 필요. 이전 WAR를 자동 최신으로 인정하지 않는다. 현재 서버는 정상 실행 상태로 유지하고 사용자 확인 대기.
