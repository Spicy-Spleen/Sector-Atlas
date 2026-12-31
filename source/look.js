// ---------- drawing with the game's own art, read from the player's own game folder ----------
const PIC=new Map,JUMP='#b678ff';
function pic(p){if(!p)return null;let o=PIC.get(p);if(!o){const i=new Image;o={i,ok:false};i.onload=()=>{o.ok=true;PIC.set('n',(PIC.get('n')||0)+1);paint();if(NV.on&&!raf)raf=requestAnimationFrame(npaint)};i.onerror=()=>o.bad=true;i.src='/art?t='+T+'&p='+encodeURIComponent(p);PIC.set(p,o)}return o.ok?o.i:null}
const picBad=p=>!!(PIC.get(p)||{}).bad;
const rgb=(c,a=1)=>`rgba(${c[0]},${c[1]},${c[2]},${a})`,BALL=new Map;
const look=id=>D&&D.looks&&D.looks[D.worlds[id]]||null;
// the game lays clouds over many planets as a second picture, tinted and partly see-through
const CLOUD=new Map;function clouds(l){if(!l||!l.cl)return null;const k=l.cl+l.cc;if(CLOUD.has(k))return CLOUD.get(k);const im=pic(l.cl);if(!im)return null;const t=document.createElement('canvas');t.width=1024;t.height=512;const g=t.getContext('2d',{willReadFrequently:true});g.drawImage(im,0,0,1024,512);
 const m=g.getImageData(0,0,1024,512),a=m.data,c=l.cc&&l.cc.length>2?l.cc:[255,255,255],o=(c[3]??255)/255;for(let i=0;i<a.length;i+=4){a[i]*=c[0]/255;a[i+1]*=c[1]/255;a[i+2]*=c[2]/255;a[i+3]*=o}const s=new Uint32Array(a.buffer);CLOUD.set(k,s);return s}
// the same, over a big planet that turns. The clouds drift a little faster than the ground
function cloudOver(q,l,m,x,y,R,N,turn){const s=clouds(l);if(!s)return;if(!m.co){m.co=document.createElement('canvas');m.co.width=m.co.height=N;m.cc=m.co.getContext('2d');m.cd=m.cc.createImageData(N,N)}const Z=new Uint32Array(m.cd.data.buffer),{u,v}=m;for(let i=0;i<v.length;i++)if(v[i]>=0)Z[i]=s[v[i]*1024+(((u[i]+turn*1.4+.2)%1)*1024|0)];
 m.cc.putImageData(m.cd,0,0);q.save();q.beginPath();q.arc(x,y,R-1,0,7);q.clip();q.drawImage(m.co,x-R,y-R,R*2,R*2);q.restore()}
// wrap a flat planet picture around a ball
function ball(l){const cl=clouds(l),K=l.tex+l.tint+(cl?l.cl:'');let b=BALL.get(K);if(b)return b;const im=pic(l.tex);if(!im)return null;const N=160,w=512,h=256,t=document.createElement('canvas');t.width=w;t.height=h;const c=t.getContext('2d',{willReadFrequently:true});c.drawImage(im,0,0,w,h);
 const s=c.getImageData(0,0,w,h).data,o=document.createElement('canvas');o.width=o.height=N;const q=o.getContext('2d'),d=q.createImageData(N,N),k=l.tint||[255,255,255];
 for(let y=0;y<N;y++)for(let x=0;x<N;x++){const u=(x+.5)/N*2-1,v=(y+.5)/N*2-1,r=u*u+v*v;if(r>1)continue;const z=Math.sqrt(1-r),X=((Math.atan2(u,z)/6.2832+.5)*w|0)%w,Y=Math.min(h-1,(Math.asin(v)/3.1416+.5)*h|0),i=(Y*w+X)*4,j=(y*N+x)*4;d.data[j]=s[i]*k[0]/255;d.data[j+1]=s[i+1]*k[1]/255;d.data[j+2]=s[i+2]*k[2]/255;if(cl){const q=cl[Y*2*1024+X*2],a=(q>>>24)/255;d.data[j]+=((q&255)-d.data[j])*a;d.data[j+1]+=((q>>8&255)-d.data[j+1])*a;d.data[j+2]+=((q>>16&255)-d.data[j+2])*a}d.data[j+3]=255*Math.min(1,(1-Math.sqrt(r))*N/3)}
 q.putImageData(d,0,0);BALL.set(K,o);return o}
function glow(c,x,y,R,col,a=1){const g=c.createRadialGradient(x,y,0,x,y,R);g.addColorStop(0,rgb(col,.95*a));g.addColorStop(.18,rgb(col,.55*a));g.addColorStop(.5,rgb(col,.14*a));g.addColorStop(1,rgb(col,0));c.fillStyle=g;c.beginPath();c.arc(x,y,R,0,7);c.fill()}
function drawStar(c,x,y,R,l){const col=l&&l.icon||[255,220,140];if(l&&l.hole){glow(c,x,y,R*2.2,[255,170,90],.8);c.fillStyle='#000';c.beginPath();c.arc(x,y,R,0,7);c.fill();c.strokeStyle='#ffc890';c.lineWidth=2;c.stroke();return}
 if(l&&l.neb){glow(c,x,y,R*2.6,col,.5);return}
 const halo=pic('graphics/fx/star_halo.png');c.save();c.globalCompositeOperation='lighter';glow(c,x,y,R*2.7,col,.75);c.restore();const b=l&&ball(l);if(b)c.drawImage(b,x-R,y-R,R*2,R*2);else{c.fillStyle=rgb(col);c.beginPath();c.arc(x,y,R,0,7);c.fill()}
 c.save();c.globalCompositeOperation='lighter';const g=c.createRadialGradient(x,y,0,x,y,R);g.addColorStop(0,'rgba(255,255,255,.55)');g.addColorStop(1,rgb(col,.25));c.fillStyle=g;c.beginPath();c.arc(x,y,R,0,7);c.fill();c.restore()}
function drawPlanet(c,x,y,R,l,sx,sy){const b=l&&ball(l),col=l&&l.icon||[140,150,165];if(b)c.drawImage(b,x-R,y-R,R*2,R*2);else{c.fillStyle=rgb(col);c.beginPath();c.arc(x,y,R,0,7);c.fill()}
 const a=Math.atan2(sy-y,sx-x),g=c.createRadialGradient(x+Math.cos(a)*R*.75,y+Math.sin(a)*R*.75,R*.35,x+Math.cos(a)*R*.5,y+Math.sin(a)*R*.5,R*1.75);g.addColorStop(0,'rgba(0,0,0,0)');g.addColorStop(.55,'rgba(0,0,8,.35)');g.addColorStop(1,'rgba(0,0,8,.93)');c.fillStyle=g;c.beginPath();c.arc(x,y,R+.6,0,7);c.fill();
 if(l&&l.air){c.strokeStyle=rgb(l.air,.5);c.lineWidth=Math.max(1,R*.09);c.beginPath();c.arc(x,y,R,a-1.5,a+1.5);c.stroke()}}
let JI=null;function drawJump(c,x,y,R){glow(c,x,y,R*1.5,[182,120,255],.55);const im=pic('graphics/icons/jump-point2.png');if(im&&!JI){JI=document.createElement('canvas');JI.width=im.width;JI.height=im.height;const q=JI.getContext('2d');q.drawImage(im,0,0);q.globalCompositeOperation='source-in';q.fillStyle=JUMP;q.fillRect(0,0,99,99)}
 if(JI)c.drawImage(JI,x-R,y-R,R*2,R*2);else{c.strokeStyle=JUMP;c.lineWidth=2.5;c.beginPath();c.arc(x,y,R*.6,0,7);c.stroke()}}
// the corner brackets the game puts round something you have selected
function brackets(c,x,y,R,col){c.strokeStyle=col;c.lineWidth=2.2;const k=R*.55;c.beginPath();for(const[a,b]of[[-1,-1],[1,-1],[1,1],[-1,1]]){c.moveTo(x+a*R,y+b*(R-k));c.lineTo(x+a*R,y+b*R);c.lineTo(x+a*(R-k),y+b*R)}c.stroke()}
// five kinds of thing, each with its own shape and colour
const KIND={sos:['#ffc44d','Distress call'],danger:['#ff5a4a','Danger'],job:['#ffd200','Job or story'],big:['#ff9a3d','Big find'],salvage:['#6fa8ff','Salvage'],sig2:['#e4f4fa','Strong signal'],sig:['#9db9c2','Unidentified'],colony:['#5fe08a','Good to settle'],gate:['#35d6e8','Gate'],survey:['#ffffff','To survey']};
const KO={danger:'danger',sig:'sig',sig2:'sig2',quest:'job',omega:'job',story:'job',big:'big',ship:'salvage',lab:'salvage',home:'colony',colony:'colony',trait:'colony',survey:'survey',gate:'gate'};
const kindC=c=>KIND[KO[c]]?KIND[KO[c]][0]:C[c][1];
// a contact with no name yet: a loose handful of triangles that come and go, the way the game's radar draws them
let sigAt=0;function sigMark(c,x,y,r,col='#a9c6cf'){sigAt=performance.now();const t=sigAt/1000,a0=c.globalAlpha;c.fillStyle=col;for(let i=0;i<9;i++){const a=i*2.4+Math.sin(t*.5+i)*.4,d=r*(.35+.85*((i*.37)%1))*(1+.15*Math.sin(t*.9+i*2)),z=r*.62,u=x+Math.cos(a)*d,v=y+Math.sin(a)*d*.8;c.globalAlpha=a0*(.08+.62*Math.pow(Math.max(0,Math.sin(t*1.7+i*2.1)),1.5));c.beginPath();c.moveTo(u,v-z);c.lineTo(u+z*.95,v+z*.7);c.lineTo(u-z*.95,v+z*.7);c.fill()}c.globalAlpha=a0}
// a red circle with a bar and a dot in it: something in there shoots back
function dangerMark(c,x,y,r){c.beginPath();c.arc(x,y,r*1.15,0,7);c.strokeStyle='#02060b';c.lineWidth=r*.9;c.stroke();c.fillStyle='#ff5a4a';c.fill();c.fillStyle='#fff';c.fillRect(x-r*.17,y-r*.72,r*.34,r*.86);c.fillRect(x-r*.17,y+r*.36,r*.34,r*.34)}
function mark(c,kind,x,y,r){if(kind=='danger')return dangerMark(c,x,y,r);if(kind=='sig')return sigMark(c,x,y,r*1.25);if(kind=='sig2'){sigMark(c,x,y,r*1.8,'#ffffff');sigMark(c,x,y,r*1.2,'#ffffff');return}const col=KIND[kind]?KIND[kind][0]:'#aadeff';c.beginPath();
 if(kind=='job'){c.moveTo(x,y-r*1.25);c.lineTo(x+r*1.05,y);c.lineTo(x,y+r*1.25);c.lineTo(x-r*1.05,y);c.closePath()}
 else if(kind=='big'){for(let i=0;i<10;i++){const a=i*Math.PI/5-Math.PI/2,q=i%2?r*.55:r*1.35;c[i?'lineTo':'moveTo'](x+Math.cos(a)*q,y+Math.sin(a)*q)}c.closePath()}
 else if(kind=='salvage')c.rect(x-r*.88,y-r*.88,r*1.76,r*1.76);
 else if(kind=='gate'){for(let i=0;i<6;i++){const a=i*Math.PI/3;c[i?'lineTo':'moveTo'](x+Math.cos(a)*r*1.1,y+Math.sin(a)*r*1.1)}c.closePath()}
 else c.arc(x,y,r,0,7);
 c.lineJoin='round';c.strokeStyle='#02060b';c.lineWidth=r*.95;c.stroke();if(kind=='gate'||kind=='survey'){c.strokeStyle=col;c.lineWidth=r*.45;c.stroke()}else{c.fillStyle=col;c.fill()}}
const SPOT=new Map;function spot(col){const k=col.join();let s=SPOT.get(k);if(!s){s=document.createElement('canvas');s.width=s.height=64;const c=s.getContext('2d');glow(c,32,32,32,col);c.fillStyle='rgba(255,255,255,.95)';c.beginPath();c.arc(32,32,5,0,7);c.fill();SPOT.set(k,s)}return s}
const kindSvg=k=>{const p={sos:'<circle cx="8" cy="8" r="3"/><circle cx="8" cy="8" r="6.6" fill="none" stroke="currentColor" stroke-width="2"/>',danger:'<circle cx="8" cy="8" r="7.5"/><path d="M7 3.2h2v5.6H7zM7 10.4h2v2.2H7z" fill="#fff"/>',sig:'<path d="M8 2l6 11H2z"/>',sig2:'<path d="M8 1l3.5 6.5h-7zM4 8.5l4 6.5H0zM12 8.5l4 6.5H8z"/>',job:'<path d="M8 1l6 7-6 7-6-7z"/>',big:'<path d="M8 0l2.1 5.1 5.5.4-4.2 3.6 1.3 5.4L8 11.6l-4.7 2.9 1.3-5.4L.4 5.5l5.5-.4z"/>',salvage:'<path d="M2.5 2.5h11v11h-11z"/>',colony:'<circle cx="8" cy="8" r="6"/>',gate:'<path d="M8 1.5l5.6 3.2v6.6L8 14.5l-5.6-3.2V4.7z" fill="none" stroke="currentColor" stroke-width="2.6"/>',survey:'<circle cx="8" cy="8" r="5" fill="none" stroke="currentColor" stroke-width="2.4"/>'}[k];return p?`<svg class="ki" viewBox="0 0 16 16" aria-hidden="true" style="color:${KIND[k][0]}" fill="currentColor">${p}</svg>`:''};
const best=cs=>{const k=cs.map(c=>KO[c]||'x');return Object.keys(KIND).find(x=>k.includes(x))||'x'};
// a star in its own colour, with the best thing there marked beside it
function sysMark(c,s,x,y,R,cs,al=1){c.globalAlpha=al;const l=D.looks&&D.looks[s.star],z=R*1.9;c.drawImage(spot(l&&l.icon||[170,190,215]),x-z,y-z,z*2,z*2);if(cs){const o=cs.filter(k=>k!='danger');if(o.length)mark(c,best(o),x+R*.95,y-R*.8,R*.62);if(o.length<cs.length)dangerMark(c,x-R*.95,y-R*.8,Math.max(5,R*.55))}c.globalAlpha=1}
function backdrop(c,p,W,H,dim){c.fillStyle='#02050a';c.fillRect(0,0,W,H);const im=pic(p);if(im){const k=Math.max(W/im.width,H/im.height);c.globalAlpha=dim;c.drawImage(im,(W-im.width*k)/2,(H-im.height*k)/2,im.width*k,im.height*k);c.globalAlpha=1}}
