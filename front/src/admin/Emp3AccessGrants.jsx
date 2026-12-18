import React,{useEffect,useRef,useState} from 'react';
import {Alert,Button,Form,Table} from 'react-bootstrap';
import * as api from '../api/emp3GrantAdminApi.js';

function requestId(){
 if(typeof crypto.randomUUID==='function')return crypto.randomUUID();
 const bytes=crypto.getRandomValues(new Uint8Array(16));bytes[6]=(bytes[6]&15)|64;bytes[8]=(bytes[8]&63)|128;
 const hex=Array.from(bytes,b=>b.toString(16).padStart(2,'0')).join('');return `${hex.slice(0,8)}-${hex.slice(8,12)}-${hex.slice(12,16)}-${hex.slice(16,20)}-${hex.slice(20)}`;
}

export default function Emp3AccessGrants({account}){
 const [datasets,setDatasets]=useState([]),[dataset,setDataset]=useState(''),[organizations,setOrganizations]=useState([]),[organization,setOrganization]=useState('');
 const [start,setStart]=useState(''),[end,setEnd]=useState(''),[reason,setReason]=useState(''),[rows,setRows]=useState([]),[revision,setRevision]=useState('');
 const [busy,setBusy]=useState(false),[error,setError]=useState(''),[notice,setNotice]=useState(''),[allowed,setAllowed]=useState(false);
 const epoch=useRef(0),pending=useRef(false),attempt=useRef(null);
 useEffect(()=>{let active=true;api.options('').then(({data})=>{if(!active)return;setAllowed(account.role==='OPERATOR'||Number(data.managerId)===Number(account.id));setDatasets(data.datasets);setDataset(data.datasets[0]?.DATASET_ID??'');}).catch(()=>{if(active)setError('EMP3 관리자 정보를 확인하지 못했습니다.');});return()=>{active=false;epoch.current++;attempt.current=null;};},[account.id]);
 const refresh=async(current,d)=>{const {data}=await api.list(account.id,d);if(current!==epoch.current)return;setRows(data.grants);setRevision(data.revision);};
 useEffect(()=>{const current=++epoch.current;setRows([]);setRevision('');setOrganization('');setError('');attempt.current=null;if(!dataset||!allowed)return;
  setBusy(true);Promise.all([api.options(dataset),api.list(account.id,dataset)]).then(([options,list])=>{if(current!==epoch.current)return;setOrganizations(options.data.organizations);setOrganization(options.data.organizations[0]?.ID??'');setRows(list.data.grants);setRevision(list.data.revision);}).catch(()=>{if(current===epoch.current)setError('EMP3 권한 목록을 불러오지 못했습니다.');}).finally(()=>{if(current===epoch.current)setBusy(false);});
  return()=>{if(epoch.current===current)epoch.current++;};
 },[account.id,dataset,allowed]);
 const change=async row=>{
  if(pending.current||busy||!revision||!reason.trim()||(!row&&(!start||!organization)))return;
  if(row&&!window.confirm('선택한 EMP3 권한 한 건을 회수할까요? 겹치는 다른 권한은 남을 수 있습니다.'))return;
  const current=epoch.current,d=dataset;
  const content=row?{dataset:d,reason:reason.trim(),revision}:{dataset:d,capability:'HR_PROFILE_READ',scope:'ORG',organization,validFrom:start,validTo:end||null,reason:reason.trim(),revision};
  const fingerprint=JSON.stringify({grantId:row?.id??'',...content});
  if(attempt.current?.fingerprint!==fingerprint){try{attempt.current={fingerprint,requestId:requestId()};}catch{setError('안전한 요청 ID를 만들 수 없습니다. 브라우저 환경을 확인하세요.');return;}}
  const body={...content,requestId:attempt.current.requestId};pending.current=true;setBusy(true);setError('');setNotice('');let committed=false;
  try{
   if(row)await api.revoke(account.id,row.id,body);else await api.grant(account.id,body);committed=true;
   if(current!==epoch.current)return;attempt.current=null;
   await refresh(current,d);if(current===epoch.current){setReason('');setNotice('EMP3 권한 변경과 감사 저장이 완료됐습니다. 대상 사용자에게 갱신 알림을 요청했습니다.');}
  }catch(failure){if(current!==epoch.current)return;const status=failure?.response?.status;
   if(status===409){attempt.current=null;setError('권한 목록 또는 요청이 충돌했습니다. 최신 목록을 확인한 뒤 다시 입력하세요.');setRows([]);setRevision('');try{await refresh(current,d);}catch{if(current===epoch.current)setError('최신 권한을 확인하지 못했습니다. 자료 묶음을 다시 선택하세요.');}}
   else setError(committed?'저장은 완료됐지만 재조회에 실패했습니다. 자료 묶음을 다시 선택해 확인하세요.':status===403?'관리자 또는 대상 계정 권한이 변경되었습니다.':status===400?'조직과 효력 기간, 비밀정보 없는 1~200자 변경 사유를 확인하세요.':status===503?'권한·감사 저장소를 사용할 수 없습니다. 미적용 마이그레이션 또는 서버 상태를 확인하세요.':'권한 변경 결과를 확인하지 못했습니다. 같은 내용 재시도는 같은 요청 ID를 사용합니다.');
   if(status===401||status===403){setRows([]);setRevision('');setAllowed(false);}
  }finally{pending.current=false;if(current===epoch.current)setBusy(false);}
 };
 return <section aria-label="EMP3 권한 관리"><h3>EMP3 권한 · {account.username}</h3>
  <p>기존 12개 업무 권한과 별도로 관리합니다. HR_PROFILE_READ / ORG만 부여·회수하며, 선택 조직의 유효한 하위 조직에도 적용될 수 있습니다.</p>
  {error&&<Alert variant="danger" role="alert">{error}</Alert>}{notice&&<Alert variant="success" role="status">{notice}</Alert>}
  {!allowed?<p>본인 DEVELOPER 또는 OPERATOR 계정만 관리할 수 있습니다.</p>:<>
   <Form.Group><Form.Label htmlFor="e3-grant-dataset">자료 묶음</Form.Label><Form.Select id="e3-grant-dataset" disabled={busy} value={dataset} onChange={e=>setDataset(e.target.value)}>{datasets.map(d=><option key={d.DATASET_ID} value={d.DATASET_ID}>{d.NAME} · {d.DATASET_ID}</option>)}</Form.Select></Form.Group>
   <Form.Group><Form.Label htmlFor="e3-grant-org">조직</Form.Label><Form.Select id="e3-grant-org" disabled={busy} value={organization} onChange={e=>setOrganization(e.target.value)}>{organizations.map(o=><option key={o.ID} value={o.ID}>{o.NAME} · {o.ID}</option>)}</Form.Select></Form.Group>
   <Form.Label htmlFor="e3-grant-start">효력 시작일(포함)</Form.Label><Form.Control id="e3-grant-start" type="date" disabled={busy} value={start} onChange={e=>setStart(e.target.value)}/>
   <Form.Label htmlFor="e3-grant-end">효력 종료일(미포함, 비우면 종료 미정)</Form.Label><Form.Control id="e3-grant-end" type="date" disabled={busy} value={end} onChange={e=>setEnd(e.target.value)}/>
   <p>권한은 현재도 유효하고 업무 조회 기간 전체를 포함해야 합니다. 유한 기간은 최대 10년이며 조직의 유효기간을 벗어날 수 없습니다.</p>
   <Form.Label htmlFor="e3-grant-reason">변경 사유(필수, 비밀번호·토큰·직원 민감정보 입력 금지)</Form.Label><Form.Control id="e3-grant-reason" disabled={busy} maxLength={200} value={reason} onChange={e=>setReason(e.target.value)}/>
   <Button disabled={busy||!revision||!start||!organization||!reason.trim()} onClick={()=>change(null)}>HR_PROFILE_READ 부여</Button>
   <Table responsive><thead><tr><th>권한 / 범위</th><th>조직</th><th>시작</th><th>종료(미포함)</th><th>관리</th></tr></thead><tbody>{rows.map(r=><tr key={r.id}><td>{r.capability} / {r.scope}</td><td>{r.organization??'직원 매핑 범위'}</td><td>{r.validFrom}</td><td>{r.validTo??'종료 미정'}</td><td>{r.capability==='HR_PROFILE_READ'&&r.scope==='ORG'?<Button disabled={busy||!revision||!reason.trim()} onClick={()=>change(r)}>회수 · {r.id}</Button>:'이번 단계 변경 불가'}</td></tr>)}</tbody></Table>
   {!rows.length&&<p>표시할 기존 권한이 없습니다.</p>}<p>겹치는 조직·기간의 다른 grant가 있으면 한 건을 회수해도 실효 권한이 남을 수 있습니다.</p>
  </>}
 </section>;
}
