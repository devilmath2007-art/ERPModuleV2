import tempfile
import unittest
import re
from pathlib import Path
from emp3_lab.schema import TABLES, export

ROOT=Path(__file__).resolve().parents[3]

class SchemaTests(unittest.TestCase):
    def test_foreign_keys_resolve_inside_boundary_in_creation_order(self):
        seen=set()
        for table in TABLES:
            names=[c['name'] for c in table['columns']]
            self.assertEqual(len(names),len(set(names)))
            self.assertTrue(set(table['pk'])<=set(names))
            seen.add(table['name'])
            for local,parent in table['refs']:
                self.assertIn(local,names)
                self.assertIn('E3_'+parent,seen)
            for unique in table['unique']:
                self.assertTrue(set(unique)<=set(names))

    def test_artifact_reproducible_and_no_legacy_mutations(self):
        (ROOT/'.runtime').mkdir(exist_ok=True)
        with tempfile.TemporaryDirectory(dir=ROOT/'.runtime') as a,tempfile.TemporaryDirectory(dir=ROOT/'.runtime') as b:
            self.assertTrue(Path(a).resolve().is_relative_to((ROOT/'.runtime').resolve()))
            self.assertTrue(Path(b).resolve().is_relative_to((ROOT/'.runtime').resolve()))
            result=export(a);export(b)
            self.assertEqual(result['tables'],28)
            for p in Path(a).iterdir():self.assertEqual(p.read_bytes(),(Path(b)/p.name).read_bytes())
            sql=(Path(a)/'009_emp3_design.sql').read_text(encoding='utf-8')
            self.assertFalse(re.search(r'\b(ALTER|DROP|INSERT|UPDATE|DELETE|GRANT|NEXTVAL|CONNECT)\b',sql))
            names=re.findall(r'CONSTRAINT (\w+)',sql)
            self.assertEqual(len(names),len(set(names)))
            self.assertTrue(all(len(n)<=30 for n in names))
            self.assertTrue(all(n.startswith('E3_') for n in re.findall(r'REFERENCES (\w+)',sql)))

if __name__=='__main__':unittest.main()
