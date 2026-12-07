import Explanation from '../common/Explanation.jsx';
import {help} from './presentation.js';
import {useState} from 'react';
import {Button,Form,Badge} from 'react-bootstrap';
import {treeRows,display} from './catalog.js';
const roleLabel=value=>String(value).split(' · ').map(display).join(' · ');
export default function OrganizationChart({data}){
 const [mode,setMode]=useState('organizations'),[query,setQuery]=useState(''),[zoom,setZoom]=useState(1),[collapsed,setCollapsed]=useState(new Set()),[selected,setSelected]=useState(null);
 const nodes=data?.[mode]??[],visible=treeRows(nodes,query,collapsed),byParent=new Map();
 for(const node of visible){const parent=visible.some(p=>p.id===node.parentId)?node.parentId:null;if(!byParent.has(parent))byParent.set(parent,[]);byParent.get(parent).push(node);}
 const toggle=id=>setCollapsed(old=>{const next=new Set(old);if(next.has(id))next.delete(id);else next.add(id);return next;});
 const keyDown=(event,node)=>{if(event.key==='ArrowRight'){setCollapsed(old=>new Set([...old].filter(id=>id!==node.id)));event.preventDefault();}else if(event.key==='ArrowLeft'){setCollapsed(old=>new Set([...old,node.id]));event.preventDefault();}else if(['ArrowDown','ArrowUp','Home','End'].includes(event.key)){const buttons=[...event.currentTarget.closest('[role="tree"]').querySelectorAll('[data-node-select]')],index=buttons.findIndex(b=>b.dataset.nodeSelect===node.id);const next=event.key==='Home'?0:event.key==='End'?buttons.length-1:Math.max(0,Math.min(buttons.length-1,index+(event.key==='ArrowDown'?1:-1)));buttons[next]?.focus();event.preventDefault();}};
 const branch=(parent,depth=0)=><ul role={depth?'group':'tree'} aria-label={depth?undefined:'조직 계층'} className="org-children">{(byParent.get(parent)??[]).map(node=><li key={node.id} role="treeitem" aria-expanded={node.hasChildren?query!==''||!collapsed.has(node.id):undefined} className="org-branch">
  <article className={`org-card ${selected?.id===node.id?'is-selected':''}`}>
   <button type="button" data-node-select={node.id} onKeyDown={e=>keyDown(e,node)} onClick={()=>setSelected(node)} className="org-card-main" aria-label={`${node.label} 상세정보`}><strong>{node.label}</strong><span>{roleLabel(node.subtitle)}</span>{node.organization&&<span>{node.organization}</span>}{node.headcount!=null&&<Badge bg="secondary">직접 {node.headcount}명 · 하위 포함 {node.totalHeadcount??node.headcount}명</Badge>}{node.restrictedParent&&<span>상위 연결 비공개</span>}</button>
   {node.hasChildren&&<button type="button" onClick={()=>toggle(node.id)} aria-label={`${node.label} ${collapsed.has(node.id)?'펼치기':'접기'}`} className="org-toggle">{collapsed.has(node.id)?'＋ 펼치기':'− 접기'}</button>}
  </article>{byParent.has(node.id)&&branch(node.id,depth+1)}</li>)}</ul>;
 return <section aria-label="시점별 조직도">
  <div className="emp3-toolbar"><Form.Group controlId="org-mode"><Form.Label>조직도 유형</Form.Label><Form.Select value={mode} onChange={e=>{setMode(e.target.value);setSelected(null);setCollapsed(new Set());}}><option value="organizations">부서 중심 조직도</option><option value="employees">직원 중심 조직도</option></Form.Select></Form.Group>
   <Form.Group controlId="org-search"><Form.Label>조직·직원 검색</Form.Label><Form.Control type="search" value={query} onChange={e=>setQuery(e.target.value)} placeholder="이름, 조직, 사번"/></Form.Group>
   <div className="org-zoom" role="group" aria-label="조직도 확대 축소"><Button variant="outline-secondary" disabled={zoom<=.5} onClick={()=>setZoom(z=>Math.max(.5,z-.1))}>축소</Button><output aria-live="polite">{Math.round(zoom*100)}%</output><Button variant="outline-secondary" disabled={zoom>=1.5} onClick={()=>setZoom(z=>Math.min(1.5,z+.1))}>확대</Button></div>
   <Button variant="outline-secondary" onClick={()=>{setCollapsed(new Set());setQuery('');}}>모두 펼치기</Button><Button variant="outline-secondary" onClick={()=>setCollapsed(new Set(nodes.map(n=>n.id)))}>모두 접기</Button>
  </div>
  <p className="text-body-secondary">기준일 {data?.asOf} · 허용된 노드 {nodes.length}개 · 인원은 열람 범위 내 직접 소속 기준입니다. 방향키로 탐색하고 Enter로 상세를 엽니다.</p>
  <div className="org-layout"><div className="org-viewport" tabIndex={0} aria-label="가로·세로 스크롤 가능한 조직도"><div className="org-canvas" style={{zoom}}>{visible.length?branch(null):<p role="status">검색 결과 또는 열람 가능한 조직이 없습니다.</p>}</div></div>
   <aside className="org-detail" aria-label="조직도 상세정보"><h3>상세정보</h3>{selected?<dl>{Object.entries(selected).filter(([k,v])=>!['id','orgId','depth','hasChildren','parentId','restrictedParent'].includes(k)&&v!=null).map(([key,value])=><div key={key}><dt>{['fte','directFte','totalFte'].includes(key)?<Explanation term={help.terms.fte} label={{id:'사번·코드',label:'명칭',subtitle:'분류·직책',organization:'소속 조직',orgId:'조직 코드',headcount:'직접 소속 인원',totalHeadcount:'하위 포함 인원',fte:'근로 비율',directFte:'직접 소속 FTE',totalFte:'하위 포함 FTE',grade:'직급'}[key]??key}/>:{id:'사번·코드',label:'명칭',subtitle:'분류·직책',organization:'소속 조직',orgId:'조직 코드',headcount:'직접 소속 인원',totalHeadcount:'하위 포함 인원',fte:'근로 비율',directFte:'직접 소속 FTE',totalFte:'하위 포함 FTE',grade:'직급'}[key]??key}</dt><dd>{String(value).split(' · ').map(display).join(' · ')}</dd></div>)}</dl>:<p>카드를 선택하면 허용된 상세정보를 표시합니다.</p>}</aside></div>
 </section>;
}
