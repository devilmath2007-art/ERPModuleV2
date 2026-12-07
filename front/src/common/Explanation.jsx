import {useEffect,useId,useRef,useState} from 'react';
import {createPortal} from 'react-dom';
import {Modal} from 'react-bootstrap';
import './help.css';

/** B-type contextual help. Static explanations and authorized live evidence stay separate. */
export default function Explanation({term,label,actual,children}){
 const [open,setOpen]=useState(false),[shown,setShown]=useState(false),[position,setPosition]=useState({left:8,top:8});
 const trigger=useRef(),action=useRef(),hideTimer=useRef(),anchorPoint=useRef(),id=useId();
 const title=term?.ko??label;
 const cancelHide=()=>clearTimeout(hideTimer.current);
 const hide=()=>{cancelHide();hideTimer.current=setTimeout(()=>setShown(false),160);};
 const place=()=>{const rect=trigger.current?.getBoundingClientRect();if(!rect)return;const width=action.current?.offsetWidth??82,height=action.current?.offsetHeight??34;setPosition({left:Math.max(8,Math.min(anchorPoint.current==null?rect.left:anchorPoint.current-width/2,window.innerWidth-width-8)),top:rect.bottom+height<window.innerHeight-8?rect.bottom-1:Math.max(8,rect.top-height+1)});};
 const reveal=event=>{if(typeof event?.clientX==='number')anchorPoint.current=event.clientX;cancelHide();place();setShown(true);};
 const leave=event=>{if(event.pointerType!=='touch')hide();};
 const showDetail=()=>{cancelHide();setShown(false);setOpen(true);};
 useEffect(()=>{
  if(!shown)return;
  place();
  const outside=e=>{if(!trigger.current?.contains(e.target)&&!action.current?.contains(e.target))setShown(false);};
  const escape=e=>{if(e.key==='Escape')setShown(false);};
  const scroll=()=>setShown(false);
  document.addEventListener('pointerdown',outside);document.addEventListener('keydown',escape);window.addEventListener('resize',place);window.addEventListener('scroll',scroll,true);
  return()=>{document.removeEventListener('pointerdown',outside);document.removeEventListener('keydown',escape);window.removeEventListener('resize',place);window.removeEventListener('scroll',scroll,true);};
 },[shown]);
 useEffect(()=>()=>cancelHide(),[]);
 if(!term&&!children)return label??null;
 return <><button ref={trigger} type="button" className="erp-help-term" aria-label={`${label??title} 도움말`} aria-haspopup="dialog" aria-expanded={shown||open} aria-controls={open?`${id}-dialog`:shown?`${id}-action`:undefined}
  onPointerEnter={reveal} onPointerLeave={leave} onFocus={reveal} onBlur={hide}
  onClick={event=>event.detail===0?showDetail():reveal()}
  onKeyDown={event=>{if(event.key==='ArrowDown'){event.preventDefault();reveal();requestAnimationFrame(()=>action.current?.focus());}if(event.key==='Escape')setShown(false);}}>{label??title}</button>
  {shown&&!open&&createPortal(<button ref={action} id={`${id}-action`} type="button" className="erp-help-action" style={position} aria-label={`${label??title} 상세 도움말 열기`} onPointerEnter={cancelHide} onPointerLeave={leave} onFocus={cancelHide} onBlur={hide} onClick={showDetail}>도움말</button>,document.body)}
  <Modal show={open} onHide={()=>setOpen(false)} onExited={()=>trigger.current?.focus({preventScroll:true})} size="lg" aria-labelledby={`${id}-title`} id={`${id}-dialog`} scrollable>
   <Modal.Header closeButton><Modal.Title id={`${id}-title`}>{title} · 설명과 계산 근거</Modal.Title></Modal.Header>
   <Modal.Body className="erp-explanation"><dl>{[['영어 원어·대응어/약어','en'],['영문 표현의 기준','englishBasis'],['정의','definition'],['사용 목적','purpose'],['적용 대상·원천','application'],['계산식','formula'],['변수·단위','variables'],['설명용 가상 예시','example'],['출처·집계 조건','source'],['결과 해석','interpretation'],['한계·주의','limit']].map(([text,key])=>term?.[key]&&<div key={key}><dt>{text}</dt><dd>{term[key]}</dd></div>)}</dl>{actual&&<section><h5>실제 허용 데이터의 계산 과정</h5>{actual}</section>}{children}</Modal.Body>
  </Modal></>;
}
