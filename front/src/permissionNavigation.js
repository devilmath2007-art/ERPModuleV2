import { domainAccess, describeDomain } from './authorization.js';

const domains = [['DEPT', '/DeptSelectView', '부서 관리'], ['EMP', '/EmpSelectView', '사원 관리'], ['EMP2', '/Emp2SelectView', '점수 관리']];
export function syncPermissionNavigation(user) {
  const nav = document.querySelector('.navigation-links');
  if (!nav) return;
  const menus = [...domains, ['ADMIN', '/AccountPermissionsView', '계정 권한 관리']];
  for (const [domain, href, label] of menus) {
    let link = nav.querySelector(`[data-domain-menu="${domain}"]`);
    const visible = domain === 'ADMIN' ? user.role === 'DEVELOPER' : domainAccess(user, domain).visible;
    if (!visible) { link?.remove(); continue; }
    if (!link) {
      link = document.createElement('a'); link.dataset.domainMenu = domain;
      link.href = href; link.textContent = label;
      const next = menus.slice(menus.findIndex(item => item[0] === domain) + 1)
        .map(item => nav.querySelector(`[data-domain-menu="${item[0]}"]`)).find(Boolean);
      nav.insertBefore(link, next || nav.querySelector('[data-current-identity]'));
    }
  }
  const identity = nav.querySelector('[data-current-identity]');
  if (identity) identity.textContent = user.username ? `로그인: ${user.username} · ROLE: ${user.role}` : '로그인 정보를 확인할 수 없습니다.';
}
export function syncHomeCards(user) {
  const grid = document.querySelector('.menu-grid');
  if (!grid) return;
  for (const [domain, href, label] of domains) {
    const access = domainAccess(user, domain);
    let card = grid.querySelector(`[data-domain-card="${domain}"]`);
    if (!access.visible && !card) continue;
    if (!card) {
      card = document.createElement('a'); card.className = 'menu-card';
      card.dataset.domainCard = domain; card.href = href;
      const eyebrow = document.createElement('span'); eyebrow.className = 'eyebrow'; eyebrow.textContent = domain;
      const title = document.createElement('h2'); title.textContent = label;
      const description = document.createElement('p'); description.dataset.domainDescription = domain;
      const action = document.createElement('span'); action.className = 'card-action'; action.textContent = `${label} 열기 →`;
      card.append(eyebrow, title, description, action);
      const next = domains.slice(domains.findIndex(item => item[0] === domain) + 1)
        .map(item => grid.querySelector(`[data-domain-card="${item[0]}"]`)).find(Boolean);
      grid.insertBefore(card, next || null);
    }
    card.hidden = !access.visible; card.style.display = access.visible ? '' : 'none';
    card.querySelector('[data-domain-description]').textContent = describeDomain(domain, access);
  }
}
