"""Synthetic child-process boundaries only. No model, HTTP listener or database."""
import asyncio
import json
import os
from pathlib import Path
import sys
import tempfile
import threading
import time
import unittest
from unittest.mock import patch
from uuid import uuid4

from app.research_worker import ResearchWorker, WorkerError, interpret_reusable
from app.chatbot import InterpretRequest

FIXTURE = '''import sys,json,time,os
if "no-ready" in sys.argv: time.sleep(2)
print('{"apiVersion":1,"status":"READY"}',flush=True)
for line in sys.stdin:
 r=json.loads(line);mode=r['messages'][-1]
 if mode=='crash':os._exit(2)
 if mode=='slow':time.sleep(0.5)
 if mode=='bad-json':print('private-invalid-response',flush=True);continue
 if mode=='oversize':print('x'*70000,flush=True);continue
 if mode=='slow-write':time.sleep(0.5)
 out={'apiVersion':1,'requestId':r['requestId'],'dataset':r['dataset'],'candidateVersion':r['candidateVersion'],'gate_allowed':False,'status':'ANALYSIS_READY','intent':'EMP_COUNT','messages_seen':len(r['messages']),'secrets_absent':not any(k in os.environ for k in ('DB_PASSWORD','INTERNAL_API_KEY','OPENAI_API_KEY'))}
 if mode=='wrong-id':out['requestId']='other'
 print(json.dumps(out),flush=True)
'''


class ResearchWorkerTests(unittest.TestCase):
    def setUp(self):
        self.directory = tempfile.TemporaryDirectory()
        self.root = Path(self.directory.name)
        (self.root / 'erp_interpret.py').write_text(FIXTURE, encoding='utf-8')
        self.worker = ResearchWorker(sys._base_executable, self.root)
        self.worker.start()

    def tearDown(self):
        self.worker.close()
        self.directory.cleanup()

    def payload(self, message='ok'):
        return dict(requestId=str(uuid4()), dataset='SYN-fixture', businessDate='2026-12-11',
                    candidateVersion=str(uuid4()), organizations=[dict(id='ORG', name='가상팀')], messages=[message])

    def wait_ready(self):
        deadline = time.monotonic() + 4
        while not self.worker.ready and time.monotonic() < deadline:
            time.sleep(0.01)
        self.assertTrue(self.worker.ready)

    def test_reuse_response_identity_and_no_transcript_memory(self):
        process = self.worker._session.process
        first = self.payload();first['messages'].append('ok')
        self.assertEqual(self.worker.request(first)['messages_seen'], 2)
        second = self.payload()
        response = self.worker.request(second)
        self.assertEqual(response['requestId'], second['requestId'])
        self.assertEqual(response['messages_seen'], 1)
        self.assertIs(self.worker._session.process, process)

    def test_concurrent_admission_is_immediate_and_never_mixes_responses(self):
        request = self.payload('slow');results=[]
        thread = threading.Thread(target=lambda: results.append(self.worker.request(request)))
        thread.start()
        deadline=time.monotonic()+1
        while not self.worker._request.locked() and time.monotonic()<deadline:time.sleep(0.001)
        started=time.monotonic()
        with self.assertRaises(WorkerError) as failure:self.worker.request(self.payload())
        self.assertEqual(failure.exception.kind,'BUSY');self.assertLess(time.monotonic()-started,0.1)
        thread.join(2);self.assertFalse(thread.is_alive());self.assertEqual(results[0]['requestId'],request['requestId'])

    def test_timeout_late_output_recovery_and_restart_limit(self):
        old=self.worker._session.process
        with patch('app.research_worker.REQUEST_TIMEOUT',0.05):
            with self.assertRaises(WorkerError) as failure:self.worker.request(self.payload('slow'))
        self.assertEqual(failure.exception.status,504)
        with self.assertRaises(WorkerError):self.worker.request(self.payload())
        self.wait_ready();response=self.worker.request(self.payload())
        self.assertFalse(response['gate_allowed']);self.assertIsNot(self.worker._session.process,old)
        self.assertIsNotNone(old.poll());self.assertEqual(self.worker._restarts,1)
        with self.assertRaises(WorkerError):self.worker.request(self.payload('crash'))
        time.sleep(0.1);self.assertFalse(self.worker.ready);self.assertEqual(self.worker._restarts,1)

    def test_crash_and_malformed_responses_fail_closed(self):
        for mode in ('crash','bad-json','oversize','wrong-id'):
            with self.subTest(mode=mode):
                worker=ResearchWorker(sys._base_executable,self.root)
                try:
                    worker.start()
                    with self.assertRaises(WorkerError):worker.request(self.payload(mode))
                finally:worker.close()

    def test_ready_timeout_and_close_during_recovery_leave_no_owned_process(self):
        with self.assertRaises(WorkerError):self.worker.request(self.payload('crash'))
        self.worker.close();self.assertFalse(self.worker.ready)
        self.assertFalse(self.worker._recovery and self.worker._recovery.is_alive())
        self.assertEqual(self.worker._owned,[])
        (self.root/'erp_interpret.py').write_text('import time\ntime.sleep(2)',encoding='utf-8')
        worker=ResearchWorker(sys._base_executable,self.root)
        try:
            with patch('app.research_worker.READY_TIMEOUT',0.05):
                with self.assertRaises(WorkerError):worker.start()
            self.assertFalse(worker.ready);self.assertEqual(worker._owned,[])
        finally:worker.close()

    def test_adapter_error_log_uses_safe_id_and_existing_http_mapping(self):
        value=InterpretRequest(**self.payload('slow'))
        with patch('app.research_worker.REQUEST_TIMEOUT',0.05),self.assertLogs('uvicorn.error',level='WARNING') as log:
            from fastapi import HTTPException
            with self.assertRaises(HTTPException) as failure:interpret_reusable(value,self.worker)
        self.assertEqual(failure.exception.status_code,504)
        self.assertIn('error_type=TIMEOUT',log.output[0]);self.assertNotIn('가상팀',' '.join(log.output))

    def test_child_environment_has_no_credentials(self):
        with patch.dict(os.environ,{'DB_PASSWORD':'fixture-only','INTERNAL_API_KEY':'fixture-only','OPENAI_API_KEY':'fixture-only'}):
            worker=ResearchWorker(sys._base_executable,self.root)
            try:
                worker.start();self.assertTrue(worker.request(self.payload())['secrets_absent'])
            finally:worker.close()

    def test_lifespan_prepares_and_closes_worker_without_server(self):
        from app.main import api,lifespan
        with patch.dict(os.environ,{'ERP_CHATBOT_RESEARCH_ROOT':str(self.root),'ERP_CHATBOT_PYTHON':sys._base_executable}):
            async def exercise():
                async with lifespan(api):
                    self.assertTrue(api.state.research_worker.ready)
                    from app.main import chatbot_interpret,health
                    self.assertEqual(chatbot_interpret(InterpretRequest(**self.payload()))['messages_seen'],1)
                    self.assertEqual((await health())['status'],'ready')
                    process=api.state.research_worker._session.process
                self.assertIsNotNone(process.poll());self.assertIsNone(api.state.research_worker)
            asyncio.run(exercise())


if __name__=='__main__':unittest.main()
