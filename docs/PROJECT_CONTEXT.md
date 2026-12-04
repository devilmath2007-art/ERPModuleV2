# ERPModuleV2 확정 설계와 개발 환경

이 문서는 고정 설계의 기준이다. 진행 상태는 STATUS, 단계 승인·완료 조건은 ROADMAP, 행동 규칙은 AGENTS, 설치는 README에서 관리한다.

## 프로젝트와 원본

현재 작업 경로는 `C:\ERPModuleV2`, 원본 완성본은 `C:\ERPModuleV1`이다. V1과 역사적 참고 원본 `C:\SpringBoot\SpringBootHR`, `C:\SpringBoot\react`는 읽기 전용이다. 그 안에서 빌드·설치·테스트를 실행하지 않는다. Java 패키지는 jin.boot.erp, 메인은 jin.boot.erp.ErpModuleV1Application을 유지한다. Gradle rootProject.name은 ERPModuleV2이며 예전 group/application 표시는 독립 동작에 문제가 없어 유지했다.

## 검증된 환경

| 구성 | 버전/기준 |
| --- | --- |
| Java / Gradle | 21 / Wrapper 9.6.0 (Groovy DSL) |
| Spring Boot / Security | 4.1.1 / 7.1.1 |
| Spring Framework / Hibernate | 7.0.9 / 7.4.5.Final |
| Tomcat / HikariCP | 11.0.24 / 7.0.2 |
| React / Vite | 19.3.1 / 8.3.5 |
| Node / npm | 24.22.2 / 11.19.1 (現PC 검증 환경) |
| UI / HTTP | React Bootstrap 2.10.10, Bootstrap 5.3.8, Axios 1.21.0 |
| Oracle | 사용자 확정 26ai, FREEPDB1/SCOTT, JDBC 메타데이터 23.26.2 |
| 포트 / 패키징 | Spring Boot 기본 8088, Vite 개발 5173, 실행 가능 WAR·내장 Tomcat |

세부 버전의 기준은 build.gradle, Gradle Wrapper, front/package-lock.json과 실제 빌드다. 별도 승인 없이 업그레이드하지 않는다.

## 공유 Oracle 정책

V1과 V2는 같은 DB·SCOTT 스키마를 공유한다. 별도 사용자를 만들지 않는다. 2~4단계 및 이번 5단계/6~8단계 설계 작업은 기존 구조·업무 데이터·계정·권한·시퀀스 변경을 금지한다. `ddl-auto=none`, `spring.sql.init.mode=never`를 유지하며 schema.sql/data.sql 자동 초기화를 하지 않는다. EMP2_SEQ·ACCOUNT_SEQ 등 기존 시퀀스를 재생성·초기화하지 않는다.

향후 명시 승인 단계에서는 테이블 추가·변경이 가능하나 V1 호환성과 복구를 먼저 검토하고 재현 가능한 SQL로 관리한다. V1 코드 수정은 별도 사용자 승인이 필요하다. 이번 문서의 확장 방향은 DB 변경 승인이 아니다.

## 보존할 업무 및 화면 설계

Thymeleaf는 메인·공통 메뉴를 소유하고 React는 DEPT·EMP·EMP2를 제공한다. URL은 `/`, `/DeptSelectView`, `/EmpSelectView`, `/Emp2SelectView`이다. 중복 React 부서 메뉴를 추가하지 않는다. 인증·관리 UI 확장은 이미 구현된 역할 정책을 유지한다.

기존 Thymeleaf 관리 Controller·템플릿은 비교용으로 보존하며 `hr.legacy-views-enabled=true`는 기존 화면 회귀 테스트에만 사용한다. 기본 실행에서 `/dept`, `/emp`, `/emp2`는 노출하지 않는다. 새 프로필은 임의로 만들지 않는다.

기존 Entity/Repository/Service와 REST Controller를 재사용한다. Dept/Emp/Emp2.jsx의 Axios 호출은 front/src/api/*Api.js로 분리한다. Vite `/api` 프록시는 localhost:8088을 가리키며 개발 포트는 5173이다. 서버 포트를 바꾸면 개발 프록시도 관련 작업에서 확인한다. 통합 실행은 Gradle buildReact → syncReact → processResources로 WAR에 최신 자산을 넣는다.

- DEPT: 전체/상세/등록/수정/삭제, 번호 1~99, 부서명 UTF-8 14바이트·지역 13바이트, 입력 중/blur 중복 확인, 소속 EMP 삭제 제한. 과거 Thymeleaf 중복 URL `/dept/check?deptno=...`와 validation.js는 비교용으로 보존한다.
- EMP: 전체/상세/등록/수정/삭제, 번호 중복·입력 검증·DB 제약처리·연관 부서 유지.
- EMP2: 점수 CRUD, 합계/평균, 이름/기간/기준/임계값 통계, CSV 전체 검증·원자성·중복 규칙·오류 유지. 기존 `/emp2/statistics`, `/emp2/upload` 비교용 구현 보존.
- 정확한 바이트·숫자·날짜·NULL·반올림·CSV 규칙은 기존 [react-feature-map.md](react-feature-map.md)와 실제 Service/테스트를 함께 확인한다. 해당 문서의 예전 테스트 수치는 역사적 결과다.
- 회원가입, 로그인/로그아웃, BCrypt, Remember-Me, 승인 대기/승인, DEVELOPER/OPERATOR/USER, 12개 업무 권한, USER 개별 조회·승급·강등, 최신 세션 권한 재검사, SSE 알림을 보존한다.

## 외부 설정·실행 관리

현재 표준 키는 DB_URL, DB_USERNAME, DB_PASSWORD, SERVER_PORT다. `.env`는 로컬 전용 Java properties이며 Spring Boot 표준 config import와 스크립트 공통 파서가 읽는다. OS 환경변수를 우선한다. IntelliJ/Gradle/WAR는 저장소 루트를 작업 디렉터리로 사용한다. 비밀값은 서버 전용이며 React에 전달하지 않는다.

setup/check/start/stop.bat → scripts/Project.ps1 → Project.Common.ps1로 공통화했다. 시작은 기존 통합 WAR를 사용한다. `.runtime`의 실행 ID·PID·생성시각·WAR 경로로 프로세스를 확인하며 ManagedShutdown은 일치하는 로컬 종료 파일을 받으면 Spring context를 닫는다. HTTP 종료 API·Actuator·외부 포트를 추가하지 않는다. 기존 브라우저 열기는 유지하되 스크립트/검증 실행에서 끌 수 있다.

현재 모듈을 실제 분리하지 않는다. [5단계 설계](MODULE_REUSE_DESIGN.md)는 단일 WAR 안의 논리적 경계와 현재 인증/권한/SSE 결합을 명시한다. 상세 재사용 시에는 기존 코드/테스트 묶음을 선별하고 호스트의 설정 차이만 최소 수정한다.

후속 단계의 번호와 범위는 6=Audit Log, 7=SSE 고도화, 8=Python·FastAPI 통합으로 2026-12-04 사용자 지시에 따라 설계했다. 상세 API/실패 정책/검증·DB 승인 조건은 [ROADMAP](ROADMAP.md)이 기준이다. 설계 완료와 구현 완료를 구분한다. 6단계 감사 저장은 기존 업무 보호를 위한 커밋 후 best-effort 안이며 무손실 감사를 보장하지 않는다. 전용 감사 테이블은 실제 DDL/쓰기 승인 전의 제안이다. 7단계는 최신 상태 재조회 방식과 기존 서버 인가를 유지한다. 8단계는 Java를 유일한 브라우저/DB 진입점으로 두고 Python에는 점수 분포 계산에 필요한 비식별 최소 값만 전달하며 기존 Java 통계를 대체하지 않는다.

FASTAPI_URL, FASTAPI_PORT, INTERNAL_API_KEY는 8단계 구현 후 분석 활성일 때만 사용할 예정이며 현재 필수 설정·구현이 아니다. OPENAI_API_KEY·ML·AI Agent는 더 이후의 별도 범위이고 8단계에서 강제로 도입하지 않는다.

## 협업과 역사적 결정

비공개 V2 GitHub 저장소를 소스·기록의 기준으로 사용한다. 인증/연결 상태는 STATUS와 COLLABORATION에서 관리한다. 소스·설계·테스트와 안전한 문서만 공유하고 로컬 자격정보/로그/캐시/산출물은 제외한다.

2026-12-04 사용자는 별도 ChatGPT에서 Private ERPModuleV2의 AGENTS/STATUS/ROADMAP/PROJECT_CONTEXT/MODULE_CATALOG를 실제 읽고 main `2eac2c0`을 확인했다고 보고했다. 4단계의 해당 접근 검증은 PASS로 갱신한다. 기존 다른 미검증 항목은 유지하며 과거 2~4단계 보고서에는 확인 시점별 결과를 덧붙여 보존한다.

1단계는 Java 205 + React/JS 105 = 310 자동 테스트, 빌드, WAR/Oracle 연결 성공, V1 13,557파일 해시 차이 0을 기록했다. 사용자는 추가 실제 브라우저 검증을 생략하고 1단계를 종료했다. 미검증 항목은 NOT TESTED 그대로이며 사용자 직접 정상 작동 확인은 사용자 보고다. 기존 [보고서](ERPModuleV2/stage1-2026-12-04/검증보고서.md)·[일지](ERPModuleV2/stage1-2026-12-04/개발기록.md)에 종료 결정을 추가했다.

기존 SpringBootHRReact 이식 규칙 원문은 [기존AGENTS-보존본](ERPModuleV2/stage2-4-2026-12-04/기존AGENTS-보존본.md)에 역사자료로 남긴다. 구형 경로/패키지/이식 승인 범위는 현재 상태가 아니며 최신 사용자 지시와 이 문서로 대체된다. 핵심 원본 보호·기능 보존·DB/보안·검증 원칙은 계속 적용한다.
