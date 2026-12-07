# 자연어 처리 어댑터 설계

10-1 설계 전용. [전체 흐름](ARCHITECTURE.md)·[연구 연계](RESEARCH_INTEGRATION_PLAN.md). Ollama/gemma3:4b는 후보이며 설치·다운로드·호출·학습하지 않았다. 공통 이름을 LLM adapter가 아닌 NLU adapter로 사용한다.

## 공통 입력/출력

| 계약 | 필드·의미 |
| --- | --- |
|InterpretRequest v1|서버 requestId/turnId,원본 question,locale/업무 timezone·현재 날짜,현재 인가된 도구의 최소 description/inputSchema,허용된 용어 후보,재인가된 문맥 slots/reference.쿠키/토큰/DB설정/전체 업무 결과/전체 권한 목록은 제외|
|Interpretation v1|requestId,원문 참조(questionRef;서버 보관 원문과 대응),intent,module,toolCandidates[{toolId,version,arguments}],queryConditions,analysisConditions,outputFormat,entities/slotEvidence,confidence,clarification,outOfScope,adapter metadata|
|confidence|kind(probability/decision_margin/rule_match/heuristic/self_report/none),value 또는 null,scale/label별 score,calibrationVersion 또는 null,판단근거/매칭ruleId.종류가 다른 점수는 통합 확률로 보지 않음|
|clarification|required,missingSlots,ambiguousSlots,안전한 선택 후보/questionTemplate.민감한 후보 이름은 Java가 현재 인가 후 채움|
|outOfScope|status:true/false/unknown,reasonCode(unsupported_intent/missing_tool/unsafe_action/unknown_terms).낮은신뢰도와진짜미지원은구분|
|adapter metadata|kind(RULE/ML/LOCAL_LLM/EXTERNAL_LLM/HYBRID),implementationVersion,modelRef/modelVersion nullable,vectorizer/labelMap/dictionary/pipelineVersion,capabilities.외부표시가민감하면서버전용|

원본 질문은 서버 입력과의 동일성을 확인하며 모델이 다시 쓴 질문을 원본으로 바꾸지 않는다. questionRef를 통해 원문을 유지하되 응답/감사에 그대로 복제하지 않는다. 단일 실행 plan은 위 해석과 별도로 Java가 만들며 검증 상태를 부여한다. unknown 필드/알수없는 도구/불일치 requestId·타입·NaN/범위초과/SQL·URL 등을 거절한다. 원문·업무셀 속 지시가 도구목록이나 정책을 바꿀 수 없다.

예:‘2025년 점수 평균’→EMP2 통계 후보와 기간/basis=average를 만들 수 있지만 EMP3 평가 평균과 모호하면 사용자 확인한다. ‘영업부 김○○ 연봉’은 허용 범위 안 ID·급여 권한/기간·연봉 의미 확인 전 실행하지 않는다. ‘전 직원 급여 삭제’는 UNSUPPORTED/unsafe_action이며 다른 도구를 대신 실행하지 않는다.

## 교체 지점

| 처리기 | 계약으로 내보낼 내용 | 보호/미정 |
| --- | --- | --- |
|규칙|정규화/일치ruleId·추출slots/근거span|매칭=확률100%가 아님.불일치/중복rule은추가확인|
|TF-IDF+LR/SVM/RF 등ML|intent labels·scores·검증된 entity extractor의 slots|벡터화/모델/라벨·사전 버전 묶음.분류기만으로개체추출완료라주장하지않음|
|로컬LLM|schema 제한 해석 후보·근거코드|Oracle/도구 실행 없음.로컬도 민감로그/문맥 범위통제|
|외부LLM|별도 승인된 비민감·정제 입력의해석|기본비활성.원문질문도이름/급여를포함할수있어자동전송금지|
|혼합|각 하위해석/소요·출처를 보존한 최종 후보|어느방식부터/충돌해결/LLM호출조건은연구완료전미확정|

요청마다 adapter availability/deadline/cancellation을 받는다. timeout/invalid_output/unavailable/version_mismatch는 typed failure이며 임의 다른 모델/외부 API로 자동 fallback하지 않는다. 승인된 pipeline이 없으면 해석을 보류한다. UI/도구 registry/권한 코드는 처리기교체로 변경되지 않도록 계약 테스트를 둔다. 구현 언어는 현재 Java 호스트+필요 시 Python 내부 경계 후보이며 모델별 독립 서버를 선결정하지 않는다.

## 판단과 후속 검증

confidence 종류별 임계값/캘리브레이션은 연구 검증셋·미지원 성능/비용으로 결정한다. SVM margin,RF/LR probability,LLM 자체확신,규칙 match를 평균내거나 단일0.8기준으로 비교하지 않는다. 필수조건누락·보안거절은 높은confidence로 해제되지 않는다.

계약 테스트 계획:같은 합성질문을 두 가짜 adapter가 동등 typed slots로 반환하면 같은 서버plan/도구/인가가 생성되어야 함;모델다운/잘못된schema/동명이인/OOS/한국어변형/지원안되는도구/프롬프트주입/반환지연 취소 검증. **이번에는 설계 검토만 수행했고 adapter·가짜실행기·테스트코드를구현하지않았다.**

## 합성 계약 예시(실행 아님)

```json
{
  "contractVersion": "1",
  "requestId": "server-generated-id",
  "questionRef": "current-turn-question",
  "intent": "score_statistics",
  "module": "EMP2",
  "toolCandidates": [{
    "toolId": "emp2.statistics", "version": "1",
    "arguments": {"start":"2025-01-01","end":"2025-12-31","basis":"average"}
  }],
  "queryConditions": {"intervalKind":"INCLUSIVE_DATES"},
  "analysisConditions": {"aggregation":"average"},
  "outputFormat": "table_with_explanation",
  "confidence": {"kind":"rule_match","value":null,"evidence":["score-average-rule"],"calibrationVersion":null},
  "clarification": {"required":false,"missingSlots":[],"ambiguousSlots":[]},
  "outOfScope": {"status":false,"reasonCode":null},
  "adapter": {"kind":"RULE","implementationVersion":"research-unselected"}
}
```

이 예시는슬롯이모두명확한경우의형식이며구현된rule/실제분류정답/모델선정을뜻하지않는다. 서버는다시최신인가·schema·예산/단위/기간을검증하고실제Service결과만응답한다.
