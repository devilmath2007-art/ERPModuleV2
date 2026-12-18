import {useEffect,useRef,useState} from 'react';
import {Alert,Badge,Button,Form,Nav} from 'react-bootstrap';
import * as api from '../api/emp3Api.js';
import {accessStamp} from './accessState.js';
import {sections} from './catalog.js';
import ManpowerPanel from './ManpowerPanel.jsx';
import BusinessTable from './BusinessTable.jsx';
import EvaluationPanel from './EvaluationPanel.jsx';
import OrganizationChart from './OrganizationChart.jsx';
import RecordEditor from './RecordEditor.jsx';
import ManagementDialog from './ManagementDialog.jsx';
import './emp3.css';
import EmpCountChatbot from './EmpCountChatbot.jsx';
const writable=new Set(['org','org_parent','job','employee','employment','assignment','reporting','responsibility','compensation','period','project','time_entry','labor_cost','outcome','observation','skill_record']);
export default function Emp3({authChecking=false,chatbotAllowed=false,chatbotRevision=''}){
 const [chatVersion,setChatVersion]=useState(0);
 const [theme,setTheme]=useState(()=>{try{return localStorage.getItem('erp-color-mode')??'system';}catch{return 'system';}});
 useEffect(()=>{const root=document.documentElement,previous=root.getAttribute('data-bs-theme'),media=window.matchMedia('(prefers-color-scheme: dark)');const apply=()=>root.setAttribute('data-bs-theme',theme==='system'?(media.matches?'dark':'light'):theme);apply();try{localStorage.setItem('erp-color-mode',theme);}catch{}media.addEventListener('change',apply);return()=>{media.removeEventListener('change',apply);if(previous)root.setAttribute('data-bs-theme',previous);else root.removeAttribute('data-bs-theme');};},[theme]);
 const [dataset,setDataset]=useState('SYN-full-009a46312bca'),[start,setStart]=useState('2025-01-01'),[end,setEnd]=useState('2026-01-01'),[asOf,setAsOf]=useState(''),[section,setSection]=useState('chart');
 const [scope,setScope]=useState(null),[graph,setGraph]=useState(null),[rows,setRows]=useState([]),[next,setNext]=useState(''),[after,setAfter]=useState(''),[busy,setBusy]=useState(false),[error,setError]=useState(''),[notice,setNotice]=useState(''),[editor,setEditor]=useState(null),[references,setReferences]=useState({}),[revision,setRevision]=useState(0);
 const flight=useRef(0),controller=useRef(),editing=useRef(false),validated=useRef(0),graphCache=useRef(),verification=useRef(),current=useRef(),loadedSection=useRef(section);
 current.current={dataset,start,end,scope,busy};
 useEffect(()=>{editing.current=!!editor;},[editor]);
 const clear=()=>{setChatVersion(n=>n+1);verification.current?.abort();verification.current=null;controller.current?.abort();flight.current++;graphCache.current=null;setRows([]);setGraph(null);setScope(null);setReferences({});setEditor(null);setNext('');};
 const reload=()=>{clear();setRevision(n=>n+1);};
 const verifyAccess=async()=>{
  const state=current.current;if(!state.scope||state.busy||verification.current)return;
  const abort=new AbortController(),epoch=flight.current;verification.current=abort;
  try{const {data:latest}=await api.context(state.dataset,{start:state.start,end:state.end},abort.signal);
   if(abort.signal.aborted||epoch!==flight.current)return;
   if(accessStamp(latest)!==accessStamp(state.scope))reload();else validated.current=Date.now();
  }catch(e){if(!abort.signal.aborted&&epoch===flight.current){clear();setBusy(false);setError(e?.response?.status===401?'세션이 만료되었습니다. 다시 로그인하세요.':'권한 또는 서버 확인이 불가능하여 민감정보를 숨겼습니다. 다시 조회하세요.');}}
  finally{if(verification.current===abort)verification.current=null;}
 };
 useEffect(()=>{
  const invalidate=()=>{reload();};
  const check=()=>{if(!current.current.scope){if(!current.current.busy)reload();}else verifyAccess();};
  const focus=()=>{if(document.visibilityState==='visible'&&!editing.current&&Date.now()-validated.current>15000){if(!current.current.scope&&!current.current.busy)reload();else verifyAccess();}};
  const hide=()=>clear();
  window.addEventListener('erp-emp3-invalidated',invalidate);window.addEventListener('erp-emp3-check',check);window.addEventListener('erp-current-user',check);window.addEventListener('focus',focus);window.addEventListener('pagehide',hide);document.addEventListener('visibilitychange',focus);
  const timer=setInterval(focus,60000);
  return()=>{window.removeEventListener('erp-emp3-invalidated',invalidate);window.removeEventListener('erp-emp3-check',check);window.removeEventListener('erp-current-user',check);window.removeEventListener('focus',focus);window.removeEventListener('pagehide',hide);document.removeEventListener('visibilitychange',focus);clearInterval(timer);controller.current?.abort();verification.current?.abort();};
 },[]);
 useEffect(()=>{const sequence=++flight.current;controller.current?.abort();const abort=new AbortController();controller.current=abort;setBusy(true);setError('');setRows([]);setEditor(null);if(loadedSection.current!==section){loadedSection.current=section;setScope(null);}
  (async()=>{if(!dataset||!start||!end||start>=end)throw Error('입력');const {data:context}=await api.context(dataset,{start,end},abort.signal);if(sequence!==flight.current)return;if(!asOf){if(!context.latestAsOf)throw Error('기준일 없음');setAsOf(context.latestAsOf);return;}if(current.current.scope&&accessStamp(context)!==accessStamp(current.current.scope)){reload();return;}let graphData;
   if(context.capabilities.includes('HR_PROFILE_READ')){const cacheKey=JSON.stringify([dataset,asOf]);graphData=graphCache.current?.key===cacheKey?graphCache.current.data:(await api.chart(dataset,asOf,abort.signal)).data;graphCache.current={key:cacheKey,data:graphData};if(sequence!==flight.current)return;setGraph(graphData);}
   if(!['chart','manpower'].includes(section)){const refs={employee:(graphData?.employees??[]).map(n=>({ID:n.id,DISPLAY_NAME:n.label,ORGANIZATION:n.organization})),org:(graphData?.organizations??[]).map(n=>({ID:n.id,NAME:n.label}))};await Promise.all(['period','metric','model','model_item','job','project'].filter(r=>context.resources[r]?.read).map(async r=>{const page=await api.records(dataset,r,{start,end,limit:100},abort.signal);refs[r]=page.data.rows;}));if(sequence!==flight.current)return;setReferences(previous=>{for(const name of Object.keys(refs))if(JSON.stringify(previous[name])===JSON.stringify(refs[name]))refs[name]=previous[name];return refs;});}
   if(!['chart','manpower','analysis'].includes(section)&&context.resources[section]?.read){const {data}=await (section==='observation'?api.observations(dataset,{start,end,after},abort.signal):api.records(dataset,section,{start,end,after,limit:50},abort.signal));if(sequence!==flight.current)return;setRows(data.rows);setNext(data.next);}
   if(sequence===flight.current){setScope(context);validated.current=Date.now();setBusy(false);}
  })().catch(e=>{if(abort.signal.aborted||sequence!==flight.current)return;clear();setBusy(false);setError(e?.response?.status===403?'이 자료 범위의 인사 권한이 없습니다. 민감정보를 표시하지 않습니다.':e?.response?.status===503?'감사 기록 또는 서버 확인이 불가능하여 민감정보 조회를 중단했습니다.':'조회하지 못했습니다. 자료·기간·연결을 확인하고 다시 조회하세요.');});return()=>abort.abort();
 },[dataset,start,end,asOf,section,after,revision]);
 const params={start,end};const can=cap=>scope?.capabilities.includes(cap);const resource=scope?.resources[section];
 const loadReferences=async(sequence,signal)=>{const refs={employee:(graph?.employees??[]).map(n=>({ID:n.id,DISPLAY_NAME:n.label,ORGANIZATION:n.organization})),org:(graph?.organizations??[]).map(n=>({ID:n.id,NAME:n.label}))};for(const name of ['job','period','metric','model','project','outcome'])if(scope?.resources[name]?.read)refs[name]=(await api.records(dataset,name,{...params,limit:100},signal)).data.rows;if(sequence===flight.current)setReferences(refs);return refs;};
 const open=async kind=>{setError('');try{const sequence=flight.current;await loadReferences(sequence,controller.current?.signal);if(sequence===flight.current)setEditor(kind);}catch{clear();setError('참조 자료의 권한 또는 연결을 확인할 수 없습니다.');}};
 const saved=()=>{setNotice(scope?.testOnly?'검증을 완료했습니다. 테스트 입력은 롤백되어 기존 자료가 유지됩니다.':'저장했습니다. 최신 권한과 자료를 확인합니다.');setAfter('');reload();};
 const saveRecord=async form=>{const values={};for(const field of resource.fields){if(['ID','RECORDED_AT','REVISION','SUPERSEDES_ID'].includes(field.name))continue;values[field.name]=form[field.name]===''||form[field.name]==null?null:form[field.name];}if(resource.fields.some(f=>f.name==='RECORDED_AT'))values.RECORDED_AT=new Date().toISOString();if(resource.fields.some(f=>f.name==='REVISION'))values.REVISION=1;await api.append(dataset,section,params,{expectedVersion:scope.version,values,parentId:form.parentId||null});saved();};
 const saveManagement=async form=>{const body={...form,expectedVersion:scope.version};delete body.outcome;if(editor==='model')body.version=Number(body.version);if(editor==='metric'){body.version=Number(body.version);delete body.items;delete body.revision;}if(editor==='appraisal'){body.revision=Number(body.revision);body.evaluator=body.evaluator||null;delete body.items;delete body.version;delete body.sensitivity;}if(editor==='model'){delete body.sensitivity;delete body.revision;}if(editor==='contribution'){delete body.version;delete body.revision;delete body.sensitivity;}
  const path=editor==='model'?'models':editor==='metric'?'metrics':editor==='appraisal'?'appraisals':`outcomes/${encodeURIComponent(form.outcome)}/contributions`;await api.action(dataset,path,body,params);saved();};
 const perform=async(path,body={})=>{setBusy(true);try{await api.action(dataset,path,{...body,expectedVersion:scope.version},params);saved();}catch(e){setError(e?.response?.status===403?'이 작업에 필요한 독립 승인 또는 범위 권한이 없습니다.':'현재 상태·버전·완료 자료를 확인하세요.');if(e?.response?.status===403)clear();}finally{setBusy(false);}};
 const visibleSections=sections.filter(([name])=>name==='manpower'?can('HR_PROFILE_READ'):scope?.resources[name]);

 return <main className="emp3-page" aria-busy={busy||authChecking} hidden={authChecking}><header className="emp3-heading"><div><p className="emp3-eyebrow">PEOPLE & ORGANIZATION</p><h1>인사·조직 관리</h1><p>조직의 변화와 사람의 기여를 같은 기준으로 살펴봅니다.</p></div><div><Badge bg="secondary">가상 기업 · 연구용</Badge><Form.Select aria-label="색상 모드" value={theme} onChange={e=>setTheme(e.target.value)}><option value="system">시스템 색상</option><option value="light">라이트 모드</option><option value="dark">다크 모드</option></Form.Select></div></header>
  {chatbotAllowed&&!authChecking&&!!asOf&&
    <Button variant="outline-primary" onClick={()=>{
        const url = `/Emp3ChatbotView?${new URLSearchParams({dataset,asOf})}`;
        const name = 'ERP_EMP3_CHATBOT';
        const width = Math.max(1,Math.floor(Number(window.screen?.availWidth)||1100));
        const height = Math.max(1,Math.floor(Number(window.screen?.availHeight)||850));
        const left = Number.isFinite(window.screen?.availLeft)?window.screen.availLeft:0;
        const top = Number.isFinite(window.screen?.availTop)?window.screen.availTop:0;
        const features = `popup=yes,width=${width},height=${height},left=${left},top=${top},resizable=yes,scrollbars=yes`;
        const existing = window.erpEmp3ChatbotWindow;
        if(existing && !existing.closed){
            try {
                if(existing.location.pathname === '/Emp3ChatbotView'){
                    existing.focus();
                    return;
                }
            } catch {
                // 기존 창의 위치를 확인할 수 없으면 새 요청으로 처리
            }
        }
        const popup = window.open('',name,features);
        if(popup){
            window.erpEmp3ChatbotWindow = popup;
            try {
                if(popup.location.href === 'about:blank' || popup.location.pathname !== '/Emp3ChatbotView'){
                    popup.location.replace(url);
                }
            } catch {
                popup.location.replace(url);
            }
            popup.focus();
        } else {
            window.alert('팝업이 차단되었습니다. Edge에서 이 사이트의 팝업을 허용하세요.');
        }
    }}>ERP AI 챗봇 열기</Button>}

  <div className="emp3-toolbar emp3-filters"><Form.Group controlId="emp3-dataset"><Form.Label>자료 묶음</Form.Label><Form.Control value={dataset} onChange={e=>{clear();setAsOf('');setDataset(e.target.value);setAfter('');}}/></Form.Group><Form.Group controlId="emp3-start"><Form.Label>조회 시작일</Form.Label><Form.Control type="date" value={start} onChange={e=>{clear();setStart(e.target.value);setAfter('');}}/></Form.Group><Form.Group controlId="emp3-end"><Form.Label>조회 종료일(미포함)</Form.Label><Form.Control type="date" value={end} onChange={e=>{clear();setEnd(e.target.value);setAfter('');}}/></Form.Group><Form.Group controlId="emp3-asof"><Form.Label>조직도 기준일</Form.Label><Form.Control type="date" value={asOf} onChange={e=>{setAsOf(e.target.value);}}/></Form.Group><Button onClick={reload} disabled={busy}>다시 조회</Button></div>
  {error&&<Alert variant="danger" role="alert">{error}</Alert>}{notice&&<Alert variant="info" dismissible onClose={()=>setNotice('')}>{notice}</Alert>}{busy&&<p role="status">권한과 자료 확인 중…</p>}
  {scope?.testOnly&&<Alert variant="warning">{scope.testOnlyReadOnly?'읽기 전용 검증 환경입니다. Oracle 가상 데이터·메모리 권한/감사만 사용하며 업무 쓰기는 차단됩니다.':'검증 전용 환경입니다. Oracle 가상 데이터를 조회하며 입력 검증 후 변경은 롤백됩니다.'}</Alert>}{scope&&<><Nav variant="pills" className="emp3-sections" aria-label="인사 업무 선택"><Nav.Item><Nav.Link as="button" active={section==='chart'} disabled={!can('HR_PROFILE_READ')} onClick={()=>{setSection('chart');setAfter('');}}>조직도</Nav.Link></Nav.Item>{can('APPRAISAL_READ')&&<Nav.Item><Nav.Link as="button" active={section==='analysis'} onClick={()=>{setSection('analysis');setAfter('');}}>평가·통계 분석</Nav.Link></Nav.Item>}{visibleSections.map(([name,label])=><Nav.Item key={name}><Nav.Link as="button" active={section===name} onClick={()=>{setSection(name);setAfter('');}}>{label}</Nav.Link></Nav.Item>)}</Nav>
   <section className="emp3-workspace"><div className="emp3-toolbar"><h2>{section==='analysis'?'평가·통계 분석':section==='chart'?'조직도':sections.find(s=>s[0]===section)?.[1]}</h2>{writable.has(section)&&resource?.write&&<Button disabled={busy} onClick={()=>open('record')}>새 기록 등록</Button>}{['model','metric'].includes(section)&&can('APPRAISAL_MODEL_WRITE')&&<Button disabled={busy} onClick={()=>open(section)}>새 버전 등록</Button>}{section==='appraisal'&&can('APPRAISAL_WRITE')&&<Button disabled={busy} onClick={()=>open('appraisal')}>평가 초안 생성</Button>}{section==='contribution'&&can('APPRAISAL_WRITE')&&<Button disabled={busy} onClick={()=>open('contribution')}>공동 기여 등록</Button>}</div>
   {section==='analysis'?<EvaluationPanel key={`${dataset}-${start}-${end}-${revision}`} dataset={dataset} start={start} end={end} graph={graph} references={references} inspect={!!scope.resources.appraisal?.inspect} onDenied={clear}/>:section==='chart'?graph?<OrganizationChart key={`${asOf}-${revision}`} data={graph}/>:!busy&&<p>조직도 열람 권한이 필요합니다.</p>:section==='manpower'?<ManpowerPanel key={`${dataset}-${start}-${end}-${asOf}-${revision}`} dataset={dataset} start={start} end={end} asOf={asOf} onDenied={clear}/>:<>{!resource?.read?<p>이 목록의 조회 권한이 없습니다. 등록 권한과 별도로 관리됩니다.</p>:<><p className="text-body-secondary">{sections.find(s=>s[0]===section)?.[2]} · 현재 페이지 {rows.length}건 · 종료일은 포함하지 않습니다.</p><BusinessTable key={`${section}-${revision}`} dataset={dataset} section={section} rows={rows} references={references} inspect={!!resource?.inspect} start={start} end={end} onDenied={clear} actions={['model','appraisal','outcome'].includes(section)?row=><>{section==='model'&&row.STATUS==='DRAFT'&&can('APPRAISAL_MODEL_APPROVE')&&<Button size="sm" disabled={busy} onClick={()=>perform(`models/${encodeURIComponent(row.ID)}/approve`)}>모델 승인</Button>}{section==='appraisal'&&row.STATUS==='DRAFT'&&can('APPRAISAL_REVIEW')&&<Button size="sm" disabled={busy} onClick={()=>perform(`appraisals/${encodeURIComponent(row.ID)}/transition`,{target:'REVIEW'})}>확정 검토 요청</Button>}{section==='appraisal'&&row.STATUS==='FINALIZED'&&can('APPRAISAL_RELEASE')&&<Button size="sm" disabled={busy} onClick={()=>perform(`appraisals/${encodeURIComponent(row.ID)}/transition`,{target:'RELEASED'})}>결과 공개</Button>}{section==='outcome'&&row.STATUS==='DRAFT'&&can('APPRAISAL_CONTRIBUTION_APPROVE')&&<Button size="sm" disabled={busy} onClick={()=>perform(`outcomes/${encodeURIComponent(row.ID)}/approve`)}>귀속 승인</Button>}</>:null}/>{!rows.length&&!busy&&<p role="status">조회 범위에 자료가 없습니다.</p>}<div className="emp3-toolbar"><Button variant="outline-secondary" disabled={!after||busy} onClick={()=>setAfter('')}>첫 페이지</Button><Button variant="outline-primary" disabled={!next||busy} onClick={()=>setAfter(next)}>다음 페이지</Button></div></>}</>}
   </section></>}
  {editor==='record'&&resource&&<RecordEditor resource={section} metadata={resource} references={references} onClose={()=>setEditor(null)} onSave={saveRecord}/>} {editor&&editor!=='record'&&<ManagementDialog kind={editor} references={references} onClose={()=>setEditor(null)} onSave={saveManagement}/>}
 </main>;
}
