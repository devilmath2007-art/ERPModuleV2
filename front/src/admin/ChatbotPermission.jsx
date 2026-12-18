import React,{useEffect,useRef,useState} from 'react';
import {Alert,Button,Form} from 'react-bootstrap';
import {getChatbotPermission,saveChatbotPermission} from '../api/chatbotPermissionAdminApi.js';

const requestId=()=>{
 if(globalThis.crypto.randomUUID)return globalThis.crypto.randomUUID();
 const bytes=globalThis.crypto.getRandomValues(new Uint8Array(16));bytes[6]=(bytes[6]&15)|64;bytes[8]=(bytes[8]&63)|128;
 const s=Array.from(bytes,b=>b.toString(16).padStart(2,'0')).join('');return `${s.slice(0,8)}-${s.slice(8,12)}-${s.slice(12,16)}-${s.slice(16,20)}-${s.slice(20)}`;
};
export default function ChatbotPermission({account}){
 const [saved,setSaved]=useState(null),[desired,setDesired]=useState(false),[busy,setBusy]=useState(false),[error,setError]=useState(''),[message,setMessage]=useState('');
 const generation=useRef(0),pending=useRef(false),retry=useRef(null);
 useEffect(()=>{let active=true;const token=++generation.current;setSaved(null);setBusy(true);setError('');retry.current=null;
  getChatbotPermission(account.id).then(({data})=>{if(active&&token===generation.current){setSaved(data);setDesired(data.enabled);}})
   .catch(()=>{if(active)setError('챗봇 권한을 확인하지 못했습니다. 계정을 다시 선택하세요.');}).finally(()=>{if(active)setBusy(false);});
  return()=>{active=false;generation.current++;};
 },[account.id]);
 const save=async()=>{
  if(pending.current||busy||!saved?.configured||desired===saved.enabled)return;
  pending.current=true;setBusy(true);setError('');setMessage('');const token=generation.current;
  const body=retry.current?.enabled===desired?retry.current:{enabled:desired,revision:saved.revision,requestId:requestId()};retry.current=body;
  try{const {data}=await saveChatbotPermission(account.id,body);if(token!==generation.current)return;setSaved(data);setDesired(data.enabled);retry.current=null;setMessage('챗봇 사용 권한을 저장했습니다. 업무 자료 권한은 별도로 적용됩니다.');}
  catch(failure){if(token!==generation.current)return;
   if(failure?.response?.status===409){retry.current=null;setError('다른 변경과 충돌했습니다. 현재 권한을 다시 확인하세요.');try{const {data}=await getChatbotPermission(account.id);if(token===generation.current){setSaved(data);setDesired(data.enabled);}}catch{if(token===generation.current)setSaved(null);}}
   else if([401,403].includes(failure?.response?.status)){setSaved(null);retry.current=null;setError('챗봇 권한을 관리할 권한이 없습니다.');}
   else setError('저장 결과를 확인하지 못했습니다. 같은 선택으로 재시도하면 요청 ID를 재사용합니다.');
  }finally{pending.current=false;if(token===generation.current)setBusy(false);}
 };
 return <fieldset disabled={busy} aria-label="챗봇 사용 권한"><legend>챗봇 사용 · CHATBOT_USE</legend>
  <p>챗봇 사용만 허용합니다. EMP3 조직·기간·보수·평가 권한을 부여하지 않습니다. 유효기간은 없습니다.</p>
  {error&&<Alert variant="danger" role="alert">{error}</Alert>}{message&&<p role="status">{message}</p>}
  {saved&&<><p>현재 상태: {saved.enabled?'허용':'거부'}</p>{!saved.configured&&<p role="alert">CHATBOT_USE 마이그레이션이 적용되지 않았습니다.</p>}
   <Form.Check label="챗봇 사용 허용" checked={desired} disabled={!saved.configured} onChange={e=>{setDesired(e.target.checked);retry.current=null;}}/>
   <Button onClick={save} disabled={busy||!saved.configured||desired===saved.enabled}>챗봇 권한 저장</Button></>}
  {busy&&<p role="status">챗봇 권한 처리 중...</p>}
 </fieldset>;
}
