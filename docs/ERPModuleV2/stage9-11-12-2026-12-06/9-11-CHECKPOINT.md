# 9-11 완료 체크포인트

저장: 2026-12-06T02:39:29.1179463+09:00. 상태: PASS. 실제 Oracle SCOTT/FREEPDB1에 승인된 E3_ 28테이블·70DDL 및 full 합성 경계 SYN-full-009a46312bca를 단일 적재 commit했다. 모든28테이블2,759,026셀 원본 왕복·활성/검증된 제약·PK/FK/날짜 거절 PASS. 실제 기존6테이블 데이터/컬럼/제약/인덱스/기존 시퀀스 지문 전후 동일 PASS. 신규 연결 검증 완료. 원래 Oracle/V1 데이터 변경 없음.

리허설: 별도 E3_REHEARSAL_20261206 스키마에서 동일28테이블·샘플68,723셀 및 전체 왕복·전체 적재 rollback/경계 부재·전체 commit 후 재조회·부정 제약 PASS. 리허설에 샘플/전체를 보존했다. 기존6테이블 암호화 AES256-GCM 로컬 백업·복호 바이트 일치 PASS; 키/백업은 ACL 보호 .runtime/emp3-db-backup 에만 있고 업로드하지 않는다. 복구는 EMP3 API 차단/이전 앱 복원·신규 객체/자료 보존, 데이터/객체 삭제를 자동 수행하지 않는다. 기존 데이터 복원 쓰기는 불필요하며 수행하지 않았다.

재개: 위 데이터가 있으면 create/load를 다시 실행하지 않는다. evidence/project-{preflight,create,load,verify}.txt 및 project/existing-before.properties, backup-proof.txt, Git 변경을 확인한다. 중복 적재는 도구에서 거절한다. 전체 생성/의미 검증은9-9 결과+동일 manifest/CSV SHA로 재사용했다.

다음:9-12 Java 구현 파일이 작업 트리에 작성 중이다. 아직 컴파일/권한/계산/회귀 미완료. 신규 API는 기본 거절하고 기존 실제 계정에 인사 권한을 자동 부여하지 않는다.9-13 미착수. 남은 작업은 구현/동등성·범위/권한·읽기실행·회귀·문서/보안/commit/push다.
