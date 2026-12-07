const {test}=require('node:test'),assert=require('node:assert/strict'),fs=require('node:fs'),path=require('node:path'),vm=require('node:vm');
const flatten=n=>Array.isArray(n)?n.flatMap(flatten):n&&typeof n==='object'?[n,...flatten(n.children)]:[];
const text=n=>Array.isArray(n)?n.map(text).join(''):n&&typeof n==='object'?text(n.children):n==null?'':String(n);
async function screen(){
 const {transformWithOxc}=await import('vite');const states=[],effects=[],calls=[];let cursor=0,fail=false,deferred;
 const context=vm.createContext({AbortController,Date,TextEncoder,React:{createElement:(type,props,...children)=>({type,props:props||{},children})},Explanation:'Explanation',Alert:'Alert',Button:'Button',Table:'Table',Form:Object.assign('Form',{Group:'Group',Label:'Label',Control:'Control'}),
  useState(v){const i=cursor++;if(!(i in states))states[i]=v;return[states[i],next=>states[i]=typeof next==='function'?next(states[i]):next];},useRef(v){const i=cursor++;if(!(i in states))states[i]={current:v};return states[i];},useEffect(fn){effects.push(fn);},
  getDistribution:async(params,signal)=>{calls.push({params,signal});if(fail)throw{response:{data:{message:'분석 서비스가 비활성화되어 있습니다.'}}};if(deferred)return deferred;return{data:{distribution:{validCount:0,buckets:[{lower:0,upper:1000000000,upperInclusive:true,count:0}]},excludedCount:1}};}});
 const validation=fs.readFileSync(path.join(__dirname,'validation.js'),'utf8').replace(/export /g,'');
 const source=fs.readFileSync(path.join(__dirname,'emp2/DistributionPanel.jsx'),'utf8').replace(/^import .*;\r?\n/gm,'').replace('export default ','');
 vm.runInContext(validation+'\n'+(await transformWithOxc(source,'DistributionPanel.jsx',{jsx:{runtime:'classic'}})).code+'\nglobalThis.view=DistributionPanel;',context);
 const view=(disabled=false)=>{cursor=0;effects.length=0;return context.view({disabled});};
 return{view,calls,states,effects,setFail:v=>fail=v,defer(){let resolve;deferred=new Promise(r=>resolve=r);return resolve;},
  change(name,value){flatten(view()).find(n=>n.type==='Control'&&n.props.id===`distribution-${name}`).props.onChange({target:{value}});},
  submit(){return flatten(view()).find(n=>n.props.onSubmit).props.onSubmit({preventDefault(){}});}};
}
test('distribution validates period and width before requesting analysis',async()=>{
 const s=await screen();s.change('bucketWidth','1');await s.submit();assert.equal(s.calls.length,0);assert.match(text(s.view()),/구간 너비/);
 s.change('bucketWidth','100000000');s.change('start','2026-12-05');s.change('end','2026-01-01');await s.submit();assert.equal(s.calls.length,0);assert.match(text(s.view()),/기간/);
});
test('distribution has explicit empty/null-excluded state and safe server-unavailable message',async()=>{
 const s=await screen();await s.submit();assert.match(text(s.view()),/분석할 점수가 없습니다/);assert.match(text(s.view()),/제외 1건/);
 assert.deepEqual(Object.keys(s.calls[0].params),['bucketWidth']);assert.equal(s.calls[0].params.bucketWidth,100000000);
 s.setFail(true);await s.submit();assert.match(text(s.view()),/비활성화/);assert.equal(s.states[1],null);
});
test('distribution blocks duplicate requests and aborts before a late response can render',async()=>{
 const s=await screen();const release=s.defer();const first=s.submit();await s.submit();assert.equal(s.calls.length,1);
 assert.equal(flatten(s.view(true)).find(n=>n.type==='fieldset').props.disabled,true);
 s.view();const cleanup=s.effects[0]();cleanup();assert.equal(s.calls[0].signal.aborted,true);
 release({data:{distribution:{validCount:3,buckets:[]},excludedCount:0}});await first;assert.equal(s.states[1],null);
});
