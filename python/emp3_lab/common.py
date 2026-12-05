import csv
import hashlib
import json
from pathlib import Path
from decimal import Decimal, ROUND_HALF_UP, localcontext

def canonical(value):return json.dumps(value,ensure_ascii=False,sort_keys=True,separators=(',',':'))
def digest(value):return hashlib.sha256(canonical(value).encode('utf-8')).hexdigest()
def file_hash(path):return hashlib.sha256(Path(path).read_bytes()).hexdigest()
def number(value):
    if isinstance(value,bool):raise ValueError('Boolean is not a numeric observation')
    result=Decimal(str(value))
    if not result.is_finite() or abs(result)>Decimal('1e18'):raise ValueError('Invalid finite numeric range')
    return result
def decstr(value):return '' if value is None else format(number(value),'f')
def money(value):
    with localcontext() as ctx:
        ctx.prec=34
        return number(value).quantize(Decimal('.01'),rounding=ROUND_HALF_UP)
def save_json(path,value):
    path=Path(path);path.parent.mkdir(parents=True,exist_ok=True)
    path.write_text(json.dumps(value,ensure_ascii=False,sort_keys=True,indent=2)+'\n',encoding='utf-8')
def save_csv(path,columns,rows):
    path=Path(path);path.parent.mkdir(parents=True,exist_ok=True)
    with path.open('w',encoding='utf-8',newline='') as f:
        w=csv.DictWriter(f,fieldnames=columns,extrasaction='raise',lineterminator='\n');w.writeheader()
        for row in rows:w.writerow({k:'' if v is None else v for k,v in row.items()})
def load_csv(path):
    with Path(path).open(encoding='utf-8',newline='') as f:return list(csv.DictReader(f))
