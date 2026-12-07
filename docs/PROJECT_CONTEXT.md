# ERPModuleV2 확정 설계와 개발 환경

2026-12-07 최신:9-20 이후 사용자는10-1 통합 챗봇 공통 아키텍처 **설계만** 승인했다. [AI 설계 색인](AI_CHATBOT_DESIGN.md)과 [아키텍처](chatbot/ARCHITECTURE.md)가 신규 논리 경계다. 규칙/ML/로컬·외부LLM/혼합을 교체하는 NLU 계약이며 Ollama/gemma3:4b와 라우팅/임계값은 미확정이다. 독립 ERPChatbotResearch는 수정/학습하지 않는다. Java 유일 인가/Oracle 경계·읽기/분석 전용·외부 민감전송 금지·단일 WAR·기존 도구/B형 재사용을 유지한다. 아래10단계 미착수는 당시 이력이며 현재도 **구현은 미착수**,다음10-2에는 별도 지시가 필요하다.

2026-12-06 최신 상태:9-15~9-16까지 구현·영향 검증 후 EMP3 개발 종료. 아래 단계별 미착수/금지 설명은 당시 이력이며 최신 STATUS가 우선이다. [실행/평가·통계 이용 안내](emp3/USER_GUIDE.md)와 UI_SECURITY의 최신 계약을 따른다. 검증된 Python 연구 모델·Java Decimal 엔진을 재사용하고 모델 재연구/전체 데이터 재생성은 하지 않았다.10단계 챗봇은 미착수다. 실제 계정/영속 grant/감사 쓰기 테스트/DB 변경/V1 변경 없음.


이 문서는 고정 설계의 기준이다. 진행 상태는 STATUS, 단계 승인·완료 조건은 ROADMAP, 행동 규칙은 AGENTS, 설치는 README에서 관리한다.

## 2026-12-05 최상위 목표 갱신

2026-12-06 현재 승인/결과:9-8~9-10의 오프라인 작업으로 확대했다.28테이블/240컬럼/77FK의 설계 DDL(미적용), 표준 라이브러리 Python emp3_lab 생성/검증/계산 모듈,24명6개월 샘플 및100명5년 합성 자료와 실험 결과가 추가됐다. 기존 업무 코드/Oracle/V1은 변경하지 않는다. 아래9-7 당시의 미확정/미착수 문구는 그 시점 이력이며 최신 실제 결과는 STATUS/EMP3_DESIGN/DATABASE/EXPERIMENTS를 따른다.

현재 연구 제안은 Decimal34·HALF_UP 최종2자리·cap120·alpha0 기본/승인 지표opt-in0.01·EXCLUDE/선택 DEFAULT60/필수 REQUIRED·추정 비활성·실제 완료90%다. 직무별 선택 항목 내 동일 가중치와 책임별 시나리오를 비교했다. 설정의 수학적 근거/누락 편향/연간 부분 초안 한계는 EXPERIMENTS에 기록하며 실제 인사 정책/DB 적용 승인으로 해석하지 않는다.

사용자 확정 순서:9 EMP3 인사·조직·성과평가→10 ERP 전체 통합 AI 챗봇→11심화 통계→12ML/성과 예측→13경영 대시보드→14AI 분석 보고서→15AI Agent 지원→16공통 모듈 독립화/재사용 검증. EMP3 이후 통계/ML 전체 완성을 기다리지 않고 챗봇을 먼저 구축해 도구를 연결한다. 단계 순서의 확정은 미래 구현/외부 API/DDL 포괄 승인이 아니다.

현재 승인/결과는9-1~9-7 상세 설계다. 신규 업무 전 Odoo 공식 벤치마크, 실제 기존 코드/Oracle 읽기 조사, 단계별 결과 저장/STATUS 재개 체크포인트를 공통 원칙에 반영했다. 기존 DEPT/EMP/EMP2 개선은 방향 검토만 승인되었고 현재 업무 소스/DDL/DML은 변경하지 않는다. EMP3 독립 안정ID·이력/두 조직도·공통 평가 사전·계산/모델 버전·보수/권한 분리 후보는 [EMP3_DESIGN](EMP3_DESIGN.md)을 따른다. 구체 c/가중치/상한·물리 ERD·급여 의미/원가 정책은 확정하지 않았다.

9-1 실제 관찰에서는 EMP2 이름 그룹96개가 EMP 이름과 정확히 일치하지 않아 자동 이관/조인 대상이 아니었다. EMP SAL의 주기/통화는 확인되지 않았다. 기존 단순 부서/급여/점수를 새 HR 사실로 추정하지 않고 별도 명시 매핑·기간·출처 검토를 요구한다. 기존 업무 호환/원본 보존 정책은 계속 적용한다.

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

6=Audit Log, 7=SSE 고도화, 8=Python·FastAPI 통합은 2026-12-05 사용자 승인으로 구현했다. 상세 API/실패 정책/인수 조건은 [ROADMAP](ROADMAP.md), 실행 근거는 [6~8단계 기록](ERPModuleV2/stage6-8-2026-12-05/)을 따른다. 감사 저장은 커밋 후 REQUIRES_NEW best-effort이며 무손실 감사를 보장하지 않는다. 승인된 신규 ERP_AUDIT_LOG/ERP_AUDIT_LOG_SEQ와 인덱스만 적용했다. 기존 여섯 테이블·컬럼·시퀀스는 지문으로 보존 확인한다. 복구는 우선 V2 감사 비활성/이전 버전 복원이며 감사 기록/객체 삭제는 별도 승인 대상이다. V1 코드·쿼리·기존 스키마는 변경하지 않는다.

SSE는 기존 이벤트명·10분 연결·25초 heartbeat·3초 재연결을 유지한다. 제한된 비동기 송신 큐와 연결당 병합, 최신 수신 자격 재검사·원자적 종료, 프런트 GET 단일 진행/후속1개·늦은 응답 무효화·pagehide 정리를 사용한다. 영속 replay나 외부 브로커는 없다.

분석은 ERP_ANALYTICS_ENABLED=false가 기본이며 활성일 때만 FASTAPI_URL/FASTAPI_PORT/INTERNAL_API_KEY를 요구한다. 검증 환경은 Python3.12.10, FastAPI0.165.1, Uvicorn0.55.0이며 전체 의존성은 python/requirements.lock에 고정한다. Java만 Oracle와 브라우저를 담당하고 Python은 loopback에서 비식별 점수 분포만 계산한다. 10,000점·본문1MiB·100구간 상한, 연결2초/응답5초/총7초 예산, 실패 시 분석만502/503/504로 격리한다. .venv와 실행 상태/로그는 Git 제외다. 공통 스크립트는 Python 자식 환경에서 DB 자격정보를 제거하고 각 실행 ID·PID·생성시각·경로를 검사한다. OPENAI_API_KEY·ML·AI Agent는 승인 범위 밖이다.

## 협업과 역사적 결정

비공개 V2 GitHub 저장소를 소스·기록의 기준으로 사용한다. 인증/연결 상태는 STATUS와 COLLABORATION에서 관리한다. 소스·설계·테스트와 안전한 문서만 공유하고 로컬 자격정보/로그/캐시/산출물은 제외한다.

2026-12-04 사용자는 별도 ChatGPT에서 Private ERPModuleV2의 AGENTS/STATUS/ROADMAP/PROJECT_CONTEXT/MODULE_CATALOG를 실제 읽고 main `2eac2c0`을 확인했다고 보고했다. 4단계의 해당 접근 검증은 PASS로 갱신한다. 기존 다른 미검증 항목은 유지하며 과거 2~4단계 보고서에는 확인 시점별 결과를 덧붙여 보존한다.

1단계는 Java 205 + React/JS 105 = 310 자동 테스트, 빌드, WAR/Oracle 연결 성공, V1 13,557파일 해시 차이 0을 기록했다. 사용자는 추가 실제 브라우저 검증을 생략하고 1단계를 종료했다. 미검증 항목은 NOT TESTED 그대로이며 사용자 직접 정상 작동 확인은 사용자 보고다. 기존 [보고서](ERPModuleV2/stage1-2026-12-04/검증보고서.md)·[일지](ERPModuleV2/stage1-2026-12-04/개발기록.md)에 종료 결정을 추가했다.

기존 SpringBootHRReact 이식 규칙 원문은 [기존AGENTS-보존본](ERPModuleV2/stage2-4-2026-12-04/기존AGENTS-보존본.md)에 역사자료로 남긴다. 구형 경로/패키지/이식 승인 범위는 현재 상태가 아니며 최신 사용자 지시와 이 문서로 대체된다. 핵심 원본 보호·기능 보존·DB/보안·검증 원칙은 계속 적용한다.

## 2026-12-06 9-11~9-12 확정 구현 경계

이전9-10 당시의 미적용/백엔드 미착수 설명은 역사적 상태다. 최신 승인으로 신규 E3_28테이블·240컬럼·77FK 및86인덱스와 검증된 합성 full 자료를 리허설 후 SCOTT/FREEPDB1에 적용했다. 기존6테이블·구조/제약/인덱스·시퀀스 지문을 보존 확인했다. V1 변경/레거시 자동 이관·이름 조인은 없다. 물리 배포는011_emp3.sql(예약어 SHARE 인용), 운영/설정/보수적 조회·복구·권한 경계는 [IMPLEMENTATION](emp3/IMPLEMENTATION.md)으로 일원화한다. Java 단일 WAR/JdbcTemplate·기존 인증/CSRF/최신 권한 검사·트랜잭션을 재사용하며 실제 공통 모듈 분리/대규모 구조 변경은 하지 않았다.

Python EXPERIMENTS의 제안을 초기 연구 설정으로 적용하며 항목별 모델 새 버전·외부 설정·계산 snapshot/hash로 변경을 추적한다. 실제 계정의 HR grant나 합성 직원과의 동일인 연결을 자동 생성하지 않는다.9-13 이후는 미착수이며 현재 백엔드 구현·검증 결과와 사용 한도 재개점은 STATUS/9-11 체크포인트를 따른다.

## 2026-12-06 EMP3 9-13~9-14

React17업무 구분/두 조직도·현재/과거시점·공통 테마와既存 API를 연결하고 서버 행/필드/기간·민감 조회 fail-closed 감사·기존 SSE 무효화를 통합했다. 상세 사용/재사용 의존성과 권한·테스트 경계는 [EMP3 UI 및 보안](emp3/UI_SECURITY.md)을 기준으로 한다. `/Emp3View`는 인증 화면이며 HR 권한을 자동 부여하지 않는다. 테스트 전용 신원은 WAR에 포함하지 않는다. 기존 DB 객체/실제 계정/V1 변경 없음.9-15 이후 미착수.

## 2026-12-07 9-17 갱신

최신 사용자 지시로 기존9-16 종료 후 EMP3 사용자 검토/분석 개선9-17-1~6을 진행했다. 기존 Oracle28테이블·모델/원천·V1·공통 보안/엔진을 보존하고 이름 기반 UI·공통 설명·승인 기여 경로·계층 맨파워/책임·비영속 민감도를 추가했다. 실제/자동 검증·제약은 STATUS 및 해당9-17 보고서가 기준이다.10단계 챗봇은 미착수이며 추가 승인 필요.

## 2026-12-07 9-18 확정 운영 경계

사용자가 읽기 전용 합성 EMP3 미리보기의 Private 내부망 공개를 명시 승인했다. 기본 localhost는 유지하며 LAN은 선택된 실제 RFC1918 IPv4/인터페이스·서브넷으로 제한한다. 임시 방화벽은 시작/종료 UAC로 관리하고 기존 규칙/V1/Oracle/Python 리스너는 변경하지 않는다. 실제 운영 데이터/계정과 테스트 신원은 분리한다. 운영 WAR에는 테스트 클래스/설정이 포함되지 않는다. 이용/동작은 USER_GUIDE·9-18 기록,현재 실행 URL/전달 상태는 STATUS가 기준이다.10단계 미착수.
