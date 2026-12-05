"""Controlled sensitivity experiments, not a real-world HR calibration claim."""
import copy
import json
import math
from collections import defaultdict,Counter
from decimal import Decimal,localcontext
from fractions import Fraction
from pathlib import Path
from .common import load_csv,file_hash,digest,save_csv,save_json,money,decstr
from .generator import rng,rollup,month_add
from datetime import date
from .scoring import aggregate,metric_score,economic

D=Decimal

def average(values):return sum(values)/len(values) if values else 0
def ranks(values):
    ordered=sorted(values,key=lambda k:values[k]);result={};i=0
    while i<len(ordered):
        j=i+1
        while j<len(ordered) and values[ordered[j]]==values[ordered[i]]:j+=1
        for k in ordered[i:j]:result[k]=(i+j-1)/2+1
        i=j
    return result
def correlation(a,b):
    if len(a)<2:return None
    ra,rb=ranks(a),ranks(b);ma=average(list(ra.values()));mb=average(list(rb.values()))
    va=sum((x-ma)**2 for x in ra.values());vb=sum((x-mb)**2 for x in rb.values())
    if not va or not vb:return None  # A constant vector has no defined rank correlation.
    return sum((ra[k]-ma)*(rb[k]-mb) for k in a)/math.sqrt(va*vb)

def compare(base,other,records):
    common={k for k in base if k in other and base[k]['score'] and other[k]['score']}
    delta=[float(D(other[k]['score'])-D(base[k]['score'])) for k in common]
    groups=defaultdict(list)
    for k in common:groups[records[k]['group']].append(k)
    correlations=[];overlaps=[]
    for group,keys in groups.items():
        if len(keys)<5:continue
        a={k:D(base[k]['score']) for k in keys};b={k:D(other[k]['score']) for k in keys};r=correlation(a,b)
        if r is not None:correlations.append((r,len(keys)))
        n=max(1,math.ceil(len(keys)*.1));cut_a=sorted(a.values(),reverse=True)[n-1];cut_b=sorted(b.values(),reverse=True)[n-1]
        sa={k for k in keys if a[k]>=cut_a};sb={k for k in keys if b[k]>=cut_b}
        overlaps.append(len(sa&sb)/len(sa|sb))  # Include cutoff ties; do not invent an ordering by employee ID.
    return {'matched':len(common),'mean_absolute_shift':round(average([abs(x) for x in delta]),6),'mean_signed_shift':round(average(delta),6),
            'within_model_period_spearman':round(sum(r*n for r,n in correlations)/sum(n for _,n in correlations),6) if correlations else None,
            'mean_top_decile_overlap':round(average(overlaps),6),'rank_groups':len(correlations)}

def role_weights(items,model,scenario):
    result=copy.deepcopy(items)
    if scenario=='equal':return result
    def multiplier(code):
        domain=int(code[:2])
        if scenario=='economic_heavy':return 2 if domain in {4,5} else 1
        if scenario=='management_heavy':return 2 if domain in {11,12,13,19} else 1
        if scenario=='role_balanced':
            if model=='MANAGER':return 3 if domain in {11,12} else 2 if domain in {13,19} else 1
            if model=='EXECUTIVE':return 3 if domain in {13,19} else 2 if domain in {14,17} else 1
            if model in {'RD','SPECIALIST'}:return 3 if domain in {6,7,15} else 2 if domain in {8,20} else 1
            return 3 if domain in {1,2,3,4,5,16} else 2 if domain in {6,7,17,18} else 1
        raise ValueError('Unknown weight scenario')
    for item in result:item['weight']=decstr(D(item['weight'])*multiplier(item['metric']))
    # aggregate normalizes; preserve unrounded ratios instead of repeatedly rounding weights.
    return result

def apportion(outcome,rows,mixture=None):
    """Preserve every outcome cent, including losses; never invent total value."""
    amount=D(outcome['VALUE_AMOUNT']);parts=defaultdict(D)
    for r in rows:parts[r['KIND']]+=D(r['SHARE'])
    if not rows or sum(parts.values())!=1 or any(D(r['SHARE'])<=0 for r in rows):raise ValueError('Invalid source contribution total')
    if mixture is not None and (set(mixture)!=set(parts) or sum(mixture.values())!=1 or any(x<0 for x in mixture.values())):raise ValueError('Invalid contribution mixture')
    if money(amount)!=amount:raise ValueError('Outcome currency must have cent precision')
    cents=int(abs(amount)*100);sign=-1 if amount<0 else 1;quotas=[]
    for row in rows:
        share=Fraction(row['SHARE']) if mixture is None else Fraction(row['SHARE'])/Fraction(parts[row['KIND']])*Fraction(mixture[row['KIND']])
        quotas.append(cents*share)
    allocated=[q.numerator//q.denominator for q in quotas]
    # Largest remainder: <= one cent from each ideal quota, no residual gift to the last/manager row.
    order=sorted(range(len(rows)),key=lambda i:(-(quotas[i]-allocated[i]),digest([outcome.get('ID',''),rows[i].get('ID',str(i))])))
    for i in order[:cents-sum(allocated)]:allocated[i]+=1
    result=[(row,D(sign*n)/100) for row,n in zip(rows,allocated)]
    if sum((v for _,v in result),D(0))!=amount:raise AssertionError('Value conservation failure')
    return result

def load_records(directory):
    observation={r['ID']:r for r in load_csv(directory/'observation.csv')};metric={r['ID']:r for r in load_csv(directory/'metric.csv')}
    weights={(r['MODEL_ID'],r['METRIC_ID']):r for r in load_csv(directory/'model_item.csv')}
    appraisal={r['ID']:r for r in load_csv(directory/'appraisal.csv')};period={r['ID']:r for r in load_csv(directory/'period.csv')}
    records={k:{'row':v,'group':(v['MODEL_ID'],v['PERIOD_ID']),'items':[],'period_kind':period[v['PERIOD_ID']]['KIND']} for k,v in appraisal.items()}
    for r in load_csv(directory/'appraisal_item.csv'):
        app=appraisal[r['APPRAISAL_ID']];obs=observation[r['OBSERVATION_ID']];w=weights[app['MODEL_ID'],r['METRIC_ID']]
        records[r['APPRAISAL_ID']]['items'].append({'metric':metric[r['METRIC_ID']]['CODE'],'kind':metric[r['METRIC_ID']]['CALC_TYPE'],
                    'actual':obs['ACTUAL'],'target':obs['TARGET'],'previous':obs['PREVIOUS_VALUE'],'weight':w['WEIGHT'],'state':obs['STATE']})
    return records,metric,period

def partial_source_draft(items,monthly,month_ids):
    """Aggregate available raw facts, never average normalized monthly scores.

    Source-count coverage is diagnostic, NOT a bound on missing volume/value.
    Partial results remain drafts even if the count-coverage threshold is met.
    """
    split=[];known_weight=Fraction(0);total_weight=sum((Fraction(i['weight']) for i in items),Fraction(0));used=0;expected=0
    def decimal_fraction(value):
        with localcontext() as ctx:
            ctx.prec=34
            return D(value.numerator)/D(value.denominator)
    for item in items:
        rows=[monthly.get(('M'+item['metric'],pid)) for pid in month_ids]
        observed=[r for r in rows if r and r['STATE'] in {'OBSERVED','OBSERVED_ZERO'}]
        expected+=len(rows);used+=len(observed)
        fraction=Fraction(len(observed),len(rows))
        if item['kind'] in {'STEP','GROWTH'} and (not rows[-1] or rows[-1]['STATE'] not in {'OBSERVED','OBSERVED_ZERO'}):
            observed=[];fraction=Fraction(0)
        if item['kind']=='GROWTH' and (not rows[0] or rows[0]['STATE'] not in {'OBSERVED','OBSERVED_ZERO'}):
            observed=[];fraction=Fraction(0)
        known_weight+=Fraction(item['weight'])*fraction
        if observed:
            raw=rollup(item['kind'],observed)
            split.append({**item,'actual':raw['ACTUAL'],'target':raw['TARGET'],'previous':raw['PREVIOUS_VALUE'],
                          'state':raw['STATE'],'weight':decstr(decimal_fraction(Fraction(item['weight'])*fraction))})
        if fraction<1:
            split.append({**item,'metric':item['metric']+':missing','actual':'','state':'MISSING','weight':decstr(decimal_fraction(Fraction(item['weight'])*(1-fraction)))})
    result=aggregate(split,min_actual=0,cap=120)
    coverage=known_weight/total_weight if total_weight else Fraction(0)
    return {'draft_score':result['score'],'weighted_source_coverage':decstr(decimal_fraction(coverage)),
            'coverage_numerator':coverage.numerator,'coverage_denominator':coverage.denominator,
            'observed_month_items':used,'expected_month_items':expected,
            'status':'COMPLETE_INPUT_DRAFT' if known_weight==total_weight else 'PARTIAL_INPUT_DRAFT',
            'count_coverage_not_a_score_error_bound':True}

def run(directory,output,*,seed=20261206):
    directory=Path(directory);output=Path(output)
    manifest=json.loads((directory/'manifest.json').read_text(encoding='utf-8'))
    if not manifest['synthetic'] or manifest['config']['kind']!='SYNTHETIC':raise ValueError('Experiments accept synthetic datasets only')
    for name,h in manifest['sha256'].items():
        if Path(name).name!=name or file_hash(directory/name)!=h:raise ValueError('Input artifact integrity failure')
    fingerprint=digest({p.name:file_hash(p) for p in sorted(Path(__file__).parent.glob('*.py'))})
    config={'dataset':manifest['dataset_id'],'input_manifest_hash':file_hash(directory/'manifest.json'),'code_hash':fingerprint,'seed':seed,
            'precision':34,'rounding':'HALF_UP','score_scale':2,'alpha_grid':['0','.01','.05','.1','.25','1'],
            'cap_grid':[100,120,150,200],'default_grid':[0,50,60,80,100],'missing_rates':['.1','.3','.5'],
            'weight_scenarios':['equal','role_balanced','economic_heavy','management_heavy']}
    if output.exists():
        prior=json.loads((output/'manifest.json').read_text(encoding='utf-8'))
        if prior['config']!=config or any(file_hash(output/n)!=h for n,h in prior['sha256'].items()):raise ValueError('Experiment output exists with different inputs/code; choose new directory')
        return {'reused':True,'summary':prior['summary']}
    records,metric,period=load_records(directory)
    def score_all(**kwargs):return {k:aggregate(r['items'],**kwargs) for k,r in records.items()}
    base=score_all(min_actual=0,cap=150)
    smooth=[]
    for alpha in config['alpha_grid']:
        scores=base if alpha=='0' else score_all(alpha=alpha,min_actual=0,cap=150)
        smooth.append({'alpha':alpha,**compare(base,scores,records),'calculated':sum(v['status']=='CALCULATED' for v in scores.values())})
    caps=[]
    for cap in config['cap_grid']:
        scores=score_all(min_actual=0,cap=cap)
        raw=[D(t['raw']) for v in scores.values() for t in v['trace'] if t.get('raw')]
        caps.append({'cap':cap,**compare(base,scores,records),'clipped_item_fraction':round(sum(v>cap for v in raw)/len(raw),6) if raw else 0})
    weight_results=[]
    for scenario in config['weight_scenarios']:
        scores={k:aggregate(role_weights(r['items'],r['row']['MODEL_ID'],scenario),min_actual=0,cap=120) for k,r in records.items()}
        control=score_all(min_actual=0,cap=120)
        weight_results.append({'scenario':scenario,**compare(control,scores,records)})
    coverage=[]
    for threshold in ['0','.7','.8','.9','1']:
        scores=score_all(min_actual=threshold,cap=120)
        by_kind=defaultdict(Counter)
        for k,value in scores.items():by_kind[records[k]['period_kind']][value['status']]+=1
        for kind,counts in by_kind.items():coverage.append({'min_actual':threshold,'period_kind':kind,'total':sum(counts.values()),'calculated':counts['CALCULATED'],'blocked':sum(counts.values())-counts['CALCULATED'],
                                                          'worst_missing_score_bound':float((1-D(threshold))*120)})
    monthly_by_employee=defaultdict(dict)
    for row in load_csv(directory/'observation.csv'):
        if period[row['PERIOD_ID']]['KIND']=='MONTH':monthly_by_employee[row['EMPLOYEE_ID']][row['METRIC_ID'],row['PERIOD_ID']]=row
    partial=[]
    for key,record in records.items():
        p=period[record['row']['PERIOD_ID']];a=date.fromisoformat(p['START_ON']);b=date.fromisoformat(p['END_ON'])
        count=(b.year-a.year)*12+b.month-a.month
        source=partial_source_draft(record['items'],monthly_by_employee[record['row']['EMPLOYEE_ID']],[f'M{month_add(a,i):%Y%m}' for i in range(count)])
        partial.append({'appraisal_id':key,'period_kind':p['KIND'],**source})
    # Counterfactual hiding on complete observed inputs. Complete synthetic score is a comparator, not real-world truth.
    complete={k:r for k,r in records.items() if all(i['state'] in {'OBSERVED','OBSERVED_ZERO'} for i in r['items']) and aggregate(r['items'],min_actual=1,cap=120)['status']=='CALCULATED'}
    sample=sorted(complete,key=lambda k:digest([seed,k]))[:300]
    missing=[]
    for mechanism in ['MCAR','HIDE_LOW']:
        for rate in config['missing_rates']:
            cases=[]
            for k in sample:
                original=complete[k]['items'];gold=D(aggregate(original,min_actual=1,cap=120)['score']);changed=copy.deepcopy(original)
                order=list(range(len(changed)))
                if mechanism=='MCAR':rng(seed,'hide',k,rate).shuffle(order)
                else:order.sort(key=lambda i:D(metric_score(changed[i]['kind'],changed[i]['actual'],changed[i]['target'],changed[i].get('previous'),cap=120)['score']))
                for index in order[:max(1,round(float(rate)*len(order)))]:changed[index].update(state='MISSING',actual='')
                cases.append((gold,changed))
            scenarios=[('EXCLUDE',60),('REQUIRED',60)]+[('DEFAULT',n) for n in config['default_grid']]
            for policy,default in scenarios:
                errors=[];blocked=0
                for gold,changed in cases:
                    value=aggregate(changed,policy=policy,default=default,min_actual=0,cap=120)
                    if value['score']:errors.append(float(D(value['score'])-gold))
                    else:blocked+=1
                missing.append({'mechanism':mechanism,'missing_fraction':rate,'policy':policy,'default':default if policy=='DEFAULT' else '',
                                'cases':len(cases),'scored':len(errors),'blocked':blocked,'mean_bias':round(average(errors),6),
                                'rmse':round(math.sqrt(average([x*x for x in errors])),6) if errors else None})
    # Deliberate rater perturbations, same observed inputs and no automatic "bias correction".
    rater=[]
    reference=score_all(min_actual=0,cap=120)
    for shift in [-1,1]:
        changed={}
        for k,r in records.items():
            rows=copy.deepcopy(r['items'])
            for item in rows:
                if item['kind']=='QUALITATIVE' and item['state'] in {'OBSERVED','OBSERVED_ZERO'}:item['actual']=str(max(1,min(5,int(D(item['actual']))+shift)))
            changed[k]=aggregate(rows,min_actual=0,cap=120)
        rater.append({'rubric_level_shift':shift,**compare(reference,changed,records)})
    # Financial ledger and value allocation experiments preserve every outcome cent.
    outcomes={r['ID']:r for r in load_csv(directory/'outcome.csv')};contribution=defaultdict(list)
    for row in load_csv(directory/'contribution.csv'):contribution[row['OUTCOME_ID']].append(row)
    labor={(r['EMPLOYEE_ID'],r['PERIOD_ID']):r for r in load_csv(directory/'labor_cost.csv')}
    assignment=load_csv(directory/'assignment.csv')
    assignment_cache={}
    def assignment_at(employee,pid):
        key=(employee,pid)
        if key not in assignment_cache:
            day=period[pid]['START_ON'];assignment_cache[key]=next(r for r in assignment if r['EMPLOYEE_ID']==employee and r['VALID_FROM']<=day and (not r['VALID_TO'] or day<r['VALID_TO']))
        return assignment_cache[key]
    mixture_defs={'source_60_25_15':None,'direct_70_20_10':{'DIRECT':D('.7'),'INDIRECT':D('.2'),'STRATEGIC':D('.1')},
                  'support_40_35_25':{'DIRECT':D('.4'),'INDIRECT':D('.35'),'STRATEGIC':D('.25')},
                  'equal_thirds':{'DIRECT':D('.33333334'),'INDIRECT':D('.33333333'),'STRATEGIC':D('.33333333')}}
    financial=[];credit_rows=[];allocation_summaries=[];financial_control={};financial_records={}
    for name,mixture in mixture_defs.items():
        values=defaultdict(lambda:defaultdict(D));error=D(0)
        for oid,outcome in outcomes.items():
            allocated=apportion(outcome,contribution[oid],mixture);error+=abs(sum((amount for _,amount in allocated),D(0))-D(outcome['VALUE_AMOUNT']))
            for row,amount in allocated:
                values[row['EMPLOYEE_ID'],outcome['PERIOD_ID']][row['KIND']]+=amount
                if mixture is None:credit_rows.append({'outcome_id':oid,'contribution_id':row['ID'],'employee_id':row['EMPLOYEE_ID'],'kind':row['KIND'],'source_share':row['SHARE'],'allocated_value':decstr(amount),'currency':'KRW'})
        results={};manager=D(0);total=D(0)
        for (employee,pid),row in labor.items():
            parts=values[employee,pid];value=sum(parts.values(),D(0));result=economic(value,row['SALARY_ACCRUAL'],row['TOTAL_COST'])
            total+=value
            current=assignment_at(employee,pid)
            if current['TRACK']=='MANAGER':manager+=value
            key=employee+':'+pid
            # Efficiency ranking compared only inside the same model/period-like role cohort.
            results[key]={'score':result['cost_efficiency']};financial_records[key]={'group':(current['JOB_ID']+':'+current['TRACK'],pid)}
            if mixture is None:
                financial.append({'employee_id':employee,'period_id':pid,'direct_value':decstr(parts['DIRECT']),'indirect_value':decstr(parts['INDIRECT']),
                                  'strategic_value':decstr(parts['STRATEGIC']),'total_value':decstr(value),'salary_accrual':row['SALARY_ACCRUAL'],'total_cost':row['TOTAL_COST'],**result,'currency':'KRW'})
        if mixture is None:financial_control=results
        allocation_summaries.append({'scenario':name,'company_value':decstr(total),'manager_value':decstr(manager),'manager_value_fraction':decstr(manager/total) if total else '',
                                     'conservation_error':decstr(error),**compare(financial_control,results,financial_records)})
    # Explicit formula/units/edge vectors accompany the aggregate comparisons.
    vectors=[]
    for kind,a,t,b,c in [('INCREASE',80,100,None,0),('INCREASE',80,100,None,10),('DECREASE',80,100,None,10),
                         ('PROXIMITY',95,100,None,0),('THRESHOLD',4,4,None,0),('STEP',3,4,None,0),('QUALITATIVE',4,5,None,0),
                         ('ECONOMIC',150,100,None,0),('ECONOMIC',-50,100,None,0),('GROWTH',110,10,100,0),
                         ('GROWTH',10,10,0,0),('INCREASE',0,0,None,10),('DECREASE',0,100,None,0),('DECREASE',0,100,None,'.5')]:
        vectors.append({'actual':str(a),'target':str(t),'previous':str(b) if b is not None else '',**metric_score(kind,a,t,b,c=c,cap=120)})
    units=[]
    for c in [0,1,10,100]:
        for factor in [1,1000]:
            units.append({'c':c,'factor':factor,'unconverted_c_score':metric_score('INCREASE',80*factor,100*factor,c=c)['score'],
                          'converted_c_score':metric_score('INCREASE',80*factor,100*factor,c=c*factor)['score']})
    # Proposed technical baseline is conservative and versioned; normative HR weights remain human choices.
    proposed={'version':'emp3-research-v1','status':'PROPOSED_NOT_PRODUCTION_HR_APPROVAL','precision':34,'rounding':'HALF_UP','final_scale':2,
              'global_smoothing_alpha':'0','smoothing_opt_in_alpha':'.01','smoothing_allowed_types':['INCREASE','DECREASE'],
              'score_floor':'0','score_cap':'120','ordinal_rubric':[0,25,50,75,100],
              'default_missing_policy':'EXCLUDE','optional_default_score':'60','min_actual_share':'.9','allow_estimated':False,
              'required_missing':'BLOCK_FINAL','weights':'equal within role-specific selected metric model; role-balanced is a review scenario',
              'annual_partial_mode':'DRAFT_ONLY_WITH_EXPLICIT_MONTHLY_SOURCE_COVERAGE; never an automatic official result',
              'monetary_credit':'source approved shares only; no automatic multiplication or manager double credit',
              'cent_allocation':'largest remainder with deterministic hash tie break; signed totals conserved',
              'zero_or_missing_cost':'no efficiency; independent nonfinancial view remains available',
              'model_decisions':'no automated promotion termination or compensation'}
    recommended=score_all(cap=120,min_actual='.9')
    output.mkdir(parents=True)
    tables={'smoothing':smooth,'caps':caps,'missing_policies':missing,'weights':weight_results,'coverage':coverage,'partial_source_drafts':partial,'rater_bias':rater,
            'contribution_scenarios':allocation_summaries,'economic_monthly':financial,'attributed_values':credit_rows,'formula_cases':vectors,'unit_invariance':units}
    for name,rows in tables.items():save_csv(output/(name+'.csv'),list(rows[0]),rows)
    for name,scores in [('baseline',base),('proposed',recommended)]:
        rows=[{'appraisal_id':k,'model':records[k]['row']['MODEL_ID'],'period':records[k]['row']['PERIOD_ID'],**{x:v[x] for x in ['status','score','actual_share','default_share','estimated_share','missing_share']}} for k,v in scores.items()]
        save_csv(output/('scores_'+name+'.csv'),list(rows[0]),rows)
    save_json(output/'trace_samples.json',{k:{'baseline':base[k],'proposed':recommended[k]} for k in sorted(records)[:12]})
    save_json(output/'proposed_settings.json',proposed)
    summary={'appraisals':len(records),'controlled_complete_cases':len(sample),'baseline_states':dict(Counter(v['status'] for v in base.values())),
             'proposed_states':dict(Counter(v['status'] for v in recommended.values())),
             'financial_rows':len(financial),'missing_cost_rows':sum(r['state']=='MISSING_COST' for r in financial),'zero_cost_rows':sum(r['state']=='ZERO_COST' for r in financial),
             'negative_value_rows':sum(D(r['total_value'])<0 for r in financial),
             'partial_source_drafts_over_90pct':sum(Fraction(r['coverage_numerator'],r['coverage_denominator'])>=Fraction(9,10) for r in partial),
             'allocation_scenarios_conserve':all(D(r['conservation_error'])==0 for r in allocation_summaries),
             'controlled_tests_are_not_real_hr_ground_truth':True}
    save_json(output/'summary.json',summary)
    save_json(output/'manifest.json',{'synthetic':True,'config':config,'summary':summary,'sha256':{p.name:file_hash(p) for p in sorted(output.iterdir())}})
    return {'reused':False,'summary':summary}
