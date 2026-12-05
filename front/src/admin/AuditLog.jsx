import React, { useState, useEffect, useRef } from 'react';
import { Alert, Button, Form, Table } from 'react-bootstrap';
import { getAuditEntries } from '../api/auditApi.js';

export default function AuditLog() {
  const [filters, setFilters] = useState({ start:'', end:'', domain:'', action:'', result:'', actor:'' });
  const [query,setQuery] = useState({page:0,size:25});
  const [data,setData] = useState({rows:[],total:0});
  const [busy,setBusy] = useState(false), [error,setError] = useState('');
  const revision=useRef(0);
  useEffect(()=>{
    const current=++revision.current, controller=new AbortController();
    setBusy(true);setError('');
    getAuditEntries(query,controller.signal).then(response=>{if(current===revision.current)setData(response.data);})
      .catch(()=>{if(current===revision.current&&!controller.signal.aborted)setError('감사 기록을 불러오지 못했습니다.');})
      .finally(()=>{if(current===revision.current)setBusy(false);});
    return()=>{revision.current++;controller.abort();};
  },[query]);
  const search=event=>{
    event.preventDefault();
    if(filters.start&&filters.end&&filters.start>filters.end){setError('시작일은 종료일보다 늦을 수 없습니다.');return;}
    if(filters.actor&&!/^[1-9]\d*$/.test(filters.actor)){setError('사용자 ID는 양의 정수입니다.');return;}
    setQuery({...Object.fromEntries(Object.entries(filters).filter(([,v])=>v!=='')),page:0,size:25});
  };
  return <section aria-label="감사 로그"><h3>감사 로그</h3>
    <p>UTC 기준 조회 · V2 기록만 표시합니다. 감사 저장 장애 시 기록이 누락될 수 있습니다.</p>
    <Form onSubmit={search}>
      {['start','end','actor'].map(name=><Form.Group key={name}><Form.Label htmlFor={`audit-${name}`}>{{start:'시작일 (UTC)',end:'종료일 (UTC)',actor:'사용자 ID'}[name]}</Form.Label>
        <Form.Control id={`audit-${name}`} type={name==='actor'?'text':'date'} value={filters[name]} onChange={e=>setFilters({...filters,[name]:e.target.value})}/></Form.Group>)}
      {[['domain','업무',['AUTH','ACCOUNT','DEPT','EMP','EMP2','SECURITY']],['action','행위',['LOGIN','LOGOUT','REGISTER','APPROVE','PERMISSIONS','USER_READS','PROMOTE','DEMOTE','CREATE','UPDATE','DELETE','CSV_IMPORT','ACCESS']],['result','결과',['SUCCESS','FAILURE','DENIED']]].map(([name,label,values])=><Form.Group key={name}>
        <Form.Label htmlFor={`audit-${name}`}>{label}</Form.Label><Form.Select id={`audit-${name}`} value={filters[name]} onChange={e=>setFilters({...filters,[name]:e.target.value})}><option value="">전체</option>{values.map(v=><option key={v}>{v}</option>)}</Form.Select></Form.Group>)}
      <Button type="submit" disabled={busy}>감사 조회</Button>
    </Form>
    {error&&<Alert role="alert" variant="danger">{error}</Alert>}{busy&&<p role="status">감사 조회 중...</p>}
    <Table responsive><thead><tr>{['시각 (UTC)','사용자 ID','업무','행위','대상 ID','결과','사유','요약'].map(v=><th key={v}>{v}</th>)}</tr></thead><tbody>
      {data.rows.map(row=><tr key={row.id}>{[row.occurredAt,row.actorId??'익명',row.domain,row.action,row.targetId??'',row.result,row.reason,row.summary??''].map((v,i)=><td key={i}>{v}</td>)}</tr>)}
      {!data.rows.length&&<tr><td colSpan={8}>감사 기록이 없습니다.</td></tr>}
    </tbody></Table>
    <Button disabled={busy||query.page===0} onClick={()=>setQuery({...query,page:query.page-1})}>이전 감사</Button>
    <span> {query.page+1}쪽 · {data.total}건 </span>
    <Button disabled={busy||(query.page+1)*query.size>=data.total} onClick={()=>setQuery({...query,page:query.page+1})}>다음 감사</Button>
  </section>;
}
