import {useEffect,useRef,useState} from 'react';
import {Alert,Button,Form,ProgressBar,Modal} from 'react-bootstrap';
import Explanation from '../common/Explanation.jsx';
import * as api from '../api/empCountApi.js';
import {createConversation,initialConversation} from './countConversation.js';
import './countChatbot.css';

export default function EmpCountChatbot({dataset,asOf,standalone=false,authChecking=false}){
 const [open,setOpen]=useState(standalone),[input,setInput]=useState(''),[view,setView]=useState(initialConversation);
 const client=useRef(null),history=useRef(null),inputRef=useRef(null),focusPending=useRef(false);
 const initialReset=useRef(true),verification=useRef({checking:authChecking,waiters:new Set()});
 verification.current.checking=authChecking;
 useEffect(()=>{
  // Hold responses during revalidation. A hard invalidation aborts both transport and waiters.
  const verifiedResponse=async(promise,signal)=>{
   const response=await promise;
   if(signal.aborted)throw Error('Conversation cancelled');
   if(verification.current.checking)await new Promise((resolve,reject)=>{
    const cleanup=()=>{verification.current.waiters.delete(resume);signal.removeEventListener('abort',abort);};
    const resume=()=>{cleanup();resolve();},abort=()=>{cleanup();reject(Error('Conversation cancelled'));};
    verification.current.waiters.add(resume);signal.addEventListener('abort',abort,{once:true});
    if(signal.aborted)abort();
   });
   if(signal.aborted)throw Error('Conversation cancelled');
   return response;
  };
  const conversation=createConversation({reset:signal=>verifiedResponse(api.reset(signal),signal),
   turn:(body,signal)=>verifiedResponse(api.turn(body,signal),signal)},setView);client.current=conversation;
  initialReset.current=true;
  const invalidate=()=>{initialReset.current=false;focusPending.current=false;conversation.invalidate();setInput('');};
  for(const event of ['erp-emp3-invalidated','erp-auth-changed','pagehide'])window.addEventListener(event,invalidate);
  return()=>{conversation.dispose();for(const event of ['erp-emp3-invalidated','erp-auth-changed','pagehide'])window.removeEventListener(event,invalidate);};
 },[dataset,asOf,standalone]);
 useEffect(()=>{
  if(authChecking)return;
  for(const resume of [...verification.current.waiters])resume();
  if(standalone&&initialReset.current){initialReset.current=false;focusPending.current=true;void client.current?.reset();}
 },[authChecking,dataset,asOf,standalone]);
 useEffect(()=>{
  if(focusPending.current&&open&&!view.busy&&!view.needsReset&&!authChecking){inputRef.current?.focus();focusPending.current=false;}
 },[open,view.busy,view.needsReset,authChecking]);
 useEffect(()=>{
  const log=history.current,last=log?.lastElementChild;
  const result=view.messages.at(-1)?.result;
  if((result?.analysis?.performance||['DEPT_COUNT_RESULT','DEPT_SALARY_RESULT'].includes(result?.status))&&last){
   log.scrollTo?.({top:log.scrollTop+last.getBoundingClientRect().top-log.getBoundingClientRect().top,behavior:'smooth'});
   if(!standalone)log.scrollIntoView?.({block:'start',behavior:'smooth'});
  }else log?.scrollTo?.({top:log.scrollHeight,behavior:'smooth'});
 },[view.messages,view.busy,standalone]);
 useEffect(()=>{if(open&&!standalone)history.current?.closest('.emp-count-panel')?.scrollIntoView?.({block:'end',behavior:'smooth'});},[open,standalone]);
 const start=()=>{if(authChecking)return false;setInput('');focusPending.current=true;return client.current?.reset();};
 const submit=async event=>{event.preventDefault();const message=input.trim();if(!message||view.busy||view.needsReset||authChecking)return;if(await client.current?.send({dataset,asOf,message}))setInput('');};
 return <section className={`emp-count-chat${standalone?' emp-count-standalone':''}`} aria-label="EMP3 직원 수 챗봇">
  {!standalone&&<Button variant="outline-primary" aria-expanded={open} aria-controls="emp-count-dialogue" onClick={()=>{if(open){client.current?.invalidate();setOpen(false);}else{setOpen(true);start();}}}>{open?'챗봇 닫기':'ERP 챗봇 열기'}</Button>}
  {open&&<div id="emp-count-dialogue" className="emp-count-panel">
   <header className="emp-count-heading"><h2>EMP3 분석 대화</h2><div className="emp-count-actions"><Explanation label="도움말"><p>직원 정보·직원 수·부서 목록을 조회할 수 있습니다. 직원 수는 단일 조직·단일 기준일의 직접 주 소속 인원을 기준으로 합니다. 부서 목록은 허용된 조직 또는 선택한 조직을 표시하며 하위 조직을 자동 포함하지 않습니다. 필요한 확인에는 아래 입력란으로 답하세요. 조회는 현재 권한과 필수 감사를 통과해야 합니다.</p><p>성과 그래프와 표를 클릭하면 동일한 조회 결과를 크게 볼 수 있습니다. 실제 매출과 합성 성과, 확정 평가와 임시 계산을 구분하세요.</p></Explanation><Button variant="outline-secondary" disabled={view.resetting||authChecking} onClick={start}>새 대화</Button></div></header>
   <p className="emp-count-context">기준일 {asOf} · {dataset}</p>
   {view.error&&<Alert variant="danger" role="alert">{view.error} <a href="/login">로그인 화면</a>{view.needsReset&&<Button variant="outline-secondary" disabled={view.resetting||authChecking} onClick={start}>초기화 다시 시도</Button>}</Alert>}
   <div className="emp-count-history" ref={history} role="log" aria-label="대화 이력" aria-live="polite">
    {!view.messages.length&&<p>예: {asOf} 기준 [허용된 조직명] 직원 수를 알려줘.</p>}
    {view.messages.map((message,index)=><article key={index} className={`emp-count-message ${message.role}`}><strong>{message.role==='user'?'질문':'안내'}</strong><p className="emp-count-message-text">{message.text}</p>
   {message.result?.status==='EMPLOYEE_LIST_RESULT'&&<section className="emp-count-result" aria-label="직원 선택"><h3>직원 목록</h3><p>{message.result.asOf} 기준 · {message.result.employees.length}명 · 직접 주 소속</p>{!message.result.employees.length&&<p>자료 없음</p>}<ul>{message.result.employees.map(e=><li key={e.id}><Button variant="link" disabled={view.busy||view.needsReset||authChecking||index!==view.messages.length-1} onClick={()=>client.current?.send({dataset,asOf,message:`${e.code} 직원 선택`,employeeId:e.id})}>{e.name} · {e.code} · {e.organization}</Button></li>)}</ul></section>}
   {message.result?.status==='EMP3_ANALYSIS_RESULT'&&<AnalysisResult analysis={message.result.analysis}/>}
   {message.result?.status==='EMPLOYEE_REPORT_RESULT'&&<EmployeeReport report={message.result.report}/>}
   {message.result?.status==='COUNT_RESULT' &&<article className="emp-count-result" aria-label="직원 수 결과"><h3>{message.result.organization}</h3><p className="emp-count-number">{message.result.headcount}명</p><dl><dt>기준일</dt><dd>{message.result.asOf}</dd><dt>인원 정의</dt><dd>{message.result.countBasis}</dd><dt>자료 구분</dt><dd>{message.result.synthetic?'합성 자료':'서버 응답: 합성 자료 아님'}</dd></dl></article>}
   {message.result?.status==='DEPT_SALARY_RESULT'&&<article className="emp-count-result" aria-label="부서별 평균 계약 기본연봉 결과">
    <h3>부서별 평균 계약 기본연봉</h3><p>기준일 {message.result.asOf} · 원(KRW) · 하위 팀 포함 · 현재 인사·보수 조회 권한 범위</p>
    <p>{message.result.salaryBasis} · {message.result.synthetic?'합성 자료':'EMP3 자료'}</p>
    <DepartmentComparisonChart result={message.result}/>
    <div className="table-responsive"><table className="table"><thead><tr><th>부서</th><th>평균 계약 기본연봉</th><th>산정인원</th><th>제외인원</th></tr></thead><tbody>{message.result.organizations.map(org=><tr key={org.id}><td>{org.name}</td><td>{org.average===null?'자료 없음':org.average.replace(/\B(?=(\d{3})+\.)/g,',')+'원'}</td><td>{org.included}명</td><td>{org.excluded}명</td></tr>)}</tbody></table></div>
    <p>조회 범위 평균: {message.result.average===null?'자료 없음':message.result.average.replace(/\B(?=(\d{3})+\.)/g,',')+'원'} · 산정 {message.result.included}명 / 제외 {message.result.excluded}명</p>
    <p>제외인원은 보수 조회 권한이 확인된 직원 중 유효한 KNOWN 계약 자료가 없는 인원입니다. 권한 없는 직원은 집계하지 않습니다.</p>
    {message.result.ungrouped>0&&<p>허용된 상위 부서로 귀속할 수 없는 직원 {message.result.ungrouped}명은 평균에서 제외했습니다.</p>}
    {!message.result.organizations.length&&<p>현재 권한과 기준일에 해당하는 부서 자료가 없습니다.</p>}
   </article>}
   {message.result?.status==='DEPT_RANK_RESULT'&&<article className="emp-count-result" aria-label="부서 직원 수 순위 결과">
    <h3>{message.result.metric==='HEADCOUNT'?(message.result.operation==='MAX'?'직원 수가 가장 많은 부서':'직원 수가 가장 적은 부서'):(message.result.operation==='MAX'?'평균 계약 기본연봉이 가장 높은 부서':'평균 계약 기본연봉이 가장 낮은 부서')}</h3>
    <p>기준일 {message.result.asOf} · 현재 조회 권한 범위</p>
    <p>{message.result.metric==='HEADCOUNT'?message.result.countBasis:message.result.salaryBasis} · {message.result.synthetic?'합성 자료':'EMP3 자료'}</p>
    {message.result.organizations.map(org=><p key={org.id}><strong>{org.name}</strong> — {message.result.metric==='HEADCOUNT'?org.headcount+'명':Number(org.average).toLocaleString('ko-KR')+'원'}</p>)}
    {!message.result.organizations.length&&<p>현재 조회 가능한 부서가 없습니다.</p>}
   </article>}
   {message.result?.status==='DEPT_COUNT_RESULT'&&<article className="emp-count-result" aria-label="부서별 직원 수 결과">
    <h3>부서별 직원 수</h3><p>기준일 {message.result.asOf} · 현재 조회 권한 범위의 부서만 표시</p>
    <p>{message.result.countBasis} · {message.result.synthetic?'합성 자료':'EMP3 자료'}</p>
    <DepartmentComparisonChart result={message.result}/>
    <div className="table-responsive"><table className="table"><thead><tr><th>부서</th><th>직접 주 소속 직원 수</th></tr></thead><tbody>{message.result.organizations.map(org=><tr key={org.id}><td>{org.name}</td><td>{org.headcount}명</td></tr>)}</tbody></table></div>
    {!message.result.organizations.length&&<p>현재 권한과 기준일에 해당하는 부서 자료가 없습니다.</p>}
   </article>}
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
   <Form onSubmit={submit}><Form.Label htmlFor="emp-count-input">질문 또는 확인 응답</Form.Label><Form.Control as="textarea" id="emp-count-input" ref={inputRef} rows={2} maxLength={1000} value={input} disabled={view.busy||view.needsReset||authChecking} onChange={event=>setInput(event.target.value)} onKeyDown={event=>{if(event.key!=='Enter'||event.shiftKey||event.isComposing||event.nativeEvent?.isComposing||event.keyCode===229||event.nativeEvent?.keyCode===229)return;event.preventDefault();if(event.repeat||event.nativeEvent?.repeat||authChecking||view.busy||view.needsReset||!input.trim())return;event.currentTarget.form?.requestSubmit();}}/><Button type="submit" disabled={view.busy||view.needsReset||authChecking||!input.trim()}>전송</Button></Form>
  </div>}
 </section>;
}

const shown=value=>value===null||value===undefined||value===''?'자료 없음':String(value);
const sourceLabel=value=>({OBSERVED:'실제값',OBSERVED_ZERO:'실제값 0',ESTIMATED:'추정값',MISSING:'자료 없음',actual:'실제값',estimated:'추정값',default:'기본값',missing:'자료 없음',DRAFT:'초안',REVIEW:'확정 검토 대기',FINALIZED:'확정',RELEASED:'공개',TEMPORARY:'임시 계산',FINAL:'확정 평가',DIRECT:'직접',INDIRECT:'간접',STRATEGIC:'전략'}[value]??shown(value));
// Preferences contain only these fixed IDs; this component has no verified account ID.
const EMPLOYEE_CARD_IDS=Object.freeze(['profile','quality','observations','stored','compensation','economics']);
const EMPLOYEE_CARD_ORDER_KEY='emp3.employee-report.card-order.v1';
const EMPLOYEE_CARD_LABELS={profile:'직원 기본정보',quality:'평가·성과·자료 품질',observations:'관측 성과 원천',stored:'저장 평가',compensation:'보수',economics:'기여도·보수 대비 효율'};
function readEmployeeCardOrder(){
 try{
  const saved=JSON.parse(window.localStorage.getItem(EMPLOYEE_CARD_ORDER_KEY));
  if(Array.isArray(saved)&&saved.length===EMPLOYEE_CARD_IDS.length&&new Set(saved).size===EMPLOYEE_CARD_IDS.length&&saved.every(id=>EMPLOYEE_CARD_IDS.includes(id)))return saved;
 }catch{/* Unavailable storage or invalid JSON: keep the default layout. */}
 return [...EMPLOYEE_CARD_IDS];
}
function moveEmployeeCard(order,id,target){
 const from=order.indexOf(id),to=order.indexOf(target);
 if(from<0||to<0||from===to)return order;
 const next=[...order];next.splice(from,1);next.splice(to,0,id);return next;
}
function EmployeeReport({report:r}){
 const e=r.employee,c=r.contribution??{},economic=c.economics??{};
 const [order,setOrder]=useState(readEmployeeCardOrder),dragged=useRef(null);
 const saveOrder=next=>{setOrder(next);try{window.localStorage.setItem(EMPLOYEE_CARD_ORDER_KEY,JSON.stringify(next));}catch{/* Reordering still works in memory. */}};
 const move=(id,target)=>{const next=moveEmployeeCard(order,id,target);if(next!==order)saveOrder(next);};
 const cards={
 profile:<ExpandableVisual label="직원 기본정보"><dl>{[['직원 코드',e.code],['소속',e.organization],['직급',e.grade],['직책·경로',e.position],['재직 상태',e.employmentState]].map(([label,v])=><div key={label}><dt>{label}</dt><dd>{shown(v)}</dd></div>)}</dl></ExpandableVisual>,
 quality:<ExpandableVisual label="평가·성과·자료 품질"><section><h4>평가·성과·자료 품질</h4>{!r.permissions.APPRAISAL_READ?<p>평가 조회 권한 없음</p>:!r.evaluations.length?<p>평가 자료 없음</p>:r.evaluations.map((p,i)=><section key={i}>{p.restricted?<p>민감 평가 항목 조회 권한 없음 · {sourceLabel(p.workflowState)}</p>:<>
   <p>모델 {p.modelDefinition?.CODE} v{p.modelDefinition?.VERSION} · {p.periodStart} ~ {p.periodEnd} · {sourceLabel(p.workflowState)} · 임시 계산</p>
   <p>임시 점수 {shown(p.calculation?.provisionalScore)} · 적격 점수 {shown(p.calculation?.score)} (확정 평가와 구분)</p>
   <p>가중치 기준 실제값 비중 {shown(p.calculation?.actualShare)} / 기본값 {shown(p.calculation?.defaultShare)} / 추정값 {shown(p.calculation?.estimatedShare)} / 누락 {shown(p.calculation?.missingShare)}</p>
   <div className="table-responsive"><table className="table"><thead><tr><th>평가 항목</th><th>목표</th><th>실적</th><th>적용 점수·달성률</th><th>자료 구분</th></tr></thead><tbody>{p.inputs?.map((item,j)=>{const trace=p.calculation?.trace?.find(t=>t.metric===item.metric);return <tr key={j}><td>{p.metricDefinitions?.find(m=>m.CODE===item.metric)?.NAME??item.metric}</td><td>{shown(item.target)}</td><td>{shown(item.actual)}</td><td>{shown(trace?.applied)}</td><td>{sourceLabel(item.state)} · {sourceLabel(trace?.provenance)}</td></tr>;})}</tbody></table></div>
  </>}</section>)}</section></ExpandableVisual>,
 observations:r.permissions.APPRAISAL_READ&&<ExpandableVisual label="관측 성과 원천"><section><h4>관측 성과 원천</h4>{!r.observations?.length?<p>성과 자료 없음</p>:<div className="table-responsive"><table className="table"><thead><tr><th>지표</th><th>기간</th><th>목표</th><th>실적</th><th>자료 구분</th></tr></thead><tbody>{r.observations.map((o,i)=><tr key={i}><td>{o.METRIC_ID}</td><td>{o.PERIOD_ID}</td><td>{shown(o.TARGET)}</td><td>{shown(o.ACTUAL)}</td><td>{sourceLabel(o.STATE)}</td></tr>)}</tbody></table></div>}</section></ExpandableVisual>,
 stored:r.permissions.APPRAISAL_READ&&!!r.storedEvaluations?.length&&<ExpandableVisual label="저장 평가"><section><h4>저장 평가</h4>{r.storedEvaluations.map((s,i)=><p key={i}>{sourceLabel(s.EVALUATION_STATE)} · {sourceLabel(s.APPRAISAL_STATE)} · 점수 {shown(s.SCORE)}</p>)}</section></ExpandableVisual>,
 compensation:<ExpandableVisual label="보수"><section><h4>보수</h4>{!r.permissions.COMPENSATION_READ?<p>보수 조회 권한 없음</p>:!r.compensation.length?<p>보수 자료 없음</p>:r.compensation.map((s,i)=><p key={i}>{shown(s.AMOUNT)} {shown(s.CURRENCY)} · {shown(s.FREQUENCY)} · {sourceLabel(s.STATE)} · {s.VALID_FROM} ~ {s.VALID_TO??'계속'} · 계약액 (발생액과 구분)</p>)}</section></ExpandableVisual>,
 economics:<ExpandableVisual label="기여도·보수 대비 효율"><section><h4>기여도·보수 대비 효율</h4>{!r.economicAvailable?<p>자료 없음 또는 해당 직원·기간의 평가·보수·원가 조회 권한 부족</p>:<>
   <p>완결 월 기간 {economic.start} ~ {economic.end} · {economic.currency} · 원가 완전성 {economic.costComplete?'충족':'자료 부족'}</p>
   <p>직접 기여 {shown(economic.contributions?.DIRECT)} / 간접 기여 {shown(economic.contributions?.INDIRECT)} / 전략 기여 {shown(economic.contributions?.STRATEGIC)}</p>
   <p>발생 급여 {shown(economic.salaryAccrual)} · 총인건비 {shown(economic.totalCost)} · 연봉 발생액 대비 효율 {shown(economic.economics?.salaryEfficiency)}배 · 총원가 대비 {shown(economic.economics?.costEfficiency)}배</p>
   {c.trace?.map((t,i)=><p key={i}>{sourceLabel(t.kind)} 기여 · 승인 성과 {shown(t.outcomeValue)} × 배분율 {shown(t.share)} → 귀속 {shown(t.allocated)} {t.currency} · {t.formula}</p>)}
   {!c.trace?.length&&<p>승인 기여 원천 자료 없음</p>}
  </>}</section></ExpandableVisual>
 };
 const visible=order.filter(id=>Boolean(cards[id]));
 return <section className="emp-count-result" aria-label="직원 종합 보고"><h3>{e.name} 직원 종합 보고</h3>
  <p>기준일 {r.asOf} · {r.synthetic?'합성 자료 · 연구용':'EMP3 자료'} · 평가·성과 기간 {r.start} 이상 ~ {r.end} 미만</p>
  <div className="emp-card-order-toolbar"><span>카드 배치</span><button type="button" onClick={()=>saveOrder([...EMPLOYEE_CARD_IDS])}>기본 순서 복원</button></div>
  <div className="emp-result-grid" aria-label="직원 보고 카드">
   {visible.map((id,index)=><div key={id} className="emp-employee-card" data-employee-card={id}
    onDragOver={event=>{if(dragged.current){event.preventDefault();event.dataTransfer.dropEffect='move';}}}
    onDrop={event=>{event.preventDefault();event.stopPropagation();if(dragged.current)move(dragged.current,id);dragged.current=null;}}>
    <div className="emp-card-order-controls" role="group" aria-label={`${EMPLOYEE_CARD_LABELS[id]} 순서 변경`}>
     <button type="button" className="emp-card-drag-handle" draggable aria-label={`${EMPLOYEE_CARD_LABELS[id]} 드래그하여 이동`}
      onDragStart={event=>{event.stopPropagation();dragged.current=id;event.dataTransfer.effectAllowed='move';event.dataTransfer.setData('text/plain',id);}}
      onDragEnd={()=>{dragged.current=null;}}>이동 ↕</button>
     <button type="button" aria-label={`${EMPLOYEE_CARD_LABELS[id]} 위로 이동`} disabled={index===0} onClick={()=>move(id,visible[index-1])}>위 ↑</button>
     <button type="button" aria-label={`${EMPLOYEE_CARD_LABELS[id]} 아래로 이동`} disabled={index===visible.length-1} onClick={()=>move(id,visible[index+1])}>아래 ↓</button>
    </div>
    {cards[id]}
   </div>)}
  </div>
  <p>추정·기본값은 실제 관측과 다릅니다. 임시 계산은 확정 평가가 아니며, 자료 없음은 0이 아닙니다.</p>
 </section>;
}

function AnalysisResult({analysis:a}){
 if(a.performance)return <PerformanceResult analysis={a}/>;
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

function PerformanceResult({analysis:a}){
 const economics=a.economics;
 const series=performanceSeries(a),valid=series.filter(point=>point.valid),latest=valid.at(-1);
 const sameSeries=valid.length>0&&new Set(valid.map(point=>point.key)).size===1;
 const max=Math.max(1,...valid.flatMap(point=>[point.target,point.actual]));
 const organization=a.frames.flatMap(frame=>frame.groups).find(group=>group.organization)?.organization??a.organization;
 return <section className="emp-count-result" aria-label="부서 성과 분석 결과">
  <h3>{organization} 성과 분석</h3>
  <p>{a.organization} · 직접 소속 평가 · 임시 연구 보고서</p>
  <p>조회 기간 {a.start} 이상 ~ {a.end} 미만 · 기준일 {a.asOf}</p>
  <div className="emp-performance-cards" aria-label="핵심 성과 수치">
   <div><span>승인 업무 성과 가치 · 조회 기간 전체</span><strong>{economics?.complete?`${performanceNumber(economics.value)} ${economics.currency}`:'자료 부족'}</strong><small>하위 조직 포함 · 합성 성과는 실제 매출액이 아닙니다.</small></div>
   <div><span>최근 관측 기간 목표 · 직접 소속</span><strong>{latest?performanceNumber(latest.target):'자료 부족'}</strong><small>{latest?.label??'비교 가능한 관측값 없음'} · 부서 목표 달성</small></div>
   <div><span>최근 관측 기간 실적 · 직접 소속</span><strong>{latest?performanceNumber(latest.actual):'자료 부족'}</strong><small>{latest?.label??'비교 가능한 관측값 없음'} · 목표 대비 단위</small></div>
   <div><span>기존 산식 적용 점수</span><strong>{latest?.applied==null?'자료 부족':`${performanceNumber(latest.applied)}점`}</strong><small>단순 목표 달성률과 다를 수 있습니다.</small></div>
  </div>
  <div className="emp-performance-visuals emp-result-grid">
  <ExpandableVisual label="목표 대비 실적 그래프"><section className="emp-performance-chart" aria-label="목표 대비 실적 그래프">
   <h4>목표 대비 실적 · 부서 목표 달성</h4>
   <p>직접 소속 · 지표 13.1 · 목표 대비 단위 · 회색: 목표 / 청록: 실적</p>
   {sameSeries&&<div className="emp-performance-scale" aria-label={`공통 가로축 0 ~ ${max}`}><span>0</span><span>{performanceNumber(max)} · 목표 대비 단위</span></div>}
   {!sameSeries?<p>자료 부족 · 동일 지표·단위·모델 버전의 관측값이 필요합니다.</p>:series.map(point=><div className="emp-performance-period" key={point.period}>
    <strong>{point.label}</strong>
    {!point.valid?<p>자료 부족 · 결측·추정·중복 원천은 비교하지 않습니다.</p>:<>
     <div className="emp-performance-bar"><span>목표 {performanceNumber(point.target)}</span><ProgressBar variant="secondary" aria-label={`${point.label} 목표 ${point.target}`} now={point.target/max*100}/></div>
     <div className="emp-performance-bar"><span>실적 {performanceNumber(point.actual)}</span><ProgressBar variant="info" aria-label={`${point.label} 실적 ${point.actual}`} now={point.actual/max*100}/></div>
    </>}
   </div>)}
  </section></ExpandableVisual>
  <ExpandableVisual label="기간별 성과 추세 그래프"><section className="emp-performance-chart" aria-label="기간별 성과 추세 그래프">
   <h4>기간별 실적 추세 · 직접 소속</h4>
   {sameSeries&&valid.length>=2?<>
    <div className="emp-performance-trend"><svg viewBox="0 0 720 240" role="img" aria-label="부서 목표 달성의 관측 실적 추세">
     <line x1="60" y1="190" x2="680" y2="190" stroke="currentColor"/><line x1="60" y1="25" x2="60" y2="190" stroke="currentColor"/>
     <text x="10" y="32">{performanceNumber(max)}</text><text x="35" y="194">0</text>
     {series.map((point,i)=>{const x=80+i*580/Math.max(1,series.length-1),y=190-point.actual/max*150,previous=series[i-1];return <g key={point.period}>
      {point.valid&&previous?.valid&&<line x1={80+(i-1)*580/Math.max(1,series.length-1)} y1={190-previous.actual/max*150} x2={x} y2={y} stroke="var(--bs-info)" strokeWidth="3"/>}
      {point.valid&&<><circle cx={x} cy={y} r="5" fill="var(--bs-info)"/><text x={x} y={y-12} textAnchor="middle">{performanceNumber(point.actual)}</text></>}
      <text x={x} y="222" textAnchor="middle">{point.shortLabel}</text>
     </g>;})}
    </svg></div><p>같은 지표·단위·모델 버전의 관측 실적만 표시합니다. 누락 기간은 선으로 연결하지 않습니다.</p>
   </>:<p>자료 부족 · 비교 가능한 관측 기간이 두 개 이상 필요합니다.</p>}
  </section></ExpandableVisual>
     <ExpandableVisual label="분기별 목표·실적 표"><div className="table-responsive emp-performance-period-table"><table className="table table-sm"><thead><tr><th>기간</th><th>목표</th><th>실적</th><th>기존 적용 점수</th></tr></thead><tbody>{series.map(point=><tr key={point.period}><td>{point.shortLabel}</td><td>{point.valid?performanceNumber(point.target):'자료 부족'}</td><td>{point.valid?performanceNumber(point.actual):'자료 부족'}</td><td>{point.valid?performanceNumber(point.applied):'자료 부족'}</td></tr>)}</tbody></table></div></ExpandableVisual>
  </div>
  <section className="emp-performance-summary" aria-label="핵심 분석 요약"><h4>핵심 분석 요약</h4>
   {!latest?<p>목표·실적의 관측 자료가 부족하여 성과 방향을 판단할 수 없습니다.</p>:<p>{latest.label}의 부서 목표 달성 지표는 목표 {performanceNumber(latest.target)}, 실적 {performanceNumber(latest.actual)}로, 실적이 목표를 {latest.actual>latest.target?'상회했습니다':latest.actual<latest.target?'밑돌았습니다':'충족했습니다'}. {latest.applied!=null&&`기존 산식 적용 점수는 ${performanceNumber(latest.applied)}점입니다.`}</p>}
   <p>연간 성과 가치는 하위 조직 포함 금액이며, 위 그래프는 직접 소속 평가 지표입니다. 서로 합산하거나 같은 척도로 비교하지 않습니다. 연구용 임시 계산이며 확정 평가가 아닙니다.</p>
  </section>
  <details className="emp-performance-detail"><summary>원본 평가표·계산 근거·자료 출처 펼치기</summary>
  <p>{a.source}</p>
  {economics?.complete?<p>승인 업무 성과 가치 {shown(economics.value)} {shown(economics.currency)} · {economics.basis} · 합성 자료는 실제 매출액이 아닙니다.</p>:<p>{a.amountBasis}</p>}
  {!a.frames.length&&<p>해당 기간의 평가·목표·실적 자료 없음</p>}
  {a.frames.map(frame=><section key={frame.period}>
   <h4>{frame.start} ~ {frame.end} · {frame.period}</h4>
   {!frame.groups.length&&<p>해당 조직의 성과 자료 없음</p>}
   {frame.groups.map((group,i)=><p key={i}>{group.organization??group.organizationId} · 모델 {group.model} · 평가 {shown(group.count)}건 · 임시 평균 {shown(group.mean)}점</p>)}
   <ExpandableVisual label={`원본 평가표 ${frame.period}`}><div className="table-responsive"><table className="table"><thead><tr><th>지표</th><th>단위</th><th>목표</th><th>실적</th><th>기존 산식 적용 점수</th><th>자료 구분</th></tr></thead><tbody>
    {frame.rows.flatMap((row,i)=>row.preview?.inputs?.map((item,j)=>{const definition=row.preview.metricDefinitions?.find(m=>m.CODE===item.metric);const trace=row.preview.calculation?.trace?.find(t=>t.metric===item.metric);return <tr key={`${i}-${j}`}><td>{definition?.NAME??item.metric}</td><td>{shown(definition?.UNIT)}</td><td>{shown(item.target)}</td><td>{shown(item.actual)}</td><td>{shown(trace?.applied)}</td><td>{sourceLabel(item.state)} · {sourceLabel(trace?.provenance)}</td></tr>;}))}
   </tbody></table></div></ExpandableVisual>
   <details><summary>계산 근거·자료 출처</summary><p>{a.source}</p><p>{frame.basis}</p>{frame.rows.map((row,i)=><p key={i}>모델 {row.preview?.modelDefinition?.CODE??row.model} v{shown(row.preview?.modelDefinition?.VERSION)} · {sourceLabel(row.workflowState)} · 임시 점수 {shown(row.preview?.calculation?.provisionalScore)}</p>)}</details>
  </section>)}
  <p>적용 점수는 기존 지표별 산식·상한·하한을 반영한 값이며 단순 목표 달성률과 다를 수 있습니다. 자료 없음은 0이 아닙니다.</p>
  </details>
 </section>;
}

function DepartmentComparisonChart({result}){
 const salary=result.status==='DEPT_SALARY_RESULT';
 const label=salary?'부서별 평균 계약 기본연봉 세로 막대그래프':'부서별 직원 수 세로 막대그래프';
 // Only bar proportions use a scaled ratio. Visible values remain the exact API strings.
 const scaled=value=>{
  if(value===null)return null;
  if(!/^\d+(?:\.\d{1,2})?$/.test(String(value)))return undefined;
  const [whole,fraction='']=String(value).split('.');
  return BigInt(whole)*100n+BigInt(fraction.padEnd(2,'0'));
 };
 if(!Array.isArray(result.organizations)||!result.organizations.length)return <p>그래프 자료 없음 · 아래 상세 표를 확인하세요.</p>;
 const points=result.organizations.map(org=>{
  const value=salary?org.average:org.headcount;
  const displayValue=value===null?'자료 없음':salary?String(value).replace(/\B(?=(\d{3})+\.)/g,',')+'원':`${value}명`;
  return {id:org.id,name:org.name,value,shown:displayValue,units:scaled(value),included:org.included,excluded:org.excluded};
 });
 if(points.some(point=>point.units===undefined))return <p role="status">그래프를 표시할 수 없습니다. 아래 상세 표를 확인하세요.</p>;
 const maximum=points.reduce((max,point)=>point.units!==null&&point.units>max?point.units:max,0n);
 return <div className="emp-department-comparison"><ExpandableVisual label={label}>
  <section className="emp-department-chart" aria-label={label}>
   <h4>{label}</h4><p>기준일 {result.asOf} · {salary?'원(KRW) · 하위 팀 포함':'명 · 직접 주 소속 인원'} · 현재 조회 권한 범위</p>
   <div className="emp-department-plot">{points.map(point=><div key={point.id} className="emp-department-chart-row" data-department-id={point.id} data-value={point.value} style={{'--emp-bar-height':`${maximum===0n||point.units===null?0:Number(point.units*10000n/maximum)/100}%`}}>
    <span className="emp-department-chart-value">{point.shown}</span>
    <div className="emp-department-column">{point.units!==null&&<ProgressBar variant={salary?'info':'primary'} now={maximum===0n?0:Number(point.units*10000n/maximum)/100} aria-label={`${point.name} ${point.shown}`} aria-valuetext={point.shown} title={`${point.name} ${point.shown}`}/>}</div>
    <strong className="emp-department-chart-name">{point.name}</strong>
    {salary&&<small>산정 {point.included}명 · 제외 {point.excluded}명</small>}
   </div>)}</div>
  </section>
 </ExpandableVisual></div>;
}

function ExpandableVisual({label,children}){
 const [expanded,setExpanded]=useState(false);
 const open=()=>setExpanded(true),close=()=>setExpanded(false);
 return <div className="emp-expandable-visual">
  <button type="button" className="emp-visual-expand" aria-label={`${label} 확대`} aria-haspopup="dialog" onClick={open}>확대 ↗</button>
  <div className="emp-visual-preview" role="button" tabIndex={0} aria-label={`${label} 클릭하여 확대`} aria-haspopup="dialog" onClick={open} onKeyDown={event=>{if(event.key==='Enter'||event.key===' '){event.preventDefault();open();}}}>{children}</div>
  {expanded&&<Modal show onHide={close} size="xl" fullscreen="lg-down" scrollable centered className="emp-visual-modal" aria-label={`${label} 확대 창`}><Modal.Header closeButton><Modal.Title>{label}</Modal.Title></Modal.Header><Modal.Body><p>현재 조회 결과와 동일한 데이터입니다. 확대를 위해 다시 조회하지 않습니다.</p>{children}</Modal.Body><Modal.Footer><Button variant="secondary" onClick={close}>닫기</Button></Modal.Footer></Modal>}
 </div>;
}

const performanceNumber=value=>value==null?'자료 부족':Number(value).toLocaleString('ko-KR',{maximumFractionDigits:2});
function performanceSeries(analysis){
 const numeric=value=>value!==null&&value!==undefined&&String(value).trim()!==''&&Number.isFinite(Number(value));
 return [...analysis.frames].sort((a,b)=>a.start.localeCompare(b.start)).map(frame=>{
  const candidates=frame.rows.flatMap(row=>(row.preview?.inputs??[]).filter(item=>item.metric==='13.1').map(item=>({row,item})));
  const candidate=candidates.length===1?candidates[0]:null,item=candidate?.item,preview=candidate?.row.preview;
  const definition=preview?.metricDefinitions?.find(metric=>metric.CODE===item?.metric);
  const version=preview?.modelDefinition?.VERSION;
  const valid=!!candidate&&version!=null&&definition?.UNIT==='목표 대비'&&definition?.CALC_TYPE==='INCREASE'&&['OBSERVED','OBSERVED_ZERO'].includes(item.state)&&numeric(item.target)&&numeric(item.actual)&&Number(item.target)>=0&&Number(item.actual)>=0;
  const shortLabel=/^Q\d{6}$/.test(frame.period)?`${frame.start.slice(0,4)} ${Math.floor((Number(frame.start.slice(5,7))-1)/3)+1}분기`:frame.period;
  return {period:frame.period,label:`${frame.start} ~ ${frame.end}`,shortLabel,valid,target:valid?Number(item.target):0,actual:valid?Number(item.actual):0,applied:valid?preview.calculation?.trace?.find(trace=>trace.metric===item.metric)?.applied:null,key:`${candidate?.row.employee}:${candidate?.row.model??preview?.modelDefinition?.CODE}:${version}:${definition?.VERSION}:${definition?.UNIT}`};
 });
}
