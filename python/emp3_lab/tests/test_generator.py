import copy
import json
import tempfile
import unittest
from pathlib import Path
from decimal import Decimal as D
from emp3_lab.generator import generate,rollup
from emp3_lab.common import load_csv
from emp3_lab.schema import TABLES
from emp3_lab.validation import validate,validate_data

ROOT=Path(__file__).resolve().parents[3]

class GeneratorTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        (ROOT/'.runtime').mkdir(exist_ok=True)
        cls.temp=tempfile.TemporaryDirectory(prefix='emp3-test-',dir=ROOT/'.runtime')
        cls.base=Path(cls.temp.name);cls.folder=cls.base/'fixture'
        generate(cls.folder,employees=12,months=3,label='fixture')
        cls.manifest=json.loads((cls.folder/'manifest.json').read_text(encoding='utf-8'))
        cls.data={t['name'][3:].lower():load_csv(cls.folder/(t['name'][3:].lower()+'.csv')) for t in TABLES}
        cls.data['manpower_monthly']=load_csv(cls.folder/'manpower_monthly.csv')
    @classmethod
    def tearDownClass(cls):
        if not cls.base.resolve().is_relative_to((ROOT/'.runtime').resolve()):raise RuntimeError('Unsafe cleanup target')
        cls.temp.cleanup()

    def test_fixture_valid_and_deterministic(self):
        self.assertEqual(validate(self.folder)['status'],'PASS')
        other=self.base/'replay';generate(other,employees=12,months=3,label='fixture')
        self.assertEqual(self.manifest,json.loads((other/'manifest.json').read_text(encoding='utf-8')))
        self.assertTrue(generate(self.folder,employees=12,months=3,label='fixture')['reused'])
        with self.assertRaises(ValueError):generate(self.folder,employees=12,months=3,label='fixture',seed=2)

    def reject(self,mutate,rule):
        data=copy.deepcopy(self.data);manifest=copy.deepcopy(self.manifest);mutate(data)
        for key in manifest['counts']:manifest['counts'][key]=len(data[key])
        result=validate_data(data,manifest)
        self.assertEqual(result['status'],'FAIL');self.assertIn(rule,{i['rule'] for i in result['issues']})

    def test_reject_cross_dataset_and_missing_parent(self):
        self.reject(lambda d:d['employee'][0].update(DATASET_ID='OTHER'),'dataset_isolation')
        self.reject(lambda d:d['assignment'][0].update(ORG_ID='NONEXISTENT'),'foreign_key')

    def test_reject_temporal_cycle(self):
        def change(d):
            for report in d['reporting']:
                child=next((r for r in d['reporting'] if r['MANAGER_ID']==report['EMPLOYEE_ID']),None)
                if child:report['MANAGER_ID']=child['EMPLOYEE_ID'];return
            raise AssertionError('No chain to mutate')
        self.reject(change,'temporal_cycle')

    def test_reject_time_overlap_cost_and_currency(self):
        def overlap(d):
            row=dict(d['time_entry'][0]);row['ID']='MUTATED';row['PROJECT_ID']=d['project'][-1]['ID'];d['time_entry'].append(row)
        self.reject(overlap,'time_overlap')
        self.reject(lambda d:d['labor_cost'][0].update(RESIDUAL_COST='0'),'cost_conservation')
        self.reject(lambda d:d['labor_cost'][0].update(CURRENCY='USD'),'currency_consistency')

    def test_reject_double_credit_and_self_approval(self):
        self.reject(lambda d:d['contribution'][0].update(SHARE='1'),'contribution_conservation')
        self.reject(lambda d:d['contribution'][0].update(APPROVER_ID=d['contribution'][0]['EMPLOYEE_ID']),'independent_approval')

    def test_rollup_rates_not_average_percentages_and_ordinal_not_mean(self):
        def row(actual,n=None,d=None):return dict(ACTUAL=str(actual),TARGET='100',PREVIOUS_VALUE='10',NUMERATOR=n,DENOMINATOR=d,STATE='OBSERVED')
        ratio=rollup('INCREASE',[row(20,'20','100'),row(8,'80','1000')])
        self.assertLess(abs(D(ratio['ACTUAL'])-D(10000)/1100),D('.00000001'))
        self.assertNotEqual(D(ratio['ACTUAL']),14)
        self.assertEqual(rollup('QUALITATIVE',[row(1),row(5)])['ACTUAL'],'1.00000000')
        self.assertEqual(rollup('STEP',[row(4),row(2)])['ACTUAL'],'2.00000000')

    def test_hash_tampering_detected(self):
        folder=self.base/'tampered';generate(folder,employees=12,months=3,label='fixture')
        path=folder/'employee.csv';path.write_text(path.read_text(encoding='utf-8').replace('가상직원','changed'),encoding='utf-8')
        self.assertIn('artifact_sha256',{i['rule'] for i in validate(folder)['issues']})

if __name__=='__main__':unittest.main()
