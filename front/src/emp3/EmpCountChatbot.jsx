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
   <header className="emp-count-heading"><h2>EMP3 직원 조회 대화</h2><Button variant="outline-secondary" disabled={view.resetting} onClick={start}>새 대화</Button></header>
   <p>직원 정보·직원 수·부서 목록을 조회할 수 있습니다. 직원 수는 단일 조직·단일 기준일의 직접 주 소속 인원을 기준으로 합니다. 부서 목록은 허용된 조직 또는 선택한 조직을 표시하며 하위 조직을 자동 포함하지 않습니다. 필요한 확인에는 아래 입력란으로 답하세요. 조회는 현재 권한과 필수 감사를 통과해야 합니다.</p>
   <p>데이터셋: {dataset} · 기준일: {asOf}</p>
   {view.error&&<Alert variant="danger" role="alert">{view.error} <a href="/login">로그인 화면</a></Alert>}
   <div className="emp-count-history" ref={history} role="log" aria-label="대화 이력" aria-live="polite">
    {!view.messages.length&&<p>예: {asOf} 기준 [허용된 조직명] 직원 수를 알려줘.</p>}
    {view.messages.map((message,index)=><article key={index} className={`emp-count-message ${message.role}`}><strong>{message.role==='user'?'질문':'안내'}</strong><p>{message.text}</p>
   {message.result?.status==='EMPLOYEE_LIST_RESULT'&&<section className="emp-count-result" aria-label="직원 선택"><h3>직원 목록</h3><p>{message.result.asOf} 기준 · {message.result.employees.length}명 · 직접 주 소속</p>{!message.result.employees.length&&<p>자료 없음</p>}<ul>{message.result.employees.map(e=><li key={e.id}><Button variant="link" disabled={view.busy||view.needsReset||index!==view.messages.length-1} onClick={()=>client.current?.send({dataset,asOf,message:`${e.code} 직원 선택`,employeeId:e.id})}>{e.name} · {e.code} · {e.organization}</Button></li>)}</ul></section>}
   {message.result?.status==='EMP3_ANALYSIS_RESULT'&&<AnalysisResult analysis={message.result.analysis}/>}
   {message.result?.status==='EMPLOYEE_REPORT_RESULT'&&<EmployeeReport report={message.result.report}/>}
   {message.result?.status==='COUNT_RESULT' &&<article className="emp-count-result" aria-label="직원 수 결과"><h3>{message.result.organization}</h3><p className="emp-count-number">{message.result.headcount}명</p><dl><dt>기준일</dt><dd>{message.result.asOf}</dd><dt>인원 정의</dt><dd>{message.result.countBasis}</dd><dt>자료 구분</dt><dd>{message.result.synthetic?'합성 자료':'서버 응답: 합성 자료 아님'}</dd></dl></article>}
   {message.result?.status==='DEPT_LIST_RESULT'&&<article className="emp-count-result" aria-label="부서 목록 결과">
    <h3>부서 목록</h3>
    <p>기준일: {message.result.asOf}</p>
    <p>조회 범위: {message.result.organizationScope==='AUTHORIZED'?'조회 권한이 있는 조직':'선택한 조직'}</p>
    <p>하위 조직 자동 포함: 아니요</p>
    <p>조회 상태: {message.result.complete?'완료':'일부 결과'}</p>
    {message.result.organizations.length===0
     ?<p>조회된 부서가 없습니다.</p>
     :<ul>{message.result.organizations.map(org=><li key={org.id}>{org.name} ({org.id})</li>)}</ul>}
   </article>}
    </article>)}
   </div>
   {Number.isInteger(view.budget)&&<p>확인 질문 {view.budget} / {view.maxBudget}회</p>}
   {view.busy&&<p role="status">처리 중입니다…</p>}
   <Form onSubmit={submit}><Form.Label htmlFor="emp-count-input">질문 또는 확인 응답</Form.Label><Form.Control as="textarea" id="emp-count-input" rows={3} maxLength={1000} value={input} disabled={view.busy||view.needsReset} onChange={event=>setInput(event.target.value)}/><Button type="submit" disabled={view.busy||view.needsReset||!input.trim()}>전송</Button></Form>
  </div>}
 </section>;
}

const shown=value=>value===null||value===undefined||value===''?'자료 없음':String(value);
const sourceLabel=value=>({OBSERVED:'실제값',OBSERVED_ZERO:'실제값 0',ESTIMATED:'추정값',MISSING:'자료 없음',actual:'실제값',estimated:'추정값',default:'기본값',missing:'자료 없음',DRAFT:'초안',REVIEW:'확정 검토 대기',FINALIZED:'확정',RELEASED:'공개',TEMPORARY:'임시 계산',FINAL:'확정 평가',DIRECT:'직접',INDIRECT:'간접',STRATEGIC:'전략'}[value]??shown(value));
function EmployeeReport({report:r}){
 const e=r.employee,c=r.contribution??{},economic=c.economics??{};
 return <section className="emp-count-result" aria-label="직원 종합 보고"><h3>{e.name} 직원 종합 보고</h3>
  <p>기준일 {r.asOf} · {r.synthetic?'합성 자료 · 연구용':'EMP3 자료'} · 평가·성과 기간 {r.start} 이상 ~ {r.end} 미만</p>
  <dl>{[['직원 코드',e.code],['소속',e.organization],['직급',e.grade],['직책·경로',e.position],['재직 상태',e.employmentState]].map(([label,v])=><div key={label}><dt>{label}</dt><dd>{shown(v)}</dd></div>)}</dl>
  <h4>평가·성과·자료 품질</h4>{!r.permissions.APPRAISAL_READ?<p>평가 조회 권한 없음</p>:!r.evaluations.length?<p>평가 자료 없음</p>:r.evaluations.map((p,i)=><section key={i}>{p.restricted?<p>민감 평가 항목 조회 권한 없음 · {sourceLabel(p.workflowState)}</p>:<>
   <p>모델 {p.modelDefinition?.CODE} v{p.modelDefinition?.VERSION} · {p.periodStart} ~ {p.periodEnd} · {sourceLabel(p.workflowState)} · 임시 계산</p>
   <p>임시 점수 {shown(p.calculation?.provisionalScore)} · 적격 점수 {shown(p.calculation?.score)} (확정 평가와 구분)</p>
   <p>가중치 기준 실제값 비중 {shown(p.calculation?.actualShare)} / 기본값 {shown(p.calculation?.defaultShare)} / 추정값 {shown(p.calculation?.estimatedShare)} / 누락 {shown(p.calculation?.missingShare)}</p>
   <div className="table-responsive"><table className="table"><thead><tr><th>평가 항목</th><th>목표</th><th>실적</th><th>적용 점수·달성률</th><th>자료 구분</th></tr></thead><tbody>{p.inputs?.map((item,j)=>{const trace=p.calculation?.trace?.find(t=>t.metric===item.metric);return <tr key={j}><td>{p.metricDefinitions?.find(m=>m.CODE===item.metric)?.NAME??item.metric}</td><td>{shown(item.target)}</td><td>{shown(item.actual)}</td><td>{shown(trace?.applied)}</td><td>{sourceLabel(item.state)} · {sourceLabel(trace?.provenance)}</td></tr>;})}</tbody></table></div>
  </>}</section>)}
  {r.permissions.APPRAISAL_READ&&<section><h4>관측 성과 원천</h4>{!r.observations?.length?<p>성과 자료 없음</p>:<div className="table-responsive"><table className="table"><thead><tr><th>지표</th><th>기간</th><th>목표</th><th>실적</th><th>자료 구분</th></tr></thead><tbody>{r.observations.map((o,i)=><tr key={i}><td>{o.METRIC_ID}</td><td>{o.PERIOD_ID}</td><td>{shown(o.TARGET)}</td><td>{shown(o.ACTUAL)}</td><td>{sourceLabel(o.STATE)}</td></tr>)}</tbody></table></div>}</section>}
  {!!r.storedEvaluations?.length&&<section><h4>저장 평가</h4>{r.storedEvaluations.map((s,i)=><p key={i}>{sourceLabel(s.EVALUATION_STATE)} · {sourceLabel(s.APPRAISAL_STATE)} · 점수 {shown(s.SCORE)}</p>)}</section>}
  <h4>보수</h4>{!r.permissions.COMPENSATION_READ?<p>보수 조회 권한 없음</p>:!r.compensation.length?<p>보수 자료 없음</p>:r.compensation.map((s,i)=><p key={i}>{shown(s.AMOUNT)} {shown(s.CURRENCY)} · {shown(s.FREQUENCY)} · {sourceLabel(s.STATE)} · {s.VALID_FROM} ~ {s.VALID_TO??'계속'} · 계약액 (발생액과 구분)</p>)}
  <h4>기여도·보수 대비 효율</h4>{!r.economicAvailable?<p>자료 없음 또는 해당 직원·기간의 평가·보수·원가 조회 권한 부족</p>:<>
   <p>완결 월 기간 {economic.start} ~ {economic.end} · {economic.currency} · 원가 완전성 {economic.costComplete?'충족':'자료 부족'}</p>
   <p>직접 기여 {shown(economic.contributions?.DIRECT)} / 간접 기여 {shown(economic.contributions?.INDIRECT)} / 전략 기여 {shown(economic.contributions?.STRATEGIC)}</p>
   <p>발생 급여 {shown(economic.salaryAccrual)} · 총인건비 {shown(economic.totalCost)} · 연봉 발생액 대비 효율 {shown(economic.economics?.salaryEfficiency)}배 · 총원가 대비 {shown(economic.economics?.costEfficiency)}배</p>
   {c.trace?.map((t,i)=><p key={i}>{sourceLabel(t.kind)} 기여 · 승인 성과 {shown(t.outcomeValue)} × 배분율 {shown(t.share)} → 귀속 {shown(t.allocated)} {t.currency} · {t.formula}</p>)}
   {!c.trace?.length&&<p>승인 기여 원천 자료 없음</p>}
  </>}
  <p>추정·기본값은 실제 관측과 다릅니다. 임시 계산은 확정 평가가 아니며, 자료 없음은 0이 아닙니다.</p>
 </section>;
}

function AnalysisResult({analysis:a}){
 return <section className="emp-count-result" aria-label="평가 통계·추세 결과"><h3>평가 통계·추세</h3>
  <p>기준일 {a.asOf} · 조회 범위 {a.start} 이상 ~ {a.end} 미만 · {a.employee?`직원 ${a.employee}`:`조직 ${a.organization}`}</p>
  <p>{a.selectionBasis}</p><p>연구용 임시 재계산과 기술통계입니다. 저장된 확정 평가를 대체하지 않습니다.</p>
  {!a.frames.length&&<p>해당 범위의 평가 자료 없음</p>}
  {a.frames.map(f=><section key={f.period}><h4>{f.start} ~ {f.end} · {f.period}</h4><p>{f.basis}</p>
   {a.employee?<div className="table-responsive"><table className="table"><thead><tr><th>모델·버전</th><th>업무 상태</th><th>임시 점수</th><th>실제/기본/추정/누락 비중</th></tr></thead><tbody>{f.rows.map((r,i)=>{const p=r.preview,c=p?.calculation;return <tr key={i}><td>{p?.modelDefinition?.CODE??r.model} v{p?.modelDefinition?.VERSION??'자료 없음'}</td><td>{sourceLabel(r.workflowState)}</td><td>{shown(c?.provisionalScore)}</td><td>{shown(c?.actualShare)} / {shown(c?.defaultShare)} / {shown(c?.estimatedShare)} / {shown(c?.missingShare)}</td></tr>;})}</tbody></table>{!f.rows.length&&<p>동일 기간 평가 자료 없음</p>}</div>
   :<div className="table-responsive"><table className="table"><thead><tr><th>조직</th><th>모델</th><th>평가/점수 존재</th><th>임시 평균</th></tr></thead><tbody>{f.groups.map((g,i)=><tr key={i}><td>{g.organization??g.organizationId}</td><td>{g.model}</td><td>{shown(g.count)} / {shown(g.scoredCount)}</td><td>{shown(g.mean)}</td></tr>)}</tbody></table>{!f.groups.length&&<p>해당 조직의 평가 자료 없음</p>}</div>}
  </section>)}
 </section>;
}
