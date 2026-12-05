"""Single, reviewable contract for Oracle design artifacts. Never executes SQL."""
from pathlib import Path
import csv

ID='VARCHAR2(64 CHAR)'
TEXT='VARCHAR2(200 CHAR)'
MONEY='NUMBER(24,2)'
DEC='NUMBER(24,8)'
TABLES=[]

def col(name, typ=ID, nullable=False, note=''):
    return {'name':name,'type':typ,'nullable':nullable,'note':note or name.lower()}

def table(name, columns, refs=(), checks=(), unique=(), history=False, sensitive='INTERNAL'):
    columns=[col('DATASET_ID','VARCHAR2(32 CHAR)')]+([] if name=='DATASET' else [col('ID')])+columns
    if history:
        columns += [col('REVISION','NUMBER(9)',note='Optimistic version, positive'),
                    col('RECORDED_AT','TIMESTAMP(6) WITH TIME ZONE'),col('SUPERSEDES_ID',nullable=True)]
        refs=list(refs)+[('SUPERSEDES_ID',name)]
    item={'name':'E3_'+name,'columns':columns,'pk':['DATASET_ID']+([] if name=='DATASET' else ['ID']),
          'refs':list(refs),'checks':list(checks)+(['REVISION > 0'] if history else []),
          'unique':list(unique),'sensitivity':sensitive}
    if name!='DATASET': item['refs'].insert(0,('DATASET_ID','DATASET'))
    TABLES.append(item)
    return item

def span(): return [col('VALID_FROM','DATE'),col('VALID_TO','DATE',True)]
SPAN='VALID_TO IS NULL OR VALID_TO > VALID_FROM'
def enum(name, values):return name+' IN ('+','.join("'"+v+"'" for v in values.split())+')'

table('DATASET',[col('NAME',TEXT),col('KIND','VARCHAR2(12 CHAR)'),col('SEED','NUMBER(20)',True),
      col('START_ON','DATE'),col('END_ON','DATE'),col('GEN_VERSION','VARCHAR2(32 CHAR)'),col('LOCK_VERSION','NUMBER(9)')],
      checks=[enum('KIND','SYNTHETIC LIVE'),'END_ON > START_ON','LOCK_VERSION >= 0'])
table('ORG',[col('CODE','VARCHAR2(40 CHAR)'),col('NAME',TEXT),col('KIND','VARCHAR2(16 CHAR)')]+span(),
      checks=[SPAN,enum('KIND','COMPANY DIVISION DEPARTMENT TEAM')],unique=[['CODE']])
table('ORG_PARENT',[col('CHILD_ID'),col('PARENT_ID')]+span(),refs=[('CHILD_ID','ORG'),('PARENT_ID','ORG')],
      checks=[SPAN,'CHILD_ID <> PARENT_ID'],history=True)
table('JOB',[col('CODE','VARCHAR2(40 CHAR)'),col('NAME',TEXT),col('FAMILY','VARCHAR2(32 CHAR)')],unique=[['CODE']])
table('EMPLOYEE',[col('EMPLOYEE_CODE','VARCHAR2(40 CHAR)'),col('DISPLAY_NAME',TEXT)],unique=[['EMPLOYEE_CODE']],sensitive='HR_PROFILE')
table('EMPLOYMENT',[col('EMPLOYEE_ID')]+span()+[col('REASON','VARCHAR2(24 CHAR)')],
      refs=[('EMPLOYEE_ID','EMPLOYEE')],checks=[SPAN],history=True,sensitive='HR_PROFILE')
table('ASSIGNMENT',[col('EMPLOYEE_ID'),col('ORG_ID'),col('JOB_ID'),col('GRADE','NUMBER(2)'),
      col('POSITION','VARCHAR2(24 CHAR)'),col('TRACK','VARCHAR2(16 CHAR)'),col('FTE','NUMBER(7,6)')]+span(),
      refs=[('EMPLOYEE_ID','EMPLOYEE'),('ORG_ID','ORG'),('JOB_ID','JOB')],
      checks=[SPAN,'GRADE BETWEEN 1 AND 9','FTE > 0 AND FTE <= 1',enum('TRACK','WORKER MANAGER SPECIALIST')],history=True,sensitive='HR_PROFILE')
table('REPORTING',[col('EMPLOYEE_ID'),col('MANAGER_ID')]+span(),refs=[('EMPLOYEE_ID','EMPLOYEE'),('MANAGER_ID','EMPLOYEE')],
      checks=[SPAN,'EMPLOYEE_ID <> MANAGER_ID'],history=True,sensitive='HR_PROFILE')
table('RESPONSIBILITY',[col('EMPLOYEE_ID'),col('ORG_ID'),col('KIND','VARCHAR2(16 CHAR)'),col('SHARE','NUMBER(7,6)')]+span(),
      refs=[('EMPLOYEE_ID','EMPLOYEE'),('ORG_ID','ORG')],checks=[SPAN,'SHARE > 0 AND SHARE <= 1',enum('KIND','PEOPLE BUDGET PROJECT')],history=True,sensitive='APPRAISAL')
table('COMPENSATION',[col('EMPLOYEE_ID'),col('COMPONENT','VARCHAR2(24 CHAR)'),col('AMOUNT',MONEY,True),
      col('CURRENCY','CHAR(3 CHAR)'),col('FREQUENCY','VARCHAR2(12 CHAR)'),col('STATE','VARCHAR2(12 CHAR)')]+span(),
      refs=[('EMPLOYEE_ID','EMPLOYEE')],checks=[SPAN,enum('STATE','KNOWN ZERO MISSING'),enum('FREQUENCY','ANNUAL MONTHLY'),
      "(STATE='MISSING' AND AMOUNT IS NULL) OR (STATE='KNOWN' AND AMOUNT IS NOT NULL AND AMOUNT > 0) OR (STATE='ZERO' AND AMOUNT IS NOT NULL AND AMOUNT=0)"],history=True,sensitive='COMPENSATION')
table('PERIOD',[col('KIND','VARCHAR2(12 CHAR)'),col('START_ON','DATE'),col('END_ON','DATE')],
      checks=['END_ON > START_ON',enum('KIND','MONTH QUARTER YEAR')],unique=[['KIND','START_ON','END_ON']])
table('PROJECT',[col('ORG_ID'),col('NAME',TEXT),col('VALUE_BASIS','VARCHAR2(24 CHAR)')],refs=[('ORG_ID','ORG')],
      checks=[enum('VALUE_BASIS','BEFORE_LABOR AFTER_LABOR')])
table('TIME_ENTRY',[col('EMPLOYEE_ID'),col('PROJECT_ID'),col('PERIOD_ID'),col('WORK_ON','DATE'),col('MINUTES','NUMBER(9)'),
      col('START_MINUTE','NUMBER(4)'),col('END_MINUTE','NUMBER(4)')],
      refs=[('EMPLOYEE_ID','EMPLOYEE'),('PROJECT_ID','PROJECT'),('PERIOD_ID','PERIOD')],checks=['MINUTES > 0 AND MINUTES <= 1440',
      'START_MINUTE >= 0 AND END_MINUTE <= 1440 AND END_MINUTE > START_MINUTE AND MINUTES=END_MINUTE-START_MINUTE'],
      unique=[['EMPLOYEE_ID','PROJECT_ID','WORK_ON']])
table('LABOR_COST',[col('EMPLOYEE_ID'),col('ORG_ID'),col('PERIOD_ID'),col('SALARY_ACCRUAL',MONEY,True),col('TOTAL_COST',MONEY,True),
      col('CAPACITY_MINUTES','NUMBER(9)'),col('ALLOCATED_COST',MONEY,True),col('RESIDUAL_COST',MONEY,True),col('CURRENCY','CHAR(3 CHAR)'),
      col('STATE','VARCHAR2(12 CHAR)')],refs=[('EMPLOYEE_ID','EMPLOYEE'),('ORG_ID','ORG'),('PERIOD_ID','PERIOD')],
      checks=['CAPACITY_MINUTES >= 0',enum('STATE','KNOWN ZERO MISSING'),
      "(STATE='MISSING' AND TOTAL_COST IS NULL AND SALARY_ACCRUAL IS NULL AND ALLOCATED_COST IS NULL AND RESIDUAL_COST IS NULL) OR (STATE IN ('KNOWN','ZERO') AND TOTAL_COST IS NOT NULL AND SALARY_ACCRUAL IS NOT NULL AND ALLOCATED_COST IS NOT NULL AND RESIDUAL_COST IS NOT NULL AND TOTAL_COST >= 0 AND SALARY_ACCRUAL >= 0 AND ALLOCATED_COST >= 0 AND RESIDUAL_COST >= 0 AND TOTAL_COST=ALLOCATED_COST+RESIDUAL_COST)"],
      unique=[['EMPLOYEE_ID','ORG_ID','PERIOD_ID']],sensitive='LABOR_COST')
table('OUTCOME',[col('PROJECT_ID'),col('PERIOD_ID'),col('VALUE_AMOUNT',MONEY),col('CURRENCY','CHAR(3 CHAR)'),
      col('VALUE_BASIS','VARCHAR2(24 CHAR)'),col('SOURCE_KEY',ID),col('STATUS','VARCHAR2(12 CHAR)')],
      refs=[('PROJECT_ID','PROJECT'),('PERIOD_ID','PERIOD')],checks=[enum('VALUE_BASIS','BEFORE_LABOR AFTER_LABOR'),enum('STATUS','DRAFT APPROVED')],unique=[['SOURCE_KEY']],sensitive='APPRAISAL')
table('CONTRIBUTION',[col('OUTCOME_ID'),col('EMPLOYEE_ID'),col('KIND','VARCHAR2(12 CHAR)'),col('SHARE','NUMBER(9,8)'),
      col('APPROVER_ID'),col('EVIDENCE_REF',ID)],refs=[('OUTCOME_ID','OUTCOME'),('EMPLOYEE_ID','EMPLOYEE'),('APPROVER_ID','EMPLOYEE')],
      checks=['SHARE > 0 AND SHARE <= 1','EMPLOYEE_ID <> APPROVER_ID',enum('KIND','DIRECT INDIRECT STRATEGIC')],
      unique=[['OUTCOME_ID','EMPLOYEE_ID','KIND']],sensitive='APPRAISAL')
table('METRIC',[col('CODE','VARCHAR2(12 CHAR)'),col('VERSION','NUMBER(9)'),col('NAME',TEXT),col('UNIT','VARCHAR2(24 CHAR)'),
      col('CALC_TYPE','VARCHAR2(16 CHAR)'),col('SENSITIVITY','VARCHAR2(24 CHAR)')],
      checks=['VERSION > 0',enum('CALC_TYPE','INCREASE DECREASE PROXIMITY THRESHOLD STEP QUALITATIVE ECONOMIC GROWTH')],unique=[['CODE','VERSION']])
table('MODEL',[col('CODE','VARCHAR2(24 CHAR)'),col('VERSION','NUMBER(9)'),col('CONFIG_HASH','CHAR(64 CHAR)'),
      col('STATUS','VARCHAR2(12 CHAR)')],checks=['VERSION > 0',enum('STATUS','DRAFT APPROVED RETIRED')],unique=[['CODE','VERSION']])
table('MODEL_ITEM',[col('MODEL_ID'),col('METRIC_ID'),col('WEIGHT',DEC),col('MISSING_POLICY','VARCHAR2(12 CHAR)'),
      col('DEFAULT_SCORE',DEC,True),col('SMOOTHING_C',DEC),col('SCORE_FLOOR',DEC),col('SCORE_CAP',DEC)],
      refs=[('MODEL_ID','MODEL'),('METRIC_ID','METRIC')],checks=['WEIGHT >= 0','SMOOTHING_C >= 0','SCORE_CAP >= SCORE_FLOOR',
      enum('MISSING_POLICY','DEFAULT EXCLUDE REQUIRED'),"MISSING_POLICY <> 'DEFAULT' OR DEFAULT_SCORE IS NOT NULL"],unique=[['MODEL_ID','METRIC_ID']])
table('OBSERVATION',[col('EMPLOYEE_ID'),col('METRIC_ID'),col('PERIOD_ID'),col('ACTUAL',DEC,True),col('TARGET',DEC,True),
      col('NUMERATOR',DEC,True),col('DENOMINATOR',DEC,True),
      col('PREVIOUS_VALUE',DEC,True),col('STATE','VARCHAR2(24 CHAR)'),col('EVIDENCE_REF',ID)],
      refs=[('EMPLOYEE_ID','EMPLOYEE'),('METRIC_ID','METRIC'),('PERIOD_ID','PERIOD')],
      checks=[enum('STATE','OBSERVED OBSERVED_ZERO MISSING ESTIMATED NOT_APPLICABLE INACTIVE'),'DENOMINATOR IS NULL OR DENOMINATOR > 0',
      '(NUMERATOR IS NULL AND DENOMINATOR IS NULL) OR (NUMERATOR IS NOT NULL AND DENOMINATOR IS NOT NULL)',
      "(STATE IN ('MISSING','NOT_APPLICABLE','INACTIVE') AND ACTUAL IS NULL) OR (STATE='OBSERVED_ZERO' AND ACTUAL IS NOT NULL AND ACTUAL=0) OR (STATE IN ('OBSERVED','ESTIMATED') AND ACTUAL IS NOT NULL)"],
      unique=[['EMPLOYEE_ID','METRIC_ID','PERIOD_ID']],sensitive='APPRAISAL')
table('APPRAISAL',[col('EMPLOYEE_ID'),col('PERIOD_ID'),col('MODEL_ID'),col('EVALUATOR_ID',nullable=True),
      col('STATUS','VARCHAR2(20 CHAR)'),col('INPUT_HASH','CHAR(64 CHAR)'),col('REVISION','NUMBER(9)')],
      refs=[('EMPLOYEE_ID','EMPLOYEE'),('PERIOD_ID','PERIOD'),('MODEL_ID','MODEL'),('EVALUATOR_ID','EMPLOYEE')],
      checks=['REVISION > 0','EVALUATOR_ID IS NULL OR EMPLOYEE_ID <> EVALUATOR_ID',enum('STATUS','DRAFT REVIEW FINALIZED RELEASED APPEAL')],
      unique=[['EMPLOYEE_ID','PERIOD_ID','MODEL_ID','REVISION']],sensitive='APPRAISAL')
table('APPRAISAL_ITEM',[col('APPRAISAL_ID'),col('METRIC_ID'),col('OBSERVATION_ID'),col('RATER_LEVEL','NUMBER(2)',True)],
      refs=[('APPRAISAL_ID','APPRAISAL'),('METRIC_ID','METRIC'),('OBSERVATION_ID','OBSERVATION')],
      checks=['RATER_LEVEL BETWEEN 1 AND 5'],unique=[['APPRAISAL_ID','METRIC_ID']],sensitive='APPRAISAL')
table('SKILL_RECORD',[col('EMPLOYEE_ID'),col('SKILL_CODE','VARCHAR2(32 CHAR)'),col('LEVEL_NO','NUMBER(2)'),
      col('RECORD_KIND','VARCHAR2(16 CHAR)'),col('EVIDENCE_REF',ID)]+span(),refs=[('EMPLOYEE_ID','EMPLOYEE')],
      checks=[SPAN,'LEVEL_NO BETWEEN 1 AND 5',enum('RECORD_KIND','OBSERVED TRAINING CERTIFICATE')],history=True,sensitive='HR_PROFILE')
table('WORKFLOW_EVENT',[col('APPRAISAL_ID'),col('ACTOR_ID',nullable=True),col('FROM_STATE','VARCHAR2(20 CHAR)'),
      col('TO_STATE','VARCHAR2(20 CHAR)'),col('OCCURRED_AT','TIMESTAMP(6) WITH TIME ZONE'),col('REASON_CODE','VARCHAR2(24 CHAR)')],
      refs=[('APPRAISAL_ID','APPRAISAL'),('ACTOR_ID','EMPLOYEE')],sensitive='APPRAISAL')
table('SOURCE_MAP',[col('SOURCE_MODULE','VARCHAR2(16 CHAR)'),col('SOURCE_KEY',ID),col('EMPLOYEE_ID',nullable=True),col('ORG_ID',nullable=True)],
      refs=[('EMPLOYEE_ID','EMPLOYEE'),('ORG_ID','ORG')],checks=[enum('SOURCE_MODULE','DEPT EMP EMP2 ACCOUNT'),
      '(EMPLOYEE_ID IS NOT NULL AND ORG_ID IS NULL) OR (EMPLOYEE_ID IS NULL AND ORG_ID IS NOT NULL)'],unique=[['SOURCE_MODULE','SOURCE_KEY']],sensitive='HR_PROFILE')
table('ACCESS_GRANT',[col('ACTOR_ACCOUNT_ID','NUMBER(19)'),col('CAPABILITY','VARCHAR2(40 CHAR)'),
      col('SCOPE_KIND','VARCHAR2(16 CHAR)'),col('ORG_ID',nullable=True)]+span(),refs=[('ORG_ID','ORG')],
      checks=[SPAN,enum('SCOPE_KIND','SELF ASSIGNED ORG'),"(SCOPE_KIND='ORG' AND ORG_ID IS NOT NULL) OR (SCOPE_KIND IN ('SELF','ASSIGNED') AND ORG_ID IS NULL)"],sensitive='SECURITY')
table('CALC_RUN',[col('CONFIG_HASH','CHAR(64 CHAR)'),col('INPUT_HASH','CHAR(64 CHAR)'),col('ALGORITHM','VARCHAR2(32 CHAR)'),
      col('RUN_KIND','VARCHAR2(16 CHAR)'),col('CREATED_AT','TIMESTAMP(6) WITH TIME ZONE')],checks=[enum('RUN_KIND','EXPERIMENT OFFICIAL')],sensitive='APPRAISAL')
table('CALC_RESULT',[col('RUN_ID'),col('APPRAISAL_ID'),col('SCORE',DEC,True),col('ACTUAL_SHARE',DEC),col('DEFAULT_SHARE',DEC),
      col('ESTIMATED_SHARE',DEC),col('MISSING_SHARE',DEC),col('STATUS','VARCHAR2(24 CHAR)'),col('TRACE_JSON','CLOB')],
      refs=[('RUN_ID','CALC_RUN'),('APPRAISAL_ID','APPRAISAL')],checks=["TRACE_JSON IS JSON",enum('STATUS','CALCULATED REQUIRED_MISSING INSUFFICIENT NO_ITEMS'),
      'ACTUAL_SHARE BETWEEN 0 AND 1','DEFAULT_SHARE BETWEEN 0 AND 1','ESTIMATED_SHARE BETWEEN 0 AND 1','MISSING_SHARE BETWEEN 0 AND 1',
      "(STATUS='NO_ITEMS' AND ACTUAL_SHARE+DEFAULT_SHARE+ESTIMATED_SHARE+MISSING_SHARE=0) OR (STATUS<>'NO_ITEMS' AND ACTUAL_SHARE+DEFAULT_SHARE+ESTIMATED_SHARE+MISSING_SHARE BETWEEN 0.999999 AND 1.000001)",
      "(STATUS='CALCULATED' AND SCORE IS NOT NULL) OR (STATUS<>'CALCULATED' AND SCORE IS NULL)"],unique=[['RUN_ID','APPRAISAL_ID']],sensitive='APPRAISAL')

GLOSSARY={
 'NUMERATOR':'비율 관측의 원분자; 기간 합산 후 분모로 나눔', 'DENOMINATOR':'비율 관측의 양의 원분모; 미입력은 NULL',
 'START_MINUTE':'수행일 자정부터 시작 분(포함)', 'END_MINUTE':'수행일 자정부터 종료 분(미포함); 겹침 검증에 사용',
 'DATASET_ID':'데이터 경계 ID. 합성/실제 혼합 및 경계 간 FK를 차단', 'ID':'경계 내 불변 업무/기록 ID, 응용프로그램 생성; Oracle NEXTVAL 불필요',
 'NAME':'가상 표시명 또는 업무 정의명', 'DISPLAY_NAME':'가상 직원 표시명; 동일성 조인 키 아님', 'KIND':'아래 CHECK에 열거된 분류 코드',
 'SEED':'합성 생성 난수 seed; 실데이터에는 NULL', 'START_ON':'기간 시작일 포함, 자정', 'END_ON':'기간 종료일 미포함, 자정',
 'GEN_VERSION':'생성기/입력 형식 버전', 'LOCK_VERSION':'그래프 수정의 경계 잠금/낙관적 충돌 버전', 'CODE':'업무 분류 불변 코드',
 'VALID_FROM':'효력 시작일 포함', 'VALID_TO':'효력 종료일 미포함, NULL은 종료 미정', 'CHILD_ID':'하위 조직 ID', 'PARENT_ID':'상위 조직 ID',
 'FAMILY':'직무군 코드', 'EMPLOYEE_CODE':'표시 사번; 경계 내 유일', 'EMPLOYEE_ID':'직원 불변 ID', 'ORG_ID':'조직 불변 ID', 'JOB_ID':'직무 ID',
 'MANAGER_ID':'해당 기간 직속 관리자 직원 ID', 'GRADE':'직급 수준 1~9, 보직/책임과 별개', 'POSITION':'보직 코드', 'TRACK':'실무/관리/전문 경로',
 'FTE':'주/겸직 근로용량 비율, 겹치는 구간 합 <=1 검증 필요', 'SHARE':'기여/책임 배분 비율, 금액/점수와 별개',
 'REVISION':'양의 낙관적/정정 버전', 'RECORDED_AT':'기록 시각(시간대 포함), 과거 효력일과 분리', 'SUPERSEDES_ID':'정정 전 기록; 원값 삭제 없이 체인 보존',
 'REASON':'고용/발령 원인 코드', 'COMPONENT':'보수 구성 코드; 연봉 포함 구성 중복 가산 금지', 'AMOUNT':'구성별 통화 금액, FREQUENCY 주기 기준',
 'CURRENCY':'ISO 통화 코드; 합성 기본 KRW', 'FREQUENCY':'ANNUAL/MONTHLY 금액 주기', 'STATE':'실제 관측/결측/0 등 상태, NULL과 구별',
 'PROJECT_ID':'업무/프로젝트 ID', 'PERIOD_ID':'월/분기/연도 기간 ID', 'WORK_ON':'업무 수행일', 'MINUTES':'해당 프로젝트 투입 분, 일 합/용량 추가 검증',
 'SALARY_ACCRUAL':'평가기간 계약 연봉 발생분(통화 금액)', 'TOTAL_COST':'고용주 부담 포함 합성 총인건비 발생액',
 'CAPACITY_MINUTES':'유급 가용시간(분)', 'ALLOCATED_COST':'승인 시간에 배부된 원가', 'RESIDUAL_COST':'미배부 잔여 원가, TOTAL_COST와 합계 보존',
 'VALUE_AMOUNT':'승인된 성과 가치; 음수 허용, 매출/이익과 혼동 금지', 'VALUE_BASIS':'인건비 차감 전/후 가치 기준',
 'SOURCE_KEY':'원천 사건 중복 방지 키; 레거시 매핑은 원천 PK 문자열', 'STATUS':'업무/계산 상태 enum', 'OUTCOME_ID':'공동 성과 ID',
 'APPROVER_ID':'귀속 승인 직원 ID; 수혜자와 달라야 함', 'EVIDENCE_REF':'합성 근거/실제 승인된 증빙의 식별자만, 원문/파일 비밀정보 제외',
 'VERSION':'정의/모델 버전', 'UNIT':'원천 단위(건수/시간/비율/금액/루브릭)', 'CALC_TYPE':'실행 코드가 아닌 허용 계산 유형',
 'SENSITIVITY':'Java DTO/도구에서 적용할 민감도 분류', 'CONFIG_HASH':'정규 JSON 설정 SHA256', 'MODEL_ID':'버전 고정 모델 ID',
 'METRIC_ID':'버전 고정 평가 항목 ID', 'WEIGHT':'음이 아닌 가중치; 모델 합0은 서비스에서 거절', 'MISSING_POLICY':'DEFAULT/EXCLUDE/REQUIRED',
 'DEFAULT_SCORE':'결측에 대입할 환산 점수, 평활화 c와 구별', 'SMOOTHING_C':'지표 단위의 선택적 비율 상수', 'SCORE_FLOOR':'clip 하한', 'SCORE_CAP':'clip 상한',
 'ACTUAL':'원천 실적 Decimal, 상태에 따라 NULL', 'TARGET':'사전 합의 목표', 'PREVIOUS_VALUE':'성장률 기준값', 'EVALUATOR_ID':'배정 평가자; NULL은 미배정/최고경영 검토 대기',
 'INPUT_HASH':'평가 입력 snapshot SHA256', 'APPRAISAL_ID':'평가 회차 ID', 'OBSERVATION_ID':'검증 가능한 기간 원천 관측 ID', 'RATER_LEVEL':'합성 평가자 루브릭 관찰 1~5, 자동 인사 처분 아님',
 'SKILL_CODE':'역량/교육/자격 코드', 'LEVEL_NO':'증빙 기반 역량 수준 1~5', 'RECORD_KIND':'관측/교육/자격 구분; 교육이 실제 역량과 동일하지 않음',
 'ACTOR_ID':'변경 행위자 직원 ID; 실제 계정 연결은 SOURCE_MAP/정책에서 검증', 'FROM_STATE':'전이 전 상태', 'TO_STATE':'전이 후 상태',
 'OCCURRED_AT':'전이 시각(시간대 포함)', 'REASON_CODE':'원문 의견을 담지 않는 전이 사유 코드', 'SOURCE_MODULE':'DEPT/EMP/EMP2/ACCOUNT 원천 종류',
 'ACTOR_ACCOUNT_ID':'기존 ACCOUNT 식별자. FK 없음; V1 삭제/수정에 신규 DB 종속성을 만들지 않고 Java가 최신 확인',
 'CAPABILITY':'인사 업무 권한 코드, 기존 시스템 역할과 분리', 'SCOPE_KIND':'SELF/ASSIGNED/ORG 접근 범위', 'ALGORITHM':'계산 알고리즘 버전',
 'RUN_KIND':'합성 실험/공식 산출 분리', 'CREATED_AT':'계산 실행 시각', 'RUN_ID':'계산 실행 ID', 'SCORE':'최종 반올림 점수; 확정 불가 시 NULL',
 'ACTUAL_SHARE':'대상 원가중치 중 실제 완료 비중', 'DEFAULT_SHARE':'원가중치 중 기본값 적용 비중', 'ESTIMATED_SHARE':'원가중치 중 허용 추정 비중',
 'MISSING_SHARE':'원가중치 중 제외/필수 누락 비중', 'TRACE_JSON':'허용된 계산 trace JSON; 원시 민감 의견/SQL/프롬프트 저장 금지'}

def export(directory):
    directory=Path(directory);directory.mkdir(parents=True,exist_ok=True)
    ddl=['-- DESIGN ONLY. NOT APPLIED. Requires separate 9-11 approval and rehearsal.',
         '-- No existing objects, users, grants, sequences or data are changed.']
    dictionary=[];erd=['# EMP3 physical ERD (design only)','','```mermaid','erDiagram']
    for i,t in enumerate(TABLES,1):
        prefix=f'E3_T{i:02}';cols=t['columns'];definitions=[]
        for c in cols:
            definitions.append('  '+c['name']+' '+c['type']+('' if c['nullable'] else ' NOT NULL'))
            dictionary.append([t['name'],c['name'],c['type'],'Y' if c['nullable'] else 'N',t['sensitivity'],GLOSSARY.get(c['name'],c['note'])])
        definitions.append(f"  CONSTRAINT {prefix}_PK PRIMARY KEY ({','.join(t['pk'])})")
        covered=[t['pk']]
        for n,uq in enumerate(t['unique'],1):
            columns=['DATASET_ID']+uq;covered.append(columns)
            definitions.append(f"  CONSTRAINT {prefix}_U{n} UNIQUE ({','.join(columns)})")
        for n,expression in enumerate(t['checks'],1):definitions.append(f'  CONSTRAINT {prefix}_C{n} CHECK ({expression})')
        indexes=[]
        for n,(column,parent) in enumerate(t['refs'],1):
            local=['DATASET_ID'] if parent=='DATASET' else ['DATASET_ID',column]
            remote=['DATASET_ID'] if parent=='DATASET' else ['DATASET_ID','ID']
            definitions.append(f"  CONSTRAINT {prefix}_F{n} FOREIGN KEY ({','.join(local)}) REFERENCES E3_{parent} ({','.join(remote)})")
            if not any(x[:len(local)]==local for x in covered):
                extra=next((x for x in ['VALID_FROM','PERIOD_ID','WORK_ON'] if x in {c['name'] for c in cols} and x not in local),None)
                ix=local+([extra] if extra else []);covered.append(ix)
                indexes.append(f"CREATE INDEX {prefix}_I{n} ON {t['name']} ({','.join(ix)});")
            erd.append(f'    E3_{parent} ||--o{{ {t["name"]} : {column}')
        ddl.append('CREATE TABLE '+t['name']+' (\n'+',\n'.join(definitions)+'\n);')
        ddl.extend(indexes)
    erd+=['```','','Composite dataset foreign keys prevent cross-dataset references. Optional references are nullable; service temporal/scope checks remain required.']
    (directory/'009_emp3_design.sql').write_text('\n\n'.join(ddl)+'\n',encoding='utf-8')
    (directory/'ERD.md').write_text('\n'.join(erd)+'\n',encoding='utf-8')
    with (directory/'data_dictionary.csv').open('w',encoding='utf-8',newline='') as f:
        w=csv.writer(f);w.writerow(['table','column','oracle_type','nullable','sensitivity','meaning']);w.writerows(dictionary)
    return {'tables':len(TABLES),'columns':len(dictionary),'foreign_keys':sum(len(t['refs']) for t in TABLES)}

if __name__=='__main__':
    import argparse,json
    p=argparse.ArgumentParser();p.add_argument('directory');print(json.dumps(export(p.parse_args().directory)))
