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

    const isCount=data.status==='COUNT_RESULT';
    const isDeptList=data.status==='DEPT_LIST_RESULT';
    update({
     revision:data.revision,
     result:isCount||isDeptList?data:null,
     messages:[...state.messages,{
      role:'assistant',
      text:isCount?'직원 수 조회가 완료됐습니다.'
       :isDeptList?'부서 목록 조회가 완료됐습니다.'
       :data.message||`처리 상태: ${data.status}`
     }],
     budget:data.budget_used,
     maxBudget:data.max_clarifications
    });
   }
   return true;
  }catch(error){
   if(disposed||version!==epoch||abort.signal.aborted)return false;
   const code=error?.response?.status;
   if(code===401||code===403){cancel();update({...initialConversation(),error:code===401?'로그인이 만료됐습니다. 다시 로그인하세요.':'현재 조회 권한이 없습니다. 관리자에게 확인하세요.'});}
   else update({result:null,needsReset:kind==='reset'||code===409||!code,error:code===409?'대화 상태가 변경됐습니다. 새 대화를 시작하세요.':'요청을 완료하지 못했습니다. 새 대화 또는 입력 후 다시 전송으로 재시도하세요.'});
   return false;
  }finally{if(!disposed&&version===epoch)update({busy:false,resetting:false});}
 };
 return {send:body=>request('turn',body),reset:()=>request('reset'),invalidate,
  dispose(){cancel();disposed=true;},view:()=>state};
}
