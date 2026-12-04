export function domainAccess(user, domain) {
  const permitted = action => user?.role === 'DEVELOPER'
    || (user?.role === 'USER' && action === 'READ' && user.permissions?.includes(`${domain}_READ`))
    || (user?.role === 'OPERATOR' && Array.isArray(user.permissions) && user.permissions.includes(`${domain}_${action}`));
  const access = { read: permitted('READ'), create: permitted('CREATE'), update: permitted('UPDATE'), delete: permitted('DELETE') };
  return { ...access, visible: Object.values(access).some(Boolean) };
}

// 권한 판단은 domainAccess에서 수행하고, 이 함수는 그 결과를 문구로만 표현한다.
export function describeDomain(domain, access) {
  const actions = [];
  if (access.read) actions.push(domain === 'EMP2' ? '조회·기간 검색·통계' : '조회');
  if (access.create) actions.push(domain === 'EMP2' ? '등록·CSV 업로드' : '등록');
  if (access.update) actions.push('수정');
  if (access.delete) actions.push('삭제');
  if (!actions.length) return '이용 가능한 기능이 없습니다.';
  return `${{ DEPT: '부서', EMP: '사원', EMP2: '점수' }[domain]} ${actions.join('·')} 기능을 사용할 수 있습니다.`;
}
