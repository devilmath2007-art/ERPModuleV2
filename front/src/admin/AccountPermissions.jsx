import React, { useState, useEffect, useRef } from 'react';
import { Alert, Button, Form, Table } from 'react-bootstrap';
import { getAccounts, getPermissionCatalog, getAccountPermissions, saveAccountPermissions, demoteOperator } from '../api/adminPermissionApi.js';
import AccountApprovals from './AccountApprovals.jsx';
import UserAccountPolicy from './UserAccountPolicy.jsx';
import AuditLog from './AuditLog.jsx';
import Emp3AccessGrants from './Emp3AccessGrants.jsx';
import ChatbotPermission from './ChatbotPermission.jsx';

function AccountPermissions() {
  const [accounts, setAccounts] = useState([]);
  const [catalog, setCatalog] = useState([]);
  const [selected, setSelected] = useState(null);
  const [saved, setSaved] = useState([]);
  const [draft, setDraft] = useState([]);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [success, setSuccess] = useState('');
  const revision = useRef(0);
  const pending = useRef(false);
  const userDirty = useRef(false);
  const dirty = [...saved].sort().join(',') !== [...draft].sort().join(',');
  useEffect(() => {
    let active = true;
    setBusy(true);
    Promise.all([getAccounts(), getPermissionCatalog()]).then(([a, p]) => {
      if (active) { setAccounts(a.data); setCatalog(p.data); }
    }).catch(() => { if (active) setError('계정 및 권한 목록을 불러오지 못했습니다.'); })
      .finally(() => { if (active) setBusy(false); });
    return () => { active = false; revision.current++; };
  }, []);
  useEffect(() => {
    const warn = event => { if (dirty) { event.preventDefault(); event.returnValue = ''; } };
    window.addEventListener('beforeunload', warn);
    return () => window.removeEventListener('beforeunload', warn);
  }, [dirty]);
  const choose = async account => {
    if (pending.current || busy || ((dirty || userDirty.current) && !window.confirm('저장하지 않은 변경이 있다면 유실됩니다. 다른 계정을 선택할까요?'))) return;
    userDirty.current=false;
    const current = ++revision.current;
    setBusy(true); setSelected(null); setError(''); setSuccess('');
    try {
      const {data} = await getAccountPermissions(account.id);
      if (current !== revision.current) return;
      const ids = data.permissions.map(p => p.id);
      setSelected(data.account); setSaved(ids); setDraft(ids);
    } catch { if (current === revision.current) setError('계정 권한을 불러오지 못했습니다.'); }
    finally { if (current === revision.current) setBusy(false); }
  };
  const toggle = id => setDraft(current => current.includes(id) ? current.filter(value => value !== id) : [...current, id]);
  const save = async () => {
    if (pending.current || busy || selected?.role !== 'OPERATOR' || !dirty) return;
    pending.current = true; setBusy(true); setError(''); setSuccess('');
    const current = revision.current;
    let committed = false;
    try {
      await saveAccountPermissions(selected.id, draft);
      committed = true;
      const [grants, list] = await Promise.all([getAccountPermissions(selected.id), getAccounts()]);
      if (current !== revision.current) return;
      const ids = grants.data.permissions.map(p => p.id);
      setSelected(grants.data.account); setSaved(ids); setDraft(ids); setAccounts(list.data);
      setSuccess('권한을 저장했습니다. 로그인 중인 대상 사용자에게 변경 알림을 보냈습니다.');
    } catch {
      if (current === revision.current) setError(committed ? '저장은 완료됐지만 재조회에 실패했습니다. 계정을 다시 선택해 확인하세요.' : '권한 저장에 실패했습니다. 서버 상태와 선택 내용을 확인하세요.');
    } finally { pending.current = false; if (current === revision.current) setBusy(false); }
  };
  const demote = async () => {
    if (pending.current || busy || selected?.role !== 'OPERATOR') return;
    if (!window.confirm('저장된 READ 권한만 유지하고 모든 쓰기·CSV 권한을 회수하여 USER로 강등할까요? 저장하지 않은 변경은 적용되지 않습니다.')) return;
    const current=revision.current;
    pending.current=true;setBusy(true);setError('');setSuccess('');
    let committed=false;
    try {
      await demoteOperator(selected.id);committed=true;
      if(current!==revision.current)return;
      setSelected(null);setSaved([]);setDraft([]);
      const {data}=await getAccounts();
      if(current===revision.current){setAccounts(data);setSuccess('USER로 강등했습니다. READ만 유지되며 모든 쓰기·CSV 권한이 회수되었습니다.');}
    } catch(failure) {
      if(current===revision.current)setError(committed?'강등은 완료됐지만 목록 갱신에 실패했습니다. 다시 조회하세요.':failure?.response?.data?.message || '강등에 실패했습니다. 계정 상태를 다시 확인하세요.');
    } finally {pending.current=false;if(current===revision.current)setBusy(false);}
  };
  return <section>
    <details><summary>감사 로그 조회</summary><AuditLog /></details>
    <h2>계정 권한 관리</h2>
    <AccountApprovals onApproved={async () => { const response = await getAccounts(); setAccounts(response.data); }} />
    <p>USER의 조회 권한과 OPERATOR의 업무 권한을 관리합니다. DEVELOPER 계정은 역할 변경 대상이 아닙니다.</p>
    {error && <Alert variant="danger" role="alert">{error}</Alert>}
    {success && <Alert variant="success" role="status">{success}</Alert>}
    {busy && <p role="status">처리 중...</p>}
    <Table striped bordered responsive><thead><tr><th>USERNAME</th><th>ROLE</th><th>ENABLED</th><th>Permission 수</th><th>관리</th></tr></thead>
      <tbody>{accounts.map(account => <tr key={account.id}>
        <td>{account.username}</td><td>{account.role}</td><td>{account.enabled ? '1' : '0'}</td><td>{account.permissionCount}</td>
        <td><Button disabled={busy} onClick={() => choose(account)}>{account.role === 'OPERATOR' ? '권한 설정' : '조회'}</Button></td>
      </tr>)}</tbody></Table>
    {selected && <div>
      <h3>{selected.username} · {selected.role}</h3>
      {['DEVELOPER','OPERATOR'].includes(selected.role)&&<ChatbotPermission key={selected.id} account={selected}/>}
      {selected.role === 'USER' && <UserAccountPolicy key={selected.id} account={selected} onDirtyChange={value=>{userDirty.current=value;}} onChanged={async promoted => {
        const response=await getAccounts();setAccounts(response.data);
        if(promoted){setSelected(null);setSaved([]);setDraft([]);setSuccess('OPERATOR로 승급했습니다. 계정을 선택하여 12개 Permission을 관리하세요.');}
      }} />}
      {selected.role === 'DEVELOPER' && <p>이 계정은 기존 12개 권한 변경 대상이 아닙니다. 본인 EMP3 권한은 별도 영역에서 관리합니다.</p>}
      {selected.role !== 'USER' && ['DEPT','EMP','EMP2'].map(domain => <fieldset key={domain} disabled={busy || selected.role !== 'OPERATOR'}>
        <legend>{domain}</legend>
        {catalog.filter(p => p.code.startsWith(`${domain}_`)).map(permission => <Form.Check key={permission.id}
          id={`permission-${permission.id}`} label={`${permission.name} (${permission.code})`} checked={draft.includes(permission.id)}
          onChange={() => toggle(permission.id)} />)}
      </fieldset>)}
      {selected.role === 'OPERATOR' && <Button onClick={save} disabled={busy || !dirty}>권한 저장</Button>}
      {selected.role === 'OPERATOR' && <Button onClick={demote} disabled={busy}>USER로 강등</Button>}
      {dirty && <p>저장하지 않은 변경 사항이 있습니다.</p>}
      {['DEVELOPER','OPERATOR'].includes(selected.role)&&<Emp3AccessGrants key={selected.id} account={selected}/>}
    </div>}
  </section>;
}
export default AccountPermissions;
