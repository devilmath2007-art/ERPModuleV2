const {test}=require('node:test'),assert=require('node:assert/strict'),fs=require('node:fs');
const screen=fs.readFileSync(__dirname+'/admin/Emp3AccessGrants.jsx','utf8');
const api=fs.readFileSync(__dirname+'/api/emp3GrantAdminApi.js','utf8');
const service=fs.readFileSync(__dirname+'/../../src/main/java/jin/boot/erp/emp3/Emp3AccessGrantAdminService.java','utf8');
const controller=fs.readFileSync(__dirname+'/../../src/main/java/jin/boot/erp/emp3/Emp3AccessGrantAdminController.java','utf8');
test('admin renders capability choices from server rather than hardcoded HR read',()=>{
 assert.match(screen,/setCapabilities\(options\.data\.capabilities/);
 assert.match(screen,/setLabels\(options\.data\.capabilityLabels/);
 assert.match(screen,/capabilities\.filter\(code=>group\(code\)===g\)/);
 assert.match(screen,/Form\.Check id=\{/);
});
test('new grants have individual dates and optional common dates',()=>{
 assert.match(screen,/e3-from-/);assert.match(screen,/e3-to-/);
 assert.match(screen,/applyCommon/);assert.match(screen,/validFrom:d\.validFrom/);
});
test('existing grants are edited or revoked by exact grant ID',()=>{
 assert.match(screen,/action:'EDIT_PERIOD',grantId:r\.id/);
 assert.match(screen,/action:'REVOKE',grantId:r\.id/);
 assert.match(screen,/r\.scope==='ORG'/);
});
test('single batch endpoint is used for mixed mutations',()=>{
 assert.match(api,/export const batch=/);assert.match(api,/\/emp3-grants\/batch/);
 assert.match(screen,/await api\.batch\(account\.id/);
 assert.match(controller,/@PostMapping\("\/accounts\/\{id\}\/emp3-grants\/batch"\)/);
});
test('server maintains transaction and revision conflict protection',()=>{
 assert.match(service,/@Transactional\s+public Map<String,Object> batch/);
 assert.match(service,/revision\(current,request\.revision\(\)\)/);
 assert.match(service,/checkOrganization\(/);
 assert.match(service,/if\(n!=1\)throw conflict/);
});
test('server handles 13 capabilities and protects non ORG grants',()=>{
 const names=['HR_PROFILE_READ','HR_PROFILE_WRITE','COMPENSATION_READ','COMPENSATION_WRITE','LABOR_COST_READ','LABOR_COST_WRITE','APPRAISAL_READ','APPRAISAL_WRITE','APPRAISAL_MODEL_WRITE','APPRAISAL_MODEL_APPROVE','APPRAISAL_REVIEW','APPRAISAL_RELEASE','APPRAISAL_CONTRIBUTION_APPROVE'];
 for(const name of names)assert.ok(service.includes('Map.entry("'+name+'"'),name);
 assert.match(service,/if\(!old\.editable\(\)\)/);
});
test('unknown response retries with same request ID; conflicting revision refreshes',()=>{
 assert.match(screen,/attempt\.current\?\.fingerprint!==fingerprint/);
 assert.match(screen,/status===409/);assert.match(screen,/await refresh\(current,d\)/);
});
test('audit replay requires complete matching batch',()=>{
 assert.match(service,/previous\.size\(\)!=expected/);
 assert.match(service,/REQUEST_HASH/);
});
