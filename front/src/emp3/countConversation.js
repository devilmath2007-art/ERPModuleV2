export const initialConversation=()=>({messages:[],revision:0,busy:false,resetting:false,needsReset:true,error:'',result:null,budget:undefined,maxBudget:undefined});

// Keep request sequencing outside rendering so even an abort-ignoring transport cannot restore old data.
export function createConversation(api,publish){
 let state=initialConversation(),epoch=0,flight,disposed=false;
 const update=changes=>{state={...state,...changes};if(!disposed)publish(state);};
 const cancel=()=>{epoch++;flight?.abort();flight=null;};
 const invalidate=()=>{cancel();update({...initialConversation(),error:'권한·화면 상태가 변경되어 이전 결과를 지웠습니다. 새 대화를 시작하세요.'});};
 const request=async(kind,body)=>{
  if(disposed||(state.busy&&(kind==='turn'||state.resetting))||(kind==='turn'&&state.needsReset))return false;
  cancel();const version=epoch,abort=new AbortController();flight=abort;
  update({...((kind==='reset')?initialConversation():{messages:[...state.messages,{role:'user',text:body.message}]}),busy:true,resetting:kind==='reset',error:'',result:null});
  try{
   const {data}=await (kind==='reset'?api.reset(abort.signal):api.turn({...body,revision:state.revision},abort.signal));
   if(disposed||version!==epoch||abort.signal.aborted)return false;
   if(kind==='reset'){
    if(data.status!=='RESET'||data.revision!==0)throw Error('Invalid reset response');
    update({...initialConversation(),needsReset:false});
   }else{
    if(!Number.isSafeInteger(data.revision)||data.revision!==state.revision+1)throw Error('Invalid response revision');
    if(data.status==='COUNT_RESULT'&&(!Number.isSafeInteger(data.headcount)||data.headcount<0||typeof data.organization!=='string'||typeof data.asOf!=='string'||typeof data.countBasis!=='string'||typeof data.synthetic!=='boolean'))throw Error('Invalid count response');

    if(data.status==='DEPT_COUNT_RESULT'){
     if(typeof data.dataset!=='string'||data.dataset!==body.dataset||typeof data.asOf!=='string'
      ||data.organizationScope!=='AUTHORIZED'||data.includeDescendants!==false||data.complete!==true
      ||typeof data.countBasis!=='string'||typeof data.synthetic!=='boolean'||!Array.isArray(data.organizations)
      ||data.organizations.length>500||new Set(data.organizations.map(o=>o?.id)).size!==data.organizations.length
      ||!data.organizations.every(o=>o&&typeof o.id==='string'&&typeof o.name==='string'&&Number.isSafeInteger(o.headcount)&&o.headcount>=0))throw Error('Invalid department count response');
    }

    if(data.status==='DEPT_SALARY_RESULT'){
     const count=n=>Number.isSafeInteger(n)&&n>=0;
     const average=(v,n)=>n===0?v===null:typeof v==='string'&&/^\d+\.\d{2}$/.test(v);
     if(data.dataset!==body.dataset||typeof data.asOf!=='string'||data.currency!=='KRW'
      ||data.organizationScope!=='AUTHORIZED'||data.includeDescendants!==true||data.complete!==true
      ||typeof data.salaryBasis!=='string'||typeof data.synthetic!=='boolean'
      ||!count(data.included)||!count(data.excluded)||!count(data.ungrouped)||!average(data.average,data.included)
      ||!Array.isArray(data.organizations)||data.organizations.length>500
      ||new Set(data.organizations.map(o=>o?.id)).size!==data.organizations.length
      ||!data.organizations.every(o=>o&&typeof o.id==='string'&&typeof o.name==='string'&&count(o.included)&&count(o.excluded)&&average(o.average,o.included))
      ||data.organizations.reduce((s,o)=>s+o.included,0)!==data.included
      ||data.organizations.reduce((s,o)=>s+o.excluded,0)!==data.excluded)throw Error('Invalid salary comparison response');
    }

    if(data.status==='DEPT_RANK_RESULT'){
     const headcount=data.metric==='HEADCOUNT';
     const salary=data.metric==='ANNUAL_BASE';
     if(data.dataset!==body.dataset||typeof data.asOf!=='string'
      ||!(headcount||salary)||!['MAX','MIN'].includes(data.operation)
      ||data.organizationScope!=='AUTHORIZED'||data.includeDescendants!==salary
      ||data.complete!==true||typeof data.synthetic!=='boolean'
      ||(headcount&&typeof data.countBasis!=='string')
      ||(salary&&(data.currency!=='KRW'||typeof data.salaryBasis!=='string'))
      ||!Array.isArray(data.organizations)||data.organizations.length>500
      ||new Set(data.organizations.map(o=>o?.id)).size!==data.organizations.length
      ||!data.organizations.every(o=>o&&typeof o.id==='string'&&typeof o.name==='string'
       &&(headcount?(Number.isSafeInteger(o.headcount)&&o.headcount>=0)
        :(typeof o.average==='string'&&/^\d+\.\d{2}$/.test(o.average)))))throw Error('Invalid department rank response');
     if(data.organizations.length>1&&data.organizations.some(o=>headcount
      ?o.headcount!==data.organizations[0].headcount:o.average!==data.organizations[0].average))throw Error('Invalid department rank ties');
    }

    if(data.status==='DEPT_LIST_RESULT'){
     const valid=typeof data.dataset==='string'
      &&typeof data.asOf==='string'
      &&['AUTHORIZED','SELECTED'].includes(data.organizationScope)
      &&data.includeDescendants===false
      &&typeof data.complete==='boolean'
      &&Array.isArray(data.organizations)
      &&data.organizations.length<=500
      &&data.organizations.every(org=>org&&typeof org==='object'
       &&typeof org.id==='string'&&org.id.length>0
       &&typeof org.name==='string'&&org.name.length>0)
      &&(data.organizationScope!=='SELECTED'||data.organizations.length===1);
     if(!valid)throw Error('Invalid department list response');
    }

    if(data.status==='EMPLOYEE_LIST_RESULT'&&(!Array.isArray(data.employees)||data.employees.length>500||data.complete!==true||!data.employees.every(e=>typeof e.id==='string'&&typeof e.name==='string'&&typeof e.code==='string')))throw Error('Invalid employee list');
    if(data.status==='EMPLOYEE_REPORT_RESULT'&&(!data.report||typeof data.report.employee?.id!=='string'||!Array.isArray(data.report.evaluations)||!Array.isArray(data.report.observations)||!Array.isArray(data.report.compensation)||!data.report.permissions))throw Error('Invalid employee report');
    if(data.status==='EMP3_ANALYSIS_RESULT'){
     const a=data.analysis;
     if(a?.performance!==undefined&&typeof a.performance!=='boolean')throw Error('Invalid performance response');
     if(!a||a.complete!==true||a.researchOnly!==true||typeof a.dataset!=='string'||typeof a.asOf!=='string'||!Array.isArray(a.frames)||a.frames.length>6||!a.frames.every(f=>typeof f.period==='string'&&typeof f.start==='string'&&typeof f.end==='string'&&Array.isArray(f.rows)&&Array.isArray(f.groups)))throw Error('Invalid analysis response');
    }
    const isEmployee=['EMPLOYEE_LIST_RESULT','EMPLOYEE_REPORT_RESULT','EMP3_ANALYSIS_RESULT','DEPT_SALARY_RESULT'].includes(data.status);
    const isCount=data.status==='COUNT_RESULT'||data.status==='DEPT_COUNT_RESULT'||data.status==='DEPT_RANK_RESULT';
    const isDeptList=data.status==='DEPT_LIST_RESULT';
    update({
     revision:data.revision,
     result:isCount||isDeptList||isEmployee?data:null,
     messages:[...state.messages,{
      role:'assistant',
      result:isCount||isDeptList||isEmployee?data:null,
      text:data.status==='DEPT_RANK_RESULT'?(data.organizations.length>1?`동률 부서 ${data.organizations.length}개: ${data.organizations.map(o=>o.name).join(', ')}`:data.organizations.length?(data.metric==='HEADCOUNT'?`${data.operation==='MAX'?'직원 수가 가장 많은':'직원 수가 가장 적은'} 부서: ${data.organizations[0].name} (${data.organizations[0].headcount}명, 직접 소속 기준)`:`${data.operation==='MAX'?'평균 계약 기본연봉이 가장 높은':'평균 계약 기본연봉이 가장 낮은'} 부서: ${data.organizations[0].name} (${Number(data.organizations[0].average).toLocaleString('ko-KR')}원)`):'조회 가능한 부서가 없습니다.')
       :isCount?'직원 수 조회가 완료됐습니다.'
       :isDeptList?'부서 목록 조회가 완료됐습니다.'
       :data.message||(data.status==='DEPT_SALARY_RESULT'?'부서별 평균 계약 기본연봉을 조회했습니다.':data.status==='EMPLOYEE_REPORT_RESULT'?'직원 종합 보고를 조회했습니다.':data.status==='EMP3_ANALYSIS_RESULT'?'평가 분석을 조회했습니다.':data.status==='UNSUPPORTED'?'현재 지원하지 않는 질문입니다.':'질문 조건을 확인해 주세요.')
     }],
     budget:data.budget_used,
     maxBudget:data.max_clarifications
    });
   }
   return true;
  }catch(error){
   if(disposed||version!==epoch||abort.signal.aborted)return false;
   const code=error?.response?.status;
   if(error?.response?.data?.code==='CHATBOT_ACCESS_INVALIDATED'){cancel();update({...initialConversation(),error:'챗봇 권한을 다시 확인해야 합니다. 이전 대화를 지웠습니다.'});}
   else if(code===401||code===403){cancel();update({...initialConversation(),error:code===401?'로그인이 만료됐습니다. 다시 로그인하세요.':'현재 조회 권한이 없습니다. 관리자에게 확인하세요.'});}
   else update({result:null,needsReset:kind==='reset'||code===409||!code,error:code===409?'대화 상태가 변경됐습니다. 새 대화를 시작하세요.':'요청을 완료하지 못했습니다. 새 대화 또는 입력 후 다시 전송으로 재시도하세요.'});
   return false;
  }finally{if(!disposed&&version===epoch)update({busy:false,resetting:false});}
 };
 return {send:body=>request('turn',body),reset:()=>request('reset'),invalidate,
  dispose(){cancel();disposed=true;},view:()=>state};
}
