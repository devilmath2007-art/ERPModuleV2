import json
import tempfile
import unittest
from decimal import Decimal as D
from pathlib import Path
from emp3_lab.experiments import apportion,ranks,correlation,run,partial_source_draft
from emp3_lab.generator import generate
from emp3_lab.common import load_csv

ROOT=Path(__file__).resolve().parents[3]
class ExperimentTests(unittest.TestCase):
    def test_tied_rank_statistics(self):
        values={'a':1,'b':1,'c':3}
        self.assertEqual(ranks(values),{'a':1.5,'b':1.5,'c':3})
        self.assertEqual(correlation(values,values),1)
        self.assertIsNone(correlation({'a':1,'b':1},{'a':1,'b':2}))
        self.assertIsNone(correlation({'a':1,'b':1},{'a':1,'b':1}))

    def test_signed_cent_conservation_and_reallocation(self):
        rows=[{'KIND':'DIRECT','SHARE':'.6'},{'KIND':'INDIRECT','SHARE':'.25'},{'KIND':'STRATEGIC','SHARE':'.15'}]
        for amount in ['.01','-.01','100.01','-123.45']:
            for mixture in [None,{'DIRECT':D('.4'),'INDIRECT':D('.35'),'STRATEGIC':D('.25')}]:
                allocated=apportion({'VALUE_AMOUNT':amount},rows,mixture)
                self.assertEqual(sum(v for _,v in allocated),D(amount))
        with self.assertRaises(ValueError):apportion({'VALUE_AMOUNT':'1'},rows,{'DIRECT':D(1)})
        self.assertEqual([v for _,v in apportion({'VALUE_AMOUNT':'.01'},rows)],[D('.01'),D(0),D(0)])
        self.assertEqual([v for _,v in apportion({'VALUE_AMOUNT':'-.01'},rows)],[D('-.01'),D(0),D(0)])

    def test_small_pipeline_and_no_source_mutation(self):
        (ROOT/'.runtime').mkdir(exist_ok=True)
        temp=tempfile.TemporaryDirectory(prefix='emp3-experiment-',dir=ROOT/'.runtime');base=Path(temp.name)
        try:
            source=base/'source';generate(source,employees=12,months=3,label='experiment')
            before=(source/'manifest.json').read_bytes()
            output=base/'result';result=run(source,output)
            self.assertEqual(before,(source/'manifest.json').read_bytes())
            self.assertTrue(result['summary']['allocation_scenarios_conserve'])
            required=[r for r in load_csv(output/'missing_policies.csv') if r['policy']=='REQUIRED']
            self.assertTrue(all(int(r['scored'])==0 for r in required))
            self.assertTrue(run(source,output)['reused'])
            replica=base/'replica';run(source,replica)
            self.assertEqual((output/'manifest.json').read_bytes(),(replica/'manifest.json').read_bytes())
            self.assertEqual(json.loads((output/'proposed_settings.json').read_text())['global_smoothing_alpha'],'0')
        finally:
            if not base.resolve().is_relative_to((ROOT/'.runtime').resolve()):raise RuntimeError('Unsafe cleanup target')
            temp.cleanup()

    def test_partial_draft_conserves_source_coverage_and_does_not_fill_actual_zero(self):
        items=[{'metric':'01.1','kind':'INCREASE','weight':'100','actual':'','target':'','state':'MISSING'}]
        actual={'ACTUAL':'0','TARGET':'100','STATE':'OBSERVED_ZERO','NUMERATOR':'','DENOMINATOR':'','PREVIOUS_VALUE':''}
        source={('M01.1','M202101'):actual,('M01.1','M202102'):dict(actual,ACTUAL='',STATE='MISSING')}
        value=partial_source_draft(items,source,['M202101','M202102'])
        self.assertEqual(value['draft_score'],'0.00');self.assertEqual(value['weighted_source_coverage'],'0.5')
        self.assertEqual(value['status'],'PARTIAL_INPUT_DRAFT');self.assertTrue(value['count_coverage_not_a_score_error_bound'])

    def test_exact_ninety_percent_source_boundary(self):
        items=[{'metric':f'X{i}','kind':'INCREASE','weight':'10','actual':'','target':'','state':'MISSING'} for i in range(10)]
        source={}
        for i in range(10):
            for m in range(3):
                source['MX'+str(i),'M'+str(m)]=dict(ACTUAL='80',TARGET='100',STATE='MISSING' if i<3 and m==0 else 'OBSERVED',NUMERATOR='',DENOMINATOR='',PREVIOUS_VALUE='')
        result=partial_source_draft(items,source,['M0','M1','M2'])
        self.assertEqual(result['weighted_source_coverage'],'0.9');self.assertEqual((result['coverage_numerator'],result['coverage_denominator']),(9,10))

if __name__=='__main__':unittest.main()
