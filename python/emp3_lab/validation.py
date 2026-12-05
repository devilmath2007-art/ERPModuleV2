"""File and cross-table invariants, independently checked before scale-up."""
import json
import re
from collections import defaultdict
from datetime import date,datetime,timedelta
from decimal import Decimal,InvalidOperation,ROUND_HALF_UP
from pathlib import Path
from .common import load_csv,file_hash,save_json,digest
from .schema import TABLES

D=Decimal
def validate(directory,*,hashes=True):
    directory=Path(directory);manifest=json.loads((directory/'manifest.json').read_text(encoding='utf-8'))
    data={t['name'][3:].lower():load_csv(directory/(t['name'][3:].lower()+'.csv')) for t in TABLES}
    data['manpower_monthly']=load_csv(directory/'manpower_monthly.csv')
    return validate_data(data,manifest,directory if hashes else None)

def validate_data(data,manifest,directory=None):
    issues=[];checks=defaultdict(int)
    def check(condition,rule,detail=''):
        checks[rule]+=1
        if not condition and len(issues)<100:issues.append({'rule':rule,'detail':detail})
    def num(value):return D(value) if value not in (None,'') else None
    dataset_id=manifest['dataset_id'];keys={};byid={}
    for spec in TABLES:
        name=spec['name'][3:].lower();rows=data[name];columns={c['name']:c for c in spec['columns']};primary=set();indexes=[set() for _ in spec['unique']]
        for row in rows:
            check(set(row)==set(columns),'column_contract',name)
            check(row.get('DATASET_ID')==dataset_id,'dataset_isolation',name)
            pk=tuple(row.get(c) for c in spec['pk']);check(pk not in primary,'primary_unique',name);primary.add(pk)
            for i,uq in enumerate(spec['unique']):
                key=tuple(row.get(c) for c in ['DATASET_ID']+uq)
                check(key not in indexes[i],'business_unique',name);indexes[i].add(key)
            for key,c in columns.items():
                value=row.get(key)
                if value in ('',None):check(c['nullable'],'required_value',name+'.'+key);continue
                value=str(value)
                if key=='CURRENCY':check(value==manifest['config']['currency'],'currency_consistency',name)
                if c['type'].startswith('NUMBER'):
                    try:
                        v=D(value);check(v.is_finite(),'finite_number',name+'.'+key)
                        m=re.search(r'NUMBER\((\d+)(?:,(\d+))?\)',c['type'])
                        if m and v.is_finite():
                            p,s=int(m[1]),int(m[2] or 0);normalized=v.copy_abs().normalize();scale=max(0,-normalized.as_tuple().exponent) if normalized else 0
                            integer=max(0,normalized.adjusted()+1) if normalized else 0
                            check(scale<=s and integer<=p-s,'oracle_numeric_bounds',name+'.'+key)
                    except (InvalidOperation,TypeError):check(False,'numeric_type',name+'.'+key)
                elif c['type']=='DATE':
                    try:date.fromisoformat(value)
                    except ValueError:check(False,'date_type',name+'.'+key)
                elif c['type'].startswith('TIMESTAMP'):
                    try:check(datetime.fromisoformat(value).tzinfo is not None,'timestamp_timezone',name+'.'+key)
                    except ValueError:check(False,'timestamp_type',name+'.'+key)
                else:
                    m=re.search(r'\((\d+) CHAR\)',c['type'])
                    if m:check(len(value)<=int(m[1]),'oracle_character_bounds',name+'.'+key)
                    check(not value.startswith(('=','+','@')),'csv_formula_guard',name+'.'+key)
        keys[name]=primary;byid[name]={r.get('ID'):r for r in rows}
        check(len(rows)==manifest['counts'][name],'manifest_count',name)
    for spec in TABLES:
        name=spec['name'][3:].lower()
        for row in data[name]:
            for col,parent in spec['refs']:
                if row.get(col) in ('',None):continue
                key=(row['DATASET_ID'],) if parent=='DATASET' else (row['DATASET_ID'],row[col])
                check(key in keys[parent.lower()],'foreign_key',name+'.'+col)
    check(len(data['dataset'])==1 and data['dataset'][0]['KIND']=='SYNTHETIC' and manifest['synthetic'] is True,'synthetic_boundary')
    check(not data['source_map'] and not data['access_grant'],'no_live_identity_links')
    if directory:
        for name,expected in manifest['sha256'].items():
            check(Path(name).name==name,'manifest_safe_path',name)
            check((directory/name).is_file() and file_hash(directory/name)==expected,'artifact_sha256',name)
    period=byid['period'];employment=defaultdict(list);assignment=defaultdict(list);comp=defaultdict(list)
    stop=data['dataset'][0]['END_ON'];start=data['dataset'][0]['START_ON']
    for name,group,key in [('employment',employment,'EMPLOYEE_ID'),('assignment',assignment,'EMPLOYEE_ID'),('compensation',comp,'EMPLOYEE_ID')]:
        for row in data[name]:
            group[row[key]].append(row)
            check(not row['VALID_TO'] or row['VALID_FROM']<row['VALID_TO'],'valid_span',name)
        for employee,rows in group.items():
            ordered=sorted(rows,key=lambda r:r['VALID_FROM'])
            for x,y in zip(ordered,ordered[1:]):check((x['VALID_TO'] or stop)<=y['VALID_FROM'],'temporal_overlap',name+':'+employee)
    def contains(rows,day):return [r for r in rows if r['VALID_FROM']<=day<(r['VALID_TO'] or stop)]
    boundaries=sorted({start,stop,*[r['VALID_FROM'] for name in ['employment','assignment','reporting','org_parent'] for r in data[name]],
                       *[r['VALID_TO'] for name in ['employment','assignment','reporting','org_parent'] for r in data[name] if r['VALID_TO']]})
    for day in boundaries[:-1]:
        active={e for e,rows in employment.items() if contains(rows,day)}
        for employee in active:
            current=contains(assignment[employee],day)
            check(len(current)==1,'primary_assignment_coverage',employee+':'+day)
            check(sum((num(r['FTE']) for r in current),D(0))<=1,'fte_capacity',employee)
        for name,child,parent in [('org_parent','CHILD_ID','PARENT_ID'),('reporting','EMPLOYEE_ID','MANAGER_ID')]:
            graph={}
            for row in data[name]:
                if not row['VALID_FROM']<=day<(row['VALID_TO'] or stop):continue
                check(row[child] not in graph,'single_parent',name+':'+day)
                check(row[child]!=row[parent],'self_reference',name)
                graph[row[child]]=row[parent]
                if name=='reporting':check(row[child] in active and row[parent] in active,'manager_employment',day)
            for node in graph:
                seen=set();current=node
                while current in graph:
                    if current in seen:check(False,'temporal_cycle',name+':'+day);break
                    seen.add(current);current=graph[current]
    for name in ['org_parent','reporting','responsibility','compensation','skill_record']:
        for row in data[name]:
            check(not row['VALID_TO'] or row['VALID_FROM']<row['VALID_TO'],'valid_span',name)
            if 'EMPLOYEE_ID' in row:
                check(any(e['VALID_FROM']<=row['VALID_FROM'] and (e['VALID_TO'] or stop)>=(row['VALID_TO'] or stop) for e in employment[row['EMPLOYEE_ID']]),'history_within_employment',name)
    times=defaultdict(int);daily=defaultdict(list)
    for row in data['time_entry']:
        key=(row['EMPLOYEE_ID'],row['PERIOD_ID']);p=period[row['PERIOD_ID']]
        check(p['KIND']=='MONTH' and p['START_ON']<=row['WORK_ON']<p['END_ON'],'time_period')
        check(bool(contains(employment[row['EMPLOYEE_ID']],row['WORK_ON'])),'time_employment')
        a,b,minutes=int(row['START_MINUTE']),int(row['END_MINUTE']),int(row['MINUTES'])
        check(0<=a<b<=1440 and minutes==b-a,'time_minutes');times[key]+=minutes;daily[row['EMPLOYEE_ID'],row['WORK_ON']].append((a,b))
    for intervals in daily.values():
        intervals.sort();check(all(x[1]<=y[0] for x,y in zip(intervals,intervals[1:])),'time_overlap')
        check(sum(b-a for a,b in intervals)<=480,'daily_capacity')
    labor={(r['EMPLOYEE_ID'],r['PERIOD_ID']):r for r in data['labor_cost']}
    for row in data['compensation']:
        amount=num(row['AMOUNT']);state=row['STATE']
        check((state=='MISSING' and amount is None) or (state=='ZERO' and amount==0) or (state=='KNOWN' and amount is not None and amount>0),'compensation_state')
    for (employee,pid),row in labor.items():
        p=period[pid];current=contains(comp[employee],p['START_ON'])
        check(len(current)==1,'compensation_coverage',employee+':'+pid)
        check(times[employee,pid]<=int(row['CAPACITY_MINUTES']),'monthly_capacity')
        check(p['KIND']=='MONTH' and bool(contains(employment[employee],p['START_ON'])),'labor_employment')
        if not current:continue
        c=current[0];check(row['STATE']==c['STATE'],'salary_state_consistency')
        if c['STATE']=='MISSING':check(all(row[k] in ('',None) for k in ['SALARY_ACCRUAL','TOTAL_COST','ALLOCATED_COST','RESIDUAL_COST']),'missing_cost_not_zero');continue
        a=date.fromisoformat(p['START_ON']);b=date.fromisoformat(p['END_ON']);year=date(a.year,1,1);den=D((date(a.year+1,1,1)-year).days)
        annual=num(c['AMOUNT']);q=lambda x:x.quantize(D('.01'),rounding=ROUND_HALF_UP)
        expected=q(annual*(b-year).days/den)-q(annual*(a-year).days/den)
        check(num(row['SALARY_ACCRUAL'])==expected,'salary_period_accrual')
        cost=q(expected*D(manifest['config']['employer_cost_factor']));check(num(row['TOTAL_COST'])==cost,'employer_cost')
        allocated=q(cost*times[employee,pid]/int(row['CAPACITY_MINUTES'])) if int(row['CAPACITY_MINUTES']) else D(0)
        check(num(row['ALLOCATED_COST'])==allocated and num(row['TOTAL_COST'])==num(row['ALLOCATED_COST'])+num(row['RESIDUAL_COST']),'cost_conservation')
        check(num(row['RESIDUAL_COST'])>=0,'residual_nonnegative')
    allocations=defaultdict(list)
    for row in data['contribution']:
        check(0<num(row['SHARE'])<=1,'contribution_fraction');allocations[row['OUTCOME_ID']].append(row)
        check(row['KIND'] in {'DIRECT','INDIRECT','STRATEGIC'},'contribution_kind')
        p=period[byid['outcome'][row['OUTCOME_ID']]['PERIOD_ID']]
        check(bool(contains(employment[row['EMPLOYEE_ID']],p['START_ON'])),'contribution_employment')
    for outcome,rows in allocations.items():
        check(sum((num(r['SHARE']) for r in rows),D(0))==1,'contribution_conservation',outcome)
        beneficiaries={r['EMPLOYEE_ID'] for r in rows}
        check(all(r['APPROVER_ID'] not in beneficiaries for r in rows),'independent_approval',outcome)
    for row in data['outcome']:check(row['ID'] in allocations,'outcome_allocated')
    model_items=defaultdict(list)
    for row in data['model_item']:
        check(num(row['WEIGHT'])>=0 and num(row['SMOOTHING_C'])>=0,'model_numeric');model_items[row['MODEL_ID']].append(row)
    for rows in model_items.values():check(sum((num(r['WEIGHT']) for r in rows),D(0))==100,'model_weight_total')
    for row in data['observation']:
        state=row['STATE'];value=num(row['ACTUAL']);numerator=num(row['NUMERATOR']);denominator=num(row['DENOMINATOR'])
        check((state in {'MISSING','NOT_APPLICABLE','INACTIVE'} and value is None) or (state=='OBSERVED_ZERO' and value==0) or (state in {'OBSERVED','ESTIMATED'} and value is not None),'observation_state')
        if denominator is not None:
            check(denominator>0 and numerator is not None and value is not None and abs(value-100*numerator/denominator)<=D('.00000001'),'rate_source_conservation')
        p=period[row['PERIOD_ID']]
        check(any(e['VALID_FROM']<=p['START_ON'] and (e['VALID_TO'] or stop)>=p['END_ON'] for e in employment[row['EMPLOYEE_ID']]),'observation_employment')
    items_by_appraisal=defaultdict(list)
    for row in data['appraisal_item']:
        items_by_appraisal[row['APPRAISAL_ID']].append(row)
        appraisal=byid['appraisal'][row['APPRAISAL_ID']];observation=byid['observation'][row['OBSERVATION_ID']]
        check((appraisal['EMPLOYEE_ID'],appraisal['PERIOD_ID'],row['METRIC_ID'])==(observation['EMPLOYEE_ID'],observation['PERIOD_ID'],observation['METRIC_ID']),'appraisal_source_match')
    for row in data['appraisal']:
        check(row['EVALUATOR_ID']!=row['EMPLOYEE_ID'],'no_self_final_approval')
        check(row['STATUS'] in {'DRAFT','REVIEW'},'synthetic_not_official_hr_decision')
        source=[byid['observation'][r['OBSERVATION_ID']] for r in items_by_appraisal[row['ID']]]
        check(digest(source)==row['INPUT_HASH'],'appraisal_snapshot_hash',row['ID'])
    for row in data.get('manpower_monthly',[]):
        p=period[row['PERIOD_ID']];members=[]
        for employee,spans in employment.items():
            current=contains(assignment[employee],p['START_ON']) if contains(spans,p['START_ON']) else []
            if current and current[0]['JOB_ID']=='JOB_'+row['DEPARTMENT_ID']:members.append(employee)
        check(row['DATASET_ID']==dataset_id and int(row['HEADCOUNT'])==len(members) and D(row['FTE'])==len(members),'manpower_source_count')
        check(int(row['CAPACITY_MINUTES'])==sum(int(labor[e,row['PERIOD_ID']]['CAPACITY_MINUTES']) for e in members),'manpower_source_capacity')
    final=(date.fromisoformat(stop)-timedelta(days=1)).isoformat();headcounts=defaultdict(int)
    for employee,spans in employment.items():
        if contains(spans,final):
            current=contains(assignment[employee],final)
            if current:headcounts[current[0]['JOB_ID'][4:]]+=1
    check(sum(headcounts.values())==manifest['config']['employees'],'baseline_headcount')
    check(dict(headcounts)==manifest['baseline_headcounts'],'baseline_department_counts')
    return {'status':'PASS' if not issues else 'FAIL','dataset':dataset_id,'synthetic':True,'checks':dict(checks),
            'total_checks':sum(checks.values()),'issues':issues,'counts':{k:len(v) for k,v in data.items()}}
