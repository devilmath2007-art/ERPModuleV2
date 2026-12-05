# EMP3 오프라인 합성 데이터·계산 연구 모듈

Python3.12 표준 라이브러리만 사용한다. 설치·가상환경 변경·Oracle 드라이버·DB/HTTP/LLM·인증 키가 필요 없다. 기존 python/app FastAPI와 Java/React 업무 소스를 수정하지 않는다. 루트에서 `Push-Location python` 후 실행하고 완료 후 `Pop-Location`한다.

```powershell
python -m emp3_lab.schema ../db/design/emp3
python -m emp3_lab generate ../data/emp3/sample --employees 24 --months 6 --label sample
python -m emp3_lab validate ../data/emp3/sample --report ../docs/ERPModuleV2/stage9-8-10-2026-12-06/sample-validation.json
# 샘플 PASS 확인 후에만 확대
python -m emp3_lab generate ../data/emp3/full --employees 100 --months 60 --label full
python -m emp3_lab validate ../data/emp3/full --report ../docs/ERPModuleV2/stage9-8-10-2026-12-06/full-validation.json
python -m unittest discover -s emp3_lab/tests -v
python -m emp3_lab experiment ../data/emp3/full ../data/emp3/experiments/v1
```

생성 인수: 직원9~1000, 개월3~120, 직원×개월≤50,000, 시작연도2000~2090, seed·영문 label. 기본2021~2025·seed20261205는 합성 연구 실행 설정이며 실제 회사 가정/인사 정책 승인과 다르다. 출력은 지정한 새 경로다. 기존 경로는 설정/코드/원천 사전/파일 hash가 모두 같으면 **재사용**하고 다르면 덮어쓰지 않는다. 새 실험은 새 경로를 쓴다. 데이터 생성에 영향을 주는 코드 SHA와 schema contract·사전 SHA를 manifest에 기록한다.

manifest.json의 SYNTHETIC·datasetId·실험 버전·설정/seed·가정·모든 산출물 SHA256이 기준이다. 영역/직원/기간/항목별 SHA 기반 독립 Random stream으로 재현한다. 실제 개인정보/급여 파일·.env를 읽는 기능은 없다. 데이터셋은 합성 전용이며 모델 성능·실제 기업 인과·인사결정 타당성을 증명하지 않는다.

schema.py의28테이블 CSV는 **파일 staging 계약**이다. 아직 Oracle 적재기가 없고 파일 생성/검증이 DDL 실행을 의미하지 않는다. 합성 SOURCE_MAP/ACCESS_GRANT는 비어 있어 실계정 연결이 없다. CALC_RUN/RESULT는 기초 데이터에서는 빈 표이며9-10의 별도 실험 디렉터리가 계산 산출물이다. 실제 승인된 DB 적재 시에는9-11의 변환·정밀도·제약/동시성·보안 검증이 추가로 필요하다.

검증은 PK/비즈니스키·경계 FK·필수/타입/숫자/문자 폭·효력기간/DAG/FTE·고용/시간/일 중복·원가/배부·기여 합계/독립 승인·실적/평가 snapshot·기준일 인원·SHA를 확인한다. 기존 Java 테스트는 이 연구 모듈 검증이 아니며 반대로 이 검증은 실제 Oracle/Java 보안 테스트가 아니다.

실험은 원천 파일을 고정하고8유형/단위·상수·cap·결측/가중치·평가자 성향·통화 배분·급여 효율을 비교한다. 출력 설명/수학적 권고는 docs/emp3/EXPERIMENTS.md다. 원천 SHA·실험 코드 SHA·모든 비교 설정과 결과 SHA가 실험 manifest에 저장된다. 실제 비용0/누락의 효율·순위는 기본값으로 위장하지 않는다. 부분 월 원천의 연간 집계는 source-count coverage를 보이는 초안 전용이며 실제 인사 결과 확정이 아니다.
