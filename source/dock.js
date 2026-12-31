// ---------- docked: the menu stays where it is, and the place becomes the backdrop ----------
let dockK='',dockNew=[],dockW=null,dockTm=0;
const BARS={pirates:'pirate_bar',luddic_path:'pirate_bar',hegemony:'hegemony_bar',tritachyon:'tritachyon_bar',sindrian_diktat:'bar_diktat'};
// the game has art that suits some factions' docks. Everyone else gets the plain loading bay
const SHOPS={tritachyon:'corporate_lobby',hegemony:'quartermaster',sindrian_diktat:'industrial_megafacility',pirates:'raid_plunder',luddic_path:'raid_plunder'};
const stand=r=>r>=75?'Cooperative':r>=50?'Friendly':r>=25?'Welcoming':r>=10?'Favorable':r>-10?'Neutral':r>-25?'Suspicious':r>-50?'Inhospitable':r>-75?'Hostile':'Vengeful';
function leads(){if(!D||!cur)return[];return(D.jobs||[]).filter(j=>(j.ports||[]).some(i=>D2(S(i),cur)<=10)).sort((a,b)=>b.pay-a.pay)}
let docked=null; // the port you are at, while its screen is open
function dockTick(){const box=$('ndock'),d=NV.dock&&live()&&same0()&&LV.dock||null,l=d&&look(d.id);
 docked=d&&d.size>0?d:null;document.body.classList.toggle('docked',!!d&&(d.size>0||!!d.img||!!l));
 const bigK=docked||NV.dock===false?'':wreckBig()?'wreck':holdOn()||heldIt()?'hold':'';
 if(bigK){document.body.classList.add('docked');market(false);dockSize();if(dockK!=bigK){dockK=bigK;dockW=null;$('ndi').style.opacity=1;$('ndp').style.opacity=0;box.className='on';clearInterval(dockTm);dockTm=0;dockArt(`graphics/illustrations/${bigK=='wreck'?'salvor_explore_hull':'quartermaster'}.jpg`)}return}
 if(!d||!docked&&!d.img&&!l){market(false);if(dockK){dockK='';dockW=null;box.classList.remove('on');clearInterval(dockTm);dockTm=0}return}
 const L=leads(),seen=NV.jobs||[],fresh0=L.filter(j=>!seen.includes(D.key+j.name)),shop=LV.tab=='cargo'&&!d.in,k=[d.id,d.in||0,d.img||'',L.length,shop,LV.tab=='refit'].join('|');market(shop);dockSize();if(k===dockK)return;const fresh=!dockK.startsWith(d.id+'|');dockK=k;if(fresh)dockNew=docked?fresh0:[];
 if(docked&&fresh0.length){NV.jobs=[...new Set([...seen,...fresh0.map(j=>D.key+j.name)])].slice(-200);saveNav()}
 const img=shop?'graphics/illustrations/'+(!d.mine&&SHOPS[d.fid]||'cargo_loading')+'.jpg':LV.tab=='refit'&&!d.in?'graphics/illustrations/hound_hangar_large.jpg':d.in?'graphics/illustrations/'+(BARS[d.fid]||'space_bar')+'.jpg':d.img||(l?'':'graphics/illustrations/orbital.jpg');dockW=img?null:l;
 $('ndi').style.opacity=img?1:0;$('ndp').style.opacity=img?0:1;if(img)dockArt(img);else $('ndb').style.backgroundImage='none';
 box.className='on '+(d.in?'inbar':d.fid=='pirates'||d.fid=='luddic_path'?'rough':d.size>=6?'rich':'');
 if(fresh&&NV.chime&&docked)clunk();
 if(!img){if(!dockTm)dockTm=setInterval(dockPlanet,100);dockPlanet()}else{clearInterval(dockTm);dockTm=0}}
function dockSize(){const a=$('nl');for(const x of['ndi','ndp']){$(x).style.width=a.clientWidth+'px';$(x).style.height=a.clientHeight+'px'}frame()}
const facCol=c=>c?`rgb(${c.map(v=>Math.round(v+(255-v)*Math.max(0,.62-(c[0]*.3+c[1]*.59+c[2]*.11)/255)*.75))})`:'#aadeff';
const cr=n=>Math.round(n).toLocaleString('en');
// what you would clear by carrying n of something to a port, after its tariff and the fuel to get there
const flyFuel=o=>LV&&LV.fuel?D2({x:o.x/2000,y:o.y/2000},{x:LV.h[0]/2000,y:LV.h[1]/2000})*LV.fuel[2]*25:0;
const take=(o,n,black)=>o.p*n*(black||o.i?1:1-o.t);
const toDist=o=>{const dx=o.x/2000-LV.h[0]/2000,dy=o.y/2000-LV.h[1]/2000,d=Math.hypot(dx,dy);return arrow(ang(dx,dy))+(d<.3&&!LV.hyper?'This system':d<.05?'Right here':(d<10?d.toFixed(1):d.toFixed(0))+' ly')};
const placeOf=o=>`<u>${esc(o.m)}</u>${bare(o.s)==o.m?'':', '+esc(bare(o.s))}`;
function deals(){const t=LV&&LV.trade,d=docked;if(!t||!t.rows||!d)return null;const hostile=d.rel<=-50,open=t.open&&!hostile,buy=[],sell=[],keep=[];
 for(const r of t.rows){const near=o=>flyFuel(o),best=(n,black)=>r.to.map(o=>({o,net:take(o,n,black)-near(o)})).sort((a,b)=>b.net-a.net)[0];
  // selling what you carry
  if(r.u>0){const black=r.i||!open,here=black&&!t.black?0:r.sp*r.u*(black?1:1-t.tar),b=best(r.u);if(here>0&&(!b||here>=b.net*.97))sell.push({r,here,black,over:b?here-b.net:0});else if(b&&b.net>0)keep.push({r,here,b})}
  // how much to buy comes from the helper: it stops where the price has moved too far, and counts what you already carry
  for(const q of r.by||[]){if(q.b?!t.black:!open)continue;buy.push({r,n:q.n,b:{o:q},gain:q.g,black:q.b,unit:q.pay/q.n,pay:q.pay})}}
 // the same goods from both counters: keep the legal one unless the other pays clearly more
 const seen=new Map;for(const x of buy.sort((a,b)=>b.gain-a.gain)){const y=seen.get(x.r.c);if(!y)seen.set(x.r.c,x);else if(y.black&&!x.black&&x.gain>y.gain*.7)seen.set(x.r.c,x)}
 return{buy:[...seen.values()].sort((a,b)=>b.gain-a.gain),sell:sell.sort((a,b)=>b.here-a.here),keep:keep.sort((a,b)=>b.b.net-a.b.net)}}
function dockHtml(nb,ns){const d=docked,shop=LV.tab=='cargo',N=dockNew;let h='';
 if(d.bar==1&&!d.in&&!shop&&LV.tab!='refit')h+=`<article class="nc"><h3 style="color:#ff9a3d">You haven't checked the bar yet</h3></article>`;
 if(N.length&&!shop&&!d.in&&LV.tab!='refit'){const w=N[0];h+=`<article class="nc"><h3>${N.length==1?'A new bounty':N.length+' new bounties'} nearby</h3><p>${esc(w.name.trim().replace(/^High Value Bounty: */,''))}${w.pay?' pays '+cr(w.pay)+' credits':''}${N.length>1?', the biggest of them':''}. To take one, open Intel and pick the Bounty Board.</p></article>`}
 if(d.in)return h+offers(d);
 if(NV.mode=='explore'&&!shop)return h;
 const t=LV.trade;if(!t)return h+(shop?'<article class="nc"><h3>Checking prices</h3></article>':'');
 if(!t.relay)return h+'<article class="nc"><h3>No prices here</h3><p>There is no comm relay in range, so you cannot hear what other ports pay.</p></article>';
 const x=deals();if(!x)return h;
 const row=(a,b,c,e)=>`<div class="tr"><b>${a}</b><em>${b}</em><span>${c}</span><span class="fr">${e}</span></div>`,bm='<span class="bm">black market</span>';
 const p=plan(),W=[...p.sell.map(q=>({v:q.v,h:row(`Sell ${q.n<q.r.h?cr(q.n)+' ':''}${esc(q.r.n)} here`,cr(q.v),q.black?bm:q.n<q.r.u?'then the rest elsewhere':'best price in reach','')})),...p.hold.filter(q=>q.o).map(q=>({v:net1(q.o)*q.r.u,h:row(`Hold on to ${esc(q.r.n)}`,cr(net1(q.o)*q.r.u),`sells better at ${placeOf(q.o)}${q.o.i?', '+bm:''}`,toDist(q.o))}))].sort((a,b)=>b.v-a.v);
 if(W.length||p.P){const n=Math.max(1,ns-(p.P?1:0));h+=`<article class="nc"><h3>Your cargo${W.length>n?`<small>top ${n} of ${W.length} by value</small>`:''}</h3>${p.P?`<div class="tr"><b>Take to ${esc(p.P.s.m)}</b><em>${cr(p.go.reduce((a,q)=>a+q.there,0))}</em><span>${p.go.map(q=>esc(q.r.n)).join(', ')}</span><span class="fr">${toDist(p.P.s)}</span></div>`:''}${W.slice(0,n).map(q=>q.h).join('')}</article>`}
 h+=x.buy.length?`<article class="nc"><h3>Worth buying here</h3>${x.buy.slice(0,nb).map(s=>row(`${cr(s.n)} ${esc(s.r.n)}`,'+'+cr(s.gain),`Buy at ${cr(s.unit)}${s.black?', '+bm:''}. Sell at ${placeOf(s.b.o)}${s.b.o.i?', '+bm:''} for ${cr(s.b.o.p*(s.b.o.i?1:1-s.b.o.t))}`,toDist(s.b.o))).join('')}<p class="mo">Profit is after tariffs and fuel cost.</p></article>`:`<article class="nc"><h3>Nothing worth hauling from here</h3><p>${LV.space?'After tariffs and fuel, no port in reach pays enough.':'Your hold is full.'}</p></article>`;
 return h}
function dockCards(near){const box=$('ncards');box.classList.remove('tight');const rf=LV.tab=='refit'&&LV.fleet&&!docked.in,gd=LV.tab=='cargo'&&LV.trade&&LV.trade.rows&&!docked.in;box.classList.toggle('dn',!!(rf||gd));
 const kind=[docked.id,docked.in||0,docked.pick?1:0,LV.tab||'',LV.hand&&gd?1:0,LV.ship&&rf?1:0].join();box.style.fontSize='';
 if(rf||gd){if(menu(box,rf))return}
 const strip=n=>near.length&&n?`<section class="nf"><h5>Nearby systems, within ${RI()} light-years</h5>${near.slice(0,n).map(g=>`<div><b>${esc(g.s.name)}</b><span>${esc(count(g.L).join(', '))}</span><em data-nd="${g.s.id}"></em></div>`).join('')}</section>`:'';
 const shop=LV.tab=='cargo';for(const[a,b,c]of docked.in?[[0,0,6],[0,0,4],[0,0,2],[0,0,0]]:shop?[[8,6,0],[6,5,0],[5,4,0],[4,3,0],[3,2,0],[2,1,0]]:[[4,3,5],[4,3,3],[4,3,0],[3,3,0],[2,3,0],[1,3,0],[2,2,0],[1,1,0]]){box.innerHTML=dockHtml(a,b)+(docked.in&&!docked.offers?docked.pick?talking(docked.pick):'':strip(c));if(box.scrollHeight<=box.clientHeight+1)break}
 // talking at a crowded bar: the list keeps its place, and the details below give up space instead
 if(docked.in&&docked.pick)for(let n=1;n<5&&box.scrollHeight>box.clientHeight+1;n++){box.classList.toggle('tight',n>2);box.innerHTML=dockHtml(0,0)+talking(docked.pick,n>2?n-2:n)}
 grow(box,docked.in?[docked.id,'bar'].join():kind,1.25)}
// The trade and ship screens keep one text size for as long as they are open, measured once with the fullest screen they can show.
// When something is picked up or put down only the lists get longer or shorter, so the page never swells and shrinks under your eyes
let lock={k:''};function menu(box,rf){const over=()=>box.scrollHeight>box.clientHeight+1||box.scrollWidth>box.clientWidth+1,size=v=>box.style.fontSize=v+'em',big=()=>{const c=box.querySelector('.bigs');if(c)c.style.fontSize=.84*lock.b+'em'},
  k=[docked.id,rf,innerWidth,innerHeight,NV.size].join(),held=LV.hand,ship=LV.ship,old=new Map;
 // pictures already on screen are moved over, not loaded again, so they do not blink
 for(const i of box.querySelectorAll('img'))if(i.complete&&i.naturalWidth){const a=i.getAttribute('src');old.has(a)?old.get(a).push(i):old.set(a,[i])}
 if(lock.k!=k||rf&&ship&&!lock.b){const list=lock.k==k?lock.s:0;lock={k,s:list,b:0};
  if(!list){let s=rf?1.08:1.3;if(rf)LV.ship=null;else if(!held){const r=LV.trade.rows.find(r=>r.u>0&&r.to.length>3)||LV.trade.rows[0];if(r)LV.hand={c:r.c,from:r.to.slice(0,3)}}
   for(;s>.8;s-=.04){size(s);box.innerHTML=rf?fleetCard(3):goodsHtml(4);if(!over())break}lock.s=s;LV.hand=held;LV.ship=ship}
  if(rf&&ship){size(lock.s);box.innerHTML=fleetCard(3);for(lock.b=1.5;lock.b>.8;lock.b-=.04){big();if(!over())break}}}
 let s=lock.s;const lo=rf?1:0,put=()=>{for(let n=rf?5:14;n>lo;n--){box.innerHTML=rf?fleetCard(n):goodsHtml(n);if(rf&&ship)big();if(!over())return true}return false};size(s);
 // only when even the shortest version does not fit does the text give way, and then it stays that way
 while(!put()&&s>.7){if(rf&&ship&&lock.b>.8)lock.b-=.04;else s-=.04;size(s)}if(!talk&&s<lock.s)lock.s=s;
 for(const i of box.querySelectorAll('img')){const a=old.get(i.getAttribute('src')),o=a&&a.pop();if(o){o.onload=null;if(i.dataset.z)o.dataset.z=i.dataset.z;o.className=i.className;o.style.cssText='';i.replaceWith(o);if(o.dataset.z)hull(o)}}
 return !!box.innerHTML}
// with room to spare the text grows to use it. On one screen it holds that size, so it does not jump while you trade
let gK='',gS=1;function grow(box,kind,top){let s=top;const fits=()=>box.scrollHeight<=box.clientHeight+1&&box.scrollWidth<=box.clientWidth+1;for(;s>1;s=+(s-.04).toFixed(2)){box.style.fontSize=s+'em';if(fits())break}if(s<=1){s=1;box.style.fontSize=''}if(kind==gK&&s>gS&&s<gS+.16){s=gS;box.style.fontSize=s>1?s+'em':''}gK=kind;gS=s;if(LV.tab!='refit')trim(box)}
// ---------- reading screens: you are paused in a menu here, so these are dense on purpose ----------
const kk=v=>v>=1e4?(v/1e3).toFixed(v<1e5?1:0).replace(/\.0$/,'')+'k':cr(v);
// ships lie on their side, so even a small picture shows the hull's own shape and colours
const uniq=(...a)=>a.filter((x,i)=>x&&!a.slice(0,i).some(y=>y&&y.toLowerCase()==x.toLowerCase())).map(esc).join(', ');
const SL=(t,L,f,u='',g)=>L&&L.length?`<article class="nc"><h3>${t}</h3>${L.map(x=>`<div class="sl"><span class="sh">${x.i?`<img alt="" data-z="${x.z||4}" src="/art?t=${T}&p=${encodeURIComponent(x.i)}" onload="hull(this)" onerror="this.remove()">`:''}</span><b>${esc(x.n)}<small>${nav0(x)?`<i class="nv" style="color:${coreC()}">Your navigator</i>`:g?SZ[x.z]:uniq(SZ[x.z],x.h)}${g?', '+g(x):''}</small></b><em>${f(x)}</em></div>`).join('')}${u}</article>`:'';
// a hull with a wide wingspan would shrink to a toy, so it loses the tips of its wings instead
// Only capitals do that. Everything smaller is drawn whole, and smaller by class, so the picture itself says how big the ship is
function hull(i){const w=i.naturalWidth,h=i.naturalHeight,b=i.parentElement,z=+i.dataset.z||4;if(!b||!w||!h||!b.clientWidth)return;const k=z>3?Math.min(b.clientWidth/h,b.clientHeight*1.75/w):Math.min(b.clientWidth/h,b.clientHeight/w)*[0,.5,.66,.84][z];i.style.width=w*k+'px';i.style.height=h*k+'px'}
const SZ=['','Frigate','Destroyer','Cruiser','Capital'],nav0=x=>pilot()&&x.n==pilot().s,coreC=()=>TINT[(pilot()||{}).c]||'#c79bff';
// the ship on your mouse: what it brings, against what it costs
function shipCard(){const x=LV.ship,f=LV.fleet,pc=(a,b)=>b>0?Math.round(100*a/b):0,tot=f.power+(x.mine?0:x.v),bar=(t,v,of,c)=>v?`<div class="gg"><span>${t}</span><i><u style="width:${Math.min(100,v)}%;background:${c}"></u></i><em>${v}% of ${of}</em></div>`:'',it=(a,b)=>`<div><b>${a}</b>${b}</div>`,eat=pc(x.eat[0],x.eat[1]+(x.mine?0:x.eat[0]));
 return`<article class="nc hc bigs"><div class="hh"><span class="sh">${x.i?`<img alt="" data-z="${x.z||4}" src="/art?t=${T}&p=${encodeURIComponent(x.i)}" onload="hull(this)" onerror="this.remove()">`:''}</span><div><h3>${esc(x.n)}</h3><span>${uniq(x.h,x.d||SZ[x.z])}</span>${x.who?`<span class="wo${nav0(x)?' nv':''}"${nav0(x)?` style="color:${coreC()}"`:''}>${nav0(x)?`${esc(x.who)}, your navigator`:'Officer: '+esc(x.who)}</span>`:x.v?'<span class="wo">No officer</span>':''}</div></div>
 <div class="st">${it(x.burn,'burn')}${it(x.dp,'deploy points')}${x.op[1]?it(`${x.op[1]-x.op[0]}<small>/${x.op[1]}</small>`,'ordnance'):''}${Array.isArray(x.crew)?it(cr(x.crew[0]),x.crew[0]?'crew needed':'no crew needed'):''}${it(x.cr+'%','ready')}${x.k!=null?it(cr(x.k),x.k==1?'kill':'kills'):''}</div>
 ${(r=>r?`<p class="rb">${rateTag(r)}${shopTag(r)}</p><p>${rateWhy(r,x.z,x)}${liftHtml(r,x)}</p>`:'')(rateOf(x.h,x.i,x.dp))}${shipCheck(x,rateOf(x.h,x.i,x.dp))}${bar('Fights',pc(x.v,tot),'fleet power','#5fe08a')}${bar('Cargo',pc(x.c[0],x.c[1]+(x.mine?0:x.c[0])),'your space','#aadeff')}${bar('Fuel',pc(x.f[0],x.f[1]+(x.mine?0:x.f[0])),'your tanks','#aadeff')}${eat?bar('Costs',eat,'','#ffb020').replace(/<em>.*<\/em>/,`<em>${cr(x.eat[0])} supplies a month</em>`):''}
 ${x.sys?`<p><b>${esc(x.sys)}</b>, its special ability in battle.${x.does?' '+esc(x.does):''}</p>`:''}${x.dm?`<p>${x.dm} D-${x.dm==1?'mod':'mods'}.</p>`:''}</article>`}
function fleetCard(n){if(LV.ship&&n<4)n=3;const f=LV.fleet,s=LV.sup,gauge=(t,a,b,low)=>`<div class="gg"><span>${t}</span><i><u style="width:${Math.min(100,b?a/b*100:0).toFixed(0)}%${low?';background:var(--coral)':''}"></u></i><em>${cr(a)} / ${cr(b)}</em></div>`,cw=f.crew||[0,0,0],all=f.slowN==f.n,u=(v,w)=>`${v}<small>${w}</small>`;
 return(LV.ship?shipCard():'')+`<article class="nc"><div class="st"><div><b>${f.n}</b>ships</div><div><b>${f.burn}</b>top burn</div><div><b>${cr(f.power)}</b>fleet power</div>${s?`<div><b>${cr(s[2]*30)}</b>supplies a month</div>`:''}</div>${gauge('Cargo',f.cargo[0],f.cargo[1],f.cargo[0]>f.cargo[1])}${LV.fuel?gauge('Fuel',LV.fuel[0],LV.fuel[1]):''}${gauge('Crew',cw[0],Math.max(0,cw[1]-(cw[3]||0)),cw[0]<cw[2])}${cw[0]<cw[2]?`<p class="warn">You need at least ${cr(cw[2])} crew.${cw[3]?` Your ${cr(cw[3])} marines do not count.`:''}</p>`:''}</article>`+(LV.ship?'':'<div class="two"><div>'
 +SL('Most fleet power',f.top.slice(0,n+(f.hurt.length||(f.kills||[]).length?0:1)),x=>u(Math.round(100*x.v/Math.max(1,f.power))+'%','of total'),'',x=>x.cr>=70&&x.no?'no officer':x.cr<70?`<i class="lo">${x.cr}% ready</i>`:x.cr+'% ready')+SL('Most kills',(f.kills||[]).slice(0,Math.max(1,n-1)),x=>u(cr(x.v),x.v==1?'kill':'kills'))+SL('Room to refit',f.spare.slice(0,n),x=>u(x.v,'points free'))+SL('Damaged hulls',f.hurt.slice(0,n),x=>u(x.v,`D-${x.v==1?'mod':'mods'}`))
 +'</div><div>'+(all?'':SL(`Slowest, burn ${f.burn}`,f.slow.slice(0,n),x=>x.f>x.c?u(kk(x.f),'fuel'):u(kk(x.c),'cargo'),`<p class="mo">${f.slowN>n?`and ${f.slowN-n} more. `:''}Burn ${f.next} without ${f.slowN==1?'it':'them'}.</p>`))+SL('Uses most supplies',f.eat.slice(0,n),x=>u(kk(x.v),'a month'))+SL('Carries the most',f.haul.slice(0,n),x=>u(kk(x.v),'cargo'))+'</div></div>')}
// what one unit is worth here and elsewhere, after tariffs
const net1=o=>o.p*(o.i?1:1-o.t),lyOf=o=>{const x=o.x-LV.h[0],y=o.y-LV.h[1],d=Math.hypot(x,y)/2000;return d<.3&&!LV.hyper?'in this system':`<span class="ly">${arrow(ang(x,y))}${d.toFixed(d<10?1:0)} ly</span>`};
// the trade screen gives answers, not a table: sell this here, take that there, buy this
const offTab=()=>LV.shelf=='black_market'&&LV.trade&&LV.trade.black;
const pic1=(r,c='gi')=>`<span class="${c}">${r.ic?`<img alt="" src="/art?t=${T}&p=${encodeURIComponent(r.ic)}" onerror="this.remove()">`:''}</span>`;
// one trip for everything worth carrying: each good is sold here unless that one port clearly beats it
function plan(){const t=LV.trade,legal=t.open&&docked.rel>-50,off=r=>r.i||!legal,here=r=>off(r)?(t.black?r.sp:0):r.sp*(1-t.tar),
  // money for the first x tenths of what you can sell, here
  got=(r,x)=>!x||off(r)&&!t.black?0:(r.sc?r.sc[x-1]:r.sp*r.u*x/10)*(off(r)?1:1-t.tar),own=new Map(LV.hold||[]),H=t.rows.filter(r=>r.u>0&&(!LV.hold||own.get(r.c)>0)).map(r=>({r,here:here(r),all:got(r,10),black:off(r)}));let P=null;
 for(const s of t.stop||[]){if(!s.d)continue;const go=[];let gain=-flyFuel(s);for(const q of H){const c=s.d[q.r.c];if(!c)continue;let b=0,x=10,v=q.all;for(let i=0;i<10;i++){const w=got(q.r,i)+c[9-i];if(w>v){v=w;x=i;b=c[9-i]}}
   if(x<10&&v>q.all*1.03){const n=Math.round(q.r.u*x/10);go.push({...q,n,v:got(q.r,x),take:q.r.u-n,there:b});gain+=v-q.all}}
  // a long way round has to be worth your time: one percent of the money for every light-year
  const far=go.reduce((a,q)=>a+q.there,0)*.01*Math.hypot(s.x-LV.h[0],s.y-LV.h[1])/2000,w=gain-far;if(gain>2000&&w>0&&(!P||w>P.w))P={s,go,gain,w}}
 const sell=[],hold=[];for(const q of H){const g=P&&P.go.find(g=>g.r==q.r);if(g){if(g.n>0)sell.push(g);continue}const top=q.r.to.map(o=>({o,v:net1(o)-flyFuel(o)/q.r.u})).sort((a,b)=>b.v-a.v)[0];
  // no trip planned, or this port does not take it: say where it does sell, if that is worth knowing
  if(top&&top.v>0&&top.v>q.here*(P?1.5:1.03)&&(top.v-q.here)*q.r.u>1000)hold.push({...q,o:top.o});else if(q.here>0)sell.push({...q,n:q.r.u,v:q.all});else hold.push({...q,o:null})}
 return{P,sell:sell.sort((a,b)=>b.v-a.v),go:P?P.go.sort((a,b)=>b.there-a.there):[],hold,here}}
function handCard(ha,p,x){const t=LV.trade,r=ha,blk=offTab(),legal=t.open&&docked.rel>-50,mine=blk?r.sp:p.here(r),offers=r.to.map(o=>({o,v:net1(o),net:net1(o)*(r.u||r.l)-flyFuel(o)})).sort((a,b)=>b.v-a.v),best=[...offers].sort((a,b)=>b.net-a.net)[0],b=x.buy.find(q=>q.r==r),go=p.go.some(q=>q.r==r),hold=p.hold.find(q=>q.r==r);
 const open=legal&&!r.i&&!blk,stock=open?r.o:t.black?r.b:0,pay=stock>0?r.bp*(open?1+t.tar:1):0,at=o=>`${esc(o.m)}<small>${lyOf(o)}</small>`;
 let k,big,sub;
 const part=p.sell.find(q=>q.r==r),trip=p.go.find(q=>q.r==r);
 if(!r.u&&b){k='bu';big=`Buy ${cr(b.n)} here`;sub=`Take to <b>${esc(b.b.o.m)}</b>, ${lyOf(b.b.o)}, for <b>${cr(b.gain)}</b> profit.`}
 else if(!r.u&&r.h){k='no';big='Keep it';sub=r.c=='supplies'?`Your fleet should keep about ${cr(t.own||0)}.`:'Not enough to be worth selling.'}
 else if(!r.u){k='no';big='Leave it';sub='No port in reach pays enough to be worth the trip.'}
 else if(trip&&blk&&r.sc&&r.sc[9]>=trip.v+trip.there){k='se';big=`Sell it all here`;sub=`<b>${cr(r.sc[9])}</b> on the black market, more than taking it to ${esc(p.P.s.m)}.`}
 else if(trip&&part){k='se';big=`Sell ${cr(trip.n)} here`;sub=`Take the other ${cr(trip.take)} to <b>${esc(p.P.s.m)}</b>, ${lyOf(p.P.s)}.`}
 else if(trip){k='go';big=`Take to ${esc(p.P.s.m)}`;sub=`${lyOf(p.P.s)} away. ${cr(trip.there/trip.take)} each there${mine?`, ${cr(mine)} here`:''}.`}
 else if(hold){k='go';big=hold.o?`Take to ${esc(hold.o.m)}`:'Hold on to it';sub=hold.o?`${lyOf(hold.o)} away. ${cr(net1(hold.o))} each there${mine?`, ${cr(mine)} here`:''}.`:'No port in reach buys this.'}
 else{k='se';big=r.u<r.h?`Sell ${cr(r.u)} here`:'Sell it all here';sub=`<b>${cr(part?part.v:mine*r.u)}</b> for ${cr(r.u)}.`}
 if(b&&r.u)sub+=` You could buy ${cr(b.n)} more for ${cr(b.gain)} profit.`;
 // where this port sits between the worst and the best price around
 const track=(v,rg,rev)=>{if(!v||!rg||rg[1]<=rg[0])return'';let q=Math.max(0,Math.min(1,(v-rg[0])/(rg[1]-rg[0])));const good=rev?1-q:q;return`<div class="pt"><i><u style="left:${(good*100).toFixed(0)}%"></u></i><span>Worst</span><b>${good>=.8?'Great price here':good>=.5?'Fair price here':'Poor price here'}</b><span>Best</span></div>`};
 const list=(L,v,rev,none,tag)=>{const S=[...L];if(v)S.push({me:1,v});S.sort((a,b)=>rev?a.v-b.v:b.v-a.v);const me=S.findIndex(q=>q.me),show=S.slice(0,me>=0&&me<4?4:3);if(me>=4)show.push({...S[me],far:1});return`<table class="gt pr">${show.map((q,i)=>`<tr class="${q.me?'me':i?'':'top'}${q.far?' far':''}"><td>${q.me?'This port'+(!blk&&(r.i||!legal)?'<small class="bm">black market</small>':''):at(q.o)}${q.o&&q.o.i?'<small class="bm">black market</small>':q.o&&q.o.q>=50?`<small>${tag} ${cr(q.o.q)}</small>`:''}</td><td class="n">${cr(q.v)}</td></tr>`).join('')}${v?'':`<tr class="me far"><td>This port</td><td class="n">${none}</td></tr>`}</table>`};
 const F=(LV.hand.from||[]).map(o=>({o,v:o.p*(1+o.t)}));
 return`<article class="nc hc ${k}"><div class="hh">${pic1(r,'gb')}<div><h3>${esc(r.n)}</h3><span>${r.h?cr(r.h)+' in your hold':'None in your hold'}${r.u&&r.u<r.h?`, ${cr(r.h-r.u)} of them for your fleet`:''}</span></div><div class="vd"><strong>${big}</strong><span>${sub}</span></div></div>
 <div class="two"><div><h4>If you sell, each</h4>${r.i?'':track(mine,r.sr)}${list(offers,mine,false,r.i?'black market only':'not sold here','short')}${r.sh>=10?`<p class="mo">This port is short ${cr(r.sh)}, so it pays extra.</p>`:''}</div><div><h4>If you buy, each</h4>${track(pay,r.br,true)}${list(F,pay,true,'none for sale','extra')}${r.ex>=10?`<p class="mo">This port has ${cr(r.ex)} too many, so it is cheaper.</p>`:''}</div></div></article>`}
function goodsHtml(n){const t=LV.trade,x=deals();if(!t.rows||!x)return'';const p=plan(),blk=offTab(),r0=LV.hand&&t.rows.find(r=>r.c==LV.hand.c),sum=(L,f)=>L.reduce((a,q)=>a+f(q),0),bm='<small class="bm">black market</small>';
 const row=(r,a,b,c='')=>`<div class="gr">${pic1(r)}<b>${a}</b>${c?`<span>${c}</span>`:''}<em>${b}</em></div>`,more=(L,m,f)=>L.length>m?`<p class="mo">and ${L.length-m} more${f?', '+cr(sum(L.slice(m),f)):''}</p>`:'';
 let h=blk?`<div class="bk"><b>Black market</b>No tariff here, but trading can raise suspicion.</div>`:'';if(r0)h+=handCard(r0,p,x);
 const lift=blk?1/(1-t.tar):1,S=p.sell,sv=q=>q.v*(q.black?1:lift),amt=q=>q.n<q.r.u||q.r.u<q.r.h?cr(q.n)+' ':'';
 if(S.length)h+=`<article class="nc sc se"><header><h3>Sell here</h3><strong>${cr(sum(S,sv))}</strong></header>${n<2?'':S.slice(0,n).map(q=>row(q.r,`${amt(q)}${esc(q.r.n)}${q.black?bm:''}`,cr(sv(q)))).join('')+more(S,n,sv)}</article>`;
 if(p.P){const s=p.P.s,gv=q=>q.there,m=Math.max(4,n*2),A=t.black?p.go.filter(q=>!q.black&&q.r.sc&&q.r.sc[9]>=(q.v+q.there)*.98):[],alike=A.length&&n>2?`<p class="mo">The <span class="bm">black market</span> here pays about as much: ${cr(sum(A,q=>q.r.sc[9]))} for ${A.length==p.go.length&&A.length>1?'all of it':A.length>2?`${A.length} of these`:A.map(q=>esc(q.r.n)).join(' and ')}.</p>`:'';h+=`<article class="nc sc go"><header><h3>Take to ${esc(s.m)}<small>${lyOf(s)}</small></h3><strong>${cr(sum(p.go,gv))}</strong></header>${n<3?'':`<div class="ch">${p.go.slice(0,m).map(q=>`<span>${pic1(q.r)}${q.take<q.r.h?cr(q.take)+' ':''}${esc(q.r.n)}</span>`).join('')}</div>${more(p.go,m,gv)}`}<p><b>${cr(p.P.gain)}</b> more than selling it all here, after fuel cost.</p>${alike}</article>`}
 if(p.hold.length&&n>3){const L=[...p.hold].sort((a,b)=>(b.o?b.o.p*b.r.u:0)-(a.o?a.o.p*a.r.u:0)),m=Math.max(2,n>>1);h+=`<article class="nc sc ho"><header><h3>${p.P?'Sells better elsewhere':'Keep for a better port'}</h3></header>${L.slice(0,m).map(q=>row(q.r,esc(q.r.n),q.o?`${esc(q.o.m)}, ${lyOf(q.o)}`:'No buyer in reach')).join('')}${more(L,m)}</article>`}
 const U=[...x.buy].sort((a,b)=>b.gain-a.gain),m=n<3?1:Math.max(2,Math.min(6,n>>1));
 h+=U.length?`<article class="nc sc bu"><header><h3>Buy here</h3><small>profit</small></header>${U.slice(0,m).map(g=>row(g.r,`${cr(g.n)} ${esc(g.r.n)}${g.black?bm:''}`,'+'+cr(g.gain),`Costs ${kk(g.pay)}. To ${esc(g.b.o.m)} ${lyOf(g.b.o)}`)).join('')}${more(U,m)}</article>`:`<article class="nc sc ho"><header><h3>${LV.space?'Nothing worth buying here':'Your hold is full'}</h3></header></article>`;
 return h+`<p class="mo">${blk||!t.tar?'Prices at other ports are after their tariff':`Tariffs are already counted, ${Math.round(t.tar*100)}% at this port. The game\u2019s F1 shows prices before them`}.${r0?'':' Pick up a good to see every price for it.'}</p>`}
// ---------- what you bought, what you paid, and where it sells ----------
let hold0=null;const hauls=()=>{NV.haul=NV.haul||{};return NV.haul[D.key]=NV.haul[D.key]||{}};
function haulTick(){const el=$('nhaul');if(!D||!live()||!LV.hold||!same0()){el.innerHTML='';return}
 const now=new Map(LV.hold),H=hauls();let ch=false;
 if(hold0&&hold0.key==D.key&&hold0.t!=LV.t){const up=[],spent=hold0.cr-LV.cr;for(const[c,n]of now){const d=n-(hold0.m.get(c)||0);if(d>0)up.push([c,d])}
  // only goods that arrived while you paid for them at a port count as bought; loot and mining do not
  if(up.length&&spent>0&&LV.dock&&LV.dock.size&&hold0.dock==LV.dock.id){const R=new Map((LV.trade&&LV.trade.rows||[]).map(r=>[r.c,r])),w=up.map(([c,d])=>d*((R.get(c)||{}).bp||0)),W=w.reduce((a,b)=>a+b,0);const sold=[...hold0.m].some(([c,n])=>(now.get(c)||0)<n);
   up.forEach(([c,d],i)=>{if(c=='supplies'&&d<500||!w[i])return;const paid=sold?w[i]*(1+(LV.trade.tar||0)):spent*w[i]/W,h=H[c]=H[c]||{n:0,paid:0,name:(R.get(c)||{}).n||c};h.n+=d;h.paid+=paid;ch=true})}}
 for(const c in H){const n=now.get(c)||0,h=H[c];if(n<h.n){h.paid*=n/h.n;h.n=n;ch=true}if(!h.n){delete H[c];ch=true}}
 hold0={key:D.key,t:LV.t,m:now,cr:LV.cr,dock:LV.dock&&LV.dock.id};if(ch)saveNav();
 // on the road: where to take it
 const t=LV.trade;let h='';if(!docked&&!mapView()&&!wreckOn()&&!wreckBig()&&!heldOn()&&!heldIt()&&!holdOn()&&hauling()&&t&&t.rows){const L=[];for(const r of t.rows){const b=H[r.c];if(!b)continue;const o=r.to.map(o=>({o,net:take(o,b.n)-flyFuel(o)})).sort((a,b)=>b.net-a.net)[0];if(o)L.push({b,o:o.o,gain:o.net-b.paid})}
  const stop='';if(NV.mode=='trade'&&!L.length){const M=t.rows.filter(r=>r.h>0).map(r=>{const o=r.to.map(o=>({o,net:take(o,r.h)-flyFuel(o)})).sort((a,b)=>b.net-a.net)[0];return o&&o.net>0&&{r,...o}}).filter(Boolean).sort((a,b)=>b.net-a.net);if(M.length)h=`<article class="nc"><h3>Your cargo${M.length>3?`<small>top 3 of ${M.length} by value</small>`:''}</h3>${M.slice(0,3).map(x=>`<div class="tr"><b>${esc(x.r.n)}</b><em>${cr(x.net)}</em><span>${cr(x.r.h)} units to ${placeOf(x.o)}</span><span class="fr">${toDist(x.o)}</span></div>`).join('')}${stop}</article>`}
  if(L.length)h=`<article class="nc"><h3>Your haul</h3>${L.sort((a,b)=>b.gain-a.gain).slice(0,3).map(x=>`<div class="tr"><b>${cr(x.b.n)} ${esc(x.b.name)}</b><em${x.gain<0?' style="color:var(--coral)"':''}>${x.gain<0?'':'+'}${cr(x.gain)}</em><span>Sell at ${placeOf(x.o)}${x.o.i?', <span class="bm">black market</span>':''}</span><span class="fr">${toDist(x.o)}</span></div>`).join('')}${stop}</article>`}
 if(!docked&&!wreckOn()&&!wreckBig()&&!heldOn()&&!heldIt()&&!holdOn()){const s=sellSpot(),g=buySpot();if(s||g)h+=`<article class="nc sp">${s?`<div class="tr"><b><small class="se">Best place to sell</small>${esc(s.m)}</b><em>${cr(s.g)}</em><span>${esc((w=>w.length>4?w.slice(0,3).join(', ')+` and ${w.length-3} more`:w.join(', '))((s.w||'').split(', ')))}</span><span class="fr">${toDist(s)}</span></div>`:''}${g?`<div class="tr"><b><small class="bu">Best place to buy</small>${esc(g.at.m)}</b><em class="bu">+${cr(g.g)}</em><span>${cr(g.k)} ${esc(g.n)} for ${cr(g.pay)}, then sell at ${esc(g.to.m)}</span><span class="fr">${toDist(g.at)}</span></div>`:''}</article>`}
 if(el.innerHTML!=h)el.innerHTML=h}
// where to go with what you carry, and where to fill up. Both come from the prices a comm relay lets you hear
const sellSpot=()=>{const s=!docked&&NV.mode!='explore'&&live()&&LV.trade&&(LV.trade.stop||[])[0];return s&&s.g-flyFuel(s)>=20000?s:null},buySpot=()=>!docked&&NV.mode!='explore'&&(NV.mode=='trade'||inCore())&&live()&&LV.trade&&LV.trade.get||null;
// the game's own station chatter, far off, while you trade
let mk=null,mkOn=false;function market(on){on=on&&NV.amb!==false;if(on==mkOn)return;mkOn=on;try{if(on&&!mk){mk={i:0,a:null,g:0};const next=()=>{const f=['02_market_01','03_market_02','04_market_03'][mk.i++%3];const a=new Audio(`/art?t=${T}&p=sounds/sfx_terrain/campaign_location-station_${f}.ogg`);a.volume=0;a.onended=()=>mkOn?next():0;mk.a=a;a.play().catch(()=>{})};mk.next=next}
  if(on){if(!mk.a||mk.a.ended||mk.a.paused)mk.next()}clearInterval(mk&&mk.t);if(mk)mk.t=setInterval(()=>{mk.g+=((mkOn?.2:0)-mk.g)*.12;if(mk.a)mk.a.volume=Math.max(0,Math.min(1,mk.g*(talk?.4:1)));if(!mkOn&&mk.g<.004){clearInterval(mk.t);if(mk.a)mk.a.pause()}},90)}catch(e){}}
// ---------- exploring or hauling: which of the two the side panel is for ----------
// on its own it goes by where you are: among the core worlds the cargo shows, out in the wild it does not
const inCore=()=>{const y=P1||{x:D.you.x,y:D.you.y};let n=0;for(const s of D.systems)if(s.settled&&D2(s,y)<=8&&++n>=3)return true;return false};
const hauling=()=>NV.mode=='trade'||NV.mode!='explore'&&inCore();
// a picture that is missing falls back to the planet, or to a plain station
function dockArt(p){const u=x=>`/art?t=${T}&p=${encodeURIComponent(x)}`,k=dockK,i=new Image;i.onload=()=>{if(dockK==k){$('ndm').style.backgroundImage=$('ndb').style.backgroundImage=`url("${i.src}")`;focus(i);frame();const m=$('ndm');if(m.dataset.p!=k){m.dataset.p=k;m.style.animation='none';m.offsetWidth;m.style.animation=''}}};i.onerror=()=>{if(dockK==k&&!i.alt){i.alt='1';i.src=u('graphics/illustrations/orbital.jpg')}};i.src=u(p)}
// a few seconds of the same chatter, to hear what the button does
let mkS=null;function marketTry(){try{if(mkS)mkS.pause();if(mkOn)return;const a=mkS=new Audio(`/art?t=${T}&p=sounds/sfx_terrain/campaign_location-station_02_market_01.ogg`);let n=0;a.volume=0;a.play().catch(()=>{});const i=setInterval(()=>{n++;a.volume=Math.max(0,Math.min(.3,n*.04,(45-n)*.04));if(n>=45||mkS!=a){clearInterval(i);a.pause()}},90)}catch(e){}}
// a soft docking clamp: two low knocks and a breath of air
function clunk(){loud(1400);try{ac=ac||new AudioContext;ac.resume();const t=ac.currentTime+.05;for(const[f,s,v]of[[95,0,.5],[62,.16,.42]]){const o=ac.createOscillator(),g=ac.createGain();o.type='sine';o.frequency.setValueAtTime(f*1.7,t+s);o.frequency.exponentialRampToValueAtTime(f,t+s+.07);g.gain.setValueAtTime(0,t+s);g.gain.linearRampToValueAtTime(v,t+s+.008);g.gain.exponentialRampToValueAtTime(.001,t+s+.34);o.connect(g).connect(ac.destination);o.start(t+s);o.stop(t+s+.4)}
 const n=ac.sampleRate*1.1|0,b=ac.createBuffer(1,n,ac.sampleRate),x=b.getChannelData(0);for(let i=0;i<n;i++)x[i]=(Math.random()*2-1)*Math.pow(1-i/n,2.2);const s=ac.createBufferSource(),q=ac.createBiquadFilter(),g=ac.createGain();s.buffer=b;q.type='bandpass';q.frequency.value=2300;q.Q.value=.6;g.gain.value=.055;s.connect(q).connect(g).connect(ac.destination);s.start(t+.3)}catch(e){}}
let dMap=null;const DN=560;
function dockPlanet(){const l=dockW,c=$('ndp');if(!l||!$('ndock').classList.contains('on'))return;const q=c.getContext('2d'),W=c.clientWidth,H=c.clientHeight;if(c.width!=W||c.height!=H){c.width=W;c.height=H}
 backdrop(q,cur&&cur.bg,W,H,.6);const im=pic(l.tex),R=Math.min(W,H)*.36,x=W*.5,y=H*.5;spin=(spin+.0009)%1;
 if(l.air){glow(q,x,y,R*1.35,l.air,.28)}
 if(im){if(!dMap||dMap.k!=l.tex){const w=1024,h=512,t=document.createElement('canvas');t.width=w;t.height=h;const g=t.getContext('2d',{willReadFrequently:true});g.drawImage(im,0,0,w,h);const u=new Float32Array(DN*DN),v=new Int32Array(DN*DN).fill(-1),z=DN/2;for(let j=0;j<DN;j++)for(let i=0;i<DN;i++){const a=(i+.5)/z-1,b=(j+.5)/z-1,r=a*a+b*b;if(r>=1)continue;u[j*DN+i]=Math.atan2(a,Math.sqrt(1-r))/6.2832+.5;v[j*DN+i]=Math.min(h-1,(Math.asin(b)/3.1416+.5)*h|0)}
   const o=document.createElement('canvas');o.width=o.height=DN;const oc=o.getContext('2d');dMap={k:l.tex,s:new Uint32Array(g.getImageData(0,0,w,h).data.buffer),u,v,o,oc,d:oc.createImageData(DN,DN)}}
  const{s,u,v,o,oc,d}=dMap,Z=new Uint32Array(d.data.buffer);for(let i=0;i<v.length;i++)if(v[i]>=0)Z[i]=s[v[i]*1024+(((u[i]+spin)%1)*1024|0)];oc.putImageData(d,0,0);q.save();q.beginPath();q.arc(x,y,R-1.5,0,7);q.clip();q.drawImage(o,x-R,y-R,R*2,R*2);if(l.tint&&l.tint.some(k=>k<250)){q.globalCompositeOperation='multiply';q.fillStyle=rgb(l.tint);q.fillRect(x-R,y-R,R*2,R*2)}q.restore();cloudOver(q,l,dMap,x,y,R,DN,spin)}
 else{q.fillStyle=rgb(l.icon||[140,150,165]);q.beginPath();q.arc(x,y,R,0,7);q.fill()}
 const g=q.createRadialGradient(x-R*.55,y-R*.5,R*.2,x-R*.3,y-R*.25,R*1.55);g.addColorStop(0,'rgba(0,0,0,0)');g.addColorStop(.55,'rgba(0,0,8,.35)');g.addColorStop(1,'rgba(0,0,8,.96)');q.fillStyle=g;q.beginPath();q.arc(x,y,R,0,7);q.fill()}

// ---------- put the interesting part of a picture in view ----------
// finds where the detail, light and colour are, leaves black borders out, and slides the picture to suit
let foc=null;
function focus(im){foc=null;try{const W=128,H=72,c=document.createElement('canvas');c.width=W;c.height=H;const g=c.getContext('2d',{willReadFrequently:true});g.drawImage(im,0,0,W,H);const d=g.getImageData(0,0,W,H).data,L=new Float32Array(W*H),E=new Float32Array(W*H);
 for(let i=0;i<W*H;i++){const r=d[i*4],q=d[i*4+1],b=d[i*4+2];L[i]=(r*.3+q*.59+b*.11)/255;E[i]=(Math.max(r,q,b)-Math.min(r,q,b))/255*.35+L[i]*.15}
 for(let y=1;y<H-1;y++)for(let x=1;x<W-1;x++){const i=y*W+x;E[i]+=Math.abs(L[i+1]-L[i-1])+Math.abs(L[i+W]-L[i-W])}
 const col=x=>{let m=0;for(let y=0;y<H;y++)m=Math.max(m,L[y*W+x]);return m},row=y=>{let m=0;for(let x=0;x<W;x++)m=Math.max(m,L[y*W+x]);return m};
 let x0=0,x1=W,y0=0,y1=H;while(x0<W*.6&&col(x0)<.06)x0++;while(x1>x0+W*.25&&col(x1-1)<.06)x1--;while(y0<H*.6&&row(y0)<.06)y0++;while(y1>y0+H*.25&&row(y1-1)<.06)y1--;
 const cx=new Float32Array(W),cy=new Float32Array(H);for(let y=0;y<H;y++)for(let x=0;x<W;x++){cx[x]+=E[y*W+x];cy[y]+=E[y*W+x]}
 foc={w:im.naturalWidth,h:im.naturalHeight,b:[x0/W,x1/W,y0/H,y1/H],cx,cy}}catch(e){}}
function frame(){const el=$('ndm'),W=el.clientWidth,H=el.clientHeight;if(!foc||!W||!H){el.style.backgroundSize='';el.style.backgroundPosition='';return}const k=W+'x'+H+foc.w+foc.b;if(foc.k==k)return;foc.k=k;
 const[a,b,c,d]=foc.b,cover=Math.max(W/foc.w,H/foc.h),fit=Math.max(W/((b-a)*foc.w),H/((d-c)*foc.h)),z=Math.min(fit,cover*1.6),iw=foc.w*z,ih=foc.h*z;
 // slide a window the size of the view along the picture. What sits in the middle counts most, and the far right fades out anyway
 const best=(E,view,full,lo,hi,mid)=>{const n=E.length,v=view/full;if(v>=.999)return 0;let top=-1,at=0;const s0=Math.max(0,Math.min(lo,1-v)),s1=Math.max(s0,Math.min(1-v,hi-v));for(let j=0;j<=40;j++){const s=s0+(s1-s0)*j/40;let t=0;for(let i=0;i<n;i++){const u=((i+.5)/n-s)/v;if(u>0&&u<1)t+=E[i]*Math.exp(-((u-mid)**2)/.09)}if(t>top){top=t;at=s}}return at};
 const x=best(foc.cx,W,iw,a,b,.45),y=best(foc.cy,H,ih,c,d,.5);el.style.backgroundSize=`${iw}px ${ih}px`;el.style.backgroundPosition=`${-x*iw}px ${-y*ih}px`}
// ---------- what is on offer at the bar, by kind ----------
const OK={story:['Story','#ff9a3d'],trade:['Trade','#5fe08a'],ship:['Ships and gear','#6fa8ff'],fight:['Combat','#ff6a5a'],job:['Job','#ffd84a'],rumor:['Rumor','#c79bff']};
// the class name is what a mod calls its own mission, so most mod missions sort themselves
const OT=[[/Bounty/i,'fight','Bounty'],[/Bombard|Disrupt|Conquest/i,'fight','Strike a colony'],[/CheapCommodity/i,'trade','Cheap goods'],[/Procurement/i,'trade','Wants goods delivered'],[/CommodityProduction/i,'trade','Production contract'],[/Smuggl/i,'trade','Smuggling run'],[/^Delivery/,'trade','Delivery'],[/CargoSwap/,'trade','Cargo swap'],[/CorruptPLClerk/,'trade','Cheap supplies'],[/Lobster|LuddicCraft|LuddicFarmer/,'trade','Cheap goods'],[/CommodityMission/i,'trade','Goods'],[/Freighter|SurplusShip|BuyShip|ShipHull/i,'ship','Ship for sale'],[/CustomProduction|CustProd/i,'ship','Custom order'],[/MercsOnTheRun/i,'ship','Mercenaries for hire'],[/Loan/,'job','Loan'],[/PirateBaseRumor/,'rumor','Pirate base'],[/LuddicPathBase/,'rumor','Luddic Path base'],[/Historian/,'story','Historian'],[/ScientistAICore|PlanetaryShield/,'story','Special job'],[/BlueprintIntel/,'story','Blueprint location'],[/LostOutpost/,'story','Lost outpost'],[/RelicOf/,'story','Relic'],[/SpySat/i,'job','Spy satellite'],[/Extraction/i,'job','Extraction'],[/SecurityCodes/i,'job','Steal codes'],[/Hijack/i,'job','Steal a ship'],[/Jailbreak/i,'job','Jailbreak'],[/DeadDrop/i,'job','Dead drop'],[/Transport/i,'job','Passengers'],[/Mission$/,'job','Job']];
const words=s=>s.replace(/(Bar)?(Event|Mission|Intel)+$/,'').replace(/^[A-Z]{2,}(?=[A-Z][a-z])/,'').replace(/([a-z])([A-Z])/g,'$1 $2').trim();
function offer(o){if(!o.c)return['story',o.o||'Story'];const t=OT.find(t=>t[0].test(o.c));if(t&&t[2]!='Job')return[t[1],o.n||t[2]];return[t?'job':'story',o.n||words(o.c)||'Something new']}
// the list stays put while you talk to someone, and only changes when the game's own list does
let barL=null;
function offers(d){if(d.offers)barL={id:d.id,L:d.offers,num:d.num};if(!barL||barL.id!=d.id)return'';const L=barL.L,pk=d.pick&&L.some(o=>o.id==d.pick.id)?d.pick.id:null;if(!L.length)return'<article class="nc"><h3>Nobody here has work for you</h3></article>';
 return`<article class="nc"><h3>On offer</h3>${L.map((o,i)=>{const[k,n]=offer(o),[t,c]=OK[k];return`<div class="of${pk?o.id==pk?' on':' dim':''}"><b>${barL.num?`<i>${i+1}.</i> `:''}${esc(n)}</b><span style="color:${c}">${t}</span><em>${o.p?cr(o.p):''}</em></div>`}).join('')}</article>`}
// who you are talking to, and what the trip would take
function talking(p,cut=0){let h='';const a=p.at;if(a){const Z={x:a.x/2000,y:a.y/2000},y=P1||D.you,d=D2(Z,y),sy=D.systems.filter(s=>D2(s,Z)<=1).sort((q,r)=>D2(q,Z)-D2(r,Z))[0],nm=bare(a.s||a.n),place=a.n&&bare(a.n)!=nm&&a.s!='Hyperspace'?`${a.n}, ${nm}`:bare(a.s=='Hyperspace'?a.n:nm);
  if(d<.5)h=`<p><b>${esc(place)}</b> is in this system.</p>`;else{const s=LV.sup,f=LV.fuel,days=s&&s[3]>0?d*2/s[3]:0,fu=f?d*2*f[2]:0,no=f&&fu>f[0];
   h=`<div class="tr"><b>${esc(place)}</b><em class="nd">${arrow(ang(Z.x-y.x,Z.y-y.y))}${d<10?d.toFixed(1):d.toFixed(0)} ly</em></div><p>${cut>1?'':'There and back: '}${days?`about ${Math.max(1,Math.round(days))} ${days<1.5?'day':'days'}, `:''}${fu?`${cr(fu)} fuel`:''}${days?`, ${cr(days*s[2])} supplies`:''}.</p>${no&&cut<2?'<p class="warn">You do not have the fuel for the round trip.</p>':''}`;
   const m={};for(const q of D.systems)if(!q.hidden&&D2(q,Z)<=5&&D2(q,y)>3){const e=heat(sysItems(q));for(const c in e)m[c]=(m[c]||0)+e[c]}const v=Object.values(m).reduce((a,b)=>a+b,0);if(v>=2.5&&!cut)h+=`<p>While you are there: ${strong(v).toLowerCase()} nearby, ${hints(m)}.</p>`}}
 if(!p.who&&!h)return'';return`<article class="nc tk">${p.img?`<img alt="" src="/art?t=${T}&p=${encodeURIComponent(p.img)}" onerror="this.remove()">`:''}<div><h3>${esc(p.who||'The trip')}</h3>${p.who&&cut<2?`<p class="wh">${esc([p.post,p.fac].filter(Boolean).join(', '))}</p>`:''}${h}</div></article>`}
