import React,{useEffect,useRef,useState} from 'react';
import {Alert,Button,Form,Table} from 'react-bootstrap';
import * as api from '../api/emp3GrantAdminApi.js';

function requestId(){
 if(typeof crypto.randomUUID==='function')return crypto.randomUUID();
 const bytes=crypto.getRandomValues(new Uint8Array(16));bytes[6]=(bytes[6]&15)|64;bytes[8]=(bytes[8]&63)|128;
 const hex=Array.from(bytes,b=>b.toString(16).padStart(2,'0')).join('');
 return `${hex.slice(0,8)}-${hex.slice(8,12)}-${hex.slice(12,16)}-${hex.slice(16,20)}-${hex.slice(20)}`;
}
const group=code=>code.startsWith('HR_')?'인사·조직':code.startsWith('COMPENSATION_')||code.startsWith('LABOR_COST_')?'보수·인건비':'평가·성과';
const blank=()=>({selected:false,validFrom:'',validTo:''});
export default function Emp3AccessGrants({account}){
 const [datasets,setDatasets]=useState([]),[dataset,setDataset]=useState(''),[organizations,setOrganizations]=useState([]),[organization,setOrganization]=useState('');
 const [capabilities,setCapabilities]=useState([]),[labels,setLabels]=useState({}),[drafts,setDrafts]=useState({}),[edits,setEdits]=useState({});
 const [commonStart,setCommonStart]=useState(''),[commonEnd,setCommonEnd]=useState(''),[reason,setReason]=useState('');
 const [rows,setRows]=useState([]),[revision,setRevision]=useState(''),[busy,setBusy]=useState(false),[error,setError]=useState(''),[notice,setNotice]=useState(''),[allowed,setAllowed]=useState(false);
 const epoch=useRef(0),pending=useRef(false),attempt=useRef(null);
 const clear=()=>{setDrafts({});setEdits({});attempt.current=null;};
 useEffect(()=>{let active=true;api.options('').then(({data})=>{if(!active)return;setAllowed(account.role==='OPERATOR'||Number(data.managerId)===Number(account.id));setDatasets(data.datasets);setDataset(data.datasets[0]?.DATASET_ID??'');}).catch(()=>{if(active)setError('EMP3 관리자 정보를 확인하지 못했습니다.');});return()=>{active=false;epoch.current++;attempt.current=null;};},[account.id]);
 const refresh=async(current,d)=>{const {data}=await api.list(account.id,d);if(current!==epoch.current)return;setRows(data.grants);setRevision(data.revision);};
 useEffect(()=>{const current=++epoch.current;setRows([]);setRevision('');setOrganization('');setError('');clear();if(!dataset||!allowed)return;
  setBusy(true);Promise.all([api.options(dataset),api.list(account.id,dataset)]).then(([options,list])=>{if(current!==epoch.current)return;setOrganizations(options.data.organizations);setOrganization(options.data.organizations[0]?.ID??'');setCapabilities(options.data.capabilities??[]);setLabels(options.data.capabilityLabels??{});setRows(list.data.grants);setRevision(list.data.revision);}).catch(()=>{if(current===epoch.current)setError('EMP3 권한 목록을 불러오지 못했습니다.');}).finally(()=>{if(current===epoch.current)setBusy(false);});
  return()=>{if(epoch.current===current)epoch.current++;};
 },[account.id,dataset,allowed]);
 const draft=(code,key,value)=>{setDrafts(old=>({...old,[code]:{...(old[code]??blank()),[key]:value}}));attempt.current=null;};
 const edit=(id,key,value)=>{setEdits(old=>({...old,[id]:{...old[id],[key]:value}}));attempt.current=null;};
 const applyCommon=()=>{setDrafts(old=>{const next={...old};for(const code of capabilities)if(next[code]?.selected)next[code]={...next[code],validFrom:commonStart,validTo:commonEnd};return next;});attempt.current=null;};
 const changes=()=>{
  const result=[];
  for(const code of capabilities){const d=drafts[code];if(d?.selected)result.push({action:'GRANT',capability:code,organization,validFrom:d.validFrom,validTo:d.validTo||null});}
  for(const r of rows){const e=edits[r.id];if(!e||r.scope!=='ORG'||!capabilities.includes(r.capability))continue;
   if(e.revoke)result.push({action:'REVOKE',grantId:r.id});
   else if((e.validFrom??r.validFrom)!==r.validFrom||(e.validTo??(r.validTo??''))!==(r.validTo??''))result.push({action:'EDIT_PERIOD',grantId:r.id,validFrom:e.validFrom??r.validFrom,validTo:(e.validTo??r.validTo)||null});
  }
  return result;
 };
 const save=async()=>{
  if(pending.current||busy||!revision||!reason.trim())return;
  const items=changes();if(!items.length){setError('변경할 권한을 선택하세요.');return;}
  if(items.some(i=>i.action!=='REVOKE'&&!i.validFrom)){setError('선택한 권한의 시작일을 입력하세요.');return;}
  if(!window.confirm(`EMP3 권한 ${items.length}건을 일괄 변경할까요? 전체 성공 또는 전체 취소됩니다.`))return;
  const current=epoch.current,d=dataset;
  const content={dataset:d,changes:items,reason:reason.trim(),revision};
  const fingerprint=JSON.stringify(content);
  if(attempt.current?.fingerprint!==fingerprint){try{attempt.current={fingerprint,requestId:requestId()};}catch{setError('안전한 요청 ID를 만들 수 없습니다.');return;}}
  pending.current=true;setBusy(true);setError('');setNotice('');let committed=false;
  try{
   await api.batch(account.id,{...content,requestId:attempt.current.requestId});committed=true;
   if(current!==epoch.current)return;
   await refresh(current,d);if(current===epoch.current){clear();setReason('');setNotice('EMP3 권한 일괄 저장과 감사 기록이 완료됐습니다.');}
  }catch(failure){if(current!==epoch.current)return;const status=failure?.response?.status;
   if(status===409){clear();setRows([]);setRevision('');setError('권한 충돌이 발생했습니다. 최신 목록을 확인하고 다시 선택하세요.');try{await refresh(current,d);}catch{setError('최신 목록을 확인하지 못했습니다. 자료 묶음을 다시 선택하세요.');}}
   else setError(committed?'저장은 완료됐지만 재조회에 실패했습니다. 자료 묶음을 다시 선택하세요.':status===403?'관리 권한이 변경되었습니다.':status===400?'조직·기간·변경 사유를 확인하세요.':status===503?'권한·감사 저장소를 확인할 수 없습니다.':'변경 결과를 확인하지 못했습니다. 같은 내용은 동일 요청 ID로 재시도합니다.');
   if(status===401||status===403){setAllowed(false);setRows([]);setRevision('');}
  }finally{pending.current=false;if(current===epoch.current)setBusy(false);}
 };
 const groups=['인사·조직','보수·인건비','평가·성과'];
 return <section aria-label="EMP3 권한 관리"><h3>EMP3 권한 · {account.username}</h3>
  <p>13종 업무 권한을 ORG 범위로 관리합니다. 기존 12개 업무 권한과 별개이며, 선택 조직의 하위 조직에도 적용될 수 있습니다. DEVELOPER 기본 접근은 별도 정책입니다.</p>
  {error&&<Alert variant="danger" role="alert">{error}</Alert>}{notice&&<Alert variant="success" role="status">{notice}</Alert>}
  {!allowed?<p>본인 DEVELOPER 또는 OPERATOR 계정만 관리할 수 있습니다.</p>:<>
   <Form.Group><Form.Label htmlFor="e3-grant-dataset">자료 묶음</Form.Label><Form.Select id="e3-grant-dataset" disabled={busy} value={dataset} onChange={e=>setDataset(e.target.value)}>{datasets.map(d=><option key={d.DATASET_ID} value={d.DATASET_ID}>{d.NAME} · {d.DATASET_ID}</option>)}</Form.Select></Form.Group>
   <Form.Group><Form.Label htmlFor="e3-grant-org">신규 권한 적용 조직</Form.Label><Form.Select id="e3-grant-org" disabled={busy} value={organization} onChange={e=>{setOrganization(e.target.value);attempt.current=null;}}>{organizations.map(o=><option key={o.ID} value={o.ID}>{o.NAME} · {o.ID}</option>)}</Form.Select></Form.Group>
   <h4>신규 권한 선택</h4>
   {groups.map(g=><div key={g}><h5>{g}</h5>{capabilities.filter(code=>group(code)===g).map(code=>{const d=drafts[code]??blank();return <div key={code} className="mb-2">
    <Form.Check id={`e3-cap-${code}`} type="checkbox" disabled={busy} checked={d.selected} onChange={e=>draft(code,'selected',e.target.checked)} label={`${labels[code]??code} (${code})`}/>
    {d.selected&&<div className="d-flex gap-2 flex-wrap"><Form.Group><Form.Label htmlFor={`e3-from-${code}`}>시작(포함)</Form.Label><Form.Control id={`e3-from-${code}`} type="date" disabled={busy} value={d.validFrom} onChange={e=>draft(code,'validFrom',e.target.value)}/></Form.Group>
    <Form.Group><Form.Label htmlFor={`e3-to-${code}`}>종료(미포함, 공란=무기한)</Form.Label><Form.Control id={`e3-to-${code}`} type="date" disabled={busy} value={d.validTo} onChange={e=>draft(code,'validTo',e.target.value)}/></Form.Group></div>}
   </div>})}</div>)}
   <div className="d-flex gap-2 flex-wrap align-items-end mb-3"><Form.Group><Form.Label htmlFor="e3-common-from">선택 권한 공통 시작일</Form.Label><Form.Control id="e3-common-from" type="date" disabled={busy} value={commonStart} onChange={e=>setCommonStart(e.target.value)}/></Form.Group>
    <Form.Group><Form.Label htmlFor="e3-common-to">공통 종료일</Form.Label><Form.Control id="e3-common-to" type="date" disabled={busy} value={commonEnd} onChange={e=>setCommonEnd(e.target.value)}/></Form.Group>
    <Button disabled={busy||!commonStart} onClick={applyCommon}>선택 권한에 공통 기간 적용</Button></div>
   <h4>기존 권한 · 기간 편집 / 회수</h4>
   <Table responsive><thead><tr><th>권한</th><th>조직·범위</th><th>시작(포함)</th><th>종료(미포함)</th><th>회수 선택</th></tr></thead><tbody>{rows.map(r=>{const editable=r.scope==='ORG'&&capabilities.includes(r.capability),e=edits[r.id]??{};return <tr key={r.id}><td>{labels[r.capability]??r.capability}<div><small>{r.capability} · {r.id}</small></div></td><td>{r.organization??'직원 매핑 범위'} / {r.scope}</td>
    <td>{editable?<Form.Control aria-label={`${r.id} 시작일`} type="date" disabled={busy||e.revoke} value={e.validFrom??r.validFrom} onChange={ev=>edit(r.id,'validFrom',ev.target.value)}/>:r.validFrom}</td>
    <td>{editable?<Form.Control aria-label={`${r.id} 종료일`} type="date" disabled={busy||e.revoke} value={e.validTo??(r.validTo??'')} onChange={ev=>edit(r.id,'validTo',ev.target.value)}/>:r.validTo??'종료 미정'}</td>
    <td>{editable?<Form.Check type="checkbox" aria-label={`${r.id} 회수`} disabled={busy} checked={!!e.revoke} onChange={ev=>edit(r.id,'revoke',ev.target.checked)}/>: '기존 범위 보존'}</td></tr>})}</tbody></Table>
   {!rows.length&&<p>표시할 기존 권한이 없습니다.</p>}
   <p>기존 권한의 날짜 변경과 회수는 해당 grant ID에만 적용됩니다. 다른 조직·기간의 권한은 유지됩니다. 유한 기간은 최대 10년이며 조직 유효기간을 벗어날 수 없습니다.</p>
   <Form.Label htmlFor="e3-grant-reason">변경 사유(필수, 비밀번호·토큰·민감정보 금지)</Form.Label><Form.Control id="e3-grant-reason" disabled={busy} maxLength={200} value={reason} onChange={e=>{setReason(e.target.value);attempt.current=null;}}/>
   <p>변경 예정: {changes().length}건. 저장 도중 오류가 발생하면 모두 취소됩니다.</p>
   <Button disabled={busy||!revision||!reason.trim()||changes().length===0} onClick={save}>EMP3 권한 일괄 저장</Button>
  </>}
 </section>;
}
