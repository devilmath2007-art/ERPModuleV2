import { useState, useEffect, useRef } from 'react';
import { Alert, Button, Form, Modal, Table } from 'react-bootstrap';
import { getAllEmps, getEmpById, checkEmpNumber, createEmp, updateEmp, deleteEmp } from '../api/empApi.js';
import { getAllDepts } from '../api/deptApi.js';
import { employeeErrors, errorMessage } from '../validation.js';
import Fields from '../Fields.jsx';

const EMPTY = { empno:'', ename:'', job:'', mgr:'', hiredate:'', sal:'', comm:'', deptno:'' };
export default function Emp({ access = {}, canReadDepartments = false, authChecking = false } = {}) {
  const [rows,setRows] = useState([]), [departments,setDepartments] = useState([]);
  const [form,setForm] = useState({...EMPTY}), [errors,setErrors] = useState({});
  const [mode,setMode] = useState(null), [message,setMessage] = useState(''), [serverError,setServerError] = useState('');
  const [busy,setBusy] = useState(false), [duplicate,setDuplicate] = useState({ value:null, checking:false });
  const version = useRef(0);
  const load = async () => {
    try { const [emps,depts] = await Promise.all([
      access.read ? getAllEmps() : Promise.resolve({data:[]}),
      canReadDepartments ? getAllDepts() : Promise.resolve({data:[]})
    ]); setRows(emps.data); setDepartments(depts.data); }
    catch(error) { setServerError(errorMessage(error)); }
  };
  useEffect(() => { load(); }, [access.read, canReadDepartments]);
  const close = () => { version.current++; setMode(null); setDuplicate({value:null,checking:false}); };
  const open = async (next, row) => {
    if (!access[{detail:'read',create:'create',edit:'update',delete:'delete'}[next]]) return;
    version.current++; setDuplicate({value:null,checking:false}); setErrors({}); setServerError('');
    if (!row) { setForm({...EMPTY}); setMode(next); return; }
    if (!access.read) { setForm({...EMPTY,empno:String(row.empno)}); setMode(next); return; }
    try { const response = await getEmpById(row.empno); const value = response.data;
      setForm(Object.fromEntries(Object.keys(EMPTY).map(key => [key, value[key] == null ? '' : String(value[key])]))); setMode(next);
    } catch(error) { setServerError(errorMessage(error)); }
  };
  const change = event => {
    const {name,value} = event.target; const next = {...form,[name]:value}; setForm(next);
    setErrors(prev => ({...prev,[name]:employeeErrors(next,false)[name]})); setServerError('');
    if (name === 'empno') { version.current++; setDuplicate({value:null,checking:false}); }
  };
  const check = async () => {
    if (!access.read || mode !== 'create' || employeeErrors(form).empno) return false;
    const current = ++version.current, value = String(Number(form.empno)); setDuplicate({value:null,checking:true});
    try { const response = await checkEmpNumber(Number(value));
      if (current !== version.current) return false;
      if (typeof response.data.exists !== 'boolean') throw new Error();
      setDuplicate({value:response.data.exists ? null : value,checking:false});
      setErrors(prev=>({...prev,empno:response.data.exists ? '이미 사용 중인 사원 번호입니다.' : undefined}));
      return !response.data.exists;
    } catch { if(current === version.current) { setDuplicate({value:null,checking:false}); setErrors(prev=>({...prev,empno:'중복 확인에 실패했습니다. 다시 확인하세요.'})); } return false; }
  };
  const blur = event => {
    const name = event.target.name; setErrors(prev=>({...prev,[name]:employeeErrors(form)[name]}));
    if(name === 'empno' && mode === 'create') check();
  };
  const save = async event => {
    if (!access[{create:'create',edit:'update',delete:'delete'}[mode]]) { event.preventDefault(); return; }
    event.preventDefault(); if(busy || duplicate.checking) return;
    if(mode === 'delete') {
      const error = employeeErrors(form).empno;
      if(error) {setErrors({empno:error});return;}
      await remove({empno:Number(form.empno)}); return;
    }
    const next = employeeErrors(form); if(canReadDepartments && form.deptno && !departments.some(d=>String(d.deptno) === form.deptno)) next.deptno='존재하지 않는 부서입니다.';
    setErrors(next); if(Object.keys(next).length) return;
    setBusy(true); setServerError('');
    try {
      if(mode === 'create' && access.read && duplicate.value !== String(Number(form.empno)) && !(await check())) return;
      const payload = {...form,empno:Number(form.empno),deptno:Number(form.deptno),mgr:form.mgr ? Number(form.mgr) : null,
        sal:form.sal || null,comm:form.comm || null,hiredate:form.hiredate || null,job:form.job || null};
      if(mode === 'create') await createEmp(payload); else await updateEmp(payload.empno,payload);
      setMessage('사원 정보를 저장했습니다.'); close(); await load();
    } catch(error) { setServerError(errorMessage(error)); } finally { setBusy(false); }
  };
  const remove = async row => {
    if (!access.delete) return;
    if(busy || !window.confirm(`${row.empno}번 사원을 삭제하시겠습니까?`)) return;
    setBusy(true); setServerError('');
    try { await deleteEmp(row.empno); setMessage('사원을 삭제했습니다.'); close(); await load(); }
    catch(error) { setServerError(errorMessage(error)); } finally {setBusy(false);}
  };
  const fields = [
    {name:'empno',label:'사원 번호',required:true,readOnly:mode === 'detail' || (mode === 'edit' && access.read)}, {name:'ename',label:'이름',required:true},
    {name:'job',label:'직무'}, {name:'mgr',label:'관리자 번호'},
    {name:'hiredate',label:'입사 일시',type:'datetime-local',step:1,min:'0001-01-01T00:00:00',max:'9999-12-31T23:59:59'},
    {name:'sal',label:'급여'}, {name:'comm',label:'수당'},
    {name:'deptno',label:canReadDepartments?'부서':'부서 번호',required:true,...(canReadDepartments ? {options:departments.map(d=>({value:String(d.deptno),label:`${d.deptno} / ${d.dname}`}))} : {})}
  ];
  return <section className="container py-3"><h1>사원 관리</h1>
    {message && <Alert variant="success">{message}</Alert>}{serverError && !mode && <Alert variant="danger">{serverError}</Alert>}
    <div className="d-flex gap-2 mb-3">{access.create && <Button onClick={()=>open('create')}>사원 등록</Button>}
      {!access.read && access.update && <Button onClick={()=>open('edit')}>사원 수정</Button>}
      {!access.read && access.delete && <Button variant="outline-danger" onClick={()=>open('delete')}>사원 삭제</Button>}
      {access.read && <Button variant="outline-secondary" onClick={load}>목록 새로고침</Button>}</div>
    {access.read && <div className="table-responsive"><Table striped bordered hover><thead><tr>{['번호','이름','직무','부서','급여','작업'].map(x=><th key={x}>{x}</th>)}</tr></thead>
    <tbody>{rows.map(row=><tr key={row.empno}><td>{row.empno}</td><td>{row.ename}</td><td>{row.job}</td><td>{row.deptno}</td><td>{row.sal}</td><td>
      <Button size="sm" variant="outline-primary" onClick={()=>open('detail',row)}>상세</Button>{' '}
      {access.update && <Button size="sm" variant="outline-secondary" onClick={()=>open('edit',row)}>수정</Button>}{' '}
      {access.delete && <Button size="sm" variant="outline-danger" disabled={busy} onClick={()=>remove(row)}>삭제</Button>}
    </td></tr>)}</tbody></Table>{!rows.length && <p>등록된 사원이 없습니다.</p>}</div>}
    <Modal show={!!mode && !authChecking} onHide={busy ? undefined : close}><Modal.Header closeButton={!busy}><Modal.Title>사원 {mode === 'create' ? '등록' : mode === 'edit' ? '수정' : mode === 'delete' ? '삭제' : '상세'}</Modal.Title></Modal.Header><Modal.Body>
      {serverError && <Alert variant="danger">{serverError}</Alert>}
      <Form onSubmit={save} noValidate><Fields fields={mode === 'delete' ? [fields[0]] : fields} form={form} errors={errors} onChange={change} onBlur={blur} disabled={busy || mode === 'detail'} />
      {duplicate.checking && <p role="status">사원 번호 중복 확인 중입니다.</p>}
      {duplicate.value && <p role="status">사용 가능한 사원 번호입니다.</p>}
      <p>{mode === 'create' || mode === 'edit' ? '이름·직무는 UTF-8 바이트 기준입니다. 선택 항목은 비워 둘 수 있습니다.' : mode === 'delete' ? '입력한 사원 번호의 정보를 삭제합니다.' : '사원 정보를 조회하는 화면입니다.'}</p>
      {access[{create:'create',edit:'update',delete:'delete'}[mode]] && <Button type="submit" disabled={busy || duplicate.checking}>{mode === 'delete' ? '삭제' : '저장'}</Button>}{' '}<Button variant="secondary" disabled={busy} onClick={close}>닫기</Button>
      </Form></Modal.Body></Modal>
  </section>;
}
