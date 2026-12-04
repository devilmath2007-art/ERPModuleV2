import React, { useState, useEffect, useRef } from 'react';
import { Alert, Button, Form } from 'react-bootstrap';
import { getUserReads, saveUserReads, promoteUser, getPermissionCatalog } from '../api/adminPermissionApi.js';

export default function UserAccountPolicy({ account, onChanged, onDirtyChange }) {
  const [policy, setPolicy] = useState(null);
  const [draft, setDraft] = useState([]);
  const [busy, setBusy] = useState(true);
  const [error, setError] = useState('');
  const [message, setMessage] = useState('');
  const [catalog, setCatalog] = useState([]);
  const pending = useRef(false);
  const active = useRef(true);
  useEffect(() => {
    active.current = true;
    Promise.all([getUserReads(account.id), getPermissionCatalog()])
      .then(([response, master]) => { if(active.current) { setPolicy(response.data);setDraft(response.data.permissions.map(p=>p.id));setCatalog(master.data.filter(p=>/^(DEPT|EMP|EMP2)_READ$/.test(p.code))); } })
      .catch(() => { if(active.current) setError('USER 조회 권한을 불러오지 못했습니다.'); })
      .finally(() => { if(active.current) setBusy(false); });
    return () => { active.current=false; };
  }, [account.id]);
  const change = async promote => {
    if(pending.current || busy || !account.enabled || !policy) return;
    if(promote && !window.confirm('현재 READ 권한만 유지하여 OPERATOR로 승급할까요? 쓰기 권한은 자동 부여되지 않습니다.')) return;
    pending.current=true;setBusy(true);setError('');setMessage('');
    let committed=false;
    try {
      if(promote) await promoteUser(account.id); else await saveUserReads(account.id,draft);
      committed=true;
      if(!promote) { const {data}=await getUserReads(account.id);if(active.current){setPolicy(data);setDraft(data.permissions.map(p=>p.id));} }
      await onChanged(promote);
      if(active.current) setMessage(promote?'OPERATOR로 승급했습니다.':'조회 권한을 저장했습니다.');
    } catch(failure) {
      if(active.current) setError(committed?'변경은 저장됐지만 목록 갱신에 실패했습니다. 다시 조회하세요.':failure?.response?.data?.message || '계정 설정을 변경하지 못했습니다.');
    } finally {pending.current=false;if(active.current)setBusy(false);}
  };
  const dirty=policy && [...draft].sort().join(',')!==policy.permissions.map(p=>p.id).sort().join(',');
  useEffect(()=>{onDirtyChange?.(!!dirty);return()=>onDirtyChange?.(false);},[dirty,onDirtyChange]);
  useEffect(() => {
    const warn=event=>{if(dirty){event.preventDefault();event.returnValue='';}};
    window.addEventListener('beforeunload',warn);return()=>window.removeEventListener('beforeunload',warn);
  },[dirty]);
  return <section><h3>{account.username} · USER 조회 권한</h3>
    <p>USER의 쓰기 기능은 항상 금지됩니다. READ를 전부 해제하여 저장하면 모든 업무 조회가 차단됩니다.</p>
    {error && <Alert role="alert" variant="danger">{error}</Alert>}{message && <Alert role="status" variant="success">{message}</Alert>}
    {busy && <p role="status">확인 중...</p>}
    <fieldset disabled={busy || !account.enabled}>{catalog.map(p=><Form.Check key={p.id} id={`user-read-${p.id}`} label={`${p.name} (${p.code})`}
      checked={draft.includes(p.id)} onChange={()=>setDraft(current=>current.includes(p.id)?current.filter(id=>id!==p.id):[...current,p.id])}/>)}
      <Button disabled={!dirty || busy} onClick={()=>change(false)}>조회 권한 저장</Button>{' '}
      <Button disabled={busy || !policy || !!dirty} onClick={()=>change(true)}>OPERATOR로 승급</Button>
    </fieldset>
    {!account.enabled && <p>승인된 활성 USER만 설정하거나 승급할 수 있습니다.</p>}
    {dirty && <p>변경 내용을 저장한 후 승급하세요.</p>}
  </section>;
}
