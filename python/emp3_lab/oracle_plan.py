"""Export a hash-checked, typed load contract. Does not connect to Oracle."""
import json,sys,csv
from pathlib import Path
from .schema import TABLES
from .common import file_hash,save_json

def export(source, output):
    source=Path(source).resolve();output=Path(output);output.mkdir(parents=True,exist_ok=True)
    manifest=json.loads((source/'manifest.json').read_text(encoding='utf-8'))
    for name,expected in manifest['sha256'].items():
        if file_hash(source/name)!=expected:raise ValueError('Dataset manifest mismatch')
    # Prior semantic validation is reusable only for the identical manifest/input.
    with (output/'tables.tsv').open('w',encoding='utf-8',newline='') as f:
        writer=csv.writer(f,delimiter='\t',lineterminator='\n')
        for t in TABLES:
            filename=t['name'][3:].lower()+'.csv'
            writer.writerow([t['name'],filename,file_hash(source/filename),manifest['counts'][t['name'][3:].lower()],
                ','.join(c['name'] for c in t['columns']),','.join('TIME' if c['type'].startswith('TIMESTAMP') else 'DATE' if c['type']=='DATE' else 'NUM' if c['type'].startswith('NUMBER') else 'TEXT' for c in t['columns'])])
    save_json(output/'plan.json',{'manifest_sha256':file_hash(source/'manifest.json'),'source':str(source),'tables':len(TABLES)})

if __name__=='__main__':export(*sys.argv[1:])
