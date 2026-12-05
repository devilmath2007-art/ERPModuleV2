import unittest
from decimal import Decimal as D
from emp3_lab.scoring import metric_score,aggregate,economic

def observed(code,actual,target,weight=1,kind='INCREASE',state='OBSERVED'):
    return {'metric':code,'actual':actual,'target':target,'weight':weight,'kind':kind,'state':state}

class ScoringTests(unittest.TestCase):
    def test_all_eight_types_known_vectors(self):
        cases=[('INCREASE',80,100,None,{},'80.00'),('DECREASE',80,100,None,{},'125.00'),
               ('PROXIMITY',95,100,None,{'tolerance':10},'50.00'),('THRESHOLD',4,4,None,{},'100.00'),
               ('STEP',3,None,None,{},'75.00'),('QUALITATIVE',4,None,None,{},'75.00'),
               ('ECONOMIC',150,100,None,{},'150.00'),('GROWTH',110,10,100,{},'100.00')]
        for kind,a,t,b,kwargs,expected in cases:
            with self.subTest(kind=kind):self.assertEqual(metric_score(kind,a,t,b,**kwargs)['score'],expected)

    def test_smoothing_both_sides_and_unit_invariance(self):
        a=metric_score('INCREASE',80,100,c=10);b=metric_score('INCREASE',80000,100000,c=10000)
        self.assertEqual(a['score'],'81.82');self.assertEqual(a['score'],b['score'])
        self.assertEqual(metric_score('DECREASE',80,100,c=10)['score'],'122.22')
        self.assertNotEqual(a['score'],metric_score('INCREASE',80000,100000,c=10)['score'])

    def test_zero_and_negative_are_not_imputed(self):
        self.assertEqual(metric_score('INCREASE',0,100)['score'],'0.00')
        self.assertEqual(metric_score('INCREASE',0,0,c=10)['status'],'NO_TARGET')
        self.assertEqual(metric_score('DECREASE',0,100)['status'],'ZERO_DENOMINATOR')
        self.assertEqual(metric_score('INCREASE',-1,100)['status'],'INVALID_RATIO_DOMAIN')
        self.assertEqual(metric_score('GROWTH',10,10,0)['status'],'NO_POSITIVE_BASELINE')
        loss=metric_score('ECONOMIC',-50,100);self.assertEqual(D(loss['raw']),-50);self.assertEqual(loss['score'],'0.00')

    def test_clipping_preserves_raw_and_single_final_rounding(self):
        result=metric_score('INCREASE',200,100,cap=120)
        self.assertEqual(result['raw'],'200');self.assertEqual(result['score'],'120.00')
        rows=[observed('a',1,6,50),observed('b',2,6,50)]
        self.assertEqual(aggregate(rows,min_actual=0)['score'],'25.00')

    def test_missing_policies_weight_and_original_coverage(self):
        rows=[observed('a',80,100,50),observed('b',None,100,30,state='MISSING'),observed('c',100,100,20)]
        default=aggregate(rows,policy='DEFAULT',default=60,min_actual=0)
        excluded=aggregate(rows,policy='EXCLUDE',min_actual=0)
        required=aggregate(rows,policy='REQUIRED',min_actual=0)
        self.assertEqual(default['score'],'78.00');self.assertEqual(default['actual_share'],'0.7');self.assertEqual(default['default_share'],'0.3')
        self.assertEqual(excluded['score'],'85.71');self.assertEqual(excluded['actual_share'],'0.7');self.assertEqual(excluded['missing_share'],'0.3')
        self.assertEqual(required['status'],'REQUIRED_MISSING');self.assertEqual(required['score'],'')
        self.assertEqual(aggregate(rows)['status'],'INSUFFICIENT')

    def test_inactive_excluded_estimated_not_required_evidence(self):
        rows=[observed('a',0,100,80,state='OBSERVED_ZERO'),observed('b',100,100,20,state='ESTIMATED'),observed('x',None,0,50,state='INACTIVE')]
        r=aggregate(rows,min_actual=0,allow_estimated=True);self.assertEqual(r['actual_share'],'0.8');self.assertEqual(r['score'],'20.00')
        rows[1]['policy']='REQUIRED';self.assertEqual(aggregate(rows,min_actual=0,allow_estimated=True)['status'],'REQUIRED_MISSING')

    def test_no_items_and_invalid_configuration(self):
        self.assertEqual(aggregate([])['status'],'NO_ITEMS')
        for action in [lambda:metric_score('eval("bad")',1,1),lambda:metric_score('INCREASE',True,1),
                       lambda:metric_score('INCREASE','NaN',1),lambda:metric_score('QUALITATIVE',1,c=10),
                       lambda:aggregate([observed('x',1,1,-1)]),lambda:aggregate([observed('x',1,1)],default=200)]:
            with self.assertRaises(ValueError):action()

    def test_cost_zeros_and_after_labor_no_double_deduction(self):
        self.assertEqual(economic(600000,300000,400000)['cost_efficiency'],'1.5')
        self.assertEqual(economic(600000,300000,400000)['net_value'],'200000')
        self.assertEqual(economic(200000,300000,400000,basis='AFTER_LABOR')['net_value'],'200000')
        self.assertEqual(economic(10,None,0)['cost_efficiency'],'')
        self.assertEqual(economic(10,None,None)['state'],'MISSING_COST')
        missing_cost=observed('cost',None,0,1,kind='ECONOMIC',state='MISSING')
        for policy in ['DEFAULT','EXCLUDE','REQUIRED']:
            self.assertEqual(aggregate([missing_cost],policy=policy,min_actual=0)['score'],'')

    def test_monotonicity_compression_weight_scale_and_cross_target_reversal(self):
        for c in [0,'.1',1,10]:
            increase=[D(metric_score('INCREASE',a,100,c=c,cap=100000)['raw']) for a in range(201)]
            decrease=[D(metric_score('DECREASE',a,100,c=c,cap=100000)['raw']) for a in range(1,201)]
            self.assertEqual(increase,sorted(increase));self.assertEqual(decrease,sorted(decrease,reverse=True))
        for actual in [80,120]:
            values=[abs(D(metric_score('INCREASE',actual,100,c=c)['raw'])-100) for c in [0,1,10,100]]
            self.assertEqual(values,sorted(values,reverse=True))
        first=metric_score('INCREASE',9,10,c=0);second=metric_score('INCREASE',95,100,c=0)
        self.assertLess(D(first['raw']),D(second['raw']))
        self.assertGreater(D(metric_score('INCREASE',9,10,c=100)['raw']),D(metric_score('INCREASE',95,100,c=100)['raw']))
        rows=[observed('a',80,100,2),observed('b',100,100,3)]
        scaled=[dict(r,weight=D(r['weight'])*1000) for r in rows]
        self.assertEqual(aggregate(rows)['score'],aggregate(scaled)['score'])
        self.assertEqual(aggregate(rows)['actual_share'],aggregate(scaled)['actual_share'])

if __name__=='__main__':unittest.main()
