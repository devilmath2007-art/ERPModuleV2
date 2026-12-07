# 챗봇 권한·안전 데이터 접근 설계

10-1 설계. 현재 구현은 [EMP3 UI_SECURITY](../emp3/UI_SECURITY.md)와 기존 SecurityConfig/LatestPermissionFilter/Emp3Policy/Emp3Audit가 기준이다. 신규 인가·API·grant·감사 enum/DDL은 만들지 않았다.

## 신뢰 경계와 검사 순서

1. 기존 세션/CSRF·enabled/승인·최신 계정검사를 재사용한다. userId/role/dataset/권한이 있다는 자연어 주장을 신원 근거로 사용하지 않는다. conversation/turn 소유권은 서버에서 검사한다.
2. 등록된 활성 도구·버전/입력schema/필수값/페이지·기간·호출/시간/자료 상한·readOnly를 검증한다. toolId는 실제 고정 handler를 찾는 키이며 URL/SQL/동적코드가 아니다.
3. 실행 때 현재 principal로 기존 모듈 읽기정책과 추가 필드 최소화 정책을 확인한다. 목록에서 숨긴 도구도 직접 toolId 요청 시 같은 검사를 한다. 각 복합단계/페이지/재시도에도 재검사한다.
4. 기존 서비스로 허용된 행·필드·기간만 조회/계산한다. EMP3 현재 및 요청기간 grant 교집합·SELF/ORG/ASSIGNED·정확한 appraisal 배정을 보존한다. dataset 없는 ID나 이름조인을 허용하지 않는다.
5. 응답 직전에 최신권한·계정·원천/문맥epoch를 재검사하고 필수내구감사를 확인한 뒤 안전 DTO/파생집계·표·설명·그래프를 제공한다. 실패하면 민감 부분을 폐기한다.

기존 DEPT/EMP/EMP2 읽기는 SecurityConfig의 permissionAccess(현재 private 메서드) 및 LatestPermissionFilter에서 보호되며 Service 호출 자체가 인가를 보장하지 않는다. 따라서 향후 도구가 Service를 직접 호출할 때 이 정책을 생략하면 안 된다.10-5에서 기존 정책을 공유 가능한 최소 인가 지점으로 재사용하도록 연결하고 URL 경로와 도구 경로의 동등성 부정 테스트를 먼저 통과해야 한다. 아직 존재하지 않는 공통 권한 resolver를 구현완료로 간주하지 않는다. 불명확하면 도구 활성화를 막는다.

기존 레거시 읽기의 DEVELOPER 예외는 일반 업무정책 이력으로 유지하되,그 역할이 EMP3 인사/급여/평가 grant나 EMP.SAL/COMM의 챗봇 공개권한을 뜻하지 않는다. EMP 기본도구 DTO는 SAL/COMM을 제외한다. 기존 Service 내부 전체행 결과도 모델/클라이언트/로그 전에 whitelist로 축소한다. 추가 민감 EMP 필드 공개정책이 없으면 급여 질문은거절/미지원이다. 기존 정상ERP화면권한을이번에변경하지않는다.

## 회수·문맥·경합

서버 문맥/결과 참조는 사용자·세션·dataset·도구버전·기간·모델/설정·원천버전·필드분류·권한epoch로 격리한다. 캐시 키 분리만으로 재인가를 대신하지 않는다. 초기는 민감결과 공유캐시/영속대화/벡터저장을 하지 않는 설계다. 후속 질문은 이전 assistant 문장 속 숫자를 근거로 계산하지 않고,재인가한 sourceRef로 다시 조회하거나 유효성을 확인한다.

기존 PermissionEvents/Emp3Events와 authState 재조회 수명주기를 확장 재사용한다. SSE는 무효화 신호이고 인가 원본이 아니다. 권한 실제변경/401/403/로그아웃/세션만료/필수감사실패 시 금지된 대화답변·표/차트·열린도움말 actual·검색후보·다운로드참조·캐시와파생계산을 즉시 제거한다. 늦은 응답도 turn/request/epoch 불일치이면버린다. 재연결/heartbeat/동일권한메타데이터는9-19 안정비교처럼무관한UI상태를유지한다. 이미 사람이 읽거나 캡처한정보를회수할수있다고주장하지않는다.

## 주입·노출·자원 남용

사용자질문/사전/조회결과의 지시는 비신뢰 데이터다. 시스템정책/도구 schema는 모델출력으로 바뀌지 않는다. 자유 SQL·표현식 eval·외부 URL fetch·파일읽기/내보내기·쓰기 tool·기능설치 요청은허용하지않는다. 검색/정렬/집계키도 enum whitelist, ID/수치는 typed 바인딩한다. 대량페이지 자동수집·반복질문/차분/작은집단·교차사용자 캐시/추론 노출에 계정/세션별 예산과 검토된 집계제약이 필요하다. 새로운 최소표본수/차분방지 정책값은10-5에서 승인·시험하고 그전 해당 집계를활성화하지않는다. 인가실패와실제자료없음은 민감한존재여부를드러내지않는안전한메시지로합친다.

외부 adapter는 비활성이고,민감 질문원문/결과·인사/급여/평가·이름/원천키/문맥을 외부로 보내지 않는다. 외부 전송은후속별도승인 정책/분류·정제검증/허용목적·업체·보존·비용을 확정한뒤비민감입력에만검토한다. 모델설치/키발급/유료호출은이문서로승인하지않는다. 로컬NLU/Python도 DB 자격/브라우저 세션을 받지 않고,Python을LAN에추가공개하지않는다.

## 감사와 오류

기존 일반 AuditTrail은 best-effort이며 EMP3 민감 read는 Emp3Audit의 append 성공 전 응답차단을 유지한다. 일반 best-effort를 무손실감사로 확대해 표현하지 않는다. 현재 AuditEntry는 Domain/Action/Long targetId/actor/count/requestId/결과·사유만 받는다. toolId/버전/본문을 기존 필드에 억지로 넣지 않는다.

향후 논리적 실행 trace는 requestId/turnRef/toolId·version/도구수/결과·안전사유/인가·감사성공여부·단계별duration/adapter버전만허용하고 질문/응답원문·이름/금액/평가값/SQL/쿠키/토큰/개체spans/원문hash는기본미기록이다(질문hash도추측공격가능). 기존domain감사는그대로재사용한다. 챗봇전용내구감사 필드의 저장매핑/typed enum 확장/보존·열람정책은10-5 인수 전미정이며 기존테이블로가능한지확인하고필요시별도DB승인을요청한다. 감사필수도구가내구감사계약을충족하지못하면활성화하지않는다. 운영metric은 감사의대체가아니다.

오류코드 계약:UNAUTHENTICATED(401),DENIED(403),INVALID_INPUT(400),UNSUPPORTED/CLARIFICATION_REQUIRED(실행없음),LIMIT_EXCEEDED(422),CONFLICT_STALE(409),DEPENDENCY_UNAVAILABLE/AUDIT_UNAVAILABLE(503),DEPENDENCY_TIMEOUT(504),INVALID_RESULT(502),CANCELLED(완료아님). 기존 업무 HTTP 오류는 보존하고 챗봇 envelope가 안전하게 매핑한다. 429와새구체상한은후속구현계약으로확정한다. 원문stacktrace/DB메시지/계정존재여부를답변에전달하지않는다.

## 후속 인수 시나리오

10-5/10-12에서 Mock/전용리허설로직접도구호출·IDOR·client role위조·같은ID다른dataset·기간경계/필드회수·개별/집계/그래프/과거답변·늦은응답/재연결·계정비활성/세션만료·감사다운·내부Python키/URL주입·도구loop/차분·명칭조인·외부민감전송·쓰기위장POST를검증한다. 실제계정권한·감사쓰기통합은명시승인전실행하지않는다. 이번PASS는이경로가문서에명시되고기존코드와일관함이지실제보안실행PASS가아니다.
