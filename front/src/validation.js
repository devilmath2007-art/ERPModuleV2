export const byteLength = value => new TextEncoder().encode(String(value ?? '')).length;
// Display only. Keep the original ISO value in form state and API payloads.
export const displayScoreDate = value => value ? String(value).replace('T', ' ').slice(0, 16) : '';
export const formatThreshold = value => {
  const raw = String(value ?? '').replaceAll(',', '');
  if (!/^\d*(?:\.\d*)?$/.test(raw)) return raw;
  const [whole, fraction] = raw.split('.');
  return whole.replace(/\B(?=(\d{3})+(?!\d))/g, ',') + (fraction === undefined ? '' : `.${fraction}`);
};
export function formattedNumberCaret(text, position) {
  const plainLength = text.slice(0, position).replaceAll(',', '').length;
  if (plainLength === 0) return 0;
  const formatted = formatThreshold(text);
  let count = 0;
  for (let i = 0; i < formatted.length; i++) {
    if (formatted[i] !== ',') count++;
    if (count === plainLength) return i + 1;
  }
  return formatted.length;
}
export function deleteNumberSeparator(text, start, end, key) {
  if (start !== end) return null;
  const index = key === 'Backspace' && start > 1 && text[start - 1] === ',' ? start - 2
    : key === 'Delete' && text[start] === ',' && start + 1 < text.length ? start + 1 : -1;
  if (index < 0) return null;
  return { value: text.slice(0, index) + text.slice(index + 1), caret: key === 'Backspace' ? index : start };
}
export function belowScoreGroups(rows, statistics, query) {
  if (!query.threshold) return [];
  const groups = new Map();
  const eligible = new Set((statistics?.people || []).map(person => person.name));
  const [whole, fraction = ''] = String(query.threshold).split('.');
  const scale = 10n ** BigInt(fraction.length);
  const threshold = BigInt(whole + fraction);
  for (const row of rows) {
    const below = query.basis === 'point'
      ? row.point != null && BigInt(row.point) * scale < threshold
      : eligible.has(row.name);
    if (!below) continue;
    if (!groups.has(row.name)) groups.set(row.name, { name: row.name, records: [] });
    groups.get(row.name).records.push(row);
  }
  return [...groups.values()].sort((a,b) => String(a.name ?? '').localeCompare(String(b.name ?? ''), 'ko'))
    .map(group => ({ ...group, records: group.records.slice().sort((a,b) =>
      String(a.scoreDate ?? '').localeCompare(String(b.scoreDate ?? '')) || Number(a.no) - Number(b.no)) }));
}
export const integer = (value, min, max) => /^\d+$/.test(String(value)) && Number(value) >= min && Number(value) <= max;
export function validDate(value, time = false) {
  const match = String(value).match(time ? /^(\d{4})-(\d{2})-(\d{2})T(\d{2}):(\d{2})(?::(\d{2}))?$/ : /^(\d{4})-(\d{2})-(\d{2})$/);
  if (!match) return false;
  const [, y, m, d, h = '00', minute = '00', s = '00'] = match;
  if (+y < 1 || +h > 23 || +minute > 59 || +s > 59) return false;
  const date = new Date(0); date.setUTCFullYear(+y, +m - 1, +d);
  return date.getUTCFullYear() === +y && date.getUTCMonth() === +m - 1 && date.getUTCDate() === +d;
}
export function employeeErrors(form, required = true) {
  const errors = {};
  if (!integer(form.empno, 1, 9999)) errors.empno = '사원 번호는 1~9999 정수로 입력하세요.';
  if (required && !String(form.ename ?? '').trim()) errors.ename = '사원 이름을 입력하세요.';
  if (byteLength(form.ename) > 10) errors.ename = '이름은 UTF-8 기준 10바이트 이내로 입력하세요.';
  if (byteLength(form.job) > 9) errors.job = '직무는 UTF-8 기준 9바이트 이내로 입력하세요.';
  if (form.mgr && !integer(form.mgr, 1, 9999)) errors.mgr = '관리자 번호는 1~9999 정수로 입력하세요.';
  for (const field of ['sal', 'comm']) {
    if (form[field] && (!/^\d+(?:\.\d+)?$/.test(form[field]) || Number(form[field]) > 99999.99 || /\.\d{2}.*[1-9]/.test(form[field])))
      errors[field] = '0~99999.99, 소수 둘째 자리까지 입력하세요.';
  }
  if (form.hiredate && !validDate(form.hiredate, true)) errors.hiredate = '유효한 입사 일시를 입력하세요 (연도 1~9999).';
  if (required && !form.deptno) errors.deptno = '부서를 선택하세요.';
  return errors;
}
export function scoreErrors(form, required = true) {
  const errors = {};
  if (required && !String(form.name ?? '').trim()) errors.name = '이름을 입력하세요.';
  if (byteLength(form.name) > 50) errors.name = '이름은 UTF-8 기준 50바이트 이내로 입력하세요.';
  if ((required || form.point) && !integer(form.point, 0, 1000000000)) errors.point = '점수는 0~1,000,000,000 정수로 입력하세요.';
  if ((required || form.scoreDate) && !validDate(form.scoreDate, true)) errors.scoreDate = '유효한 점수 일시를 입력하세요 (연도 1~9999).';
  return errors;
}
export function queryErrors(query) {
  const errors = {};
  for (const field of ['start', 'end']) if (query[field] && !validDate(query[field])) errors[field] = '유효한 날짜를 입력하세요.';
  if (query.start && query.end && query.start > query.end) errors.start = '시작일은 종료일 이후일 수 없습니다.';
  if (query.threshold && (!/^\d+(?:\.\d+)?$/.test(query.threshold))) errors.threshold = '기준 점수는 0 이상으로 입력하세요.';
  if (query.basis !== undefined && !['point','sum','average'].includes(query.basis)) errors.basis = '개별 점수, 합계 또는 평균 기준을 선택하세요.';
  return errors;
}
export function errorMessage(error) {
  const data = error?.response?.data;
  return typeof data === 'string' ? data : data?.message || '요청을 처리하지 못했습니다. 연결 상태와 입력값을 확인하세요.';
}
