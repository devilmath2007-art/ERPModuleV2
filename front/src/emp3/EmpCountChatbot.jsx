import {useEffect,useRef,useState} from 'react';
import {Alert,Button,Form} from 'react-bootstrap';
import * as api from '../api/empCountApi.js';
import {createConversation,initialConversation} from './countConversation.js';
import './countChatbot.css';

export default function EmpCountChatbot({dataset,asOf}){
 const [open,setOpen]=useState(false),[input,setInput]=useState(''),[view,setView]=useState(initialConversation);
 const client=useRef(null),history=useRef(null);
 useEffect(()=>{
  const conversation=createConversation(api,setView);client.current=conversation;
  const invalidate=()=>{conversation.invalidate();setInput('');};
  for(const event of ['erp-emp3-invalidated','erp-auth-changed','pagehide'])window.addEventListener(event,invalidate);
  return()=>{conversation.dispose();for(const event of ['erp-emp3-invalidated','erp-auth-changed','pagehide'])window.removeEventListener(event,invalidate);};
 },[dataset,asOf]);
 useEffect(()=>{history.current?.scrollTo?.({top:history.current.scrollHeight,behavior:'smooth'});},[view.messages,view.busy]);
 const start=()=>{setInput('');return client.current?.reset();};
 const submit=async event=>{event.preventDefault();const message=input.trim();if(!message||view.busy||view.needsReset)return;if(await client.current?.send({dataset,asOf,message}))setInput('');};
 return <section className="emp-count-chat" aria-label="EMP3 직원 수 챗봇">
  <Button variant="outline-primary" aria-expanded={open} aria-controls="emp-count-dialogue" onClick={()=>{if(open){client.current?.invalidate();setOpen(false);}else{setOpen(true);start();}}}>{open?'챗봇 닫기':'ERP 챗봇 열기'}</Button>
  {open&&<div id="emp-count-dialogue" className="emp-count-panel">
   <header className="emp-count-heading"><h2>EMP3 직원 수·부서 목록 대화</h2><Button variant="outline-secondary" disabled={view.resetting} onClick={start}>새 대화</Button></header>
   <p>직원 수와 부서 목록을 조회할 수 있습니다. 직원 수는 단일 조직·단일 기준일의 직접 주 소속 인원을 기준으로 합니다. 부서 목록은 허용된 조직 또는 선택한 조직을 표시하며 하위 조직을 자동 포함하지 않습니다. 필요한 확인에는 아래 입력란으로 답하세요. 조회는 현재 권한과 필수 감사를 통과해야 합니다.</p>
   <p>데이터셋: {dataset} · 기준일: {asOf}</p>
   {view.error&&<Alert variant="danger" role="alert">{view.error} <a href="/login">로그인 화면</a></Alert>}
   <div className="emp-count-history" ref={history} role="log" aria-label="대화 이력" aria-live="polite">
    {!view.messages.length&&<p>예: {asOf} 기준 [허용된 조직명] 직원 수를 알려줘.</p>}
    {view.messages.map((message,index)=><article key={index} className={`emp-count-message ${message.role}`}><strong>{message.role==='user'?'질문':'안내'}</strong><p>{message.text}</p></article>)}
   </div>
   {view.result?.status==='COUNT_RESULT'&&<article className="emp-count-result" aria-label="직원 수 결과"><h3>{view.result.organization}</h3><p className="emp-count-number">{view.result.headcount}명</p><dl><dt>기준일</dt><dd>{view.result.asOf}</dd><dt>인원 정의</dt><dd>{view.result.countBasis}</dd><dt>자료 구분</dt><dd>{view.result.synthetic?'합성 자료':'서버 응답: 합성 자료 아님'}</dd></dl></article>}
   {view.result?.status==='DEPT_LIST_RESULT'&&<article className="emp-count-result" aria-label="부서 목록 결과">
    <h3>부서 목록</h3>
    <p>기준일: {view.result.asOf}</p>
    <p>조회 범위: {view.result.organizationScope==='AUTHORIZED'?'조회 권한이 있는 조직':'선택한 조직'}</p>
    <p>하위 조직 자동 포함: 아니요</p>
    <p>조회 상태: {view.result.complete?'완료':'일부 결과'}</p>
    {view.result.organizations.length===0
     ?<p>조회된 부서가 없습니다.</p>
     :<ul>{view.result.organizations.map(org=><li key={org.id}>{org.name} ({org.id})</li>)}</ul>}
   </article>}
   {Number.isInteger(view.budget)&&<p>확인 질문 {view.budget} / {view.maxBudget}회</p>}
   {view.busy&&<p role="status">처리 중입니다…</p>}
   <Form onSubmit={submit}><Form.Label htmlFor="emp-count-input">질문 또는 확인 응답</Form.Label><Form.Control as="textarea" id="emp-count-input" rows={3} maxLength={1000} value={input} disabled={view.busy||view.needsReset} onChange={event=>setInput(event.target.value)}/><Button type="submit" disabled={view.busy||view.needsReset||!input.trim()}>전송</Button></Form>
  </div>}
 </section>;
}
