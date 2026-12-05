import { useState, useEffect, useRef } from 'react';
import { Alert, Button, Form, Modal, Table } from 'react-bootstrap';
import { getAllScores, getScoreById, getStatistics, createScore, updateScore, deleteScore, uploadScores } from '../api/emp2Api.js';
import { scoreErrors, queryErrors, errorMessage, validDate, displayScoreDate, formatThreshold, belowScoreGroups } from '../validation.js';
import Fields from '../Fields.jsx';
import DistributionPanel from './DistributionPanel.jsx';

const EMPTY = { name:'', point:'', scoreDate:'' };
const QUERY = { start:'',end:'',basis:'point',threshold:'' };
export default function Emp2({ access = {}, authChecking = false } = {}) {
  const [rows,setRows] = useState([]), [statistics,setStatistics] = useState(null);
  const [query,setQuery] = useState({...QUERY}), [queryError,setQueryError] = useState({});
  const [appliedQuery,setAppliedQuery] = useState({...QUERY}), [searching,setSearching] = useState(false);
  const [resultRevision,setResultRevision] = useState(0);
  const resultRef = useRef(null);
  const [form,setForm] = useState({...EMPTY}), [errors,setErrors] = useState({}), [mode,setMode] = useState(null);
  const [busy,setBusy] = useState(false), [serverError,setServerError] = useState(''), [message,setMessage] = useState('');
  const [file,setFile] = useState(null), [uploadResult,setUploadResult] = useState(null);
  const [dateMode,setDateMode] = useState('auto'), [uploadDate,setUploadDate] = useState('');
  const params = value => Object.fromEntries(Object.entries(value).filter(([,v])=>v !== ''));
  const load = async (value = query, scroll = false) => {
    if (!access.read) return;
    const invalid=queryErrors(value); setQueryError(invalid); if(Object.keys(invalid).length) return;
    setServerError('');setSearching(true);
    const statsQuery=value.basis==='point' ? {...value,basis:'sum',threshold:''} : value;
    try { const [list,stats]=await Promise.all([getAllScores(params({start:value.start,end:value.end})),getStatistics(params(statsQuery))]);
      setRows(list.data);setStatistics(stats.data);setAppliedQuery({...value});
      if (scroll) setResultRevision(previous=>previous+1);
    } catch(error) {setServerError(errorMessage(error));} finally {setSearching(false);}
  };
  useEffect(()=>{load(QUERY);},[access.read]);
  useEffect(()=>{if(resultRevision>0) resultRef.current?.scrollIntoView({behavior:'smooth',block:'start'});},[resultRevision]);
  const close=()=>setMode(null);
  const open=async(next,row)=>{
    if (!access[{detail:'read',create:'create',edit:'update',delete:'delete'}[next]]) return;
    setErrors({});setServerError('');
    if(!row){ const now=new Date(); const local=new Date(now.getTime()-now.getTimezoneOffset()*60000).toISOString().slice(0,19);
      setForm({...EMPTY,scoreDate:local});setMode(next);return; }
    if(!access.read){setForm({...EMPTY,no:String(row.no)});setMode(next);return;}
    try { const response=await getScoreById(row.no); const score=response.data;
      setForm({...score,name:score.name ?? '',point:score.point == null ? '' : String(score.point),scoreDate:score.scoreDate ?? ''});setMode(next);
    }catch(error){setServerError(errorMessage(error));}
  };
  const change=event=>{const {name,value}=event.target;
    const originalValue=name==='point' ? value.replaceAll(',','')
      : name==='scoreDate' && value === form.scoreDate.slice(0,16) ? form.scoreDate : value;
    const next={...form,[name]:originalValue};setForm(next);
    setErrors(prev=>({...prev,[name]:scoreErrors(next,false)[name]}));setServerError('');};
  const blur=event=>{const name=event.target.name;setErrors(prev=>({...prev,[name]:scoreErrors(form)[name]}));};
  const save=async event=>{
    if (!access[{create:'create',edit:'update',delete:'delete'}[mode]]) { event.preventDefault(); return; }
    event.preventDefault();if(busy)return;
    if(mode === 'delete' || (mode === 'edit' && !access.read)) {
      if(!Number.isSafeInteger(Number(form.no)) || Number(form.no) < 1){setErrors({no:'점수 번호를 양의 정수로 입력하세요.'});return;}
      if(mode === 'delete'){await remove({no:form.no});return;}
    }
    const invalid=scoreErrors(form);setErrors(invalid);if(Object.keys(invalid).length)return;
    const payload={name:form.name,point:Number(form.point),scoreDate:form.scoreDate};
    setBusy(true);setServerError('');
    try{if(mode==='create')await createScore(payload);else await updateScore(form.no,payload);
      setMessage('점수를 저장했습니다.');close();await load();
    }catch(error){setServerError(errorMessage(error));}finally{setBusy(false);}
  };
  const remove=async row=>{
    if (!access.delete) return;
    if(busy || !window.confirm(`${row.no}번 점수를 삭제하시겠습니까?`))return;
    setBusy(true);setServerError('');
    try{await deleteScore(row.no);setMessage('점수를 삭제했습니다.');close();await load();}
    catch(error){setServerError(errorMessage(error));}finally{setBusy(false);}
  };
  const upload=async event=>{
    if (!access.create) { event.preventDefault(); return; }
    event.preventDefault();if(busy)return;
    if(!file){setUploadResult({successCount:0,failureCount:0,errors:['CSV 파일을 선택하세요.']});return;}
    if(dateMode==='manual' && (!/^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}$/.test(uploadDate) || !validDate(uploadDate,true))){
      setUploadResult({successCount:0,failureCount:0,errors:['수동 날짜·시간을 년·월·일·시·분까지 올바르게 입력하세요.']});return;
    }
    if(!window.confirm('CSV의 점수 기록을 Oracle에 등록하시겠습니까? 한 행이라도 오류가 있으면 전체 취소합니다.'))return;
    setBusy(true);setUploadResult(null);
    try{const response=await uploadScores(file,dateMode,uploadDate);setUploadResult(response.data);await load();}
    catch(error){setUploadResult(error?.response?.data?.errors ? error.response.data : {successCount:0,failureCount:'산정 불가',errors:[errorMessage(error)]});}
    finally{setBusy(false);}
  };
  const selectFile=event=>{
    setFile(event.target.files?.[0] || null);
    setUploadResult(null);
  };
  const changeUploadMode=event=>{setDateMode(event.target.value);setUploadResult(null);};
  const changeUploadDate=event=>{setUploadDate(event.target.value);setUploadResult(null);};
  const fields=[{name:'name',label:'이름',required:true},{name:'point',label:'점수',required:true,formattedNumber:true,displayValue:formatThreshold(form.point)},
    {name:'scoreDate',label:'점수 일시',required:true,type:'datetime-local',min:'0001-01-01T00:00',max:'9999-12-31T23:59',step:60,displayValue:form.scoreDate.slice(0,16)}];
  const queryFields=[{name:'start',label:'시작일',type:'date',min:'0001-01-01',max:'9999-12-31'},
    {name:'end',label:'종료일',type:'date',min:'0001-01-01',max:'9999-12-31'},
    {name:'basis',label:'미달 판정 기준',options:[{value:'point',label:'개별 점수'},{value:'sum',label:'합계'},{value:'average',label:'평균'}]},
    {name:'threshold',label:'기준 점수',formattedNumber:true,displayValue:formatThreshold(query.threshold)}];
  const changeQuery=event=>{const {name,value}=event.target;const next={...query,[name]:name==='threshold'?value.replaceAll(',',''):value};setQuery(next);setQueryError(queryErrors(next));};
  const average=value=>value == null ? '데이터 없음' : formatThreshold(Number(value).toFixed(2));
  const belowGroups=belowScoreGroups(rows,statistics,appliedQuery);
  const belowRecords=belowGroups.reduce((count,group)=>count+group.records.length,0);
  return <section className="container emp2-page"><h1>점수 관리</h1>
    {access.read&&<details><summary>점수 구간 분포 분석</summary><DistributionPanel disabled={authChecking||busy}/></details>}
    {message&&<Alert variant="success">{message}</Alert>}{serverError&&!mode&&<Alert variant="danger">{serverError}</Alert>}
    {access.read && <><Form onSubmit={event=>{event.preventDefault();load(query,true);}} noValidate className="border rounded p-3 mb-2 emp2-search">
      <h2 className="h5 mb-2">미달자 검색</h2>
      <div className="row">{queryFields.map(field=><div className="col-md-3" key={field.name}><Fields fields={[field]} form={query} errors={queryError} onChange={changeQuery} onBlur={()=>setQueryError(queryErrors(query))}/></div>)}</div>
      <Button type="submit" disabled={searching}>{searching?'검색 중...':'검색'}</Button>{' '}<Button variant="outline-secondary" disabled={searching} onClick={()=>{setQuery({...QUERY});load(QUERY,true);}}>조건 초기화</Button>
      <p className="small mb-0 mt-2">시작일·종료일을 포함하며 기준 점수보다 작은 값을 찾습니다. 개별 점수는 각 기록을 판정하고, 합계·평균은 기존 이름별 계산을 사용합니다.</p>
    </Form>
    <section ref={resultRef} id="emp2-search-results" aria-labelledby="emp2-results-title" className="emp2-results border border-primary rounded p-3 mb-3">
      <h2 id="emp2-results-title" className="h5">미달자 검색 결과</h2>
      <div role="status" aria-live="polite" className="d-flex flex-wrap gap-4 mb-2">
        <div><span>미달 인원</span><div><strong className="display-5 fw-bold text-danger">{belowGroups.length}</strong><span className="fs-4">명</span></div></div>
        <div><span>미달 기록</span><div><strong className="display-5 fw-bold text-danger">{belowRecords}</strong><span className="fs-4">건</span></div></div>
      </div>
      <p className="small mb-2">{appliedQuery.threshold ? `${appliedQuery.basis==='point'?'개별 점수':appliedQuery.basis==='sum'?'합계':'평균'} ${formatThreshold(appliedQuery.threshold)} 미만` : '기준 점수를 입력하고 검색하세요.'} · 같은 이름은 한 명으로 집계합니다. 합계·평균 모드의 기록 수는 해당 이름의 선택 기간 내 기록 수입니다.</p>
      {!belowGroups.length&&<p className="mb-0">미달 검색 결과가 없습니다. 0명 · 0건</p>}
      {belowGroups.map((group,index)=><section key={index} className="border-top pt-2 mt-2">
        <h3 className="h6"><span className="text-danger fw-semibold">{group.name ?? '이름 없음'}</span> <span className="badge bg-danger ms-2">미달 {group.records.length}회</span></h3>
        <Table bordered size="sm" responsive className="mb-0"><thead><tr><th>점수 번호</th><th>날짜·시간</th><th>점수</th></tr></thead>
          <tbody>{group.records.map(record=><tr key={record.no}><td>{record.no}</td><td>{displayScoreDate(record.scoreDate)}</td><td>{record.point == null ? '미입력' : formatThreshold(record.point)}</td></tr>)}</tbody>
        </Table>
      </section>)}
    </section>
    </>}
    <h2 className="h4">점수 관리 기능</h2>
    {!access.read && access.update && <Button className="mb-3 me-2" onClick={()=>open('edit')}>점수 수정</Button>}
    {!access.read && access.delete && <Button className="mb-3 me-2" variant="outline-danger" onClick={()=>open('delete')}>점수 삭제</Button>}
    {access.create && <><Button className="mb-3" onClick={()=>open('create')}>점수 등록</Button>
    <span className="ms-2">한 건씩 입력하려면 점수 등록, 여러 건은 아래 CSV 업로드를 사용하세요.</span>
    <section id="csv-upload" aria-labelledby="csv-upload-title" className="border border-primary rounded bg-light p-3 mb-4">
      <h2 id="csv-upload-title">CSV 업로드 (점수 일괄 등록)</h2>
      <p>UTF-8 CSV 헤더: NAME,POINT,SCORE_DATE 또는 순위,닉네임,점수. 순위는 저장하지 않으며 점수의 천 단위 쉼표는 자동 제거합니다. 아래에서 선택한 날짜·시간을 CSV 내부 SCORE_DATE보다 우선하여 파일 전체에 동일하게 적용합니다. 자동은 서버의 업로드 시각이며, 자동·수동 모두 초는 00으로 저장합니다. NO는 입력하지 않습니다. 이름·점수·일시가 같은 기록이 파일 또는 DB에 있으면 거부하며 한 행이라도 오류가 있으면 전체 취소합니다.</p>
      <Form onSubmit={upload} noValidate><Form.Group controlId="csvFile"><Form.Label>CSV 파일 선택</Form.Label>
        <Form.Control type="file" accept=".csv,text/csv" disabled={busy} onChange={selectFile} aria-describedby="csv-file-name"/>
      </Form.Group>
      <p id="csv-file-name" role="status" className="mt-2">{file ? `선택한 파일: ${file.name}` : '선택한 파일 없음'}</p>
      <fieldset className="mb-3" disabled={busy}><legend className="fs-6">업로드 날짜·시간</legend>
        <Form.Check type="radio" id="csv-date-auto" name="csvDateMode" value="auto" label="자동 날짜·시간 입력" checked={dateMode==='auto'} onChange={changeUploadMode}/>
        <Form.Check type="radio" id="csv-date-manual" name="csvDateMode" value="manual" label="수동 날짜·시간 입력" checked={dateMode==='manual'} onChange={changeUploadMode}/>
        {dateMode==='manual'&&<Form.Group controlId="csv-upload-date" className="mt-2"><Form.Label>수동 날짜·시간 (년·월·일·시·분)</Form.Label>
          <Form.Control type="datetime-local" step="60" min="0001-01-01T00:00" max="9999-12-31T23:59" value={uploadDate} onChange={changeUploadDate}/>
        </Form.Group>}
      </fieldset>
      <Button type="submit" disabled={busy}>{busy ? '처리 중...' : 'CSV 업로드 실행'}</Button></Form>
      {uploadResult&&<Alert className="mt-3 mb-0" variant={uploadResult.errors?.length?'danger':'success'}>
        <p>성공: {uploadResult.successCount} · 실패: {uploadResult.failureCount}</p>
        {!!uploadResult.errors?.length&&<ul>{uploadResult.errors.map((error,index)=><li key={index}>{error}</li>)}</ul>}
      </Alert>}
    </section>
    </>}
    {access.read && <><p>시작일·종료일을 포함합니다. 이름이 같은 기록은 한 사람으로 집계하며 평균에서 NULL 점수는 제외합니다. 기준 미달은 엄격한 미만이며 평균 판정은 반올림 전 값으로 계산합니다.</p>
    <div className="table-responsive"><Table striped bordered><thead><tr>{['번호','이름','점수','점수 일시','작업'].map(x=><th key={x}>{x}</th>)}</tr></thead>
    <tbody>{rows.map(row=><tr key={row.no}><td>{row.no}</td><td>{row.name}</td><td>{formatThreshold(row.point)}</td><td>{displayScoreDate(row.scoreDate)}</td><td>
      <Button size="sm" variant="outline-primary" onClick={()=>open('detail',row)}>상세</Button>{' '}
      {access.update && <Button size="sm" variant="outline-secondary" onClick={()=>open('edit',row)}>수정</Button>}{' '}
      {access.delete && <Button size="sm" variant="outline-danger" disabled={busy} onClick={()=>remove(row)}>삭제</Button>}
    </td></tr>)}</tbody></Table>{!rows.length&&<p>등록된 점수가 없습니다. 조회 조건이 있으면 해당 기간의 결과가 없습니다.</p>}</div>
    <h2>점수 통계</h2>{statistics&&<>
      <p>조회 기록: {statistics.recordCount}건 · 점수 입력: {statistics.pointCount}건 · 전체 합계: {formatThreshold(statistics.total)} · 전체 평균: {average(statistics.average)}</p>
      {!statistics.people.length?<p>결과 없음</p>:<div className="table-responsive"><Table bordered><thead><tr>{['이름','기록 수','점수 입력 수','합계','평균'].map(x=><th key={x}>{x}</th>)}</tr></thead>
        <tbody>{statistics.people.map((person,index)=><tr key={index}><td>{person.name ?? '이름 없음'}</td><td>{person.recordCount}</td><td>{person.pointCount}</td><td>{formatThreshold(person.total)}</td><td>{average(person.average)}</td></tr>)}</tbody></Table></div>}
      <p>전체 합계·평균은 선택 기간의 전체 기록 기준입니다.</p></>}</>}
    <Modal show={!!mode && !authChecking} onHide={busy?undefined:close}><Modal.Header closeButton={!busy}><Modal.Title>점수 {mode==='create'?'등록':mode==='edit'?'수정':mode==='delete'?'삭제':'상세'}</Modal.Title></Modal.Header><Modal.Body>
      {serverError&&<Alert variant="danger">{serverError}</Alert>}<p>{form.no?`번호: ${form.no}`:mode==='create'?'번호는 자동 생성됩니다.':''}</p>
      {mode==='detail'&&<p>점수 일시: {displayScoreDate(form.scoreDate)}</p>}
      <Form onSubmit={save} noValidate><Fields fields={mode==='delete'?[{name:'no',label:'점수 번호',required:true}]:mode==='detail'?fields.filter(field=>field.name!=='scoreDate'):[...(!access.read&&mode==='edit'?[{name:'no',label:'점수 번호',required:true}]:[]),...fields]} form={form} errors={errors} onChange={change} onBlur={blur} disabled={busy||mode==='detail'}/>
        {access[{create:'create',edit:'update',delete:'delete'}[mode]]&&<Button type="submit" disabled={busy}>{mode==='delete'?'삭제':'저장'}</Button>}{' '}<Button variant="secondary" disabled={busy} onClick={close}>닫기</Button>
      </Form></Modal.Body></Modal>
  </section>;
}
