import argparse
import json
from .generator import generate
from .validation import validate
from .common import save_json

def main():
    p=argparse.ArgumentParser(description='Offline synthetic EMP3 lab; no Oracle/network access')
    sub=p.add_subparsers(dest='action',required=True)
    g=sub.add_parser('generate');g.add_argument('output');g.add_argument('--employees',type=int,default=100);g.add_argument('--months',type=int,default=60)
    g.add_argument('--start-year',type=int,default=2021);g.add_argument('--seed',type=int,default=20261205);g.add_argument('--label',default='full')
    v=sub.add_parser('validate');v.add_argument('directory');v.add_argument('--report')
    e=sub.add_parser('experiment');e.add_argument('directory');e.add_argument('output');e.add_argument('--seed',type=int,default=20261206)
    args=p.parse_args()
    if args.action=='generate':
        print(json.dumps(generate(args.output,employees=args.employees,months=args.months,start_year=args.start_year,seed=args.seed,label=args.label),ensure_ascii=False))
    elif args.action=='validate':
        result=validate(args.directory)
        if args.report:save_json(args.report,result)
        print(json.dumps({k:result[k] for k in ['status','dataset','total_checks','issues']},ensure_ascii=False))
        if result['status']!='PASS':raise SystemExit(1)
    elif args.action=='experiment':
        from .experiments import run
        print(json.dumps(run(args.directory,args.output,seed=args.seed),ensure_ascii=False))

if __name__=='__main__':main()
