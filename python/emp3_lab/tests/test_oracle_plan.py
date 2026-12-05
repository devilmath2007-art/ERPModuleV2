import json,tempfile,unittest
from pathlib import Path
from emp3_lab.oracle_plan import export

ROOT=Path(__file__).resolve().parents[3]
class OraclePlanTests(unittest.TestCase):
    def test_existing_valid_sample_exports_28_typed_hash_bound_plans(self):
        runtime=ROOT/'.runtime';runtime.mkdir(exist_ok=True)
        with tempfile.TemporaryDirectory(dir=runtime) as d:
            export(ROOT/'data/emp3/sample',d)
            rows=(Path(d)/'tables.tsv').read_text().splitlines()
            self.assertEqual(len(rows),28)
            for line in rows:
                row=line.split('\t');self.assertTrue(row[0].startswith('E3_'));self.assertEqual(len(row),6)
                self.assertEqual(len(row[4].split(',')),len(row[5].split(',')))
    def test_tampered_source_is_rejected_before_any_load_plan(self):
        runtime=ROOT/'.runtime';runtime.mkdir(exist_ok=True)
        with tempfile.TemporaryDirectory(dir=runtime) as d:
            source=Path(d)/'source';source.mkdir();(source/'dataset.csv').write_text('tampered')
            (source/'manifest.json').write_text(json.dumps({'sha256':{'dataset.csv':'not-matching'}}))
            with self.assertRaisesRegex(ValueError,'manifest mismatch'):export(source,Path(d)/'plan')
