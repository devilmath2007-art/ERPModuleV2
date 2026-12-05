"""Allowlisted Decimal calculations. No eval, SQL or model-generated expressions."""
from decimal import Decimal, localcontext, ROUND_HALF_UP
from .common import number,decstr

D=Decimal
TYPES={'INCREASE','DECREASE','PROXIMITY','THRESHOLD','STEP','QUALITATIVE','ECONOMIC','GROWTH'}

def metric_score(kind,actual,target=None,previous=None,*,c=0,cap=150,floor=0,tolerance=10):
    if kind not in TYPES:raise ValueError('Unsupported calculation type')
    a=number(actual);t=None if target in (None,'') else number(target)
    c=number(c);cap=number(cap);floor=number(floor)
    if c<0 or floor>cap:raise ValueError('Invalid score configuration')
    if c and kind not in {'INCREASE','DECREASE'}:raise ValueError('Smoothing not supported for this type')
    status='OK';raw=None
    with localcontext() as ctx:
        ctx.prec=34
        if kind in {'INCREASE','DECREASE'}:
            if t is None or a<0 or t<0:status='INVALID_RATIO_DOMAIN'
            elif t==0:status='NO_TARGET'  # 0/0 never becomes an automatic 100.
            elif kind=='INCREASE':raw=100*(a+c)/(t+c)
            elif a+c==0:status='ZERO_DENOMINATOR'
            else:raw=100*(t+c)/(a+c)
        elif kind=='PROXIMITY':
            width=number(tolerance)
            if t is None or width<=0:raise ValueError('Positive tolerance and target required')
            raw=max(D(0),100*(1-abs(a-t)/width))
        elif kind=='THRESHOLD':
            if t is None:raise ValueError('Threshold required')
            raw=D(100) if a>=t else D(0)
        elif kind=='STEP':
            if a!=a.to_integral_value() or not 0<=a<=4:status='INVALID_STEP'
            else:raw=a*25
        elif kind=='QUALITATIVE':
            if a!=a.to_integral_value() or not 1<=a<=5:status='INVALID_RUBRIC'
            else:raw=(a-1)*25
        elif kind=='ECONOMIC':
            # actual is signed attributed value; target is same-period cost.
            if t is None or t<=0:status='MISSING_OR_ZERO_COST'
            else:raw=100*a/t
        elif kind=='GROWTH':
            b=None if previous in (None,'') else number(previous)
            if b is None or b<=0:status='NO_POSITIVE_BASELINE'
            elif t is None or t<=0:status='NO_GROWTH_TARGET'
            else:raw=(100*(a-b)/b)*100/t
        clipped=None if raw is None else max(floor,min(cap,raw))
        rounded=None if clipped is None else clipped.quantize(D('.01'),rounding=ROUND_HALF_UP)
        return {'status':status,'raw':decstr(raw),'clipped':decstr(clipped),'score':decstr(rounded),'c':decstr(c),'type':kind}

def aggregate(items,*,policy='EXCLUDE',default=60,min_actual='.8',cap=150,alpha=0,allow_estimated=False):
    if policy not in {'DEFAULT','EXCLUDE','REQUIRED'}:raise ValueError('Invalid missing policy')
    if not 0<=number(min_actual)<=1 or not 0<=number(default)<=number(cap):raise ValueError('Invalid coverage/default')
    if number(alpha)<0:raise ValueError('Negative smoothing ratio')
    active=[i for i in items if i['state'] not in {'NOT_APPLICABLE','INACTIVE'}]
    weights=[number(i['weight']) for i in active]
    if any(w<0 for w in weights):raise ValueError('Negative weight')
    total=sum(weights,D(0));parts={k:D(0) for k in ['actual','default','estimated','missing']}
    traces=[];numerator=D(0);denominator=D(0);blocked=False;invalid=False
    if total==0:return {'status':'NO_ITEMS','score':'','actual_share':'0','default_share':'0','estimated_share':'0','missing_share':'0','trace':[]}
    with localcontext() as ctx:
        ctx.prec=34
        for item,w in zip(active,weights):
            if not w:continue
            state=item['state'];p=item.get('policy',policy);score=None;category='missing'
            trace={'metric':item['metric'],'state':state,'weight':decstr(w),'policy':p}
            if p not in {'DEFAULT','EXCLUDE','REQUIRED'}:raise ValueError('Invalid item policy')
            missing=state=='MISSING' or (state=='ESTIMATED' and not allow_estimated)
            if state=='ESTIMATED' and p=='REQUIRED':missing=True
            if item['kind']=='ECONOMIC' and (item.get('target') in (None,'') or number(item['target'])<=0):
                invalid=True;trace['status']='MISSING_OR_ZERO_COST'
            elif missing:
                if p=='DEFAULT':
                    score=number(item.get('default',default));category='default'
                    if not 0<=score<=number(cap):raise ValueError('Default outside score limits')
                elif p=='REQUIRED':blocked=True
            else:
                if state not in {'OBSERVED','OBSERVED_ZERO','ESTIMATED'}:raise ValueError('Unknown observation state')
                c=number(alpha)*number(item['target']) if item['kind'] in {'INCREASE','DECREASE'} and item.get('target') not in (None,'') and number(item['target'])>0 else D(0)
                trace.update(metric_score(item['kind'],item['actual'],item.get('target'),item.get('previous'),c=c,cap=cap,tolerance=item.get('tolerance',10)))
                if trace['status']=='OK':score=number(trace['clipped']);category='estimated' if state=='ESTIMATED' else 'actual'
                else:invalid=True
            parts[category]+=w
            if score is not None:numerator+=w*score;denominator+=w
            trace.update({'provenance':category,'applied':decstr(score)});traces.append(trace)
        shares={k:v/total for k,v in parts.items()}
        status='REQUIRED_MISSING' if blocked else 'INSUFFICIENT' if invalid or not denominator or shares['actual']<number(min_actual) else 'CALCULATED'
        final=(numerator/denominator).quantize(D('.01'),rounding=ROUND_HALF_UP) if status=='CALCULATED' else None
        return {'status':status,'score':decstr(final),**{k+'_share':decstr(v) for k,v in shares.items()},'trace':traces}

def economic(value,salary,cost,*,basis='BEFORE_LABOR'):
    v=number(value)
    if basis not in {'BEFORE_LABOR','AFTER_LABOR'}:raise ValueError('Unknown value basis')
    with localcontext() as ctx:
        ctx.prec=34
        def ratio(denom):return '' if denom in (None,'') or number(denom)<=0 else decstr(v/number(denom))
        return {'salary_efficiency':ratio(salary),'cost_efficiency':ratio(cost),
                'net_value':decstr(v-number(cost)) if cost not in (None,'') and basis=='BEFORE_LABOR' else decstr(v) if basis=='AFTER_LABOR' else '',
                'state':'MISSING_COST' if cost in (None,'') else 'ZERO_COST' if number(cost)==0 else 'KNOWN','basis':basis}
