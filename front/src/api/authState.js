import { getCurrentUser } from './authApi.js';

// One stream, one in-flight state request, and at most one follow-up per observer.
export function watchCurrentUser({ onUser, onChecking = () => {}, onChatbotChecking = () => {}, onError, preserveVerified = false }) {
  let active=true, paused=false, revision=0, stream, fallback, username, loggingOut=false, flight, pending=false, verified=false;
  const closeStream=()=>{stream?.close();stream=undefined;clearInterval(fallback);fallback=undefined;};
  const invalidate=()=>{revision++;pending=false;flight?.controller?.abort();flight=undefined;};
  const dispatchUser=data=>{
    if(typeof window.dispatchEvent==='function'&&typeof CustomEvent!=='undefined') {
      window.dispatchEvent(new CustomEvent('erp-current-user',{detail:data}));
      if(data?.role==='DEVELOPER')window.dispatchEvent(new CustomEvent('erp-approvals-changed'));
    }
  };
  const refresh=()=>{
    if(!active||paused||loggingOut)return;
    const current=++revision;if(!preserveVerified||!verified)onChecking();
    if(flight){pending=true;return;}
    const request={controller:typeof AbortController==='undefined'?undefined:new AbortController()};flight=request;
    getCurrentUser(request.controller?.signal).then(({data})=>{
      if(!active||paused||loggingOut||current!==revision)return;
      if(username!==undefined&&username!==data.username)closeStream();
      username=data.username;verified=true;onUser(data);if(!stream)connect();dispatchUser(data);
    }).catch(error=>{
      if(!active||paused||loggingOut||current!==revision||request.controller?.signal.aborted)return;
      if([401,403].includes(error?.response?.status)){closeStream();pending=false;dispatchUser(null);}
      verified=false;onError(error);
    }).finally(()=>{
      if(flight!==request)return;
      flight=undefined;
      if(pending&&active&&!paused&&!loggingOut){pending=false;refresh();}
    });
  };
  const visible=()=>{if(document.visibilityState==='visible'){paused=false;refresh();}};
  const resume=()=>{paused=false;refresh();};
  const connect=()=>{
    if(!active||paused||loggingOut||stream||typeof EventSource==='undefined')return;
    const connection=new EventSource('/api/auth/events');stream=connection;
    // A committed permission change is a hard invalidation; transport reconnects are not.
    const changed=()=>{if(active&&stream===connection){if(typeof Event==='function')window.dispatchEvent(new Event('erp-emp3-invalidated'));onChatbotChecking();refresh();}};
    connection.addEventListener('permissions-changed',changed);
    connection.addEventListener('approval-pending-changed',()=>{if(active&&stream===connection)refresh();});
    connection.addEventListener('emp3-changed',()=>{if(active&&stream===connection)window.dispatchEvent(new Event('erp-emp3-invalidated'));});
    connection.addEventListener('session-ended',event=>{
      if(!active||stream!==connection)return;
      closeStream();invalidate();
      if(event?.data==='logout'){loggingOut=true;onError({response:{status:401}});}
      else refresh();
    });
    const checkEmp3=()=>{if(typeof Event==='function')window.dispatchEvent(new Event('erp-emp3-check'));};
    connection.onopen=()=>{if(active&&stream===connection){onChatbotChecking();clearInterval(fallback);fallback=undefined;checkEmp3();refresh();}};
    connection.onerror=()=>{if(active&&stream===connection&&!fallback){onChatbotChecking();checkEmp3();fallback=setInterval(visible,60000);refresh();}};
  };
  const hide=()=>{paused=true;invalidate();closeStream();};
  const logout=event=>{
    if(event.target?.tagName==='FORM'&&new URL(event.target.action,window.location.href).pathname==='/logout'){loggingOut=true;hide();}
  };
  window.addEventListener('focus',visible);window.addEventListener('pageshow',resume);window.addEventListener('erp-auth-changed',refresh);
  document.addEventListener('visibilitychange',visible);document.addEventListener('submit',logout,true);window.addEventListener('pagehide',hide);
  connect();refresh();
  return()=>{
    active=false;hide();window.removeEventListener('focus',visible);window.removeEventListener('pageshow',resume);window.removeEventListener('erp-auth-changed',refresh);
    document.removeEventListener('visibilitychange',visible);document.removeEventListener('submit',logout,true);window.removeEventListener('pagehide',hide);
  };
}
