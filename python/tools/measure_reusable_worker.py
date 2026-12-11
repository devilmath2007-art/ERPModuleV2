"""Local saved-model lifecycle measurement only; no FastAPI/ERP listener or DB."""
import argparse
from copy import deepcopy
import json
from pathlib import Path
import time
from uuid import uuid4

from app.research_worker import ResearchWorker


def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--python',type=Path,required=True)
    parser.add_argument('--root',type=Path,required=True)
    args=parser.parse_args()
    worker=ResearchWorker(args.python,args.root)
    samples=[]
    base=dict(requestId=str(uuid4()),dataset='SYN-full-009a46312bca',businessDate='2026-12-11',
              candidateVersion=str(uuid4()),organizations=[dict(id='SALES_T1',name='영업 가상 팀1')],
              messages=['2025년 12월 31일 영업 가상 팀1의 재직 인원수는?'])
    try:
        started=time.perf_counter();worker.start();prepared=(time.perf_counter()-started)*1000
        process=worker._session.process
        def call(label,payload):
            started=time.perf_counter();answer=worker.request(payload)
            samples.append(dict(case=label,elapsed_ms=round((time.perf_counter()-started)*1000,3),
                                status=answer['status'],budget_used=answer['budget_used']))
            assert answer['requestId']==payload['requestId'] and answer['gate_allowed'] is False
            assert worker._session.process is process
            return answer
        first=call('A-initial',base)
        assert first['status']=='CLARIFICATION_REQUIRED' and first['budget_used']==1
        other=deepcopy(base);other.update(requestId=str(uuid4()),candidateVersion=str(uuid4()),
                 organizations=[dict(id='FIN',name='회계 가상 팀')],messages=['2025년 12월 31일 회계 가상 팀 직원 수는?'])
        isolated=call('B-independent',other)
        assert isolated['status']=='ANALYSIS_READY' and isolated['budget_used']==0
        assert isolated['organizations']==[dict(dataset=base['dataset'],id='FIN')]
        confirmed=deepcopy(base);confirmed['requestId']=str(uuid4());confirmed['messages'].append('실제 직원 수')
        ready=call('A-confirmed',confirmed)
        assert ready['status']=='ANALYSIS_READY' and ready['budget_used']==1
        repeated=deepcopy(confirmed);repeated['requestId']=str(uuid4())
        again=call('A-repeat',repeated)
        assert {k:v for k,v in ready.items() if k!='requestId'}=={k:v for k,v in again.items() if k!='requestId'}
        initial_again=deepcopy(base);initial_again['requestId']=str(uuid4())
        assert call('A-fresh-replay',initial_again)['budget_used']==1
    finally:
        started=time.perf_counter();worker.close();closed=(time.perf_counter()-started)*1000
    assert process.poll() is not None and not worker._owned
    print(json.dumps(dict(prepare_ms=round(prepared,3),requests=samples,close_ms=round(closed,3),
                          same_process=True,isolated=True,repeated_equal=True,owned_remaining=0)))


if __name__=='__main__':main()
