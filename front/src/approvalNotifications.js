import { getPendingAccounts } from './api/registrationApi.js';

// 인증 화면 공통 알림. authState의 기존 SSE 연결 한 개를 재사용한다.
export function startApprovalNotifications() {
  let revision=0;
  const userChanged=async event=>{
    const current=++revision;
    const link=document.querySelector('[data-domain-menu="ADMIN"]');
    const old=link?.querySelector('[data-approval-count]');
    if(event.detail?.role!=='DEVELOPER'){old?.remove();return;}
    if(!link)return;
    let badge=old;
    if(!badge){badge=document.createElement('span');badge.dataset.approvalCount='';badge.setAttribute('aria-live','polite');link.append(badge);}
    badge.textContent=' · 승인 대기 확인 중';
    try{
      const {data}=await getPendingAccounts();
      if(current===revision) badge.textContent=` · 승인 대기 ${data.length}건`;
    }catch{if(current===revision)badge.textContent=' · 승인 대기 확인 필요';}
  };
  window.addEventListener('erp-current-user',userChanged);
  return()=>{revision++;window.removeEventListener('erp-current-user',userChanged);};
}
