import asyncio
import os
import subprocess
import unittest
from unittest.mock import patch
from uuid import uuid4

from fastapi import HTTPException
from pydantic import ValidationError
from app.chatbot import InterpretRequest, interpret
from app.main import authorize


class ChatbotTests(unittest.TestCase):
    def payload(self):
        return dict(requestId=str(uuid4()), dataset='SYN-fixture', businessDate='2026-12-10',
                    candidateVersion=str(uuid4()), organizations=[dict(id='SALES_T1', name='영업 가상 팀1')],
                    messages=['2025-12-31 영업 가상 팀1 실제 직원 수'])

    def test_no_actor_or_unbounded_input_contract(self):
        with self.assertRaises(ValidationError): InterpretRequest(**self.payload(), actor=1)
        with self.assertRaises(ValidationError): InterpretRequest(**{**self.payload(), 'messages':['x']*17})

    def test_direct_call_requires_internal_key(self):
        with patch.dict(os.environ, {'INTERNAL_API_KEY':'fixture-'+'x'*40}):
            with self.assertRaises(HTTPException): asyncio.run(authorize(None))
            with self.assertRaises(HTTPException): asyncio.run(authorize('bad'))

    def test_unconfigured_worker_fails_without_fallback(self):
        with patch.dict(os.environ, {}, clear=True):
            with self.assertRaises(HTTPException) as result: interpret(InterpretRequest(**self.payload()))
            self.assertEqual(result.exception.status_code,503)

    def test_worker_timeout_error_and_environment_are_safe(self):
        from pathlib import Path
        import sys
        root=Path(__file__).resolve().parents[2]
        # Paths are mocked only for this failure-boundary test, not as a real model.
        with patch.dict(os.environ, {'ERP_CHATBOT_RESEARCH_ROOT':str(root), 'ERP_CHATBOT_PYTHON':sys.executable,
                                     'DB_PASSWORD':'fixture-not-a-credential','INTERNAL_API_KEY':'fixture-only'}), \
             patch('app.chatbot.Path.is_file',return_value=True):
            for failure in (subprocess.TimeoutExpired('worker',4), ValueError('private detail')):
                with patch('app.chatbot.subprocess.run', side_effect=failure) as run:
                    with self.assertRaises(HTTPException) as result: interpret(InterpretRequest(**self.payload()))
                    self.assertIn(result.exception.status_code,(503,504))
                    self.assertNotIn('private',str(result.exception.detail))
                    self.assertNotIn('DB_PASSWORD',run.call_args.kwargs['env'])
                    self.assertNotIn('INTERNAL_API_KEY',run.call_args.kwargs['env'])


if __name__ == '__main__':
    unittest.main()
