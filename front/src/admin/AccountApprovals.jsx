import React, { useState, useEffect, useRef } from 'react';
import { Alert, Button, Table } from 'react-bootstrap';
import { getPendingAccounts, approveAccount } from '../api/registrationApi.js';

export default function AccountApprovals({ onApproved }) {
  const [accounts, setAccounts] = useState([]);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(null);
  const [error, setError] = useState('');
  const [message, setMessage] = useState('');
  const active = useRef(true);
  const pending = useRef(false);
  const revision = useRef(0);
  const refresh = async () => {
    const current = ++revision.current;
    setLoading(true); setError('');
    try { const {data} = await getPendingAccounts(); if (active.current && current === revision.current) setAccounts(data); return true; }
    catch (failure) { if (active.current && current === revision.current) setError(failure?.response?.data?.message || '승인 대기 목록을 불러오지 못했습니다.'); return false; }
    finally { if (active.current && current === revision.current) setLoading(false); }
  };
  useEffect(() => {
    active.current = true; refresh();
    const changed=()=>refresh();
    window.addEventListener('erp-approvals-changed',changed);
    return () => { active.current = false; revision.current++; window.removeEventListener('erp-approvals-changed',changed); };
  }, []);
  const approve = async id => {
    if (pending.current) return;
    pending.current = true; setBusy(id); setError(''); setMessage('');
    let committed = false;
    try {
      await approveAccount(id); committed = true;
      const [refreshed] = await Promise.all([refresh(), onApproved()]);
      if (!refreshed) throw new Error('목록 재조회 실패');
      if (active.current) setMessage('승인했습니다. 해당 사용자는 USER로 로그인할 수 있습니다.');
    } catch {
      if (active.current) setError(committed ? '승인은 완료됐지만 목록 갱신에 실패했습니다. 다시 조회하세요.' : '승인에 실패했습니다. 계정 상태를 다시 확인하세요.');
    } finally { pending.current = false; if (active.current) setBusy(null); }
  };
  return <section>
    <h3>회원 승인 대기 {!loading && !error && <span aria-live="polite">({accounts.length}건)</span>}</h3>
    <p>신규 회원가입으로 등록된 비활성 USER만 표시합니다. 기존 비활성 계정은 승인 대상이 아닙니다.</p>
    {error && <Alert role="alert" variant="danger">{error}</Alert>}
    {message && <Alert role="status" variant="success">{message}</Alert>}
    <Button disabled={busy !== null || loading} onClick={refresh}>승인 목록 새로고침</Button>
    {loading ? <p role="status">승인 목록 확인 중...</p> : <Table bordered responsive><thead><tr><th>USERNAME</th><th>ROLE</th><th>ENABLED</th><th>상태</th><th>승인</th></tr></thead>
      <tbody>{accounts.map(account => <tr key={account.id}><td>{account.username}</td><td>{account.role}</td><td>{account.enabled ? '1' : '0'}</td><td>승인 대기</td>
        <td><Button disabled={busy !== null || account.role !== 'USER' || account.enabled || !account.pending} onClick={() => approve(account.id)}>승인</Button></td></tr>)}</tbody></Table>}
    {!loading && !error && accounts.length === 0 && <p>승인 대기 계정이 없습니다.</p>}
  </section>;
}
