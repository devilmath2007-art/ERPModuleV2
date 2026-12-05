"""Deterministic, standard-library-only company fixtures; never loads real data."""
import calendar
import json
import random
import re
from collections import defaultdict
from datetime import date,datetime,timedelta
from decimal import Decimal,ROUND_HALF_UP
from pathlib import Path
from . import VERSION
from .common import digest,file_hash,save_json,save_csv,money,decstr
from .schema import TABLES

D=Decimal
DEPARTMENTS=[('PROD','생산',30,3),('SALES','영업',20,2),('RD','연구개발',15,2),('QA','품질관리',10,2),
             ('SUPPLY','물류구매',10,2),('FIN','회계재무',6,0),('HR','인사총무',5,0),('PLAN','경영기획',4,0)]
MODELS={
 'WORKER':['01.1','01.2','02.3','03.1','06.1','07.1','08.2','09.1','10.1','18.1'],
 'PRODUCTION':['01.1','02.1','02.2','03.1','07.2','08.2','17.1','18.1'],
 'SALES':['01.1','01.2','04.1','05.1','10.1','16.1','16.2','18.1'],
 'SPECIALIST':['06.1','06.2','07.1','07.3','08.2','09.3','15.1','20.1'],
 'RD':['06.1','07.1','08.2','15.1','15.2','15.3','20.2','20.3'],
 'MANAGER':['11.1','11.2','11.3','12.1','12.2','12.3','13.1','13.2','13.3','14.1','19.1','19.2'],
 'EXECUTIVE':['13.1','13.3','14.2','14.3','17.2','17.3','19.1','19.2','19.3','20.2'],
 'ECONOMIC':['04.1','04.2','04.3','05.1','05.2','05.3','10.1','18.2']}

def month_add(day,count):
    index=day.year*12+day.month-1+count
    return date(index//12,index%12+1,1)
def rng(seed,domain,*keys):return random.Random(int(digest([seed,domain,*keys]),16))
def fmt(value):return decstr(D(str(value)).quantize(D('.00000001'),rounding=ROUND_HALF_UP))
def days(start,end):
    while start<end:
        yield start;start+=timedelta(days=1)
def at(rows,employee,day):
    return next(r for r in rows if r['EMPLOYEE_ID']==employee and r['VALID_FROM']<=str(day) and (not r['VALID_TO'] or str(day)<r['VALID_TO']))
def scaled_counts(count):
    # Minimum eight heads and a separate CEO; proportional remainder allocation.
    result=[1]*7+[2];remaining=count-9
    desired=[D(n)*count/100-result[i] for i,(_,_,n,_) in enumerate(DEPARTMENTS)]
    for _ in range(remaining):
        index=max(range(8),key=lambda j:desired[j]);result[index]+=1;desired[index]-=1
    return result

def generate(output,*,employees=100,months=60,start_year=2021,seed=20261205,label='full'):
    if not 9<=employees<=1000 or not 3<=months<=120 or employees*months>50000:raise ValueError('Supported size: 9..1000 employees, 3..120 months, <=50000 employee-months')
    if not 2000<=start_year<=2090 or not re.fullmatch('[a-z][a-z0-9_-]{0,23}',label):raise ValueError('Invalid year or dataset label')
    output=Path(output);catalog=json.loads((Path(__file__).parent/'metrics.json').read_text(encoding='utf-8'))
    config={'employees':employees,'months':months,'start_year':start_year,'seed':seed,'label':label,'generator':VERSION,
            'catalog_hash':digest(catalog),'employer_cost_factor':'1.18','currency':'KRW','kind':'SYNTHETIC'}
    contract_hash=digest([(t['name'],t['columns'],t['checks']) for t in TABLES]);config['contract_hash']=contract_hash
    generation_files=['__init__.py','common.py','schema.py','generator.py']
    code_hash=digest({name:file_hash(Path(__file__).parent/name) for name in generation_files});config['code_hash']=code_hash
    if output.exists():
        manifest=output/'manifest.json'
        if not manifest.is_file():raise ValueError('Output directory exists without manifest; no overwrite')
        old=json.loads(manifest.read_text(encoding='utf-8'))
        if old['config']!=config:raise ValueError('Existing dataset differs; select a new output directory')
        if not all(file_hash(output/name)==h for name,h in old['sha256'].items()):raise ValueError('Existing dataset hash mismatch; no overwrite')
        return {'reused':True,'dataset':old['dataset_id'],'counts':old['counts']}
    dataset='SYN-'+label+'-'+digest(config)[:12];start=date(start_year,1,1);end=month_add(start,months)
    data={t['name'][3:].lower():[] for t in TABLES};serial=defaultdict(int)
    def add(table,**row):
        serial[table]+=1
        row={'DATASET_ID':dataset,**row}
        if table!='dataset':row.setdefault('ID',table[:8]+str(serial[table]))
        spec=next(t for t in TABLES if t['name']=='E3_'+table.upper())
        if any(c['name']=='RECORDED_AT' for c in spec['columns']):
            row.update(REVISION=1,RECORDED_AT=row.get('VALID_FROM',str(start))+'T00:00:00+09:00',SUPERSEDES_ID=None)
        data[table].append(row);return row
    add('dataset',NAME='가온제조유통 — 합성 연구 전용',KIND='SYNTHETIC',SEED=seed,START_ON=str(start),END_ON=str(end),GEN_VERSION=VERSION,LOCK_VERSION=0)
    def span(a=start,b=None):return {'VALID_FROM':str(a),'VALID_TO':str(b) if b else None}
    add('org',ID='COMPANY',CODE='COMPANY',NAME='가상 회사',KIND='COMPANY',**span())
    for div in ['OPERATIONS','BUSINESS','SUPPORT']:
        add('org',ID=div,CODE=div,NAME='가상 본부 '+div,KIND='DIVISION',**span())
        add('org_parent',CHILD_ID=div,PARENT_ID='COMPANY',**span())
    counts=scaled_counts(employees);slots=[];dept_heads={};team_members=defaultdict(list)
    for index,(code,name,_,team_count) in enumerate(DEPARTMENTS):
        add('org',ID=code,CODE=code,NAME=name+' (가상)',KIND='DEPARTMENT',**span())
        div='OPERATIONS' if code in {'PROD','QA','SUPPLY'} else 'BUSINESS' if code in {'SALES','RD'} else 'SUPPORT'
        reorg=date(start_year+3,1,1)
        if code=='QA' and reorg<end:
            add('org_parent',CHILD_ID=code,PARENT_ID=div,**span(start,reorg));add('org_parent',CHILD_ID=code,PARENT_ID='SUPPORT',**span(reorg))
        else:add('org_parent',CHILD_ID=code,PARENT_ID=div,**span())
        add('job',ID='JOB_'+code,CODE=code,NAME=name+' 직무 (가상)',FAMILY=code)
        n=counts[index];teams=min(team_count,max(0,(n-2)//3));team_ids=[]
        for k in range(teams):
            team=code+'_T'+str(k+1);team_ids.append(team)
            add('org',ID=team,CODE=team,NAME=name+' 가상 팀'+str(k+1),KIND='TEAM',**span())
            add('org_parent',CHILD_ID=team,PARENT_ID=code,**span())
        local=[]
        for k in range(n):
            role='CEO' if code=='PLAN' and k==0 else 'HEAD' if k==(1 if code=='PLAN' else 0) else 'LEAD' if code!='PLAN' and 1<=k<=teams else 'STAFF'
            employee=f'E{len(slots)+1:05}'
            org=code if role in {'CEO','HEAD'} or not teams else team_ids[(k-1)%teams]
            if role=='HEAD':dept_heads[code]=employee
            slot={'employee':employee,'dept':code,'org':org,'role':role,'index':k};slots.append(slot);local.append(slot)
            if role=='LEAD':team_members[org].append(employee)
    ceo=next(s['employee'] for s in slots if s['role']=='CEO')
    staff=[s for s in slots if s['role']=='STAFF'];replacement_count=min(5,len(staff)//5) if months>=36 else 0
    replaced={s['employee']:i for i,s in enumerate(staff[-replacement_count:])} if replacement_count else {}
    descriptors=[];slot_by_emp={s['employee']:s for s in slots}
    for slot in slots:
        joined=date(start_year+2,1,1) if slot['employee'] in replaced else start
        descriptors.append((slot['employee'],slot,joined,None))
        if slot['employee'] in replaced:
            predecessor=f'E{employees+replaced[slot["employee"]]+1:05}'
            descriptors.append((predecessor,slot,start,joined));slot_by_emp[predecessor]=slot
    mover=next((s['employee'] for s in staff if s['dept']=='PROD'),None)
    specialist=next((s['employee'] for s in reversed(staff) if s['employee'] not in replaced),None)
    exception_employee=next((s['employee'] for s in staff if s['employee'] not in replaced),None)
    for employee,slot,joined,left in descriptors:
        add('employee',ID=employee,EMPLOYEE_CODE='SYN-'+employee,DISPLAY_NAME='가상직원-'+employee)
        add('employment',EMPLOYEE_ID=employee,REASON='SYNTHETIC_JOIN',**span(joined,left))
        cuts=sorted({joined,left or end,*[d for d in [date(start_year+2,1,1),date(start_year+3,1,1),date(start_year+4,1,1)] if joined<d<(left or end)]})
        for a,b in zip(cuts,cuts[1:]):
            transferred=employee==mover and start_year+2<=a.year<start_year+4
            org='SALES' if transferred else slot['org'];dept='SALES' if transferred else slot['dept']
            promoted=employee==specialist and a.year>=start_year+3
            role=slot['role'];track='MANAGER' if role in {'CEO','HEAD','LEAD'} else 'SPECIALIST' if promoted or slot['dept']=='RD' else 'WORKER'
            grade=8 if role=='CEO' else 6 if role=='HEAD' else 5 if role=='LEAD' else 4 if promoted else 3
            add('assignment',EMPLOYEE_ID=employee,ORG_ID=org,JOB_ID='JOB_'+dept,GRADE=grade,POSITION=role,TRACK=track,FTE='1',**span(a,b if b<end or left else None))
            manager=ceo if role=='HEAD' else dept_heads[dept] if role=='LEAD' or not team_members[org] else team_members[org][0]
            if role=='STAFF' and manager==employee:manager=dept_heads[dept]
            if role!='CEO':add('reporting',EMPLOYEE_ID=employee,MANAGER_ID=manager,**span(a,b if b<end or left else None))
            if role in {'CEO','HEAD','LEAD'}:
                add('responsibility',EMPLOYEE_ID=employee,ORG_ID='COMPANY' if role=='CEO' else org,KIND='PEOPLE',SHARE='1',**span(a,b if b<end or left else None))
        skill=rng(seed,'skills',employee).randint(2,4)
        for year in range(joined.year,(left or end).year+1):
            a=max(joined,date(year,1,1));b=min(left or end,date(year+1,1,1))
            if a>=b:continue
            add('skill_record',EMPLOYEE_ID=employee,SKILL_CODE='CORE_'+slot['dept'],LEVEL_NO=min(5,skill+(year-start_year)//2),RECORD_KIND='OBSERVED',EVIDENCE_REF='SYN-SKILL',**span(a,b))
            add('skill_record',EMPLOYEE_ID=employee,SKILL_CODE='COURSE_'+slot['dept'],LEVEL_NO=1,RECORD_KIND='TRAINING',EVIDENCE_REF='SYN-TRAINING',**span(a,b))
            if slot['dept'] in {'PROD','QA','RD'}:
                add('skill_record',EMPLOYEE_ID=employee,SKILL_CODE='CERT_'+slot['dept'],LEVEL_NO=1,RECORD_KIND='CERTIFICATE',EVIDENCE_REF='SYN-CERTIFICATE',**span(a,b))
    for code,_,_,_ in DEPARTMENTS:add('project',ID='PR_'+code,ORG_ID=code,NAME='가상 업무 '+code,VALUE_BASIS='BEFORE_LABOR')
    definitions={m['code']:m for m in catalog}
    for metric in catalog:add('metric',ID='M'+metric['code'],CODE=metric['code'],VERSION=1,NAME=metric['name'],UNIT=metric['unit'],CALC_TYPE=metric['kind'],SENSITIVITY='COMPENSATION' if metric['code'].startswith('05.') else 'APPRAISAL')
    for name,codes in MODELS.items():
        model_row=add('model',ID=name,CODE=name,VERSION=1,CONFIG_HASH='pending',STATUS='DRAFT')
        assigned=D(0)
        for index,code in enumerate(codes):
            weight=D(100)-assigned if index==len(codes)-1 else (D(100)/len(codes)).quantize(D('.00000001'),rounding=ROUND_HALF_UP)
            assigned+=weight
            add('model_item',MODEL_ID=name,METRIC_ID='M'+code,WEIGHT=fmt(weight),MISSING_POLICY='EXCLUDE',DEFAULT_SCORE='60',SMOOTHING_C='0',SCORE_FLOOR='0',SCORE_CAP='150')
        model_row['CONFIG_HASH']=digest([r for r in data['model_item'] if r['MODEL_ID']==name])
    by_month={};labor_index={};assign_index={};credits=defaultdict(lambda:defaultdict(D));manpower=[]
    for month in range(months):
        a=month_add(start,month);b=month_add(start,month+1);pid=f'M{a:%Y%m}'
        add('period',ID=pid,KIND='MONTH',START_ON=str(a),END_ON=str(b))
        active=[(emp,slot,j,l) for emp,slot,j,l in descriptors if j<b and (l is None or l>a)]
        by_month[pid]=[];dept_active=defaultdict(list);costs=defaultdict(D)
        for employee,slot,joined,left in active:
            assignment=at(data['assignment'],employee,a);assign_index[employee,pid]=assignment
            dept=assignment['JOB_ID'][4:];dept_active[dept].append(employee)
            role=assignment['POSITION'];base=120_000_000 if role=='CEO' else 75_000_000 if role=='HEAD' else 58_000_000 if role=='LEAD' else 38_000_000+rng(seed,'salary',employee).randint(0,15000)*1000
            annual=money(D(base)*(D('1.03')**(a.year-start_year)))
            state='MISSING' if employee==exception_employee and month==1 else 'ZERO' if employee==exception_employee and month==2 else 'KNOWN'
            amount=None if state=='MISSING' else D(0) if state=='ZERO' else annual
            comp=add('compensation',EMPLOYEE_ID=employee,COMPONENT='ANNUAL_BASE',AMOUNT=decstr(amount) if amount is not None else None,CURRENCY='KRW',FREQUENCY='ANNUAL',STATE=state,**span(a,b))
            actual_days=[d for d in days(max(a,joined),min(b,left or b)) if d.weekday()<5]
            capacity=len(actual_days)*480;minutes=0
            for day in actual_days:
                duration=rng(seed,'time',employee,str(day)).randint(220 if role!='STAFF' else 300,420)
                add('time_entry',EMPLOYEE_ID=employee,PROJECT_ID='PR_'+dept,PERIOD_ID=pid,WORK_ON=str(day),MINUTES=duration,START_MINUTE=540,END_MINUTE=540+duration);minutes+=duration
            if amount is None:salary=cost=allocated=residual=None
            else:
                yearstart=date(a.year,1,1);den=D(366 if calendar.isleap(a.year) else 365)
                salary=money(amount*D((b-yearstart).days)/den)-money(amount*D((a-yearstart).days)/den)
                cost=money(salary*D('1.18'));allocated=money(cost*minutes/capacity) if capacity else D(0);residual=cost-allocated
                costs[dept]+=cost
            row=add('labor_cost',EMPLOYEE_ID=employee,ORG_ID=assignment['ORG_ID'],PERIOD_ID=pid,SALARY_ACCRUAL=decstr(salary),TOTAL_COST=decstr(cost),CAPACITY_MINUTES=capacity,
                    ALLOCATED_COST=decstr(allocated),RESIDUAL_COST=decstr(residual),CURRENCY='KRW',STATE=state)
            labor_index[employee,pid]=row
        market=D('.75') if 18<=month<24 else D('1.10') if 42<=month<48 else D(1)
        for dept,members in dept_active.items():
            value=money(costs[dept]*D('1.8')*market*D(str(rng(seed,'outcome',dept,pid).uniform(.9,1.1))))
            if dept=='SALES' and month==20:value=money(-value/4)
            outcome=add('outcome',ID='O'+dept+pid,PROJECT_ID='PR_'+dept,PERIOD_ID=pid,VALUE_AMOUNT=decstr(value),CURRENCY='KRW',VALUE_BASIS='BEFORE_LABOR',SOURCE_KEY='SYN-'+dept+pid,STATUS='APPROVED')
            direct=[e for e in members if slot_by_emp[e]['role']=='STAFF'] or members
            support=[e for e,slot,_,_ in active if slot['dept'] in {'HR','FIN'} and e not in direct] or members
            strategic=list(dict.fromkeys([dept_heads[dept],ceo]))
            allocations=[]
            for kind,pool,share in [('DIRECT',direct,D('.6')),('INDIRECT',support,D('.25')),('STRATEGIC',strategic,D('.15'))]:
                allocated=D(0)
                for index,employee in enumerate(pool):
                    fraction=share-allocated if index==len(pool)-1 else (share/len(pool)).quantize(D('.00000001'),rounding=ROUND_HALF_UP)
                    allocated+=fraction;allocations.append((employee,kind,fraction))
            beneficiaries={employee for employee,_,_ in allocations}
            approver=next(e for e in dept_heads.values() if e not in beneficiaries)
            for employee,kind,fraction in allocations:
                add('contribution',OUTCOME_ID=outcome['ID'],EMPLOYEE_ID=employee,KIND=kind,SHARE=fmt(fraction),APPROVER_ID=approver,EVIDENCE_REF='SYN-ALLOCATION')
                credits[employee,pid][kind]+=value*fraction
            manpower.append({'DATASET_ID':dataset,'PERIOD_ID':pid,'DEPARTMENT_ID':dept,'HEADCOUNT':len(members),'FTE':str(len(members)),
                             'CAPACITY_MINUTES':sum(labor_index[e,pid]['CAPACITY_MINUTES'] for e in members),
                             'MANAGEMENT_SUPPORT':rng(seed,'manpower',dept,pid).randint(2,5),'MARKET_FACTOR':decstr(market)})
        for employee,slot,joined,left in active:
            assignment=assign_index[employee,pid];model=model_for(assignment)
            codes=list(dict.fromkeys(MODELS[model]+['04.1','05.1','05.2']))
            quality=D(str(rng(seed,'ability',employee).uniform(.85,1.15)))*market
            bias=rng(seed,'rater',slot['dept']).choice([-1,0,0,0,1])
            for code in codes:
                definition=definitions[code];kind=definition['kind'];r=rng(seed,'observation',employee,pid,code)
                target=D(100);previous=None;numerator=denominator=None
                if code in {'05.1','05.2'}:
                    actual=sum(credits[employee,pid].values(),D(0));costrow=labor_index[employee,pid]
                    target=None if costrow['STATE']=='MISSING' else D(costrow['SALARY_ACCRUAL' if code=='05.1' else 'TOTAL_COST'])
                    state='MISSING' if target in (None,D(0)) else 'OBSERVED'
                elif code=='04.1':
                    actual=credits[employee,pid]['DIRECT'];target=max(D(1),costs[assignment['JOB_ID'][4:]]/max(1,len(dept_active[assignment['JOB_ID'][4:]])))
                    # Signed losses remain in contribution ledger, not a non-negative ratio score.
                    state='MISSING' if actual<0 else 'OBSERVED'
                else:
                    if kind=='INCREASE':
                        if '%' in definition['unit']:
                            denominator=D(r.randint(50,200));numerator=(denominator*min(D(1),D('.9')*quality*D(str(r.uniform(.9,1.1))))).to_integral_value(rounding=ROUND_HALF_UP)
                            actual=numerator/denominator*100;target=D(95)
                        else:target=D(r.randint(40,200));actual=target*quality*D(str(r.uniform(.8,1.2)))
                    elif kind=='DECREASE':
                        target=D(10);actual=target/max(D('.1'),quality)*D(str(r.uniform(.7,1.4)))
                        if '%' in definition['unit']:
                            denominator=D(r.randint(50,200));numerator=(denominator*actual/100).to_integral_value(rounding=ROUND_HALF_UP)
                            actual=100*numerator/denominator
                    elif kind=='PROXIMITY':target=D(100);actual=target+D(r.randint(-20,20))
                    elif kind=='THRESHOLD':target=D(4);actual=D(max(1,min(5,r.randint(3,5)+bias)))
                    elif kind=='STEP':actual=D(r.randint(1,4));target=D(4)
                    elif kind=='QUALITATIVE':actual=D(max(1,min(5,r.randint(2,5)+bias)));target=D(5)
                    elif kind=='GROWTH':previous=D(50)+D(month)/10;actual=previous*(1+D(str(r.uniform(-.02,.18))));target=D(10)
                    else:actual=D(0)
                    probability=r.random()
                    state='MISSING' if probability<.035 else 'ESTIMATED' if probability<.05 else 'OBSERVED'
                    if state!='MISSING' and code=='01.1' and r.random()<.015:actual=D(0)
                if state=='MISSING':actual=None;numerator=denominator=None
                if actual==0 and state=='OBSERVED':state='OBSERVED_ZERO'
                row=add('observation',ID=f'OB{employee}:{code}:{pid}',EMPLOYEE_ID=employee,METRIC_ID='M'+code,PERIOD_ID=pid,ACTUAL=fmt(actual) if actual is not None else None,
                        TARGET=fmt(target) if target is not None else None,NUMERATOR=fmt(numerator) if numerator is not None else None,DENOMINATOR=fmt(denominator) if denominator is not None else None,
                        PREVIOUS_VALUE=fmt(previous) if previous is not None else None,STATE=state,EVIDENCE_REF='SYN-MONTHLY')
                by_month[pid].append(row)
    # Quarterly/annual records come from the monthly facts, not independent draws.
    monthly_index={(r['EMPLOYEE_ID'],r['METRIC_ID'],r['PERIOD_ID']):r for r in data['observation']}
    for length,kind,prefix in [(3,'QUARTER','Q'),(12,'YEAR','Y')]:
        for offset in range(0,months-length+1,length):
            a=month_add(start,offset);b=month_add(start,offset+length);pid=f'{prefix}{a:%Y%m}'
            add('period',ID=pid,KIND=kind,START_ON=str(a),END_ON=str(b))
            for employee,slot,joined,left in descriptors:
                if not joined<=a or (left is not None and left<b):continue  # partial periods are explicit, not invented full appraisals.
                assignment=at(data['assignment'],employee,a);model=model_for(assignment);observations=[]
                for code in MODELS[model]:
                    months_rows=[monthly_index.get((employee,'M'+code,f'M{month_add(a,i):%Y%m}')) for i in range(length)]
                    row=rollup(definitions[code]['kind'],months_rows)
                    obs=add('observation',ID=f'OB{employee}:{code}:{pid}',EMPLOYEE_ID=employee,METRIC_ID='M'+code,PERIOD_ID=pid,EVIDENCE_REF='SYN-ROLLUP',**row)
                    observations.append(obs)
                manager=next((r['MANAGER_ID'] for r in data['reporting'] if r['EMPLOYEE_ID']==employee and r['VALID_FROM']<=str(a) and (not r['VALID_TO'] or str(a)<r['VALID_TO'])),None)
                input_hash=digest([{k:'' if v is None else str(v) for k,v in o.items()} for o in observations])
                appraisal=add('appraisal',ID=f'AP{employee}:{pid}',EMPLOYEE_ID=employee,PERIOD_ID=pid,MODEL_ID=model,EVALUATOR_ID=manager,STATUS='REVIEW',INPUT_HASH=input_hash,REVISION=1)
                for obs in observations:
                    level=int(D(obs['ACTUAL'])) if definitions[obs['METRIC_ID'][1:]]['kind']=='QUALITATIVE' and obs['ACTUAL'] else None
                    add('appraisal_item',APPRAISAL_ID=appraisal['ID'],METRIC_ID=obs['METRIC_ID'],OBSERVATION_ID=obs['ID'],RATER_LEVEL=level)
                add('workflow_event',APPRAISAL_ID=appraisal['ID'],ACTOR_ID=manager,FROM_STATE='DRAFT',TO_STATE='REVIEW',OCCURRED_AT=str(b)+'T00:00:00+09:00',REASON_CODE='SYNTHETIC_REVIEW')
    # All files conform to the same physical staging contract; empty security/run tables stay empty.
    output.mkdir(parents=True)
    for spec in TABLES:
        name=spec['name'][3:].lower();save_csv(output/(name+'.csv'),[c['name'] for c in spec['columns']],data[name])
    save_csv(output/'manpower_monthly.csv',list(manpower[0]),manpower)
    save_json(output/'generation_config.json',config)
    manifest={'dataset_id':dataset,'synthetic':True,'config':config,'counts':{k:len(v) for k,v in data.items()},
              'baseline_headcounts':dict(zip([d[0] for d in DEPARTMENTS],counts)),
              'assumptions':['Not real employees or a causal/forecasting validation','100 is final-date active count; replacements increase distinct employees',
                             'Calendar-day annual salary accrual; synthetic employer multiplier 1.18 is not a legal payroll rate',
                             'Monthly compensation snapshots deliberately make missing/zero explicit','Financial value before labor; assumed 60/25/15 allocation is a scenario, not proven causality',
                             'Market shock months 18..23; department rater bias; observation missing/estimated states',
                             'Ordinal rollup median-low; steps latest; threshold minimum; ratios sum numerators/denominators',
                             'Only full employed quarters/years produce appraisals; partial months still have source facts'],
              'sha256':{p.name:file_hash(p) for p in sorted(output.iterdir()) if p.is_file()}}
    save_json(output/'manifest.json',manifest)
    return {'reused':False,'dataset':dataset,'counts':manifest['counts']}

def model_for(assignment):
    if assignment['POSITION']=='CEO':return 'EXECUTIVE'
    if assignment['TRACK']=='MANAGER':return 'MANAGER'
    if assignment['TRACK']=='SPECIALIST':return 'RD' if assignment['JOB_ID']=='JOB_RD' else 'SPECIALIST'
    return {'JOB_PROD':'PRODUCTION','JOB_SALES':'SALES'}.get(assignment['JOB_ID'],'WORKER')

def rollup(kind,rows):
    result={'ACTUAL':None,'TARGET':None,'NUMERATOR':None,'DENOMINATOR':None,'PREVIOUS_VALUE':None,'STATE':'MISSING'}
    if any(r is None or r['STATE']=='MISSING' for r in rows):return result
    actual=[D(r['ACTUAL']) for r in rows];targets=[D(r['TARGET']) for r in rows if r['TARGET'] not in (None,'')]
    result['STATE']='ESTIMATED' if any(r['STATE']=='ESTIMATED' for r in rows) else 'OBSERVED'
    if all(r['NUMERATOR'] not in (None,'') for r in rows):
        numerator=sum((D(r['NUMERATOR']) for r in rows),D(0));denominator=sum((D(r['DENOMINATOR']) for r in rows),D(0))
        value=100*numerator/denominator;result.update(NUMERATOR=fmt(numerator),DENOMINATOR=fmt(denominator));target=sum(targets)/len(targets)
    elif kind in {'INCREASE','ECONOMIC'}:value=sum(actual);target=sum(targets) if targets else None
    elif kind in {'DECREASE','PROXIMITY'}:value=sum(actual)/len(actual);target=sum(targets)/len(targets) if targets else None
    elif kind=='THRESHOLD':value=min(actual);target=targets[0] if targets else None
    elif kind=='STEP':value=actual[-1];target=targets[-1] if targets else None
    elif kind=='QUALITATIVE':value=sorted(actual)[(len(actual)-1)//2];target=targets[0] if targets else None
    elif kind=='GROWTH':value=actual[-1];target=targets[-1] if targets else None;result['PREVIOUS_VALUE']=rows[0]['PREVIOUS_VALUE']
    if value==0 and result['STATE']=='OBSERVED':result['STATE']='OBSERVED_ZERO'
    result.update(ACTUAL=fmt(value),TARGET=fmt(target) if target is not None else None);return result
