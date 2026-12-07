# EMP3 9-13 업무 화면·9-14 보안/감사/SSE 계약

## 9-15~9-16 추가 계약 (2026-12-06 최신)

이 절이 아래의 미착수/rollback 실행기 설명을 갱신한다. GET `/api/emp3/{dataset}/analysis?period=...&employee=...&compare=...`는 Emp3Analysis→기존 scoped list/Emp3EvaluationService→Emp3Calculator를 사용한다. PERIOD PK로 기간을 해석하고 현재·요청 기간 APPRAISAL_READ/HR_PROFILE_READ를 검사한다. 추가 모델 비교는 개인 선택 및 해당 직원 APPRAISAL_READ 행 범위도 요구하여 ASSIGNED의 원래 평가 허용을 다른 metric 원천으로 확장하지 않는다. 경제 항목은 급여/원가 교집합도 요구하며 읽기 감사 실패는503이다.

appraisal 원천1000행,org/assignment500행 상한 내 기존100행 페이지를 완주한다. 초과는 부분 성공이 아닌 거절이다. 선택 기간 employee+model별 최신 REVISION만 남긴다. 부서 귀속은 기간 전체를 덮는 소속1개만 사용하고 불명확하면 미확정 범주다. 타 조직을 보완 조회하지 않는다. 동일 dataset/period/model ID·설정별 임시 점수 비가중 평균(점수 존재 수/전체 수 명시)이며 최종 부서평가나 역할 간 순위가 아니다. 비교 원천은 동일 직원/기간·metric PK이고 없으면 missing이다. 명칭·단위가 비슷해도 다른 metric으로 환산하지 않는다.

보고 전후 dataset LOCK_VERSION/설정·최종 권한 scope 일치를 검사한다. 승인된 앱 경로 변경 감지는409/403이며 임의 외부 SQL 변경까지 원자 snapshot을 보장하지 않는다. 입력/설정 hash·metric 단위·workflow와 TEMPORARY 계산을 구분한다. 분석/경제 전달 숫자는 Decimal 문자열이다. Number는 막대 길이/표시 비율에만 사용하고 점수·평균·금액은 Java에서 계산한다. 그룹 평균은 소수6자리 HALF_UP이며 원래 점수는 설정 scale을 따른다.

기존 Bootstrap Table/Form/Alert/Badge/ProgressBar·테마·api/security·SSE를 재사용했다. 새 그래프 의존성/프로필/DB 객체는 없다. 분석 필터 변경/늦은 응답은 AbortController+sequence로 제거한다. 부모 권한/SSE 무효화는 분석 컴포넌트를 해제해 raw/비교/추세/경제/저장 상태도 비운다. 새 챗봇/registry 구현은 없다.

[사용법](USER_GUIDE.md),[실제 인수](../ERPModuleV2/stage9-15-16-2026-12-06/통합검증보고서.md)를 따른다. Emp3-Preview.ps1은 기존 리허설만 사용하고 업무 DML을405 차단한다. 실제 계정/영속 grant/감사 DB 테스트/새 스키마 생성은 수행하지 않는다.

2026-12-06. 신규 UI/보안 연동의 상세 기준이다. 승인·실제 결과·종료/재개 상태는 STATUS와 stage9-13-14 기록을 따른다. 기존9-11/12의 Oracle/연구 계산 결과를 재사용하며 신규 객체·영속 권한·원본 V1 변경은 없다.9-15 이후는 미착수다.

## 화면과 기존 모듈 재사용

`/Emp3View`를 기존 Thymeleaf 메인/공통 메뉴·React 부트스트랩에 연결했다. 페이지 껍데기는 인증된 사용자가 열 수 있지만 API에서 허용한 데이터/작업만 표시한다. 시스템 역할은 HR 권한을 대신하지 않는다. 기존 `Fields.jsx`, React Bootstrap Modal/Table/Form/Nav, Axios CSRF 및 `watchCurrentUser`의 기존 스트림을 재사용한다. 새 UI 프레임워크·조직도 라이브러리·React 라우터·공통 모듈 물리 분리는 없다. 기존 DEPT/EMP/EMP2 업무 소스/계약은 보존했다.

| 업무 | 기존 데이터/API 연결 |
|---|---|
|인사/조직|employee,org,employment,assignment,reporting,job,org_parent·추가/이력/주 소속·책임/역량|
|연봉/인건비|compensation,labor_cost. 통화/주기/자료 상태/발생액/배부/잔여·허용된 등록|
|목표·실적|observation의 TARGET/ACTUAL/이전값/원분자·분모/단위·누락 상태. 별도 목표 테이블을 만들지 않음|
|성과·기여도|project,time_entry,outcome,contribution. 초안 성과/공동 귀속·직접/간접/전략·독립 승인|
|맨파워|허용된 시점의 재직자 distinct·FTE·조직별 직접/하위 포함 인원. 포함 인원을 서로 더해 중복 집계하지 않음|
|평가 항목|metric의 code/version/name/unit/type/sensitivity. 회사 범위 APPRAISAL_MODEL_WRITE로 새 버전만 등록|
|평가 모델|model/model_item. 항목/가중치/누락 정책/기본값/c/clip을 명시해 새 버전 등록·승인|
|평가 관리|appraisal 초안/REVIEW 대기·확정/공개 상태 조회, 새 회차·허용된 검토/공개. 전용 계산/통계 화면은9-15 범위로 남김|

일반 기록은 기존 API의 추가/정정 체인 방식을 따르며 삭제/범용 PUT을 추가하지 않는다. 입력기에는 업무 라벨·참조 선택·필수값/자료 상태·날짜·충돌/권한 오류를 표시한다. 모델/항목/평가/공동 귀속은 전용 양식을 사용하며 자유 SQL/계산식 코드를 입력하지 않는다. 화면의 버튼은 context의 허용 작업에만 표시하고 저장 때 서버가 다시 검증한다. 기간 종료는 미포함이다.

기록 목록은50행·ID 다음 페이지, 참조 선택은 최대100행(더 넓은 기간의 참조는 조회 기간을 좁혀 사용), 조직도는 최대500노드다. 제한을 무시하고 전 테이블을 브라우저에 적재하지 않는다. 모달 편집 중 정상 focus/주기 재조회는 입력을 보존하며, 권한/SSE 무효화·페이지 종료·인증 실패는 요청을 취소하고 민감 상태·참조·입력기를 비운다. 오래된 비동기 응답은 revision/AbortController로 무시한다. 직접 API는 화면 권한과 관계없이 같은 정책을 적용한다.

## Odoo 참고·두 조직도

2026-12-06 Odoo19 공식 [Departments](https://www.odoo.com/documentation/19.0/applications/hr/employees/departments.html)의 계층 카드/인원/펼침·접힘/상세와 [New employees](https://www.odoo.com/documentation/19.0/applications/hr/employees/new_employee.html)의 관리자 조직 관계를 확인했다. 구조/상호작용을 참고했으며 소스·이미지를 복제하지 않았다. 자체 확장은 독립 부서/직원 그래프, 유효일/범위 인가, 민감 필드 제외 및 가상 표시다.

부서 중심은 조직 부모·직접 소속·하위 포함 인원, 직원 중심은 재직/소속/보고선·직무/직급·FTE를 제공한다. 확대/축소50~150%, 전체/개별 펼침/접힘, 이름/코드/조직 검색과 조상 경로 유지, 선택 상세, 방향키/Home/End/Enter를 지원한다. HTML tree/group/treeitem과 aria-expanded·라벨·포커스 표시를 사용한다. 화면 밖 노드는 스크롤 가능하며 사용자 선택이 없는 상세를 임의로 열지 않는다.

`asOf`의 `[당일,다음날)`로 업무 효력일을 조회하고 재직자만 포함한다. 서버가 허용된 노드만 반환하며 숨겨진 부모/관리자 원문 ID·이름을 추가하지 않는다. 인원은 전체 기업 수치로 추정하지 않고 허용 범위만 distinct 집계한다. knownAt 전체 bitemporal 복원은 이번 구현이 아니다. 원본/정정 이력 중 superseded 기록은 시점 자료/권한 소속·부모 판단에서 제외한다.

라이트/다크/시스템 모드는 Bootstrap data-bs-theme 및 기존 스타일 변수를 사용하고 기존 DOM 테마 속성을 복구한다. 선택은 비민감 로컬 설정이며 인증/권한을 저장하지 않는다. CSS는 EMP3 범위/뷰포트에 한정해 기존 세 화면을 재작성하지 않았다. 데스크톱 실제 화면/키보드를 확인했으며 공식 WCAG 인증/스크린리더 전 제품 인수·실제 모바일 기기는 별도 검증이다.

## API/공통 조회 계약

기존 `/api/emp3/{dataset}/records/{resource}`, dictionary, 안전 서비스/인사를 유지하고 다음을 추가했다.

- `GET /context?start&end`: 허용 자원/읽기·쓰기·필드 입력 메타/작업 capability. 읽기 전용 사용자에게는 타 조직 활동을 추론할 수 있는 회사 LOCK_VERSION을 주지 않고0으로 반환한다. 실제 수정/검토/승인 capability에만 낙관적 쓰기 버전을 제공한다.
- `GET /chart?asOf`: 기존 scoped list/시간/행 필터로 구성한 조직·직원 노드.500 초과는422, 누락을 성공으로 잘라 표시하지 않는다.
- `POST /metrics?start&end`: 회사 범위 APPRAISAL_MODEL_WRITE·expectedVersion, 새 code/version/name/unit/calcType/sensitivity. 기존 항목 덮어쓰기 없음.
- records의 Oracle DATE는 YYYY-MM-DD, NUMBER/금액/가중치는 Decimal 문자열로 직렬화해 UTC 전날 표시와 JS Number 정밀도 손실을 막는다. 계산 API의 기존 연구용 수학 계약은 바꾸지 않았다.

프런트 Axios는 emp3Api.js에만 두고 브라우저는 Oracle/Python/외부 모델에 직접 접속하지 않는다. future AI도 동일 호출자 SecurityContext/Service·행/필드/기간·감사/한도/사전을 재사용해야 한다. 자유 SQL·이름 join·LLM 도구·외부 민감 전송은 추가하지 않았다. 일시 캐시는 화면의 현재 범위에만 두고 권한 변경 시 폐기한다.

## 권한·감사·SSE

서버는 현재 ACCOUNT(enabled/승인)·현재 및 조회 기간의 capability/ORG/SELF/ASSIGNED를 매 요청 검증한다. 기관 시스템 DEVELOPER/USER의 기본 HR 허용은 없다. 읽기 끝에도 동일 범위를 재확인하고 달라지면 응답을 내보내지 않는다. 보수/원가·경제 자료는 대상 행 범위의 교집합을 요구하며 일반 관측 목록은 ECONOMIC 및 보수/원가 분류 원천을 제외한다. 평가자/증빙/개별 raterlevel은 목록에서 제거한다. ASSIGNED는 같은 직원/기간의 다른 모델이 아니라 정확한 appraisal ID에만 연결한다. 전체/이전 조직 관계를 합쳐 권한을 넓히지 않는다.

민감한 scoped list/조직도 원천·평가 preview·경제 조회는 `Emp3Audit`가 기존 AuditStore의 독립 트랜잭션 append 성공을 확인한 뒤 반환한다. 비활성/오류이면503으로 차단한다. 저장 값은 EMP3/READ·actor ID·건수·결과/사유·요청 UUID이며 이름/연봉/평가값/본문/SQL/쿠키/토큰을 받지 않는다. 신규 enum은 기존 varchar 길이에 들어가므로 DDL 변경이 없다. 업무 변경 감사는 기존 AuditTrail의 커밋 후 best-effort EMP3/UPDATE를 재사용하며 무손실 쓰기 감사를 보장한다고 주장하지 않는다.

기존 시스템 관리자 감사 조회(`/api/admin/audit`)의 count/list에서 EMP3를 제외하고 직접 EMP3 필터도403으로 거절한다. 시스템 관리자가 HR 열람 메타정보를 자동으로 얻지 않게 한 것이며, 별도 HR 감사 viewer/내보내기/보존·삭제 기능은 제공하지 않는다. 읽기 감사는 응답 전달 전 내구성을 요구하지만 네트워크 수신까지 보장하지 않는다. 원천 단위 여러 Service 조회가 한 요청 UUID에 여러 로그를 남길 수 있다.

기존 PermissionEvents의 연결/큐/정리/25초 heartbeat/재연결 체계를 재사용하고 payload는 `emp3-changed: changed`만 전송한다. 새 스트림·브로커·테이블은 없다. 업무 커밋 신호는 수정한 동일 사용자의 이미 관찰 중인 세션에만 보내 타 조직의 비공개 활동 존재를 방송하지 않는다. 요청 실패/롤백에는 커밋 신호가 없다. context를 허용받고 기존 SSE가 활성인 사용자만 watch한다. 최대256개·비활성 제거/15분 만료다.

권한 metadata(현재 계정/기간 grant/매핑)는 활성 watch만2초 주기로 fingerprint 비교한다. 외부 변경으로 회수돼도 이미 허용됐던 사용자에게 최소 무효화 신호를 보내며, 관련 없는 계정/신규 미허가 사용자에게 방송하지 않는다. DB 오류도 기존 화면을 무효화한다. 서버의 매 API 거절은 즉시 현재 DB 기준이며, 열린 화면 제거는 최대2초 점검 주기+DB/전송/HTTP 시간이다. zero-latency 보장은 아니다. 연결 오류/재연결/포커스/가시성 복귀·60초 fallback에도 context를 재확인하고 원본 권한 판단을 SSE에 맡기지 않는다.

## 안전한 검증·운영 경계

실제 계정의 권한과 영속 grant를 변경하지 않았다. 기존 Oracle 객체·데이터/시퀀스·신규 full278,933행·LOCK_VERSION0을 전후 확인했다. 새 DDL은 없으므로 추가 승인 요청도 없다. 실제 HR 사용자에게 권한을 부여하는 운영 인수는 별도 범위이며 이번 검증 성공으로 자동 부여하지 않는다.

`emp3UiServer`는 테스트 클래스 경로에만 있고 WAR에 포함되지 않는다. 기존 E3_REHEARSAL_* Oracle 가상 자료만 허용하며 신원/범위/권한 회수/감사 결과는 메모리다. 요청 쓰기는 트랜잭션 검증 후 rollback한다. 실제 감사 테이블은 호출하지 않는다. 이 단계에서는 새 리허설 객체를 만들지 않았으며 다른 PC에 없으면 임의로 생성하지 않는다.

검증용 실행은 로컬 비공개 설정을 읽어 기존 리허설 계정으로 자식 환경을 설정한 뒤 `gradlew emp3UiServer`로 수행했다. 브라우저 테스트 신원은 emp3-hr/payroll/finance/none이며 코드에 표시한 테스트 전용 문구는 실제 계정 비밀번호가 아니다. `.runtime/emp3-ui/command`의 silent-revoke/grant/disconnect/audit-down은 테스트 클래스 전용 메모리 제어이며 웹 endpoint가 아니다. 종료는 해당 실행 ready ID가 일치하는 ManagedShutdown 파일로만 한다. 다른 프로세스를 포트만 보고 종료하지 않는다.

실제 감사 쓰기 테스트 ERP_AUDIT_WRITE_INTEGRATION와 실제 계정에 임시 grant를 연결하는 ERP_EMP3_GRANT_WRITE_INTEGRATION은 명시 승인 없이 활성화하지 않는다. 과거 계산/데이터·해당 이전 검증은 유효성을 확인해 재사용했다. 실제 감사 DB의 신규 READ enum 저장 재시험·실제 HR grant 운영·타PC/장기 부하/실제 모바일·전체 과거 knownAt/이의/다면 UI는 NOT TESTED/후속으로 구분한다.

## 9-17 조회·계산 계약 (2026-12-07)

기존 인증/CSRF·Emp3Policy·행/필드/기간 인가·필수 typed Audit·SSE/권한 무효화를 재사용한다. 새 역할/영속 grant/DB 객체는 없다. 내부 ID 숨김은 서버 인가의 대체가 아니다.

| 접점 (`/api/emp3/{dataset}` 아래) | 서버 경계 |
| --- | --- |
| GET `/details/{resource}/{record}` | READ와 같은 행·기간의 기존 WRITE/APPRAISAL_REVIEW, MODEL/METRIC은 MODEL_WRITE. 보수/경제 항목은 추가 금융 교집합. 평가 연결도 APPRAISAL_READ 개별 검사 |
| GET `/observation-summary` | APPRAISAL_READ 범위, 기존 민감 항목 제외 계약, 현재 설정의 단일 관측 계산. 50행 페이지 |
| GET `/employees/{id}/contribution-trace` | 개인/기간의 APPRAISAL·LABOR_COST·COMPENSATION 교집합과 원장 범위. 다른 직원 배분은 반환하지 않음. 원본 증빙 ID는 같은 행 관리 권한에만 허용 |
| GET `/manpower` | 기존 조직도/직원 범위. 업무분/책임은 평가 열람 범위. 경제 집계는 HR/평가/보수/원가의 동일 순수 ORG 범위에만 보수적으로 허용 |
| POST `/sensitivity` | 기존 인증/CSRF 필수, SELECT 및 기존 Decimal 엔진만. 모델/평가/감사 DB 쓰기 없음. 동일 원천/설정 지문·버전/최종 인가 재확인 |

상세에서는 평가자/승인자/관리자 식별자를 제거한다. 동적 설명은 이미 인가한 값만 받으며 공통 설명 JSON에는 실제 인사·급여를 넣지 않는다. 취소/401/403/503·scope 무효화 시 자식 민감 상태를 제거한다. 조회 참조가 준비된 뒤 scope를 표시해 초기 계산 경합을 막는다. 모델/기간/참조 변경은 민감도 요청 취소·결과 초기화를 수행한다.

맨파워는 기준일 계층 distinct/FTE와 기간 전체 유효 단일 소속의 업무분/비용을 구분한다. 조직 성과/원가는 동일 기간 전체 하위 조직 범위를 쓴다. 직원500, 비용5000, 성과1000, 조직/부모500 및 기존 평가항목1000 상한이며 초과 시 부분 결과를 전체로 반환하지 않는다. 혼합 금융 scope/불완전 비용/다중 기준은 보류한다. 승인 원천 없음은 null이며 실제 승인 배분0과 구분한다. 민감도 순위 집단은 직무·등급·트랙·원 모델이며 가중치 변화는 비영속이다. 관리자라는 이유로 팀 금액을 자동 귀속하지 않는다.

실제 브라우저/부정 인가/원천 일치 증거는 [9-17 보고서](../ERPModuleV2/stage9-17-2026-12-07/통합검증보고서.md). 실제 감사/계정 권한 쓰기는 NOT TESTED(미승인), 합성 신원+메모리 감사로 검증했다.

## 9-18 미리보기 LAN 경계

최신 명시 승인으로 테스트 클래스만 선택적 Private LAN 바인딩을 지원한다. 기본 Local/127.0.0.1은 유지한다. 선택 RFC1918 실제 할당 주소만 허용하고 wildcard/public/비할당 주소를 거부한다. Java에서 ddl-auto=none/sql.init=never/bootstrap·audit·analytics·browser 비활성화를 강제한다. 기존 리허설·메모리 신원/권한·행/필드/기간 검사는 유지한다.

PowerShell은 Private 기본 게이트웨이 인터페이스 하나·방화벽 활성/인바운드 기본 차단을 확인하고 UUID별 임시 허용1/차단2 규칙으로 기존 broad Java 허용도 제한한다. 선택된 주소/포트/실행 파일에만 적용하고 Public/Domain·선택 서브넷 밖은 명시 차단한다. 네트워크/주소 변경시 정상 종료·정리하며 기본 실행 관리는 lock/active marker·ManagedShutdown을 재사용한다. 운영 WAR/메인 설정은 변경하지 않고 테스트 클래스는 패키지에서 제외한다.

기존 EMP3 업무 쓰기 가드에 더해 register GET/POST와 비EMP3 업무 쓰기도 테스트 필터에서 차단한다. POST login/logout·정확한 sensitivity만 허용하며 후자는 여전히 인증/CSRF·비영속 기존 엔진이다. 실제 Oracle 감사/권한 쓰기 opt-in은 꺼져 있다. 이전의 localhost 전용 서술은 기본/역사적 경계이며 이번 승인 LAN만 예외다. 실제 인수/물리 기기 미검증은9-18 보고서를 따른다.

9-18 최종 보강:미리보기 API 읽기는 EMP3와 auth/me·auth/events·CSRF만 허용하며 운영 모듈/실제 사용자명 확인은 차단한다. 권한/데이터 정책은 테스트 클래스에만 적용된다.

## 9-19 재검증과 상태 수명

화면 metadata60초·focus/visibility15초 임계·서버 권한 감시2초·SSE25초 keepalive를 유지한다. keepalive는 주석이라 화면 이벤트가 아니다. SSE open/error는 `erp-emp3-check`로 context를 확인하고 실제 `emp3-changed`는 기존 즉시 무효화를 유지한다. 동일 현재 사용자 정보 재수신도 조회 확인만 하며 UI를 비우지 않는다. App의 quiet 검증은 EMP3만 opt-in이고 타 업무의 기존 checking 동작은 바꾸지 않는다.

context는 이미 사용하던 Emp3Events.watch의 현재 grants/maps SHA256 지문을 accessRevision으로 반환한다(원천 행/급여값 없음). 행·기간 범위 변경은 capabilities가 같아도 다른 지문이다. 전체 context의 정렬된 메타데이터가 같으면 scope/graph/references/하위 key를 교체하지 않는다. 실제 지문/권한·버전 변경은 기존 clear/reload로 데이터를 폐기한다. clear는 root/검증 요청 취소 및 epoch 증가·그래프 캐시/참조/민감 자식 제거를 수행해 늦은 응답 복원을 차단한다. 서버 행·필드·기간 인가/필수 Audit 정책은 그대로다.

확인 실패/실제 회수에서는 민감 자료 제거가 우선이며 상위 메뉴 선택 상태·입력 기간·테마는 남긴다. pagehide/계정 변경·로그아웃은 기존 정리를 유지한다. 단순 렌더와 remount를 구분하며 주기 연장/보안 제거/강제 새로고침을 해결책으로 쓰지 않았다. 테스트 전용 same/expire 파일 명령은 각각 동일권한 알림/메모리 HttpSession.invalidate용이고 HTTP 경로나 운영WAR에는 포함되지 않는다. 실제 grant·계정·감사 쓰기 없음.
