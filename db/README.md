# V2-only Audit Log migration

2026-12-05 사용자는 ROADMAP 6~8단계 구현과 Audit Log용 새 Oracle 테이블/시퀀스 생성을 승인했다. 기존 SCOTT 객체는 보존한다. `006_audit_log.sql`은 자동 실행되지 않는다. 실행 전 `scripts/AuditSchema.java check`가 SCOTT/FREEPDB1·이름 충돌·기존 테이블/시퀀스·의존성을 확인하고 `.runtime/audit-db-before.properties`에 값 없는 지문을 기록한다. 승인 후 `apply`로 이 파일만 적용한다. `verify`는 기존 데이터/구조/시퀀스와 지문을 대조한다. JDBC 자격정보는 공통 스크립트로 환경에만 로드한다.

V1은 기존 명시적 JPA 매핑을 사용한다. 새 객체에 기존 테이블 FK/trigger/grant를 만들지 않으므로 기존 DML·시퀀스·제약이 바뀌지 않는다. V1은 이 감사를 기록하지 않는다. SCOTT 관리자는 감사도 변경할 수 있어 변조 불가능한 저장소가 아니다.

복구: V2를 정상 종료하고 감사 이벤트를 별도로 보관/검증한 뒤 V2 이전 커밋으로 되돌린다. 새 객체를 남겨도 V1과 이전 V2는 이를 참조하지 않으므로 우선 비파괴 복구가 가능하다. 완전 제거가 필요하면 **감사 데이터 보존 및 제거 승인을 별도로 확인**한 후 신규 ERP_AUDIT_LOG만 DROP TABLE 하고 신규 ERP_AUDIT_LOG_SEQ만 DROP SEQUENCE 한다(테이블 소유 인덱스/제약도 제거됨). 기존 테이블/시퀀스를 DROP하거나 재생성하지 않는다. Oracle DDL은 암묵 커밋되므로 rollback으로 복구된다고 가정하지 않는다. 부분 실패 시 적용된 신규 객체를 조사하고 자동 DROP/재실행하지 않는다.

보존기간은 자동 삭제 없이 유지한다. 용량과 별도 백업/삭제 정책은 운영자가 후속 결정한다. 최초 인덱스는 PK/UUID 유일성 및 시각/ID 정렬에만 둔다. 모든 실제 검증 쓰기는 신규 감사 테이블에만 제한하며 기존 업무·계정 변경 테스트는 Mock으로 한다.
