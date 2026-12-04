import { getCurrentUser } from './authApi.js';

// 재연결과 포커스 복귀에서도 재조회하여 놓친 변경 알림을 복구한다.
export function watchCurrentUser({ onUser, onChecking = () => {}, onError }) {
  let active = true, revision = 0, stream, fallback, username, loggingOut=false;
  const refresh = () => {
    if (loggingOut) return;
    const current = ++revision;
    onChecking();
    getCurrentUser().then(({ data }) => {
      if (active && current === revision) {
        if (username !== undefined && username !== data.username) {
          stream?.close(); clearInterval(fallback); fallback = undefined; connect();
        }
        username = data.username;
        onUser(data);
        if (!stream) connect();
        if (typeof window.dispatchEvent === 'function' && typeof CustomEvent !== 'undefined') {
          window.dispatchEvent(new CustomEvent('erp-current-user', {detail: data}));
          if (data.role === 'DEVELOPER') window.dispatchEvent(new CustomEvent('erp-approvals-changed'));
        }
      }
    }).catch(error => {
      if (!active || current !== revision) return;
      if (error?.response?.status === 401) {
        stream?.close(); stream=undefined; clearInterval(fallback); fallback=undefined;
        if (typeof window.dispatchEvent === 'function' && typeof CustomEvent !== 'undefined') window.dispatchEvent(new CustomEvent('erp-current-user',{detail:null}));
      }
      onError(error);
    });
  };
  const visible = () => { if (document.visibilityState === 'visible') refresh(); };
  for (const event of ['focus', 'pageshow', 'erp-auth-changed']) window.addEventListener(event, refresh);
  document.addEventListener('visibilitychange', visible);
  const connect = () => {
    if (typeof EventSource === 'undefined') return;
    const connection = new EventSource('/api/auth/events'); stream = connection;
    connection.addEventListener('permissions-changed', () => { if (active && stream === connection) refresh(); });
    connection.addEventListener('approval-pending-changed', () => { if (active && stream === connection) refresh(); });
    connection.addEventListener('session-ended', event => {
      if (!active || stream !== connection) return;
      connection.close();stream=undefined;clearInterval(fallback);fallback=undefined;
      if(event?.data==='logout') { loggingOut=true;revision++;onError({response:{status:401}}); }
      else refresh();
    });
    connection.onopen = () => {
      if (active && stream === connection) { clearInterval(fallback); fallback = undefined; refresh(); }
    };
    connection.onerror = () => {
      if (active && stream === connection && !fallback) { fallback = setInterval(visible, 60_000); refresh(); }
    };
  };
  connect();
  const hide = () => { stream?.close();stream=undefined;clearInterval(fallback);fallback=undefined; };
  const logout = event => {
    if(event.target?.tagName === 'FORM' && new URL(event.target.action,window.location.href).pathname === '/logout') {
      loggingOut=true;revision++;hide();
    }
  };
  document.addEventListener('submit',logout,true);
  window.addEventListener('pagehide',hide);
  refresh();
  return () => {
    active = false; revision++; stream?.close(); clearInterval(fallback);
    window.removeEventListener('pagehide',hide);
    document.removeEventListener('submit',logout,true);
    for (const event of ['focus', 'pageshow', 'erp-auth-changed']) window.removeEventListener(event, refresh);
    document.removeEventListener('visibilitychange', visible);
  };
}
