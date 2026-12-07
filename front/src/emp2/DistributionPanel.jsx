import Explanation from '../common/Explanation.jsx';
import React, { useState, useEffect, useRef } from 'react';
import { Alert, Button, Form, Table } from 'react-bootstrap';
import { getDistribution } from '../api/analyticsApi.js';
import { validDate, errorMessage } from '../validation.js';

export default function DistributionPanel({ disabled=false }={}) {
  const [form,setForm]=useState({start:'',end:'',bucketWidth:'100000000'});
  const [data,setData]=useState(null),[busy,setBusy]=useState(false),[error,setError]=useState('');
  const request=useRef(),revision=useRef(0);
  useEffect(()=>{
    if(disabled){revision.current++;request.current?.abort();setBusy(false);}
    return()=>{revision.current++;request.current?.abort();};
  },[disabled]);
  const search=async event=>{
    event.preventDefault();if(disabled||busy)return;
    if((form.start&&!validDate(form.start))||(form.end&&!validDate(form.end))||(form.start&&form.end&&form.start>form.end)){
      setError('분석 기간을 올바르게 입력하세요.');return;
    }
    if(!/^\d+$/.test(form.bucketWidth)||Number(form.bucketWidth)<10000000||Number(form.bucketWidth)>1000000000){setError('구간 너비는 10,000,000~1,000,000,000 정수입니다.');return;}
    request.current?.abort();const controller=new AbortController();request.current=controller;const current=++revision.current;
    setBusy(true);setError('');setData(null);
    try{
      const response=await getDistribution({...Object.fromEntries(Object.entries(form).filter(([,v])=>v!=='')),bucketWidth:Number(form.bucketWidth)},controller.signal);
      if(current===revision.current&&!controller.signal.aborted)setData(response.data);
    }catch(failure){if(current===revision.current&&!controller.signal.aborted)setError(errorMessage(failure));}
    finally{if(current===revision.current)setBusy(false);}
  };
  return <section aria-label="점수 분포 분석"><h3><Explanation label="점수 구간 분포"><p>현재 기간의 점수 값만 내부 분석기로 전달합니다. 기존 합계·평균 통계는 그대로 유지합니다.</p></Explanation></h3>
    <p>현재 기간의 점수 값만 내부 분석기로 전달합니다.</p>
    <Form onSubmit={search}><fieldset disabled={disabled||busy}>
      {['start','end','bucketWidth'].map(name=><Form.Group key={name}><Form.Label htmlFor={`distribution-${name}`}>{{start:'분포 시작일',end:'분포 종료일',bucketWidth:'구간 너비'}[name]}</Form.Label>
        <Form.Control id={`distribution-${name}`} type={name==='bucketWidth'?'text':'date'} value={form[name]} onChange={e=>setForm({...form,[name]:e.target.value})}/></Form.Group>)}
      <Button type="submit">분포 분석</Button></fieldset></Form>
    {busy&&<p role="status">분석 중...</p>}{error&&<Alert variant="danger" role="alert">{error}</Alert>}
    {data&&<><p>분석 점수 {data.distribution.validCount}건 · 점수 없음 제외 {data.excludedCount}건</p>
      {data.distribution.validCount===0&&<p>분석할 점수가 없습니다.</p>}
      <Table responsive><thead><tr><th>점수 구간</th><th>건수</th></tr></thead><tbody>{data.distribution.buckets.map(row=><tr key={row.lower}>
        <td>{row.lower.toLocaleString()} 이상 · {row.upper.toLocaleString()} {row.upperInclusive?'이하':'미만'}</td><td>{row.count}</td>
      </tr>)}</tbody></Table></>}
  </section>;
}
