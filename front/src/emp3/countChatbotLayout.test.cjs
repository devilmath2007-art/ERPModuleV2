const test=require('node:test'),assert=require('node:assert/strict'),fs=require('node:fs');
const css=fs.readFileSync(__dirname+'/countChatbot.css','utf8');
const layout=css.slice(css.indexOf('/* Expand only the conversation;'));
const compact=css.slice(css.indexOf('/* Compact conversation:'));
test('vertical department columns align at the bottom and scroll within narrow popups',()=>{
 assert.match(css,/\.emp-department-plot\{display:grid;grid-auto-flow:column;grid-auto-columns:minmax\(130px,1fr\)/);
 assert.match(css,/\.emp-department-chart-name\{[^}]*overflow-wrap:anywhere/);
 assert.match(css,/\.emp-department-comparison \.emp-visual-preview\{[^}]*max-height:min\(480px,55dvh\);overflow:auto/);
 assert.match(css,/\.emp-department-column \.progress\{[^}]*flex-direction:column;justify-content:flex-end/);
 assert.match(css,/\.emp-department-column \.progress-bar\{[^}]*height:var\(--emp-bar-height\)/);
 assert.match(css,/@media\(max-width:600px\)\{\.emp-department-plot\{grid-auto-columns:130px\}/);
 const source=fs.readFileSync(__dirname+'/EmpCountChatbot.jsx','utf8');
 assert.equal((source.match(/<DepartmentComparisonChart result=\{message.result\}/g)||[]).length,2);
 assert.match(source,/\['DEPT_COUNT_RESULT','DEPT_SALARY_RESULT'\]\.includes\(result\?\.status\)/);
});
test('readable conversation is scoped without changing ERP parent containers',()=>{
 assert.match(layout,/width:calc\(100vw - 32px\)/);
 assert.match(layout,/height:calc\(100dvh - 96px\)/);
 assert.match(layout,/\.emp-count-panel>\.emp-count-history\{[^}]*flex:1 1 320px;[^}]*max-height:none;[^}]*overflow:auto/s);
 assert.match(layout,/\.emp-count-panel>form\{/);
 assert.doesNotMatch(layout,/(?:^|[}\n])\s*(?:body|#root|\.emp3-page)\s*\{/);
 assert.match(compact,/height:min\(780px,calc\(100dvh - 32px\)\);min-height:0/);
 assert.match(compact,/grid-template-columns:repeat\(2,minmax\(0,1fr\)\)/);
 assert.match(compact,/\.emp-count-panel>form\{position:sticky;bottom:0/);
});
test('narrow conversation and wide result tables retain scroll access',()=>{
 assert.match(layout,/@media\(max-width:800px\)\{\s*\.emp-count-panel\{width:100%;margin-left:0;height:auto/);
 assert.match(layout,/\.emp-count-panel \.table-responsive\{[^}]*overflow:auto/);
 assert.match(layout,/\.emp-count-panel table\{min-width:640px\}/);
 assert.match(layout,/\.emp-count-panel textarea\{[^}]*max-height:180px;resize:vertical/);
 assert.match(compact,/\.emp-performance-visuals\{grid-template-columns:1fr\}/);
 assert.match(compact,/\.emp-visual-preview\{min-width:0;max-height:310px;overflow:auto/);
});

test('message whitespace collapses and messages do not stretch',()=>{
 assert.match(css,/\.emp-count-message\{[^}]*white-space:normal/);
 assert.match(css,/\.emp-count-message-text\{white-space:pre-wrap\}/);
 assert.match(css,/\.emp-count-panel>\.emp-count-history\{[^}]*justify-content:flex-start/);
 assert.match(css,/\.emp-count-history>\.emp-count-message\{flex:0 0 auto/);
});


test('employee cards reuse the responsive two-column grid without a row cap',()=>{
 const grid=css.match(/\.emp-result-grid\{([^}]+)\}/)?.[1];assert.ok(grid);
 assert.match(grid,/grid-template-columns:repeat\(2,minmax\(0,1fr\)\)/);
 assert.doesNotMatch(grid,/grid-template-rows|max-height|height:/);
 assert.match(css,/@media\(max-width:800px\)\{\s*\.emp-result-grid\{grid-template-columns:1fr\}/);
 assert.match(css,/\.emp-card-order-toolbar,\.emp-card-order-controls\{[^}]*flex-wrap:wrap/);
 assert.match(css,/\.emp-employee-card\{min-width:0\}/);
});


test('standalone layout fills only the chatbot route and preserves inner scrolling',()=>{
 const standalone=css.slice(css.indexOf('/* Standalone route only:'));assert.ok(standalone.startsWith('/* Standalone'));
 assert.ok(standalone.includes('body:has(>#root[data-page="chatbot"])'));
 assert.ok(standalone.includes('max-width:none;height:100dvh;min-height:0;margin:0;padding:0;overflow:hidden'));
 assert.ok(standalone.includes('body:has(>#root[data-page="chatbot"])>nav{display:none}'));
 assert.ok(standalone.includes('.emp-count-standalone>.emp-count-panel{width:100%;max-width:none;height:100%'));
 assert.ok(standalone.includes('min-height:0;max-height:none;flex:1 1 0;overflow:auto'));
 assert.ok(standalone.includes('.emp-count-standalone>.emp-count-panel>form{flex-shrink:0}'));
 assert.doesNotMatch(standalone,/(?:^|\n)(?:body|#root|\.emp-count-panel)\s*\{/);
 assert.match(css,/\.emp-visual-modal \.modal-body\{overflow:auto\}/);
 assert.match(css,/\.emp-visual-modal \.table-responsive\{overflow:auto/);
});

test('dedicated route forwards pending permission checks without changing ERP routing',()=>{
 const app=fs.readFileSync(__dirname+'/../App.jsx','utf8');
 assert.match(app,/authChecking=\{checking \|\| chatbotChecking\}/);
 assert.match(app,/user\.chatbotAllowed === true/);assert.match(app,/page === 'emp3'/);
});
