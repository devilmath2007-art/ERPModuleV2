# 6/7단계 실제 커밋·SSE 검증 준비

## 2026-12-23 후속 실행 완료 및 7/7단계 문서 갱신

- 5단계 Oracle 롤백 통합 테스트: 2 PASS / 0 FAIL / 0 SKIP. 6단계 실제 Oracle COMMIT·SSE 통합 테스트: 1 PASS / 0 FAIL / 0 SKIP.
- 실제 HTTP SSE 수신 및 권한 회수 후 동일 시험 세션403 검증 PASS. 시험 데이터 정리 완료 `.cleaned`와 대응 manifest 존재 확인.
- 기존 Oracle 데이터 보존은 테스트 내부 검증 결과에 근거하며 별도 수동 조회는 수행하지 않았다. 기존 main·운영 서버 변경 없음. 실제 사용자 브라우저 로그인·화면 검증까지 완료했다는 의미는 아니다.
- 아래 NOT RUN/SKIP 및 실행 금지 설명은 준비 당시의 역사적 기록으로 보존한다. 후속 실행은 완료됐으며 최종 GitHub 반영 후보 테스트4개·문서3개 총7개의 문서 상태는 READY다. commit/push/merge는 별도 지시 전 진행하지 않는다.
- 이번 문서 갱신에서는 Oracle 접속·테스트 재실행·런타임/manifest 내용 출력 없이 지정 문서3개만 수정했다.

## 근거·범위

- GitHub feature/emp3-grant-batch-editor와 독립 GrantTest HEAD는 d755cd5e97f1b930e83d552dd2d1f6783f85c7be. 제품 SSE/권한 서비스 파일에 로컬 차이 없음. 원본 main과 기존 서버/로그인 세션은 사용·변경하지 않음.
- 5단계 Oracle rollback 통합2 PASS 및 기존 Java/React PASS는 사용자 확인 결과를 재사용하며 이번에 재실행하지 않음.
- 서비스 batch가 같은 트랜잭션에서 grant와 감사 헤더/상세를 저장하고 GrantChanged를 발행. 실제 Emp3Events.grantChanged의 AFTER_COMMIT -> PermissionEvents.invalidateEmp3 -> 비동기 전송 -> emp3-changed 경로를 사용한다.
- 새로운 위험 점검으로 관련7개 테이블의 활성 USER_TRIGGERS만 SELECT,0건 확인. 그 외 Oracle 쓰기/COMMIT 실행 없음.

## 준비된 테스트

- Emp3GrantCommitSseOracleTest: 이중 opt-in 환경변수 게이트. 임시 DEVELOPER/OPERATOR2개, GC6_ 데이터셋/조직1개, HR_PROFILE_READ 부여1회·회수1회만 실제 커밋하도록 작성. 13종/EDIT_PERIOD 등5단계 항목은 반복하지 않는다.
- 첫 COMMIT 전에 .runtime/grant-commit/<run>.json에 임의 run ID, dataset/조직/계정 ID·합성 이름, 사전 요청 UUID2개, 기존 계정/권한/감사 지문4개를 원자적으로 저장. 비밀번호·DB URL·프로브 인증키·쿠키 값은 저장하지 않는다.
- 127.0.0.1 임의 포트의 별도 테스트 전용 Spring 서버와 Java HttpClient SSE 스트림을 사용한다. 생산 Emp3Events/비동기 PermissionEvents와 실제 SseEmitter를 재사용하며, 기존8088/Python/Edge는 건드리지 않는다. 시험 종료 시 자기 테스트 서버만 종료한다.
- 합성 OPERATOR만 허용하는 무작위 메모리 키 기반 테스트 인증 필터와 전용 GC6_SESSION 쿠키 사용. 실제 사용자 로그인이나 생산 로그인/CSRF/관리 API 필터를 재검증하는 시험은 아니다. CSRF는 비활성화하지 않으며 시험 HTTP는 GET뿐이다. 관리 변경은 실제 서비스/JPA 트랜잭션 호출, 생산 인증·인가 관련 기존 결과는 별도 근거로 재사용한다.
- 부여 전403 -> 부여 트랜잭션 안에서는 독립 Oracle 연결에 grant0/SSE0 -> 커밋 후 SSE 프레임 emp3-changed 수신·권한200·감사1쌍 -> 회수 커밋 후 SSE 수신·동일 HTTP 세션403·감사2쌍을 각각 검사한다. 기존 실사용 계정 세션이나 React 화면 동작의 성공으로 확대 해석하지 않는다.

## 정리·복구 안전장치

- 기존 지문 일치부터 확인하고 정확한 run/ID/계정명·역할·비로그인 암호 sentinel, dataset/조직 이미지·기간, grant capability/범위·소유자, 사전 요청 UUID에서 유도한 감사 키·실행자·대상·헤더 관계를 검사한다. prefix/LIKE만으로 삭제하지 않는다.
- 동일 트랜잭션에서 대상 행을 잠그고 신규 상세 -> 신규 감사 헤더 -> 남은 시험 grant -> 시험 조직 -> 시험 dataset -> 시험 계정 순서로 정리. 삭제 건수/이미지/FK 불일치나 다른 변경 발견 시 전체 정리를 롤백하고 manifest 보존. 기존3 grant/17 상세를 삭제하지 않는다.
- 정리 커밋 후 기존 지문과 소유 행 삭제 결과를 확인하고 <run>.cleaned 기록을 남긴다. 장애 중단 후에도 manifest로 정리만 재실행 가능. 정리 성공 전에 같은 시험을 무작정 재실행하지 않는다. 다른 사용자의 동시 변경으로 지문이 바뀌면 원래 상태로 되돌리려 하지 않고 정리를 중단·보고한다.
- 감사 시퀀스 NEXTVAL은 통상2회 소비되며 실패 시에도 공백이 남는다. ACCOUNT_SEQ는 사용하지 않고 모든 시퀀스를 초기화하지 않는다. 새 감사 삭제는 이 시험이 만든 정확한 헤더/상세에 한정하며 별도 승인이 필요하다.

## 현재 검증

- 신규 테스트 컴파일 PASS. Emp3GrantCommitPlanSafetyTest4 PASS(소유 manifest/기존 ID·이름/원본 dataset/감사 키·지문 거부).
- ERP_GRANT_COMMIT_IT=false에서 실제 커밋 시험1 SKIP/NOT RUN. Oracle COMMIT·DML·SSE 테스트 서버 실행·기존 시험 반복·React/WAR 빌드·Git commit/push 없음.
- READY는 준비 완료 판정이며, 실제 커밋/SSE/정리 성공은 아직 NOT RUN. 기존 동시 사용자 변경, 네트워크/기동 실패, 실제 복구·정리는 실행 후 결과를 별도로 판정한다.

## 다음 실행 명령 — 아래 승인 후에만

필요 승인: 임시 계정2개/dataset1개/조직1개 커밋, HR 권한 부여·회수 및 신규 감사 헤더/상세 각2건, 감사 시퀀스 소비, manifest로 식별한 신규 데이터·신규 감사만 정리 DELETE/COMMIT, loopback 임의 포트 테스트 서버 실행·종료. 기존 계정·권한·감사 수정/삭제나 기존 서버 재시작은 포함하지 않는다.

```powershell
Set-Location C:\ERPModuleV2-GrantTest
. .\scripts\Project.Common.ps1
Set-ChildEnvironment (Get-ProjectSettings)
$env:ERP_GRANT_COMMIT_IT='true'
$env:ERP_GRANT_COMMIT_APPROVAL='COMMIT_OWNED_FIXTURES_AUDITS_CLEANUP_AND_SEQUENCE_GAPS'
.\gradlew.bat test --tests jin.boot.erp.emp3.Emp3GrantCommitSseOracleTest -x buildReact -x syncReact --console=plain
```

중단 후 정리만 수행할 때는 동일 승인 범위에서 실제 생성된 manifest의 정확한 경로를 아래 환경변수에 지정하고 위의 동일 테스트 명령을 실행한다. 새 fixture·서버를 만들지 않고 소유 데이터 정리만 한다.

```powershell
$env:ERP_GRANT_COMMIT_RECOVERY_MANIFEST='C:\ERPModuleV2-GrantTest\.runtime\grant-commit\<실제 run ID>.json'
```

준비 단계는 여기서 종료하며 실제 커밋 명령은 실행하지 않는다.
