import help from './explanations.json';
export const modelName=code=>help.models[code]??(/^[A-Z0-9_]{1,24}$/.test(code??'')?`등록 모델 ${code}`:'등록 평가 모델');
const foreign={EMPLOYEE_ID:'employee',MANAGER_ID:'employee',ORG_ID:'org',CHILD_ID:'org',PARENT_ID:'org',JOB_ID:'job',PERIOD_ID:'period',METRIC_ID:'metric',MODEL_ID:'model',PROJECT_ID:'project',OUTCOME_ID:'outcome'};
export function referenceLabel(resource,id,refs){const row=(refs[resource]??[]).find(r=>r.ID===id);if(!row)return '열람 범위 밖 또는 명칭 미확인';return resource==='period'?`${row.START_ON}~${row.END_ON}`:resource==='model'?`${modelName(row.CODE)} v${row.VERSION}`:row.DISPLAY_NAME??row.NAME??row.EMPLOYEE_CODE??'승인 업무 성과';}
export function businessValue(column,value,refs){return foreign[column]?referenceLabel(foreign[column],value,refs):value;}
export const visibleColumn=column=>!['ID','RECORDED_AT','SUPERSEDES_ID','CONFIG_HASH','INPUT_HASH','EVIDENCE_REF','SOURCE_KEY','APPRAISAL_ID','RUN_ID','CALC_BASIS'].includes(column);
export const termFor=row=>help.terms[row.CODE]??help.terms[(row.METRIC_ID??'').replace(/^M/,'')];
export {help};
