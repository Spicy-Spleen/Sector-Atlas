// ---------- scanning: nothing shows up until your ship has looked for it ----------
// In hyperspace a sweep runs out from the fleet, and what it passes appears. Inside a system the game's own Active Sensor Burst
// does the looking. With Light spoilers on, a scan names what it finds. With Discovery on, it finds contacts without a name, like the
// ones on the game's radar, and each gets its name at the moment the game itself makes out what it is
const lit=new Map,icon=new Map,deep=new Set;let PU=null,WV=null,sweepAt=0;
const SWEEP=4500,BURST=5000,SR=big=>shy()?big?RI():RI()/2:RO(),FIND=['story','big','ship','lab'];
const isLit=s=>lit.has(sk(s)),isIcon=s=>icon.has(sk(s));
const canBurst=()=>{const v=String(LV&&LV.hv||'0').split('.').map(Number);return v[0]>1||v[1]>=21};
const bkey=s=>D.key+'|'+sk(s),swept=s=>(NV.burst||[]).includes(bkey(s));
let entL=null,entM=null;const entOf=id=>{if(entL!=LV.here){entL=LV.here;entM=new Map(entL.map(e=>[e.id,e]))}return entM.get(id)};
const waveHas=e=>!WV||WV.again||performance.now()-WV.t>=BURST*Math.hypot(e.x-WV.x,e.y-WV.y)/WV.R;
const inSys=()=>cur&&LV&&!LV.hyper&&canBurst();
// what the game has made out for you, remembered per save
let seenK='',seenS=new Set;const seen_=()=>{if(seenK!=D.key){seenK=D.key;seenS=new Set((NV.seen||{})[D.key]||[])}return seenS};
const ident=e=>e.k=='p'?!!e.sv:e.v>=2||!e.u&&!e.q||seen_().has(e.id);
// on the game's own radar, or passed by your burst
// Your burst also makes the game's own radar reach farther for a moment. What only shows up because of it waits for the ring, so nothing appears early and nothing flickers
const found=e=>!!e.v&&(!WV||WV.again||WV.had.has(e.id))||swept(cur)&&waveHas(e);
const unkHere=p=>{if(!inSys()||p.sys!=cur.id||!p.eid||!FIND.includes(p.cat))return false;const e=entOf(p.eid);return!!e&&(e.k=='c'||e.k=='p')&&!ident(e)};
// a find you know is here, but not where
const hid=p=>unkHere(p)&&!found(entOf(p.eid));
const mine_=()=>new Set(D.places.filter(p=>p.sys==cur.id&&p.eid).map(p=>p.eid));
const lootOf=()=>{if(!inSys())return[];const k=mine_();return LV.here.filter(e=>e.w&&!k.has(e.id)&&Math.hypot(e.x,e.y)<6e4)};
// the small things a burst picks up
const smalls=()=>lootOf().filter(e=>shy()?ident(e)&&(swept(cur)&&waveHas(e)||seen_().has(e.id)&&!e.q||e.v>=2):swept(cur)&&waveHas(e));
const hiddenHere=()=>inSys()?LV.here.filter(e=>(e.u||e.q)&&!ident(e)&&!found(e)&&Math.hypot(e.x,e.y)<6e4).length:0;
const veil=(id,eid,sys)=>({id,eid,sys,cat:'sig',sig:1,title:'Unidentified contact',text:'Something is there. Get closer to see what it is.',warn:''});
// danger: the level on the game's own warning beacon, or what the save knows about a Nexus or Omega
const DW=['','low','medium','high'];let dgM=new Map,dgT=0,dgD=null;const dng=s=>{const t=performance.now();if(dgD!=D||t-dgT>2000){dgM=new Map;dgT=t;dgD=D}let v=dgM.get(s.id);if(v==null)dgM.set(s.id,v=dng_(s));return v};const dng_=s=>Math.max(s.danger||0,s.nexus?2:0,D.places.some(p=>p.sys==s.id&&(p.omega>0||p.cat=='omega')&&alive(p)&&!(p.eid&&beaten.has(p.eid)))?3:0);
const dngItem=s=>{const v=dng(s);return v?[{id:'dg:'+s.id,eid:'',sys:s.id,cat:'danger',title:'Danger: '+DW[v],text:s.danger?'There is a warning beacon outside this system.':'Something in there fights back.',warn:''}]:[]};
// what the app may say about a system: everything it knows, or in Discovery only what you have found out
function sysItems(s){return[...dngItem(s),...known_(s)]}
function known_(s){const L=rawItems(s);if(!shy())return L;
 if(cur&&s.id==cur.id&&inSys())return[...L.filter(p=>!hid(p)&&p.cat!='survey'&&(p.cat!='omega'||String(p.id).startsWith('bounty:'))).map(p=>unkHere(p)?veil(p.id,p.eid,p.sys):p),...(NV.dsig===false?[]:lootOf().filter(e=>!ident(e)&&found(e)).map(e=>veil('w:'+e.id,e.id,s.id)))];
 const been_=gone_to(s),u=new Set((NV.unk||{})[bkey(s)]||[]),nv=unsurveyed(s.id).length,U=L.filter(p=>p.cat=='omega'&&!String(p.id).startsWith('bounty:')||FIND.includes(p.cat)&&(!been_||u.has(p.eid))),gate=!been_&&s.gate==1&&NV.dsig!==false,O=L.filter(p=>!U.includes(p)&&p.cat!='survey'&&!(gate&&p.cat=='gate')),N=U.length+(gate?1:0),R=NV.dsv!==false&&nv?[{id:'svs:'+s.id,eid:'',sys:s.id,cat:'survey',title:nv+(nv==1?' planet to survey':' planets to survey'),text:'',warn:''}]:[];
 if(!N)return[...O,...R];
 // your own scan only says something is there. A burst tells how many, and whether one is strong. What it is, only going there does
 const dp=deep.has(sk(s)),big=dp&&U.some(p=>p.cat=='big'||p.cat=='omega'),n=N>1?N+' signals':'1 signal';
 return[{...veil('sig:'+s.id,'',s.id),cat:big?'sig2':'sig',title:dp||been_?n+(big?N>1?', one of them strong':', a strong one':''):'Faint signal',text:been_?'You have not looked at '+(N>1?'these':'this')+' up close yet.':''},...O,...R]}
// keeps track of what you have made out, and calls out each contact as it gets its name
let dpK='',unL=new Map,unS=null,foundAt=new Map;function scanWatch(){if(same0()&&dpK!=D.key){dpK=D.key;deep.clear();icon.clear();lit.clear();for(const k of NV.deep||[])if(k.startsWith(D.key+'|'))deep.add(k.slice(D.key.length+1));for(const k of(NV.scan||{})[D.key]||[]){icon.set(k,0);lit.set(k,0)}}if(!inSys()||!same0()){unS=null;return}const S=seen_(),raw=rawItems(cur),n0=S.size;for(const e of LV.here)if(e.v>=2&&(e.u||e.q))S.add(e.id);
 const now=new Map([...raw.filter(unkHere).map(p=>[p.eid,p.title]),...lootOf().filter(e=>!ident(e)).map(e=>[e.id,e.hn?e.hn+' wreck':e.w])]),F=[];
 if(unS==cur.id)for(const[id,t]of unL)if(!now.has(id)&&entOf(id)){if(entOf(id).k=='c')S.add(id);F.push(t);foundAt.set(id,performance.now())}
 unL=now;unS=cur.id;let ch=false;if(S.size!=n0){const m={...(NV.seen||{})};delete m[D.key];m[D.key]=[...S].slice(-1500);NV.seen=Object.fromEntries(Object.entries(m).slice(-6));ch=true}
 const k=bkey(cur),u=raw.filter(unkHere).map(p=>p.eid),o=(NV.unk||{})[k]||[];if(u.join()!=o.join()){const m={...(NV.unk||{})};delete m[k];if(u.length)m[k]=u;NV.unk=Object.fromEntries(Object.entries(m).slice(-300));ch=true}
 if(ch)saveNav();if(F.length&&shy())say('Found: '+F.slice(0,3).join(', ')+(F.length>3?` and ${F.length-3} more`:''))}
// a distress call, on the map until you have looked into it
const calls=()=>live()&&same0()&&LV.sos||[];let sosK=null;
const callAt=c=>{const p={x:c.h[0]/2000,y:c.h[1]/2000};let b=null,bd=1;for(const s of D.systems){const d=D2(s,p);if(d<bd){bd=d;b=s}}return b};
function sosTick(){const k=calls().map(c=>c.n);if(sosK){const n=k.find(x=>!sosK.includes(x));if(n)say('Distress call from '+bare(n),'Distress call from '+bare(n)+'.')}if(live())sosK=k}
// the game always puts whoever called at the jump-point closest to the star, and they leave after about a month
let sosIn=null;function sosHere(){if(!inSys()){if(LV&&LV.hyper&&live())sosIn=null;for(const c of calls())if(LV&&LV.hyper)sosLast.set((callAt(c)||{}).id,c);return null}if(sosLast.has(cur.id)){sosIn={s:cur.id,d:sosLast.get(cur.id).d||0};sosLast.delete(cur.id)}if(!sosIn||sosIn.s!=cur.id)return null;const J=LV.here.filter(e=>e.k=='j').sort((a,b)=>Math.hypot(a.x,a.y)-Math.hypot(b.x,b.y))[0];return J?{j:J,d:sosIn.d}:null}
const sosLast=new Map;const old_=d=>d>=30?`The call is ${d} days old, so they may be gone.`:'';
const sosHereCard=()=>{const h=sosHere(),o=h&&sosOver(h.j);if(o)return`<article class="nc so"><header><h3>${kindSvg('sos')}Distress call</h3></header><p>${o==2?'You met whoever called. There is nothing left to do here.':'Nobody is here now. Whoever called has left.'}</p></article>`;return h?`<article class="nc so"><header><h3>${kindSvg('sos')}Distress call</h3><span class="nd" data-ne="${esc(h.j.id)}"></span></header><p>Look near the <b>${esc(h.j.n)}</b>. ${old_(h.d)||'It could be a fleet, a wreck or a trap.'}</p></article>`:''};
// 2 = you flew up to the caller yourself, and it isn't calling any more; 1 = nobody was there; 0 = still waiting
const sosMet=new Set,sosOver=j=>{const S=(LV.fl||[]).filter(f=>f.sos);if(S.some(f=>Math.hypot(f.x-LV.p[0],f.y-LV.p[1])<500))sosMet.add(cur.id);return sosMet.has(cur.id)?S.length?0:2:sosNobody(j)?1:0};
// you are at the jump-point, and there is no fleet and no wreck around it
const sosNobody=j=>{const near=(f,r)=>Math.hypot(f.x-j.x,f.y-j.y)<r;if(S1&&near(S1,900)&&!(LV.fl||[]).some(f=>f.sos||near(f,2500))&&!(LV.foes||[]).some(f=>near(f,2500))&&!LV.here.some(e=>e.w&&near(e,1500)))sosGone.add(cur.id);return sosGone.has(cur.id)},sosGone=new Set;
// fleets that slipped off your sensors: where you saw them last, for three days or until you look there again
const ghosts=new Map;let ghL='';function ghostTick(){if(!live()||!LV)return;if(ghL!=LV.loc){ghosts.clear();ghL=LV.loc}if(LV.hyper){ghosts.clear();return}const N=[...(LV.fl||[]),...(LV.foes||[]).map(f=>({...f,foe:1}))],ids=new Set(N.map(f=>f.id));for(const f of N)ghosts.set(f.id,{f,t:LV.clock});for(const[id,g]of ghosts)if(!ids.has(id)&&(LV.clock-g.t>3*864e5||LV.clock<g.t||Math.hypot(g.f.x-LV.p[0],g.f.y-LV.p[1])<900))ghosts.delete(id)}
const ghostsNow=()=>{const ids=new Set([...(LV.fl||[]),...(LV.foes||[])].map(f=>f.id));return[...ghosts.values()].filter(g=>!ids.has(g.f.id)).map(g=>g.f)};
const sosCard=()=>calls().map(c=>{const s=callAt(c);return!s||cur&&s.id==cur.id?'':`<article class="nc so"><header><h3>${kindSvg('sos')}Distress call</h3><span class="nd" data-nd="${s.id}"></span></header><p><b>${esc(s.name)}</b>. Someone is asking for help. ${old_(c.d||0)||'It could be a trap.'}</p></article>`}).join('');
function sosMark(x,y){const p=(performance.now()%1800)/1800;ng.lineWidth=2.5;for(const o of[p,(p+.5)%1]){ng.strokeStyle=`rgba(255,196,77,${(1-o)*.9})`;ng.beginPath();ng.arc(x,y,6+o*22,0,7);ng.stroke()}sigAt=performance.now()}
// the derelict you clicked on or flew up to
const SHAPE={PRISTINE:'Pristine',GOOD:'Good shape',AVERAGE:'Average shape',BATTERED:'Battered',WRECKED:'Badly wrecked'};
// four colors, like loot: grey, blue, gold, orange. The first three go by the base game, the last is past anything in it. What to do with the ship is up to the player
const TR=['Surplus','Standard issue','Sought after','Legendary'],TC=['#98a5ab','#6fb4ff','#ffd447','#ff7a1f'],SW=['','frigate','destroyer','cruiser','capital ship'];
let rtK=null,rtM=null;function rateOf(name,pic,dp){if(!D||!D.rates||!name)return null;if(rtK!=D.rates){rtK=D.rates;rtM=new Map;for(const k in rtK){const q=k.slice(0,k.lastIndexOf('|'));if(q&&!rtM.has(q))rtM.set(q,rtK[k])}}
 const L=D.rates[pic+'|'+name]||D.rates[pic+'|'+name.replace(/ \(D\)$/,'')]||rtM.get(pic);if(!L)return null;return dp?L.slice().sort((a,b)=>Math.abs(a.d-dp)-Math.abs(b.d-dp))[0]:L[0]}
const rateTag=r=>r?`<span class="rt" style="--r:${TC[r.t]}">${r.h?[TR[0],r.s?'Rare':TR[1],TR[2],TR[3]][r.t]+' '+{cargo:'freighter',fuel:'tanker',crew:'transport'}[r.h]:r.t==1&&r.s?'Rare find':TR[r.t]}</span>`:'';
const WY={welded:'strong built-in guns',guard:'its system keeps it alive',phase:'it can phase out of danger',bare:'no shield',shield:'strong shield for its cost',thin:'weak shield for its cost',round:'shield covers all around',fixed:'guns only face forward',turrets:'guns turn to any side',dash:'autopilot tends to charge in',slow:'turns slowly'};
function rateWhy(r,z,q){const s=SW[z]||'ship',up=t=>t?t[0].toUpperCase()+t.slice(1)+'.':'';
 if(r.h){const mine=q&&(r.h=='cargo'?q.c:r.h=='fuel'?q.f:null),load=mine&&mine[0]||r.l,eat=q&&q.eat&&q.eat[0],x=eat?load/eat/r.lp:r.x*load/r.l,n=v=>v>=9.5?Math.round(v):+v.toFixed(1),big=load/r.lm,what=r.h=='crew'?'people':r.h;
  return`Holds ${cr(load)} ${what}. ${r.l==r.lm&&big<1.15?'No base game ship holds more.':big>=1.15?`That is ${n(big)} times the ${r.ln}, the biggest base game ${r.h=='crew'?'liner':'hauler'}.`:`The ${r.ln}, the biggest base game ${r.h=='crew'?'liner':'hauler'}, holds ${cr(r.lm)}.`} For each supply it uses, it carries ${x>=.9&&x<=1.1?'about as much as':`${n(x)} times`} a typical one.`}
 const L=[];if(r.w)L.push(`Fights like a ship that costs ${r.w} deploy points, but costs ${r.d}.`);else if(r.g)L.push(`Bigger numbers than any base game ${s}.`);const y=up((r.y||[]).map(k=>WY[k]).filter(Boolean).join(', '));if(y)L.push(y);if(!L.length)L.push(['Low numbers for its cost.','Nothing stands out, good or bad.','Good all around for its cost.','Better all around than any base game ship of its size.'][r.t]);
 if(r.a)L.push(r.b?'Some of its fighters are built in.':'Its fighters are built in, so you cannot choose better ones.');if(r.b)L.push('Much of it depends on the fighters you give it.');if(r.u)L.push('Its system is unknown, so this is a guess.');if(r.m)L.push('Its extra parts are not counted.');if(r.k)L.push(`${esc(r.k)} is built in, and is not counted.`);return L.join(' ')}
// where it would stand among your own warships, from your last save. By raw strength, not by value
function rateRank(r){if(r.h)return null;const L=(D.fleet||[]).map(s=>rateOf(s.hull,s.pic)).filter(q=>q&&!q.h);return L.length>2?{at:1+L.filter(q=>q.p>r.p).length,of:L.length+1}:null}
const wreckOn=()=>live()&&same0()&&!!LV.wreck;
// a ship on your mouse in the fleet screen, away from any dock
const heldOn=()=>live()&&!docked&&LV.tab=='refit'&&!!LV.ship&&!!LV.fleet;
// how far your hullmods and officer lift a ship: the same yardstick, moved by what changed between the bare hull and yours
function lifted(r,x){const l=x.live,c=D.cuts&&D.cuts[x.z];if(!r||r.h||!r.v||!l||!c)return null;const sh=l[0]>0&&l[1]>0,e=v=>Math.max(.2,v),ln=Math.log,dp=Math.max(1,x.dp);
 let d=.1661*ln((l[8]+5)/(l[3]+5))+.51111*(l[9]-l[4])/Math.sqrt(dp);d+=.14439*ln((l[7]+1)/(l[2]+1));if(sh)d+=.14439*ln(e(l[0])/e(l[5]))+.19993*(1/e(l[5])-1/e(l[0]))+.36079*(Math.min(360,l[6])-Math.min(360,l[1]))/360;
 let t=0;for(const v of c)if(r.v+d>v+1e-6)t++;return{d,t:Math.max(r.t,t)}}
function liftHtml(r,x){if(r.h)return'';const u=lifted(r,x);if(!u)return' This is the ship itself, without the weapons and hullmods you added.';
 return`</p><p class="rb"><span>With your upgrades</span>${rateTag({t:u.t,s:r.s})}</p><p>${u.t>r.t?'Better shields, flux or turning lift it.':u.d>.03?'They make it stronger, but it keeps its color.':u.d<-.03?'Right now it is weaker than it comes.':'They do not change its shields, flux or turning much.'} Weapons are not counted.`}
// the weapon on your mouse in the cargo screen: what it is for comes first, then whether it stands out
const JOB={shield:['Shield breaker','Double damage to shields, half to armor.'],armor:['Armor breaker','Double damage to armor, half to shields.'],all:['All-rounder','Normal damage to shields, armor and hull.'],hull:['Hull shredder','Full damage to bare hull, very little to shields and armor.'],pd:['Point defense','Shoots down missiles and fighters.']};
// what the weapons on a ship are missing, in a line or two, and something in your hold that would help
const SP={S:1,M:2.2,L:4.8},FITS={BALLISTIC:['ballistic'],ENERGY:['energy'],MISSILE:['missile'],HYBRID:['ballistic','energy'],COMPOSITE:['ballistic','missile'],SYNERGY:['energy','missile'],UNIVERSAL:['ballistic','energy','missile']};
function shipCheck(x,r){if(!x.slots||!D.arms||r&&r.h)return'';const S=x.slots.map(([z,k,id,bi])=>({z,k,bi,a:id?D.arms[id]:null,id})),on=S.filter(s=>s.id&&(s.a||!s.bi)),J={shield:0,armor:0,all:0,hull:0,pd:0},L=[];if(on.some(s=>!s.a))return''; // a weapon this app cannot read: better silent than wrong
 for(const s of on){const w=SP[s.z]*(s.a.a?.6:1);J[s.a.j]+=w;if(s.a.p)J.pd+=.5}
 const free=S.filter(s=>!s.id&&!s.bi),fight=J.shield+J.armor+J.all+J.hull,sh=J.shield+J.all*.5,ar=J.armor+J.all*.5,small=SW[x.z]=='frigate',bays=x.live?x.live[9]:0,phase=((r&&r.y)||[]).includes('phase');let need='';
 const cover=J.pd>0||x.pdai||x.parts||small||bays>0||phase;
 if(!on.length){if(x.parts||bays>0||!free.length)return'';L.push('No weapons mounted.')}
 else if(!fight){if(!bays&&!x.parts)L.push('Only point defense, nothing to fight ships with.')}
 else{const a=ar/fight,s=sh/fight;
  if(a<.15){need='armor';L.push(`${J.shield>=J.hull?'Plenty to break shields':'Good against bare hull'}, but ${ar?'very little':'nothing'} to break armor.`)}
  else if(s<.15){need='shield';L.push(`${J.armor>=J.hull?'Plenty to break armor':'Good against bare hull'}, but ${sh?'very little':'nothing'} to break shields.`)}
  if(!cover){need=need||'pd';L.push('No point defense against missiles and fighters.')}
  const use=on.reduce((t,s)=>t+(s.a.k!='missile'&&s.a.j!='pd'?s.a.f||0:0),0);
  if(L.length<2&&x.vent>0&&use>x.vent*1.5)L.push(`Its guns use ${(use/x.vent).toFixed(1)} times the flux it can vent, so it may have to stop firing.`);
  if(!L.length)L.push(J.shield+J.armor<fight*.2&&J.all?'All-rounders do the work here. That is fine against anything.':J.pd?'A good mix: shields, armor and point defense are covered.':'A good mix: shields and armor are covered.')}
 if(L.length<2&&free.length&&x.op[0]>=5&&!(L[0]||'').startsWith('No weapons'))L.push(`${free.length} empty ${free.length==1?'mount':'mounts'}, and ${x.op[0]} ordnance points to spare.`);
 if(need){let best=null;for(const id of x.spare||[]){const a=D.arms[id];if(!a||a.j!=need||!a.o||a.x)continue;for(const s of S){if(s.bi||s.z!=a.z[0].toUpperCase()||!(FITS[s.k]||[]).includes(a.k))continue;if(s.a&&(s.a.j==need||s.a.j=='pd'||s.a.j=='all'&&need!='pd'))continue;if(a.o>x.op[0]+(s.a?s.a.o:0))continue;const v=(s.id?0:100)+(a.t?50:0)+(need=='pd'?-SP[s.z]*10:SP[s.z]*5)+a.o*.1;if(!best||v>best.v)best={v,a,s}}}
  if(best){const i=L.findIndex(l=>l.includes(need=='pd'?'No point defense':'to break '+(need=='armor'?'armor':'shields')));L[Math.max(0,i)]+=` From your hold, <b>${esc(best.a.n)}</b> would help, ${best.s.id?`in place of one ${esc(best.s.a.n)}`:`in an empty ${best.a.z} mount`}.`}}
 return L.length?`<p class="ck"><b>Weapons:</b> ${L.join(' ')}</p>`:''}
// only while the cargo screen or a loot window is up. What you carry in the refit screen is not on this card
const inHand=()=>live()&&(!LV.tab||LV.tab=='cargo');
const armOn=()=>inHand()&&LV.arm&&D&&D.arms&&D.arms[LV.arm]||null;
// anything else on your mouse: an item, a fighter wing or goods
// a good this port trades gets the trade card: what it is worth here, and where it sells best
// it goes by the item itself, because the game is a moment later with the trade numbers and the wrong card would flash up first
const itOn=()=>inHand()&&LV.it&&!(LV.dock&&LV.trade&&(LV.trade.rows||[]).some(r=>r.c==LV.it.id||LV.hand&&r.c==LV.hand.c))&&LV.it||null,heldIt=()=>armOn()||itOn();
// the game's pictures of weapons are 20 to 70 dots wide. Blown up they go soft, so the edges are pulled together: every dot moves a little away from the nearest edge, and then the contrast at the edges goes up. It adds no detail that is not there
function crisp(q,W,H,k){const im=q.getImageData(0,0,W,H),d=im.data,n=W*H,C=[0,1,2,3].map(()=>new Float32Array(n)),L=new Float32Array(n);for(let i=0;i<n;i++){const a=d[i*4+3]/255;C[3][i]=a;for(let c=0;c<3;c++)C[c][i]=d[i*4+c]/255*a;L[i]=(C[0][i]+C[1][i]+C[2][i])*.27+a*.6}
 const blur=(s,r)=>{let a=s;r=Math.max(1,Math.round(r));for(let p=0;p<2;p++){const b=new Float32Array(n),e=new Float32Array(n),w=2*r+1;for(let y=0;y<H;y++){let v=0,o=y*W;for(let x=-r;x<=r;x++)v+=a[o+Math.min(W-1,Math.max(0,x))];for(let x=0;x<W;x++){b[o+x]=v/w;v+=a[o+Math.min(W-1,x+r+1)]-a[o+Math.max(0,x-r)]}}for(let x=0;x<W;x++){let v=0;for(let y=-r;y<=r;y++)v+=b[Math.min(H-1,Math.max(0,y))*W+x];for(let y=0;y<H;y++){e[y*W+x]=v/w;v+=b[Math.min(H-1,y+r+1)*W+x]-b[Math.max(0,y-r)*W+x]}}a=e}return a};
 const slope=(s,f)=>{for(let y=1;y<H-1;y++)for(let x=1;x<W-1;x++){const i=y*W+x,a=s[i-W-1],b=s[i-W],c=s[i-W+1],e=s[i-1],g=s[i+1],h=s[i+W-1],j=s[i+W],l=s[i+W+1];f(i,c+2*g+l-a-2*e-h,h+2*j+l-a-2*b-c)}};
 let g=new Float32Array(n),top=1e-6;slope(L,(i,x,y)=>{g[i]=Math.hypot(x,y);if(g[i]>top)top=g[i]});for(let i=0;i<n;i++)g[i]=Math.min(1,g[i]/top*1.4);g=blur(g,k*.42);
 const X=new Float32Array(n),Y=new Float32Array(n);let m=1e-9;slope(g,(i,x,y)=>{X[i]=x;Y[i]=y;m=Math.max(m,Math.abs(x),Math.abs(y))});const R=C.map(()=>new Float32Array(n));
 for(let y=0;y<H;y++)for(let x=0;x<W;x++){const i=y*W+x,u=Math.min(W-1.001,Math.max(0,x-X[i]/m*k*.9)),v=Math.min(H-1.001,Math.max(0,y-Y[i]/m*k*.9)),a=u|0,b=v|0,s=u-a,t=v-b,o=b*W+a;for(let c=0;c<4;c++){const q=C[c];R[c][i]=(q[o]*(1-s)+q[o+1]*s)*(1-t)+(q[o+W]*(1-s)+q[o+W+1]*s)*t}}
 const S=R.map(r=>{const b=blur(r,k*.45);return r.map((v,i)=>Math.min(1,Math.max(0,v+(v-b[i])*.7)))});for(let i=0;i<n;i++){const a=S[3][i];d[i*4+3]=a*255;for(let c=0;c<3;c++)d[i*4+c]=a>.004?Math.min(255,S[c][i]/a*255):0}q.putImageData(im,0,0)}
const SHARP=new Map;
// the weapon upright, the way it lies in the cargo screen, trimmed to what is drawn and as big as its square allows
// on: a hullmod's icon, laid on the mod spec's little screen the way the game does it
function armPic(c,L,on){const im=L.map(p=>pic(p)),hm=on?pic(on):null;if(im.some((m,i)=>!m&&!picBad(L[i]))||on&&!hm&&!picBad(on))return setTimeout(()=>c.isConnected&&armPic(c,L,on),60);const ok=im.filter(Boolean);if(!ok.length){c.parentElement.remove();return}
 const W=Math.max(...ok.map(m=>m.naturalWidth)),H=Math.max(...ok.map(m=>m.naturalHeight)),t=document.createElement('canvas');t.width=W;t.height=H;const g=t.getContext('2d',{willReadFrequently:true});for(const m of ok)g.drawImage(m,(W-m.naturalWidth)/2,(H-m.naturalHeight)/2);if(hm){g.save();g.transform(42/hm.naturalWidth,0,-5/hm.naturalHeight,34/hm.naturalHeight,W/2-18,H/2-24);g.drawImage(hm,0,0);g.restore()}
 const d=g.getImageData(0,0,W,H).data;let a=W,b=H,e=-1,f=-1;for(let y=0;y<H;y++)for(let x=0;x<W;x++)if(d[(y*W+x)*4+3]>20){if(x<a)a=x;if(x>e)e=x;if(y<b)b=y;if(y>f)f=y}if(e<0){c.parentElement.remove();return}
 const w=e-a+1,h=f-b+1,N=c.width=c.height=480,k=Math.min(N*.88/w,N*.88/h,11),K=L.join()+(on||''),q=c.getContext('2d');let o=SHARP.get(K);
 if(!o){const P=Math.ceil(k*2);o=document.createElement('canvas');o.width=Math.round(w*k)+P*2;o.height=Math.round(h*k)+P*2;const p=o.getContext('2d',{willReadFrequently:true});p.imageSmoothingQuality='high';p.drawImage(t,a,b,w,h,P,P,w*k,h*k);if(k>1.6)crisp(p,o.width,o.height,k);if(SHARP.size>60)SHARP.clear();SHARP.set(K,o)}
 q.drawImage(o,(N-o.width)/2,(N-o.height)/2)}
const AMONG=['Among the lowest','Below average','Average','Above average','Among the best'],place=(p,w=AMONG)=>p==null||p<0?'':w[p>=80?4:p>=60?3:p>40?2:p>20?1:0];
const barRow=(t,v,u,p,w)=>`<div class="arow"><span>${t}</span><b>${v}${u?`<small> ${u}</small>`:''}</b>${p>=0?`<i><u style="width:${Math.max(3,p)}%"></u></i><em>${place(p,w)}</em>`:'<i class="no"></i><em></em>'}</div>`;
const HURT={kinetic:'good against shields',high_explosive:'good against armor',energy:'the same against everything',fragmentation:'good against bare hull'};
// an item in its own words, a fighter wing in numbers
function itemCard(x){const head=(sub,big,more)=>`<div class="ah"><div><h3>${esc(x.n)}</h3><p class="wd">${sub}</p>${big?`<p class="jb">${big}</p>`:''}${more||''}</div>${x.i&&x.i!='null'?'<div class="ax"><canvas></canvas></div>':''}</div>`,own=(x.m||[]).map(s=>`<p>${esc(s)}</p>`).join('');
 if(x.k=='wing'){const g=x.x,q=x.q,few=q.some(p=>p>=0);return`<article class="nc wr am handit">${head(`${x.c} ${x.c==1?'craft in the wing':'craft in the wing'}`,esc(x.r),`<p>${x.b?'Drops its load on a target, then flies back to reload.':x.d>0?'Leaves the ship to fight on its own.':'Stays close to its ship.'}</p><p class="as"><span><b>${x.o}</b> ordnance points</span>${x.s?'<span>Has <b>shields</b></span>':''}${x.d>0?`<span>Reaches <b>${cr(x.d)}</b></span>`:''}</p>`)}
  <div class="aq">${g[0]>0?barRow('Damage',cr(g[0]),x.b?'in one run':'a second',q[0]):''}${barRow('Toughness',cr(g[1]),'hull and armor',q[1])}${barRow('Speed',cr(g[2]),'',q[2],['Among the slowest','Slower than most','Average','Faster than most','Among the fastest'])}${barRow('Replaced in',cr(g[3]),'seconds each',q[3],['Among the quickest','Quicker than most','Average','Slower than most','Among the slowest'])}${few?`<p class="mo">The whole wing, compared with the base game's ${x.b?'bombers':'fighters'}.</p>`:''}</div>
  ${x.w.length?`<p class="aw"><b>Carries:</b> ${x.w.map(w=>`${w[1]>1?w[1]+' ':''}${esc(w[0])}${HURT[w[2]]?` (${HURT[w[2]]})`:''}`).join(', ')}</p>`:''}${own?`<div class="aw own">${own}</div>`:''}</article>`}
 if(x.k=='parts'){const F=x.fx||[],all=F.reduce((a,f)=>a+f[2]*f[3],0),n=k=>k+(k==1?' part':' parts'),show=F.slice(0,F.length>7?6:7);
  return`<article class="nc wr am handit">${head('For repairing ships',x.bp?`${cr(x.bp)} each to buy here`:'Fixes D-mods on your ships',`<p>${x.sp?`Buy only what you will use: a port pays just ${cr(x.sp)} for one. `:'Ports sell them, and you can find them after battles. '}Each D-mod you repair uses some up, and bigger ships need more.</p>`)}
  ${F.length?`<div class="aw own"><p><b>Your fleet needs ${n(all)}</b> to repair everything.${x.hv?` You have ${cr(x.hv)} more in your hold.`:''}</p><table class="gt pr">${show.map(f=>`<tr><td>${esc(f[0])}<small>${esc(f[1])}, ${f[2]} ${f[2]==1?'D-mod':'D-mods'}</small></td><td class="n">${n(f[3])}${f[2]>1?' each':''}</td></tr>`).join('')}</table>${F.length>show.length?`<p class="mo">and ${F.length-show.length} more ships</p>`:''}</div>`:'<div class="aw own"><p>None of your ships has a D-mod, so you do not need any right now.</p></div>'}</article>`}
 const col=x.k=='colony',fit=col?x.cf?`<p class="fit">${fitLine(x.n,0,x.cf)}.</p>`:'<p class="fit">For a colony of your own. You have none yet.</p>':'';
 return`<article class="nc wr am handit">${head(col?'Colony item':x.k=='goods'?'Goods':'Item','',fit)}${own?`<div class="aw own">${own}</div>`:''}</article>`}
function armCard(a){const j=JOB[a.j],N=[],ms=a.k=='missile',q=a.q||[],left=LV.bag&&LV.bag.w[LV.arm]||0;if(a.x)N.push('High flux use');if(a.a)N.push(a.a==1?'One shot per battle':`Runs dry after ${a.a} shots`);if(a.c)N.push('Short range');if(a.e)N.push('Knocks out weapons and engines');if(a.p)N.push('Also shoots missiles');if(a.s)N.push('Never sold in shops');if(!a.m&&!a.t&&!(a.d>=10)&&!(a.h>=10))N.push('Its numbers do not show what it does');
 // one line for each number that matters, and where it stands among its own kind
 const rk=(p,w)=>p<0||p==null?'':w[p>=80?3:p>=60?2:p>40?1:p>20?0:4],row=(t,v,u,p,w)=>v>0?`<div class="arow"><span>${t}</span><b>${cr(v)}${u?`<small> ${u}</small>`:''}</b>${p>=0?`<i><u style="width:${Math.max(3,p)}%"></u></i><em>${rk(p,w)}</em>`:'<i class="no"></i><em></em>'}</div>`:'',U=['Below average','Average','Above average','Among the best','Among the lowest'];
 const rows=(ms?row('Damage',a.h>=10?a.u:0,a.u>a.h?'a salvo':'a shot',q[0],U):row('Damage',a.d>=10?a.d:0,'a second',q[0],U))+(ms||a.u==a.d||a.j=='pd'?'':row('One hit',a.u>=10?a.u:0,'damage',q[4],['Lighter than most','Average','Heavier than most','Among the heaviest','Among the lightest']))+row('Range',a.r,'',q[1],['Shorter than most','Average','Longer than most','Among the longest','Among the shortest'])+(ms?'':row('Flux use',a.f,'a second',q[2],['Cheap for its damage','Average','Costly for its damage','Very costly','Very cheap'])+row('Turning',a.w,'degrees a second',q[3],['Slower than most','Average','Faster than most','Among the fastest','Among the slowest']));
 const small=[a.o?`<span><b>${a.o}</b> ordnance points</span>`:'',a.g&&a.g!='Special'?`<span>Homing: <b>${esc(a.g)}</b></span>`:'',left?`<span><b>${cr(left)}</b> in your hold</span>`:''].filter(Boolean).join('');
 return`<article class="nc wr am" style="border-color:${TC[a.t?2:1]}"><div class="ah"><div><h3>${esc(a.n)}</h3><p class="wd">${a.z[0].toUpperCase()+a.z.slice(1)} ${a.k}</p><p class="jb">${j[0]}</p><p>${j[1]}</p><p class="rb">${rateTag({t:a.t?2:1,s:a.s})}</p>${small?`<p class="as">${small}</p>`:''}</div>${a.i?'<div class="ax"><canvas></canvas></div>':''}</div>${N.length?`<p class="nt">${N.map(n=>`<span>${n}</span>`).join('')}</p>`:''}${rows?`<div class="aq">${rows}${q.length?`<p class="mo">Compared with the base game's ${a.z} ${a.k} weapons.</p>`:''}</div>`:''}${a.m?`<p class="aw"><b>Special:</b> ${esc(a.m)}</p>`:''}</article>`}
// your hold, while you look at it away from a shop. The game lists it all already, so this only says what is easy to miss
const holdOn=()=>live()&&!docked&&LV.tab=='cargo'&&!!LV.bag&&!!D.arms;
const PLENTY=20;
// where a colony item can go. The game's own industries answered, so this only words it
function fitLine(k,c,own){const f=own||LV.bag.cf[k];if(!f)return'';const at=(L,m)=>L.slice(0,m).map(x=>`<b>${esc(x[0])}</b> (${esc(x[1])})`).join(', ')+(L.length>m?` and ${L.length-m} more`:'');
 if(f.ok.length)return`<span class="ok">Fits</span> ${at(f.ok,c?1:2)}`;
 if(f.full.length){const o=f.full.find(x=>x[2]&&x[2]!=k);return o?`${at([o],1)} has a ${esc(o[2])} in that spot`:'Every place for it already has one'}
 if(f.no.length)return f.no[0][2]=='still being built'?`${at(f.no,1)} is still being built`:`${at(f.no,1)} does not qualify${f.no[0][2]?`. Needs: ${esc(f.no[0][2])}`:''}`;
 return f.for.length?`Needs ${f.for.slice(0,2).map(esc).join(' or ')}. No colony of yours has that`:'No colony of yours can use it'}
function holdHtml(n){const g=LV.bag,W=Object.entries(g.w).map(([id,c])=>({c,a:D.arms[id]})),all=W.reduce((t,w)=>t+w.c,0),K=W.filter(w=>w.a),sum=f=>K.filter(f).reduce((t,w)=>t+w.c,0),Z={large:0,medium:1,small:2},kinds=k=>`${cr(k)} more ${k==1?'kind':'kinds'}`;let h='';
 const gold=K.filter(w=>w.a.t),tag=(c,r)=>c?`<div><b>${cr(c)}</b>${rateTag(r)}</div>`:'';
 const J=[['Shield breakers',['shield']],['Armor breakers',['armor']],['Point defense',['pd']],['All-rounders and hull shredders',['all','hull']]].map(([t,j])=>{const L=gold.filter(w=>j.includes(w.a.j)).sort((x,y)=>Z[x.a.z]-Z[y.a.z]||y.c-x.c);return L.length?`<div><h4>${t}</h4>${L.slice(0,n).map(w=>`<p><b>${w.c}</b><span>${esc(w.a.n)}</span><em>${w.a.z}</em></p>`).join('')}${L.length>n?`<p class="mo">and ${kinds(L.length-n)}</p>`:''}</div>`:''}).join('');
 h+=`<article class="nc"><h3>${all?`${cr(all)} ${all==1?'weapon':'weapons'} in your hold`:'No weapons in your hold'}</h3>${all?`<div class="cnt">${tag(sum(w=>w.a.t),{t:2})}${tag(sum(w=>!w.a.t&&w.a.s),{t:1,s:1})}${tag(sum(w=>!w.a.t&&!w.a.s),{t:1})}</div>`:''}${J?`<div class="jg">${J}</div>`:''}</article>`;
 const P=K.filter(w=>!w.a.t&&w.c>PLENTY).sort((x,y)=>y.c-x.c),room=P.reduce((t,w)=>t+(w.c-PLENTY)*[8,4,2][Z[w.a.z]],0),m=Math.min(n,3);let two='';
 if(P.length)two+=`<article class="nc"><h3>You have plenty of</h3>${P.slice(0,m).map(w=>`<p><b>${cr(w.c)}</b> ${esc(w.a.n)}</p>`).join('')}<p class="mo">${P.length>m?`and ${kinds(P.length-m)}. `:''}Everything past ${PLENTY} of each takes up ${cr(room)} cargo space.</p></article>`;
 const C=Object.entries(g.c).sort((x,y)=>y[1]-x[1]||(x[0]<y[0]?-1:1)),ct=C.reduce((t,c)=>t+c[1],0),B=['ship blueprint','weapon blueprint','fighter blueprint','industry blueprint','blueprint package','hullmod spec'].map((t,i)=>g.b[i]?`<b>${g.b[i]}</b> ${t}${g.b[i]==1?'':'s'}`:'').filter(Boolean),q=n>3?4:3,rest=C.slice(q).reduce((t,c)=>t+c[1],0),cf=g.cf&&C.length;
 if(cf){const ok=k=>g.cf[k]?g.cf[k].ok.length?0:g.cf[k].no.length||g.cf[k].full.length?1:2:3,L=[...C].sort((x,y)=>ok(x[0])-ok(y[0])),m=Math.max(3,n+2);h+=`<article class="nc cf"><h3>${ct} colony ${ct==1?'item':'items'}</h3>${L.slice(0,m).map(([k,c])=>`<p><b>${c>1?c+' ':''}${esc(k)}</b><span>${fitLine(k,n<3)}</span></p>`).join('')}${L.length>m?`<p class="mo">and ${kinds(L.length-m)}</p>`:''}</article>`}
 if(ct&&!cf||B.length)two+=`<article class="nc"><h3>Waiting to be used</h3>${ct&&!cf?`<p><b>${ct} colony ${ct==1?'item':'items'}:</b> ${C.slice(0,q).map(([k,c])=>(c>1?c+' ':'')+esc(k)).join(', ')}${rest?` and ${rest} more`:''}</p>`:''}${B.length?`<p>${B.join(', ')} you have not learned</p>`:''}</article>`;
 if(two)h+=`<div class="tw${P.length&&(ct&&!cf||B.length)?'':' one'}">${two}</div>`;
 const s=sellSpot();if(s)h+=`<article class="nc"><div class="hgo"><div><b>Trade goods</b> Best place to sell: ${esc(s.m)}, about ${cr(s.g)} credits</div><em>${toDist(s)}</em></div></article>`;
 return`<div class="hold">${h}</div>`}
const shopTag=r=>r&&r.s?'<span>Never sold in shops</span>':'';
function wreckCard(c=''){if(!wreckOn())return'';const x=LV.wreck,it=(a,b)=>`<div><b>${a}</b>${b}</div>`,r=rateOf(x.h,x.i,x.dp),k=r&&rateRank(r);
 return`<article class="nc wr ${c}"${r?` style="border-color:${TC[r.t]}"`:''}><span class="ws">${x.i?`<img alt="" data-z="${x.z||4}" src="/art?t=${T}&p=${encodeURIComponent(x.i)}" onerror="this.remove()">`:''}</span><h3>${esc(x.h)}</h3><p class="wd">${esc(x.d||SZ[x.z])}. ${SHAPE[x.q]||''}</p>${r?`<p class="rb">${rateTag(r)}${shopTag(r)}</p><p>${rateWhy(r,x.z,x)}${k?` ${k.at==1?'It would be your strongest warship.':`In raw strength it would be number ${k.at} of your ${k.of} warships.`}`:''}${x.same?` You already have ${x.same==1?'one':x.same}.`:''}</p>`:x.same?`<p>You already have ${x.same==1?'one':x.same}.</p>`:''}<div class="st">${it(cr(x.val),'credits, undamaged')}${it(x.dp,'deploy points')}${it(x.burn,'burn')}${it(cr(x.c[0]),'cargo')}${it(cr(x.f[0]),'fuel')}${it(cr(x.crew[0]),'crew needed')}</div>${x.sys&&!c?`<p><b>${esc(x.sys)}</b>${x.does?'. '+esc(x.does):''}</p>`:''}</article>`}
// the game's own window for recovering ships, after a battle or at a derelict: all of them at a glance, best first, and the one under your mouse in full
const wreckBig=()=>live()&&same0()&&!!(LV.pool&&LV.pool.length||LV.wreck&&LV.wreck.open);
function recHtml(c){const P=LV.pool||[],at=LV.wreck&&LV.wreck.id;let h='';
 if(P.length>1){const R=P.map(([id,n,i,z,dp,s])=>({id,n,i,z,s,dp,r:rateOf(n,i,dp)})).sort((a,b)=>(b.r?b.r.t:-1)-(a.r?a.r.t:-1)||b.dp-a.dp);
  h=`<article class="nc rec${P.length>5?' two':''}${at?' few':''}"><h3>${P.length} ships you can recover</h3><div class="rl">${R.map(x=>`<div class="sl${x.id==at?' on':''}"><span class="sh">${x.i?`<img alt="" data-z="${x.z||4}" src="/art?t=${T}&p=${encodeURIComponent(x.i)}" onload="hull(this)" onerror="this.remove()">`:''}</span><b>${esc(x.n)}<small>${SZ[x.z]}, ${x.dp} deploy points</small></b><em>${rateTag(x.r)}</em></div>`).join('')}</div>${at?'':'<p class="mo">Point at a ship in the game to see more about it.</p>'}</article>`}
 return(LV.wreck?wreckCard(P.length>6?'sm':c):'')+h}
// a meteor storm: the rocks glide between two reports, and you hear about it once as it comes in and once when it is close
let mtS='',mtN='',mt1=null,mtT=0,mtG=0,mtSeen=0,RK=new Map;const rocksNow=()=>live()&&LV&&!LV.hyper&&LV.mt||null;
// every rock keeps its own name, so one that breaks up does not make the others trade places
function rockRead(m,t){const N=new Map,ids=LV.mi,gap=LV.t-mtG,ok=gap>50&&gap<4000;for(let i=0,j=0;i<m.length;i+=3,j++){const id=ids?ids[j]:j,o=ok&&(ids||RK.size*3==m.length)?RK.get(id):null,x=m[i],y=m[i+1],q={x,y,r:m[i+2],vx:0,vy:0,ex:0,ey:0,s:Math.abs(id)%97};
  if(o&&Math.hypot(x-o.x,y-o.y)<6000){if(!LV.paused){q.vx=(x-o.x)/gap;q.vy=(y-o.y)/gap}const w=rockAt(o,t);q.ex=w.x-x;q.ey=w.y-y}N.set(id,q)}RK=N;mtT=t;mtG=LV.t}
// where a rock is by now, easing out the small error of the last guess
function rockAt(q,t){const a=Math.min(1600,t-mtT),e=Math.exp(-(t-mtT)/250);return{x:q.x+q.vx*a+q.ex*e,y:q.y+q.vy*a+q.ey*e}}
function rockTick(){const m=rocksNow(),t=performance.now();if(m!=mt1){mt1=m;if(m)rockRead(m,t);else RK.clear()}if(!m)return;const k=LV.loc;if(mtS!=k||t-mtSeen>60000){mtS=k;mtN='';say('Meteor storm in this system','Meteor storm in this system.')}mtSeen=t;
 if(mtN!=k&&S1){for(let i=0;i<m.length;i+=3)if(Math.hypot(m[i]-S1.x,m[i+1]-S1.y)<1800){mtN=k;say('Meteors close to your fleet','Meteors close to your fleet.',1);break}}}
function rockDraw(X,Y,k){if(!rocksNow())return;const t=performance.now();ng.fillStyle='#c79a72';ng.strokeStyle='#02060b';ng.lineWidth=1;for(const q of RK.values()){const w=rockAt(q,t),u=X(w),v=Y(w),r=Math.max(1.6,Math.min(7,q.r*k*1.5));ng.beginPath();for(let j=0;j<7;j++){const a=j*.9+q.s,z=r*(.8+.35*((q.s*7+j*3)%5)/5);ng.lineTo(u+Math.cos(a)*z,v+Math.sin(a)*z)}ng.closePath();ng.fill();ng.stroke()}sigAt=t}
const rockCard=()=>rocksNow()?`<article class="nc so"><header><h3>Meteor storm</h3></header><p>Rocks are crossing this system. They can damage your ships.</p></article>`:'';
function sweep(big){if(!D||!P1)return;sweepAt=performance.now();PU={t:sweepAt,dur:big?BURST:shy()?2600:SWEEP,big,R:SR(big)};if(!raf)raf=requestAnimationFrame(npaint)}
// the stars you have scanned stay on your map, also after you close the app
let scN=0,scT=0;function keepScan(){if(scT)return;scT=setTimeout(()=>{scT=0;if(!D||dpK!=D.key)return;const m={...(NV.scan||{})};delete m[D.key];m[D.key]=[...icon.keys()];NV.scan=Object.fromEntries(Object.entries(m).slice(-6));saveNav()},1500)}
// where the ring is right now, measured from the ship, decides what appears. Color past the first ring, the mark itself inside it
function ringStep(){if(!PU||!D||!P1)return;const y=pos(),t=performance.now(),r=Math.min(1,(t-PU.t)/PU.dur)*PU.R;let n=false,dn=false;for(const s of D.systems){const d=D2(s,y);if(d>r)continue;const k=sk(s);if(!lit.has(k)){lit.set(k,t);n=true}if((d<=RI()||PU.big)&&!icon.has(k)){icon.set(k,t);n=true}if(PU.big&&!deep.has(k)){deep.add(k);NV.deep=[...(NV.deep||[]),D.key+'|'+k].slice(-800);if(d>RI())icon.set(k,t);n=dn=true}}if(dn||icon.size!=scN){scN=icon.size;keepScan()}if(n&&NV.on&&!ringStep.b){ringStep.b=true;setTimeout(()=>{ringStep.b=false;navTick()},0)}}
// time for the next sweep? Every nine seconds, or sooner when you cover ground fast
function sweepTick(){if(!NV.on||!live()||!LV.hyper||docked||LV.dock)return;
 if(mapView()){if(shy())return;const t=performance.now();for(const s of D.systems)if(D2(s,P1)<=RO()){const k=sk(s);if(!lit.has(k))lit.set(k,t);if(!icon.has(k)&&D2(s,P1)<=RI())icon.set(k,t)}return}
 ringStep();const w=performance.now()-sweepAt;if(sweepAt&&w<(PU&&PU.big?BURST:SWEEP)+900)return;const went=PU0?D2(PU0,P1):99;if(sweepAt&&w<(shy()?20000:9000)&&went<(shy()?RI()*.5:RO()*.35))return;if(LV.paused&&sweepAt&&shy())return;if(LV.paused&&sweepAt&&!D.systems.some(s=>D2(s,P1)<=RI()&&!isIcon(s)&&sysItems(s).length))return;sweep(false);PU0={x:P1.x,y:P1.y}}
let PU0=null;
// enemy fleets your Intel follows, where they were when you fired the burst. The wave has to finish first. Gone once your own sensors see them, or you leave
function tracked(){const T=LV&&LV.trk;if(!T||!live()||LV.hyper||!S1||T.l!=LV.loc||T.b!=LV.burst)return[];if(WV&&performance.now()-WV.t<BURST)return[];const see=new Set([...(LV.foes||[]),...ghostsNow()].map(f=>f.id));return T.f.filter(f=>!see.has(f.id)).map(f=>{const d=Math.hypot(f.x-S1.x,f.y-S1.y);return{...f,b:T.b,d,near:d<1500}})}
const trackCard=()=>tracked().slice(0,3).map(f=>`<article class="nc trk"><header><h3 class="dg">${esc(f.n)}</h3>${f.near?'':`<span class="nd" data-tk="${esc(f.id)}"></span>`}</header><p>${f.near?'It was around here at your last burst. If you cannot see it, fire another one.':'Your Intel is following this fleet. The arrow shows where it was at your last burst.'}</p></article>`).join('');
function trackDraw(X,Y,k,label,mx,my){for(const f of tracked()){const x=X(f),y=Y(f),r=Math.max(16,Math.min(44,1200*k));ng.setLineDash([6,6]);ng.strokeStyle='#ff7a6b';ng.lineWidth=2;ng.beginPath();ng.arc(x,y,r,0,7);ng.stroke();const d=Math.hypot(x-mx,y-my);if(d>r+24){ng.setLineDash([3,7]);ng.strokeStyle='#ff7a6b99';ng.beginPath();ng.moveTo(mx+(x-mx)*18/d,my+(y-my)*18/d);ng.lineTo(x-(x-mx)*r/d,y-(y-my)*r/d);ng.stroke()}ng.setLineDash([]);label(f.n,x,y,r+4,'#ff9a8d')}}
const trackSay=()=>{const T=tracked();if(!T.length)return'';const f=T[0],a=(ang(f.x-S1.x,f.y-S1.y)+382.5)%360/45|0;return`. ${f.n}: ${inDist(f.d).toLowerCase()}${f.near?'':', '+['north','northeast','east','southeast','south','southwest','west','northwest'][a]}`+(T.length>1?`, and ${T.length-1} more`:'')};
// you fired the burst in the game: the wave starts now and runs at its own pace
function burst(){if(!NV.on||!D||!same0())return;const s=where();sonar();if(LV.hyper||!s){sweep(true);setTimeout(()=>{if(!P1||!LV||!LV.hyper)return;if(shy()){const A=D.systems.filter(q=>!q.hidden&&D2(q,P1)<=RI()),n=A.filter(q=>sysItems(q).some(p=>p.sig)).length,b=A.filter(q=>sysItems(q).some(p=>p.cat=='sig2')).length,dz=A.filter(q=>dng(q)).length;say(!A.length?'Sensor burst: no stars in range':n?`Sensor burst: signals from ${n} of ${A.length} ${A.length==1?'star':'stars'}${b?`, ${b} strong`:''}${dz?`, danger at ${dz}`:''}`:`Sensor burst: no signals from ${A.length==1?'this star':'these '+A.length+' stars'}${dz?`, but danger at ${dz}`:''}`);return}const n=D.systems.filter(q=>D2(q,P1)<=RO()&&D2(q,P1)>RI()&&sysItems(q).length).length;say(n?`Sensor burst: ${n} more ${n==1?'system':'systems'} with something, ${RI()} to ${RO()} light-years away`:'Sensor burst: nothing more farther out')},BURST+200);return}
 cur=s;const was=swept(s),raw=rawItems(s),before=new Set(raw.filter(hid).map(p=>p.id)),E=LV.here.filter(e=>Math.hypot(e.x,e.y)<6e4),R=Math.max(2000,...E.map(e=>Math.hypot(e.x-S1.x,e.y-S1.y)))*1.05;
 if(!was){NV.burst=[...(NV.burst||[]),bkey(s)].slice(-600);saveNav()}WV={t:performance.now(),x:S1.x,y:S1.y,R,s:s.id,again:was,had:new Set(LV.here.filter(e=>e.v).map(e=>e.id))};sigN='';
 // each thing answers as the wave reaches it
 const eids=new Set(raw.filter(p=>before.has(p.id)).map(p=>p.eid)),hits=E.filter(e=>eids.has(e.id)||e.w).map(e=>BURST*Math.hypot(e.x-S1.x,e.y-S1.y)/R).sort((a,b)=>a-b);let last=-1e9;for(const t of hits){setTimeout(()=>{if(NV.on)navTick()},t+20);if(t-last>110){last=t;blip(t/1000)}}
 setTimeout(()=>{if(!NV.on||!cur||cur.id!=s.id)return;WV=null;
  if(shy()){const n=sysItems(s).filter(p=>p.sig).length;say(n?`Scan complete: ${n} unidentified ${n==1?'contact':'contacts'}${trackSay()}`:'Scan complete: nothing new'+trackSay())}
  else{const m=new Map;for(const p of raw)if(before.has(p.id))m.set(p.title,(m.get(p.title)||0)+1);for(const e of smalls())m.set(e.hn||e.w,(m.get(e.hn||e.w)||0)+1);const L=[...m].map(([k,n])=>n>1?k+' \u00d7'+n:k);say(L.length?'Scan complete: '+L.slice(0,4).join(', ')+(L.length>4?` and ${L.length-4} more`:'')+trackSay():'Scan complete: nothing hidden here'+trackSay())}navTick(true)},BURST+150);
 if(!raf)raf=requestAnimationFrame(npaint)}
// the sweep and the wave, drawn over the map
function scanRing(x,y,r,f,big){if(r<4)return;const a=(1-f)*(big?.95:.5),w=big?70:34,g=ng.createRadialGradient(x,y,Math.max(0,r-w),x,y,r);g.addColorStop(0,'rgba(70,200,255,0)');g.addColorStop(1,`rgba(110,215,255,${a*.55})`);ng.fillStyle=g;ng.beginPath();ng.arc(x,y,r,0,Math.PI*2);ng.fill();ng.strokeStyle=`rgba(190,238,255,${a})`;ng.lineWidth=big?3:1.8;ng.beginPath();ng.arc(x,y,r,0,7);ng.stroke()}
// new things land a little too big and settle
const popIn=t=>{const f=(performance.now()-t)/450;return f>=1||f<0?1:1+1.1*(1-f)*(1-f)};
const scanning=()=>{const n=performance.now();return PU&&n-PU.t<PU.dur+500||WV&&n-WV.t<BURST+500};
let sAc=null;const sctx=()=>{sAc=sAc||new AudioContext;sAc.resume();return sAc};
function sonar(){if(!NV.chime)return;loud(1500);try{const a=sctx(),t=a.currentTime,o=a.createOscillator(),g=a.createGain();o.type='sine';o.frequency.setValueAtTime(190,t);o.frequency.exponentialRampToValueAtTime(760,t+.5);o.frequency.exponentialRampToValueAtTime(330,t+2);g.gain.setValueAtTime(0,t);g.gain.linearRampToValueAtTime(.17,t+.08);g.gain.exponentialRampToValueAtTime(.001,t+2.2);o.connect(g).connect(a.destination);o.start(t);o.stop(t+2.3);
 const n=a.sampleRate*1.6|0,b=a.createBuffer(1,n,a.sampleRate),x=b.getChannelData(0);for(let i=0;i<n;i++)x[i]=(Math.random()*2-1)*Math.pow(1-i/n,2);const s=a.createBufferSource(),q=a.createBiquadFilter(),v=a.createGain();s.buffer=b;q.type='bandpass';q.Q.value=1.2;q.frequency.setValueAtTime(400,t);q.frequency.exponentialRampToValueAtTime(2600,t+1.4);v.gain.value=.09;s.connect(q).connect(v).connect(a.destination);s.start(t)}catch(e){}}
function blip(d){if(!NV.chime)return;try{const a=sctx(),t=a.currentTime+d,o=a.createOscillator(),g=a.createGain();o.type='sine';o.frequency.setValueAtTime(1180,t);o.frequency.exponentialRampToValueAtTime(880,t+.12);g.gain.setValueAtTime(0,t);g.gain.linearRampToValueAtTime(.11,t+.008);g.gain.exponentialRampToValueAtTime(.001,t+.22);o.connect(g).connect(a.destination);o.start(t);o.stop(t+.25)}catch(e){}}
