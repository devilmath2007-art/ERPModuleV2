"""One owned research process/model; zero queued requests, bounded startup and recovery."""
import json
import logging
import os
from pathlib import Path
import queue
import subprocess
import sys
import threading
import time
from types import SimpleNamespace
from uuid import UUID

from fastapi import HTTPException

LIMIT = 65_536
REQUEST_TIMEOUT = 4
READY_TIMEOUT = 15
LOGGER = logging.getLogger('uvicorn.error')


class WorkerError(Exception):
    def __init__(self, kind, status=503):
        self.kind, self.status = kind, status
        super().__init__(kind)


class ResearchWorker:
    def __init__(self, python, root):
        self.python = Path(python).resolve(strict=True)
        self.root = Path(root).resolve(strict=True)
        self.script = self.root / 'erp_interpret.py'
        if not self.python.is_file() or not self.script.is_file() or self.script.resolve().parent != self.root:
            raise WorkerError('CONFIG_ERROR')
        self._state = threading.Lock()
        self._request = threading.Lock()
        self._session = None
        self._owned = []
        self._closing = threading.Event()
        self._recovery = None
        self._restarts = 0

    @property
    def ready(self):
        with self._state:
            return bool(not self._closing.is_set() and self._session and self._session.process.poll() is None)

    def _offer(self, session, value):
        try:
            session.responses.put_nowait(value)
        except queue.Full:
            pass

    def _read(self, session):
        try:
            while True:
                line = session.process.stdout.readline(LIMIT + 2)
                if not line:
                    raise WorkerError('PROCESS_ERROR')
                if len(line) > LIMIT or not line.endswith(b'\n'):
                    raise WorkerError('RESPONSE_ERROR')
                value = json.loads(line)
                if not isinstance(value, dict):
                    raise WorkerError('RESPONSE_ERROR')
                if session.responses.full():
                    raise WorkerError('RESPONSE_ERROR')
                self._offer(session, value)
                del line, value  # Do not retain the previous response while blocking for another line.
        except Exception as error:
            failure = error if isinstance(error, WorkerError) else WorkerError('RESPONSE_ERROR')
            self._offer(session, failure)
            self._retire(session)

    def _spawn(self):
        env = {key: value for key, value in os.environ.items() if key.upper() in
               {'SYSTEMROOT', 'WINDIR', 'PATH', 'TEMP', 'TMP', 'USERPROFILE', 'APPDATA', 'LOCALAPPDATA'}}
        env.update(PYTHONDONTWRITEBYTECODE='1', PYTHONUTF8='1')
        with self._state:
            if self._closing.is_set():
                raise WorkerError('UNAVAILABLE')
            process = subprocess.Popen([str(self.python), '-B', str(self.script), '--serve'], cwd=self.root,
                                       env=env, stdin=subprocess.PIPE, stdout=subprocess.PIPE,
                                       stderr=sys.stderr, bufsize=0)
            session = SimpleNamespace(process=process, responses=queue.Queue(maxsize=1), reader=None, writer=None,
                                      stop_lock=threading.Lock(), stopped=False)
            self._owned.append(session)
        session.reader = threading.Thread(target=self._read, args=(session,), daemon=True)
        session.reader.start()
        try:
            value = session.responses.get(timeout=READY_TIMEOUT)
            if value != {'apiVersion': 1, 'status': 'READY'} or process.poll() is not None:
                raise WorkerError('PREPARE_ERROR')
            with self._state:
                if self._closing.is_set():
                    raise WorkerError('UNAVAILABLE')
                self._session = session
        except Exception:
            self._stop(session)
            raise WorkerError('PREPARE_ERROR') from None

    def start(self):
        self._spawn()

    def _stop(self, session, graceful=False):
        with session.stop_lock:
            if session.stopped:
                return
            try:
                self._stop_process(session, graceful)
            finally:
                session.stopped = session.process.poll() is not None

    def _stop_process(self, session, graceful=False):
        process = session.process
        try:
            if process.poll() is None:
                if graceful and not (session.writer and session.writer.is_alive()):
                    process.stdin.close()  # EOF: worker exits its request loop normally.
                    try:
                        process.wait(timeout=1)
                    except subprocess.TimeoutExpired:
                        process.kill()
                else:
                    process.kill()  # Only this Popen handle; never a port/PID search.
            process.wait(timeout=1)
        finally:
            # Keep ownership recorded if OS termination could not be confirmed.
            if process.poll() is not None:
                for pipe in (process.stdin, process.stdout):
                    if pipe and not pipe.closed:
                        pipe.close()
                for thread in (session.reader, session.writer):
                    if thread and thread is not threading.current_thread():
                        thread.join(timeout=0.2)
                with self._state:
                    if session in self._owned:
                        self._owned.remove(session)

    def _recover(self, failed):
        try:
            self._stop(failed)
            if not self._closing.wait(1):
                self._spawn()  # One automatic recovery per FastAPI lifetime; no loop.
        except Exception:
            LOGGER.warning('i01_worker_recovery error_type=PREPARE_ERROR')

    def _retire(self, session):
        with self._state:
            if self._session is not session:
                return
            self._session = None  # Late output can never be used by another request.
            if session.process.poll() is None:
                session.process.kill()
            if not self._closing.is_set() and self._restarts < 1:
                self._restarts += 1
                self._recovery = threading.Thread(target=self._recover, args=(session,), daemon=True)
                self._recovery.start()

    def request(self, payload):
        if not self._request.acquire(blocking=False):
            raise WorkerError('BUSY')  # Zero request queue, no unbounded admission wait.
        try:
            deadline = time.monotonic() + REQUEST_TIMEOUT
            raw = json.dumps(payload, ensure_ascii=True).encode('utf-8') + b'\n'
            if len(raw) > LIMIT:
                raise WorkerError('REQUEST_ERROR')
            with self._state:
                session = self._session
            if session is None or self._closing.is_set():
                raise WorkerError('UNAVAILABLE')
            try:
                if session.process.poll() is not None or not session.responses.empty():
                    raise WorkerError('PROCESS_ERROR')
                def write():
                    try:
                        view = memoryview(raw)
                        while view:
                            written = session.process.stdin.write(view)
                            if not written:
                                raise BrokenPipeError()
                            view = view[written:]
                    except Exception:
                        self._offer(session, WorkerError('PROCESS_ERROR'))
                session.writer = threading.Thread(target=write, daemon=True)
                session.writer.start()
                value = session.responses.get(timeout=max(0, deadline - time.monotonic()))
                session.writer.join(timeout=max(0, deadline - time.monotonic()))
                if isinstance(value, WorkerError):
                    raise value
                if time.monotonic() >= deadline or session.writer.is_alive():
                    raise WorkerError('TIMEOUT', 504)
                if (value.get('requestId') != payload.get('requestId') or type(value.get('apiVersion')) is not int or value.get('apiVersion') != 1
                        or value.get('dataset') != payload.get('dataset')
                        or value.get('candidateVersion') != payload.get('candidateVersion')
                        or value.get('gate_allowed') is not False or session.process.poll() is not None):
                    raise WorkerError('RESPONSE_ERROR')
                return value
            except Exception as error:
                self._retire(session)
                if isinstance(error, queue.Empty):
                    raise WorkerError('TIMEOUT', 504) from None
                if isinstance(error, WorkerError):
                    raise
                raise WorkerError('PROCESS_ERROR') from None
        finally:
            self._request.release()

    def close(self):
        self._closing.set()
        with self._state:
            self._session = None
            sessions = list(self._owned)
        for session in sessions:
            self._stop(session, graceful=True)
        if self._recovery and self._recovery is not threading.current_thread():
            self._recovery.join(timeout=2)


def interpret_reusable(value, worker):
    started = time.monotonic()
    kind, status = 'NONE', 200
    try:
        if worker is None:
            raise WorkerError('CONFIG_ERROR')
        return worker.request(value.model_dump(mode='json'))
    except WorkerError as error:
        kind, status = error.kind, error.status
        raise HTTPException(status, detail='INTERPRETATION_TIMEOUT' if status == 504 else 'INTERPRETATION_UNAVAILABLE') from None
    finally:
        try:
            request_id = str(UUID(value.requestId))
        except ValueError:
            request_id = 'none'
        LOGGER.log(logging.INFO if kind == 'NONE' else logging.WARNING,
                   'i01_worker request_id=%s internal_status=%d elapsed_ms=%d error_type=%s returncode=none',
                   request_id, status, int((time.monotonic() - started) * 1000), kind)
