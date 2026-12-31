import fs from 'node:fs';
import path from 'node:path';
import vm from 'node:vm';
import assert from 'node:assert/strict';
const root=path.resolve(import.meta.dirname,'..'),site=path.resolve(root,process.argv.find(x=>x.startsWith('--site='))?.split('=',2)[1]||'site');
const data=JSON.parse(fs.readFileSync(path.join(site,'search/search_index.json'),'utf8'));
const roots=data.docs.filter(x=>!x.location.includes('#'));
const nav=JSON.parse(fs.readFileSync(path.join(root,'mkdocs.yml'),'utf8').split('nav: ')[1]);
const leaves=x=>typeof x==='string'?[x]:Object.values(x).flatMap(leaves);
const offMenu=['maintainers/docs.md'];
const authored=[...leaves(nav),...offMenu].map(x=>x==='index.md'?'':x.endsWith('/index.md')?x.slice(0,-8):x.slice(0,-3)+'/');
assert.deepEqual(roots.map(x=>x.location).sort(),authored.sort());
assert.equal(new Set(roots.map(x=>x.location)).size,authored.length);
assert.ok(roots.every(x=>!x.location.startsWith('api/')));
const workerDir=path.join(site,'assets/javascripts/workers');
const worker=fs.readdirSync(workerDir).find(x=>/^search\..*\.min\.js$/.test(x));
let listener,response;
const context={console,addEventListener:(event,fn)=>{assert.equal(event,'message');listener=fn},postMessage:value=>{response=value},importScripts:()=>{throw new Error('Unexpected external search dependency')},fetch:()=>{throw new Error('Network forbidden in offline search check')}};
context.self=context;vm.createContext(context);vm.runInContext(fs.readFileSync(path.join(workerDir,worker),'utf8'),context);
await listener({data:{type:0,data:{...data,options:{suggest:true}}}});assert.equal(response.type,1);
const queries=[['lifecycle','run/lifecycle/'],['buffer','run/events/'],['FLX-1007','troubleshooting/errors/FLX-1007/'],['Mongoose','run/mongoose/'],['performance','reference/performance/'],['group','build/groups/'],['runInEventCycle','rules/extensions/'],['sign-in','build/sign-in/'],['first processor','start/first-processor/']];
const results=[];
for(const [query,target] of queries){await listener({data:{type:2,data:query}});assert.equal(response.type,3);const locations=response.data.items.slice(0,10).flat().map(x=>x.location);assert.ok(locations.some(x=>x.split('#')[0]===target),query+' misses '+target);results.push({query,target,rank:response.data.items.findIndex(group=>group.some(x=>x.location.split('#')[0]===target))+1});}
const routes=JSON.parse(fs.readFileSync(path.join(root,'build-reports/LEGACY-ROUTE-CHECKS.json'),'utf8'));let redirectTests=0,plainLinkTests=0;
for(const route of routes){
 assert.ok(fs.existsSync(path.join(site,route.source,'index.html')));
 if(route.action==='retained')continue;
 const html=fs.readFileSync(path.join(site,route.source,'index.html'),'utf8');const script=html.match(/<script>([\s\S]*?)<\/script>/)[1];
 const full='https://telaminai.github.io/fluxtion/'+route.target;
 assert.ok(html.includes('<body><p>This page has moved to <a href="'+full+'">'+full+'</a>.</p>'),route.source+' has no first-body absolute destination link');plainLinkTests++;
 for(const [hash,target] of [['',route.target],['removed-legacy-heading',route.target],...Object.entries(route.anchors)]){
  const base='http://127.0.0.1:8123/fluxtion/';let actual;const href=base+route.source+'?ref=old#'+encodeURIComponent(hash);
  const location={href,search:'?ref=old',hash:'#'+encodeURIComponent(hash),replace:value=>actual=value};
  vm.runInNewContext(script,{URL,location});const result=new URL(actual),expected=new URL(base+target);
  assert.equal(result.pathname,expected.pathname,route.source+' '+hash);assert.equal(result.hash,expected.hash);assert.equal(result.search,'?ref=old');redirectTests++;
 }
}
const report={searchWorker:worker,authoredPages:roots.length,queries:results,legacyPaths:routes.length,redirects:routes.filter(x=>x.action==='redirect').length,retained:routes.filter(x=>x.action==='retained').length,redirectTests,plainLinkTests,networkAccess:false};
fs.writeFileSync(path.join(root,'build-reports/SEARCH-REDIRECT-CHECKS.json'),JSON.stringify(report,null,2)+'\n');console.log(JSON.stringify(report,null,2));
