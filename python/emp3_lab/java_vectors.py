"""Deterministic Python reference vectors for Java parity; no new company generation."""
from pathlib import Path
from collections import defaultdict
from .common import load_csv,save_json,decstr,file_hash
from .scoring import aggregate,metric_score,economic
from .experiments import load_records,apportion

def export(source,output):
    source=Path(source);output=Path(output)
    import json
    manifest=json.loads((source/'manifest.json').read_text(encoding='utf-8'))
    if any(file_hash(source/name)!=expected for name,expected in manifest['sha256'].items()):raise ValueError('Source manifest mismatch')
    records,_,_=load_records(source)
    cases=[{'id':key,'items':r['items'],'expected':aggregate(r['items'],cap=120,min_actual='.9',alpha=0)} for key,r in records.items()]
    for policy in ['EXCLUDE','DEFAULT','REQUIRED']:
        for state in ['MISSING','ESTIMATED','OBSERVED_ZERO']:
            items=[{'metric':'A','kind':'INCREASE','state':'OBSERVED','actual':'80','target':'100','weight':'9'},
                   {'metric':'B','kind':'INCREASE','state':state,'actual':'0' if state!='MISSING' else '','target':'100','weight':'1','policy':policy}]
            cases.append({'id':f'{policy}-{state}','items':items,'expected':aggregate(items,cap=120,min_actual='.9',alpha=0)})
    save_json(output/'aggregate.json',cases)
    formulas=[]
    for kind,a,t,p in [('INCREASE','80','100',None),('DECREASE','80','100',None),('PROXIMITY','95','100',None),('THRESHOLD','4','4',None),('STEP','3',None,None),('QUALITATIVE','4',None,None),('ECONOMIC','-20','100',None),('GROWTH','110','10','100'),('DECREASE','0','100',None),('INCREASE','0','0',None),('ECONOMIC','10','0',None)]:
        for c in ([0,1,10] if kind in ['INCREASE','DECREASE'] else [0]):
            formulas.append({'kind':kind,'actual':a,'target':t,'previous':p,'c':c,'expected':metric_score(kind,a,t,p,c=c,cap=120)})
    save_json(output/'formula.json',formulas)
    save_json(output/'economic.json',[{'value':v,'salary':s,'cost':c,'basis':b,'expected':economic(v,s,c,basis=b)} for v,s,c in [('120','100','118'),('-20','100','118'),('10','0','0'),('10','','')] for b in ['BEFORE_LABOR','AFTER_LABOR']])
    rows=defaultdict(list)
    for r in load_csv(source/'contribution.csv'):rows[r['OUTCOME_ID']].append(r)
    allocations=[]
    for outcome in load_csv(source/'outcome.csv'):
        shares=rows[outcome['ID']];allocations.append({'id':outcome['ID'],'amount':outcome['VALUE_AMOUNT'],'shares':shares,'expected':{r['ID']:decstr(v) for r,v in apportion(outcome,shares)}})
    for amount in ['.01','-.01']:
        outcome={'ID':'ONE_CENT','VALUE_AMOUNT':amount};shares=[{'ID':'A','EMPLOYEE_ID':'E1','KIND':'DIRECT','SHARE':'.5'},{'ID':'B','EMPLOYEE_ID':'E2','KIND':'INDIRECT','SHARE':'.5'}]
        allocations.append({'id':outcome['ID'],'amount':amount,'shares':shares,'expected':{r['ID']:decstr(v) for r,v in apportion(outcome,shares)}})
    save_json(output/'contribution.json',allocations)
    save_json(output/'manifest.json',{'reference':'Python9-10 unchanged arithmetic, cap120 alpha0 EXCLUDE actual-share.9','source_manifest_sha256':file_hash(source/'manifest.json'),
        'reference_sha256':{p.name:file_hash(p) for p in [Path(__file__).with_name('scoring.py'),Path(__file__).with_name('experiments.py')]},
        'sha256':{p.name:file_hash(p) for p in sorted(output.glob('*.json')) if p.name!='manifest.json'},'aggregate_cases':len(cases),'formula_cases':len(formulas),'allocation_cases':len(allocations)})

if __name__=='__main__':
    import sys
    export(*sys.argv[1:])
