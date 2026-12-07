import {useId,useState} from 'react';
import {Button,Modal} from 'react-bootstrap';
/** Shared descriptor; a modal keeps explanations readable even inside narrow tables. */
export default function Explanation({term,actual,children}){
 const [open,setOpen]=useState(false),id=useId();
 if(!term)return null;
 return <><Button variant="link" size="sm" onClick={()=>setOpen(true)}>ⓘ {term.ko} 도움말</Button><Modal show={open} onHide={()=>setOpen(false)} size="lg" aria-labelledby={id}><Modal.Header closeButton><Modal.Title id={id}>{term.ko} · 설명과 계산 근거</Modal.Title></Modal.Header><Modal.Body className="erp-explanation"><dl>{[['영어 원어·대응어/약어','en'],['영문 표현의 기준','englishBasis'],['정의','definition'],['사용 목적','purpose'],['적용 대상·원천','application'],['계산식','formula'],['변수·단위','variables'],['설명용 가상 예시','example'],['출처·집계 조건','source'],['결과 해석','interpretation'],['한계·주의','limit']].map(([label,key])=>term[key]&&<div key={key}><dt>{label}</dt><dd>{term[key]}</dd></div>)}</dl>{actual&&<section><h5>실제 허용 데이터의 계산 과정</h5>{actual}</section>}{children}</Modal.Body></Modal></>;
}
