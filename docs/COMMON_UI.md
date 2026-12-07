# 공통 도움말 UI 규칙 — B형

2026-12-07 사용자 확정. 신규 업무 모듈도 같은 컴포넌트를 재사용한다.

| 표시 | 동작 |
| --- | --- |
| 도움말이 있는 글자 | 밑줄·배경·상시 아이콘 없는 파란 텍스트, cursor:help. hover/focus 또는 터치로 작은 도움말 버튼 표시 후 클릭. 키보드 Enter/Space로 바로 열기, ↓로 버튼 이동 |
| 상세 조회 숫자 | 동일한 파란색과 실선 밑줄, cursor:pointer. 숫자 클릭은 기존 상세 조회/계산 흐름 유지 |
| 일반 글자 | 기존 색상·서식 유지. 설명이 없는 글자에 도움말 스타일 금지 |

`front/src/common/Explanation.jsx`와 `help.css`를 사용한다. `term`은 기존 설명 descriptor, `label`은 화면 글자, `actual`은 서버가 이미 인가한 실제 계산 근거, `children`은 기존 상세 JSX다. term 없는 기존 상세 본문도 label/children으로 전달한다. 설명 내용을 새로 축약/복제하지 않는다. React 및 기존 react-bootstrap Modal 외 의존성·DB·환경설정은 없다.

```jsx
<Explanation term={existingDescriptor} label="표의 항목명" actual={authorizedEvidence}/>
<Explanation label="분석 기준·해석 한계">{existingFullBody}</Explanation>
<Button variant="link" className="erp-detail-link" onClick={existingDetail}>123</Button>
```

테마 색상은 공통 `--erp-context-blue`만 변경한다. 라이트 #2563A6, 다크 #8AB4F8. 도움말/상세 숫자가 같은 변수를 사용한다. 새 배경에서도 일반 글자 명암비4.5:1 이상을 실제 계산/브라우저로 확인한다. 제목·작은 글자·표·팝업을 확인하고 화면별 색상 덮어쓰기는 하지 않는다.

도움말 동작 버튼은 body portal/fixed로 기존 레이아웃을 밀지 않으며 viewport 가장자리에 맞춘다. 텍스트→버튼 사이160ms 이탈 유예와 재진입 취소로 이동을 보장한다. 영역 밖/스크롤/ESC에서 버튼을 숨긴다. 터치는 pointerleave로 숨기지 않고 다음 터치까지 유지한다. 상세는 기존 모달의 스크롤·ESC/닫기·포커스 제어를 재사용하고 닫으면 원래 글자로 preventScroll 복귀한다.

정적 도움말에 민감정보를 넣지 않는다. actual/children 권한 자료는 기존 인가된 컴포넌트 생명주기 안에 두어 회수 시 portal/모달도 함께 제거한다. 필수 보안 경고·오류·분석 한계의 필요한 표시를 숨기지 않는다. 업무 기능인 details/summary와 내부 관리 원천 조회는 무조건 도움말로 바꾸지 않는다.

검증은 `npm --prefix front test`의 help-ui.test.cjs 및 기존 상태/권한 테스트, 실제 hover→버튼 이동/클릭·이탈·키보드·터치·테마·표/가장자리·스크롤·숫자 상세·권한 회수로 한다. 물리 터치 검증과 합성 이벤트 단위 검증을 구분한다.
