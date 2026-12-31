// ---------- the close-up of the planet you are next to ----------
// the few that decide whether a planet is worth it come first; the rest are counted
const keyTraits=t=>{const v=x=>/ultrarich|plentiful|bountiful|rich|abundant|ruins|habitable|mild|solar|cache|artifact|beacon|lamp|shard|bore/i.test(x)?0:/ore|volatile|organic|farmland|transplutonic/i.test(x)?1:2,s=[...t].sort((a,b)=>v(a)-v(b));return s.slice(0,4).map(esc).join(', ')+(s.length>4?`, and ${s.length-4} more`:'')};
let nearP=null,spin=0,bigMap=null,bigT=0;const BN=300;
function planetTick(){const b=$('npl');let best=null,bd=1e9;if(live()&&cur&&S1&&innerHeight>640&&!docked&&!wreckOn()&&!wreckBig()&&!heldIt())for(const e of LV.here)if(e.k=='p'){const d=Math.hypot(e.x-S1.x,e.y-S1.y)-e.r-(nearP==e.id?450:0);if(d<bd){bd=d;best=e}}
 const id=best&&bd<650?best.id:null,w=id&&D.info[id];const key=id?id+(w&&(w.done||surv.has(id))):null;if(key===b.dataset.k)return;b.dataset.k=key||'';if(!key){nearP=null;b.classList.remove('on');b.dataset.k='';if(key!==null||b.dataset.k)return;return}
 nearP=id;const l=look(id),ok=w&&(w.done||surv.has(id)),P=sysItems(cur).filter(p=>p.eid==id&&p.cat!='survey');
 $('npt').innerHTML=`<h3>${esc(w?w.name:best.n)}</h3><p class="ty">${esc(w?kindOf(w):l&&l.name||'Planet')}${w&&!w.owner?`, hazard about ${w.hazard}%`:''}</p>`+(w?w.owner?`<p>${w.owner=='You'?'Your colony':esc(w.owner)+' colony'}, size ${w.size}</p>`:ok?'<p class="ok">Surveyed</p>':'<p class="no">Not surveyed yet</p>':'')+(w&&w.traits&&w.traits.length&&(ok||spoil)?`<p>${ok?'':'<b>Spoiler:</b> '}${keyTraits(w.traits)}</p>`:w&&!ok&&!w.owner?'<p>Survey it to learn more</p>':'')+(P.length?`<p class="no">${count(P).map(esc).join(', ')}</p>`:'');
 b.classList.add('on');if(!bigT)bigT=setInterval(spinPlanet,70);spinPlanet()}
function spinPlanet(){if(!NV.on||!nearP){clearInterval(bigT);bigT=0;return}const l=look(nearP),c=$('npc'),q=c.getContext('2d');if(c.width!=BN+40){c.width=c.height=BN+40}
 q.clearRect(0,0,BN+40,BN+40);const im=l&&pic(l.tex),R=BN/2,M=20+R;spin=(spin+.0016)%1;
 if(im){if(!bigMap||bigMap.k!=l.tex){const w=1024,h=512,t=document.createElement('canvas');t.width=w;t.height=h;const g=t.getContext('2d',{willReadFrequently:true});g.drawImage(im,0,0,w,h);const u=new Float32Array(BN*BN),v=new Int32Array(BN*BN).fill(-1);
   for(let y=0;y<BN;y++)for(let x=0;x<BN;x++){const a=(x+.5)/R-1,b=(y+.5)/R-1,r=a*a+b*b;if(r>=1)continue;u[y*BN+x]=Math.atan2(a,Math.sqrt(1-r))/6.2832+.5;v[y*BN+x]=Math.min(h-1,(Math.asin(b)/3.1416+.5)*h|0)}
   const o=document.createElement('canvas');o.width=o.height=BN;const oc=o.getContext('2d');bigMap={k:l.tex,s:new Uint32Array(g.getImageData(0,0,w,h).data.buffer),u,v,o,oc,d:oc.createImageData(BN,BN)}}
  const{s,u,v,o,oc,d}=bigMap,D32=new Uint32Array(d.data.buffer);for(let i=0;i<v.length;i++)if(v[i]>=0)D32[i]=s[v[i]*1024+(((u[i]+spin)%1)*1024|0)];oc.putImageData(d,0,0);q.save();q.beginPath();q.arc(M,M,R-1,0,7);q.clip();q.drawImage(o,20,20);if(l.tint&&l.tint.some(x=>x<250)){q.globalCompositeOperation='multiply';q.fillStyle=rgb(l.tint);q.fillRect(0,0,400,400)}q.restore();cloudOver(q,l,bigMap,M,M,R,BN,spin)}
 else{q.fillStyle=rgb(l&&l.icon||[140,150,165]);q.beginPath();q.arc(M,M,R,0,7);q.fill()}
 const g=q.createRadialGradient(M-R*.55,M-R*.5,R*.2,M-R*.3,M-R*.25,R*1.55);g.addColorStop(0,'rgba(0,0,0,0)');g.addColorStop(.55,'rgba(0,0,8,.35)');g.addColorStop(1,'rgba(0,0,8,.95)');q.fillStyle=g;q.beginPath();q.arc(M,M,R,0,7);q.fill();
 if(l&&l.air){q.strokeStyle=rgb(l.air,.45);q.lineWidth=5;q.beginPath();q.arc(M,M,R+1,2.4,5.6);q.stroke()}}
