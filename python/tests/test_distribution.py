import asyncio
import json
import os
from pathlib import Path
import socket
import subprocess
import sys
import tempfile
import time
import unittest
import urllib.request
import urllib.error
from uuid import uuid4
from pydantic import ValidationError
from fastapi import HTTPException
from app.main import DistributionRequest, distribute


class DistributionTests(unittest.TestCase):
    def payload(self, points, width=10_000_000):
        return {"requestId": str(uuid4()), "points": points, "bucketWidth": width}

    def test_boundaries_and_total(self):
        result = distribute(DistributionRequest(**self.payload([0, 9_999_999, 10_000_000, 1_000_000_000])))
        self.assertEqual(len(result["buckets"]), 100)
        self.assertEqual(result["buckets"][0]["count"], 2)
        self.assertEqual(result["buckets"][1]["count"], 1)
        self.assertEqual(result["buckets"][-1]["count"], 1)
        self.assertTrue(result["buckets"][-1]["upperInclusive"])
        self.assertEqual(sum(b["count"] for b in result["buckets"]), result["validCount"])

    def test_empty_and_non_divisible_width(self):
        result = distribute(DistributionRequest(**self.payload([], 300_000_000)))
        self.assertEqual(len(result["buckets"]), 4)
        self.assertEqual(result["buckets"][-1]["upper"], 1_000_000_000)
        self.assertEqual(result["validCount"], 0)

    def test_strict_validation(self):
        for values in ([True], [1.5], ["1"], [-1], [1_000_000_001], [None], [0]*10_001):
            with self.subTest(case=type(values[0]).__name__), self.assertRaises(ValidationError):
                DistributionRequest(**self.payload(values))
        with self.assertRaises(ValidationError):
            DistributionRequest(**self.payload([]), password="synthetic-do-not-echo")
        with self.assertRaises(HTTPException):
            distribute(DistributionRequest(**self.payload([], 1)))


class HttpTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.directory = tempfile.TemporaryDirectory(dir=Path.cwd().parent / '.runtime')
        with socket.socket() as sock:
            sock.bind(("127.0.0.1", 0)); cls.port = sock.getsockname()[1]
        cls.key = "synthetic-test-key-" + "x"*32
        cls.run_id = str(uuid4())
        env = {key: value for key, value in os.environ.items() if key.upper() in
               {"SYSTEMROOT", "WINDIR", "PATH", "TEMP", "TMP", "USERPROFILE", "APPDATA", "LOCALAPPDATA"}}
        env.update(INTERNAL_API_KEY=cls.key, FASTAPI_PORT=str(cls.port),
                   ERP_PYTHON_RUNTIME_DIRECTORY=cls.directory.name, ERP_PYTHON_RUNTIME_ID=cls.run_id)
        cls.process = subprocess.Popen([sys.executable, "-m", "app.server", '--run-id', cls.run_id], env=env, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
        for _ in range(100):
            if (Path(cls.directory.name)/"ready").exists():
                return
            if cls.process.poll() is not None:
                raise RuntimeError("Synthetic Python server did not start")
            time.sleep(0.1)
        raise RuntimeError("Synthetic Python server startup timeout")

    @classmethod
    def tearDownClass(cls):
        (Path(cls.directory.name)/"stop").write_text(cls.run_id, encoding="utf-8")
        cls.process.wait(timeout=10)
        if not Path(cls.directory.name).resolve().is_relative_to((Path.cwd().parent / '.runtime').resolve()):
            raise RuntimeError('Unexpected fixture cleanup path')
        cls.directory.cleanup()

    def call(self, path, data=None, key=None):
        request = urllib.request.Request(f"http://127.0.0.1:{self.port}"+path, data=data,
            headers={"X-Internal-Key": key if key is not None else self.key, "Content-Type": "application/json"})
        try:
            with urllib.request.urlopen(request, timeout=5) as response:
                return response.status, response.read()
        except urllib.error.HTTPError as response:
            return response.code, response.read()

    def test_health_requires_key(self):
        self.assertEqual(self.call("/internal/health", key="wrong")[0], 401)
        self.assertEqual(self.call("/internal/health")[0], 200)

    def test_real_http_contract(self):
        payload={"requestId": str(uuid4()), "points": [0,1_000_000_000], "bucketWidth":1_000_000_000}
        status, body=self.call("/internal/v1/emp2/distribution", json.dumps(payload).encode())
        self.assertEqual(status, 200); self.assertEqual(json.loads(body)["buckets"][0]["count"], 2)

    def test_rejected_input_is_not_echoed(self):
        status, body=self.call("/internal/v1/emp2/distribution", b'{"password":"synthetic-do-not-echo"}')
        self.assertEqual(status, 422); self.assertNotIn(b"synthetic-do-not-echo", body)
        self.assertEqual(self.call("/internal/v1/emp2/distribution", b"x"*1_048_577)[0], 422)

    def test_server_rejects_database_credentials_in_environment(self):
        env={key:value for key,value in os.environ.items() if key.upper() in {'SYSTEMROOT','WINDIR','PATH','TEMP','TMP'}}
        env['DB_PASSWORD']='synthetic-not-a-real-password'
        result=subprocess.run([sys.executable,'-m','app.server'],env=env,capture_output=True,timeout=5)
        self.assertNotEqual(result.returncode,0)
        self.assertNotIn(b'synthetic-not-a-real-password',result.stderr)


if __name__ == "__main__":
    unittest.main()
