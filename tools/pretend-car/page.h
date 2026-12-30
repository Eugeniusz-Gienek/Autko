// The page on the board. All in one, and nothing gets loaded from anywhere else.
#pragma once

static const char PAGE[] = R"page(<!DOCTYPE html>
<html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1">
<title>Pretend car</title>
<style>
:root{color-scheme:light dark;--ground:#f6f3ec;--card:#fff;--ink:#1d2327;--quiet:#55606a;--accent:#0b5d66;--on:#fff;--soft:#d9eaea;--line:#dcd7ca;--own:#b2450a}
@media(prefers-color-scheme:dark){:root{--ground:#121517;--card:#1f2427;--ink:#eceff0;--quiet:#a5afb4;--accent:#8ccbd2;--on:#0d2529;--soft:#20383c;--line:#363e42;--own:#ffab7a}}
*{box-sizing:border-box}
body{margin:0;background:var(--ground);color:var(--ink);font:16px/1.4 system-ui,sans-serif}
main{max-width:1100px;margin:auto;padding:12px;display:grid;gap:12px;grid-template-columns:repeat(auto-fit,minmax(min(100%,330px),1fr));align-items:start}
header{grid-column:1/-1;display:flex;flex-wrap:wrap;gap:8px 16px;align-items:center;padding:4px}
h1{font-size:22px;margin:0}h2{font-size:17px;margin:0 0 10px}
section{background:var(--card);border-radius:16px;padding:16px;min-width:0}
button{font:inherit;color:var(--accent);background:var(--soft);border:0;border-radius:10px;padding:9px 13px;min-height:42px;cursor:pointer}
button.now{background:var(--accent);color:var(--on)}
button.small{padding:4px 9px;min-height:34px}
button:focus-visible,input:focus-visible,select:focus-visible{outline:2px solid var(--accent);outline-offset:2px}
#key{font-weight:600;font-size:18px;width:100%;min-height:54px;background:var(--accent);color:var(--on)}
.stories{display:flex;flex-wrap:wrap;gap:8px}
#state{font-weight:600}#news{color:var(--quiet)}#news.bad{color:var(--own);font-weight:600}
label,.row{display:flex;gap:10px;align-items:center;justify-content:space-between;padding:5px 0}
.row{border-top:1px solid var(--line)}.row:first-of-type{border-top:0}
.row span:first-child{flex:1;min-width:0}
input,select{font:inherit;color:inherit;background:var(--ground);border:1px solid var(--line);border-radius:8px;padding:6px 8px;min-width:0;min-height:36px}
input:not([type]){flex:1;width:60px}
#vin{font-size:14px;letter-spacing:-.2px}
input.number{flex:none;width:92px;text-align:right}.unit{width:38px;color:var(--quiet);font-size:14px}
.own input{border-color:var(--own);color:var(--own)}
.wrong{outline:2px solid #d0342c}
p{margin:8px 0 0;color:var(--quiet);font-size:14px}
pre{margin:0;font:12.5px/1.55 ui-monospace,monospace;overflow:auto;height:330px;white-space:pre}
pre .in{color:var(--accent)}
</style></head><body><main>
<header><h1>Pretend car</h1><span id="state">…</span><span id="news" role="status"></span></header>
<section><h2>The key</h2><button id="key">…</button>
<label>Tries until it starts <input class="number" id="tries" inputmode="numeric"></label>
<label>Seconds of each try <input class="number" id="lasts" inputmode="decimal"></label>
<label>Alternator <select id="alternator"><option value="">as in the story</option><option value="1">charges</option><option value="0">doesn't charge</option></select></label>
<p>With relays wired, the voltage at the adapter follows the key.</p></section>
<section><h2>Story</h2><div class="stories" id="stories"></div><p>Another story starts from scratch: what you changed goes away, except for the vehicle number and the voltages.</p></section>
<section><h2>Fault codes</h2>
<label>Stored <input id="codes3"></label><label>Pending <input id="codes7"></label><label>Permanent <input id="codes10"></label>
<label>Lamp <select id="lamp"><option value="">as in the story</option><option value="1">on</option><option value="0">off</option></select></label>
<p>For example <b>P0302 U0100</b>. Empty means none, the word <b>story</b> brings the story's codes back.</p></section>
<section><h2>The car</h2>
<label>Vehicle number <input id="vin" maxlength="17" autocapitalize="characters" spellcheck="false"></label>
<label>Voltage with the engine off <input class="number" id="volts" inputmode="decimal" placeholder="not told"></label>
<label>Voltage with it running <input class="number" id="voltsRunning" inputmode="decimal" placeholder="the same"></label>
<p>Only what a multimeter shows at the adapter's pins 16 and 4. Autko corrects the adapter with it. Empty means that this car doesn't tell.</p>
<label>Answers after … ms <input class="number" id="slow" inputmode="numeric"></label>
<label>Gearbox answers, too <input type="checkbox" id="gearbox"></label></section>
<section id="board" hidden><h2>The board</h2><label>The relays switch on with <select id="relays"><option value="high">3.3 V</option><option value="low">0 V (many modules)</option></select></label><p id="wire"></p></section>
<section style="grid-row:span 3"><h2>Values</h2><div id="values"></div><p>× goes back to the story, – means that this car has no such sensor.</p></section>
<section style="grid-row:span 2"><h2>On the wire</h2><pre id="wireLines" tabindex="0">Nothing yet. As soon as an adapter asks
something, it's here. If it doesn't: are
CANH, CANL and the minus connected?</pre><p>&lt; is what the adapter asks, &gt; is what the car answers.</p></section>
</main><script>
const $=id=>document.getElementById(id),rows={};let after=0,busy=false,story=-1;
const PLAIN=['tries','lasts','alternator','lamp','vin','volts','voltsRunning','slow'];
async function send(what,to,field){
 try{const r=await fetch('/set',{method:'POST',headers:{'Content-Type':'application/x-www-form-urlencoded'},body:new URLSearchParams({what,to})});
  if(field)field.classList.toggle('wrong',!r.ok);if(!r.ok)news("That doesn't work: "+(to||'empty'),true);else{news('');await load()}
 }catch(e){news("The board doesn't answer",true)}}
function news(text,bad){$('news').textContent=text;$('news').className=bad?'bad':''}
// Whoever types isn't interrupted
function put(field,value){if(document.activeElement!==field&&!field.classList.contains('wrong'))field.value=value??''}
function change(field,what,to=()=>field.value.trim().replace(',','.')){field.addEventListener('change',()=>{field.classList.remove('wrong');send(what,to(),field)});
 field.addEventListener('keydown',e=>{if(e.key==='Enter')field.blur()})}
for(const id of PLAIN)change($(id),id);
for(const id of ['codes3','codes7','codes10'])change($(id),id,()=>$(id).value.trim());
change($('gearbox'),'gearbox',()=>$('gearbox').checked?'1':'0');change($('relays'),'relays',()=>$('relays').value);
$('key').onclick=()=>send('key','');
function row(v){const div=document.createElement('div');div.className='row';
 div.innerHTML='<span></span><input class="number" inputmode="decimal"><span class="unit"></span><button class="small" title="As in the story">×</button><button class="small" title="This car has no such sensor">–</button>';
 const [name,input,unit,back,none]=div.children;name.textContent=v.name;unit.textContent=v.unit;input.setAttribute('aria-label',v.name);
 change(input,'value'+v.pid);back.onclick=()=>send('value'+v.pid,'');none.onclick=()=>send('value'+v.pid,'none');
 $('values').append(div);return rows[v.pid]={div,input}}
const NAMES={'03':'stored codes','07':'pending codes','0A':'permanent codes','09 02':'vehicle number','09 00':'what it knows about itself','01 01':'lamp and tests'};
function explain(line,car){const p=line.split(' ');if(p[1]!=='<')return'';if(p[3][0]==='3')return'go on';const s=p[4],q=s+' '+p[5];
 if(NAMES[s])return NAMES[s];if(NAMES[q])return NAMES[q];if((s==='01'||s==='02')&&parseInt(p[5],16)%32===0)return'which values it has';
 if(s==='01'||s==='02'){if(p[5]==='42')return'voltage'+(s==='02'?', when it happened':'');const v=car.values.find(v=>v.pid===p[5]);return(v?v.name.toLowerCase():'?')+(s==='02'?', when it happened':'')}return''}
async function load(){if(busy)return;busy=true;
 try{const all=await(await fetch('/state?after='+after)).json(),car=all.car;
  if($('news').textContent.startsWith('The board'))news('');
  if(!$('stories').children.length)car.stories.forEach((name,i)=>{const b=document.createElement('button');b.textContent=name;b.onclick=()=>send('story',i);$('stories').append(b)});
  [...$('stories').children].forEach((b,i)=>{b.classList.toggle('now',i===car.story);b.setAttribute('aria-pressed',i===car.story)});
  if(story!==car.story){story=car.story;document.querySelectorAll('.wrong').forEach(f=>f.classList.remove('wrong'))}
  $('state').textContent=!car.awake?'asleep':car.cranking?'the starter turns…':car.running?'the engine runs'+(car.charging?'':', but nothing charges'):'the engine is off';
  $('key').textContent=!car.awake?'Wake it up':car.running?'Stop the engine':car.cranking?'Turning…':'Start the engine';
  put($('alternator'),car.alternator<0?'':car.alternator);put($('lamp'),car.lamp<0?'':car.lamp);
  for(const id of ['tries','lasts','vin','volts','voltsRunning','slow'])put($(id),car[id]);
  ['codes3','codes7','codes10'].forEach((id,i)=>{put($(id),car.codes[i].text);$(id).parentNode.classList.toggle('own',car.codes[i].own)});
  $('gearbox').checked=car.gearbox;
  for(const v of car.values){const r=rows[v.pid]||row(v);put(r.input,v.value===null?'–':v.value.toFixed(v.digits));r.div.classList.toggle('own',v.own)}
  if(all.board){$('board').hidden=false;put($('relays'),all.board.relays);$('wire').textContent=all.board.wire}
  if(car.seen<after||(!after&&car.seen))$('wireLines').textContent='';
  const box=$('wireLines'),low=box.scrollHeight-box.scrollTop-box.clientHeight<30;
  for(const line of car.lines){const span=document.createElement('span'),why=explain(line,car);span.className=line.includes('<')?'in':'';span.textContent=line+(why?'   '+why:'')+'\n';box.append(span)}
  while(box.children.length>400)box.firstChild.remove();
  if(low&&car.lines.length)box.scrollTop=box.scrollHeight;
  after=car.seen;
 }catch(e){news("The board doesn't answer",true)}busy=false}
load();setInterval(load,700);
</script></body></html>
)page";
