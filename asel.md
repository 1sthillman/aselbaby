/* Atel Bebek Telsizi 3D - EKLENTİ v1
   Kullanım: ana HTML'de, ana <script> bloğundan SONRA, </body> öncesine ekle:
   <script src="bebek-eklenti.js"></script>   (ya da içeriği <script> içine yapıştır)
   Ana koddaki hiçbir satırı değiştirmen gerekmez. */
var ECHM=0;
(()=>{
const KS=[0,2,4,5,7,9,11,12],KC=[0xFF6B8B,0xFFA94D,0xFFD84D,0x6BCB77,0x4DD0E1,0x5C9DFF,0xA78BFA,0xFF6B8B],hz=317,nr=()=>{};
const SV='fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"';
const FS1=`<svg viewBox="0 0 24 24" width="22" height="22" ${SV}><path d="M4 9V4h5M20 9V4h-5M4 15v5h5M20 15v5h-5"/></svg>`,FS2=`<svg viewBox="0 0 24 24" width="22" height="22" ${SV}><path d="M9 4v5H4M15 4v5h5M9 20v-5H4M15 20v-5h5"/></svg>`;
// ---------- arayüz: vektör ikonlar (emoji yok), mikrofon düğmesi, ayar anahtarı ----------
const ST={IDLE:'<circle cx="12" cy="12" r="8.5"/><path d="M8.5 14c1 1.4 2.2 2 3.5 2s2.5-.6 3.5-2M9 10h.01M15 10h.01"/>',LISTEN:'<path d="M8 10a4 4 0 118 0c0 2-2 2.5-2 5a2.5 2.5 0 01-5 0"/><path d="M11 10a1 1 0 112 0"/>',LAUGH:'<circle cx="12" cy="12" r="8.5"/><path d="M7.5 13.5h9a4.5 4 0 01-9 0zM8.5 9.5l1.5-1M15.5 9.5l-1.5-1"/>',CRY:'<circle cx="12" cy="12" r="8.5"/><path d="M8.5 16.5c1-1.2 2.2-1.7 3.5-1.7s2.5.5 3.5 1.7M9 10h.01M15 10h.01M8.5 12.5v3"/>',SLEEP:'<path d="M19 14.5A7.5 7.5 0 119.5 5a6 6 0 009.5 9.5z"/>',DANCE:'<path d="M9 17V6l9-2v11"/><circle cx="7" cy="17" r="2.2"/><circle cx="16" cy="15" r="2.2"/>'};
const OC=['<path d="M5 15a7 7 0 0114 0z"/><path d="M4 15h16v2.5H4z"/><circle cx="12" cy="6" r="1.5"/>','<ellipse cx="12" cy="14" rx="4.5" ry="3.5"/><path d="M10 10.7v6.6M14 10.7v6.6M8.5 9c-2-2.5.5-4.5 3-2.5M15.5 9c2-2.5-.5-4.5-3-2.5"/>','<path d="M5 17l-1-9 4.5 4L12 6l3.5 6L20 8l-1 9z"/>','<path d="M12 3c3 2.5 4 6 3 11H9C8 9 9 5.5 12 3z"/><path d="M9 14l-3 3v-4M15 14l3 3v-4M12 17v4"/>','<circle cx="12" cy="13" r="6"/><circle cx="6.5" cy="7.5" r="2.2"/><circle cx="17.5" cy="7.5" r="2.2"/><path d="M10.5 14.5h3"/>','<path d="M3 15c3 2 15 2 18 0-1.500-.5-2.500-1.500-3-3.500H6c-.5 2-1.500 3-3 3.500z"/><path d="M8 11c0-3 1-5 4-5s4 2 4 5"/>','<circle cx="12" cy="5.5" r="2"/><path d="M12 7.5V20M7.5 11h9M5 14c0 4 3 6 7 6s7-2 7-6"/>','<path d="M4 17c0-5 3-8 7-8 1-2 3-3 5-3 1.500 0 2.500 1 2.500 2.500S17 11 17 13v4H4z"/><path d="M7 9l1-2.500L10 9"/>'];
const ic=(el,p)=>{const s=el&&el.querySelector('.e');if(s&&p)s.outerHTML=`<svg viewBox="0 0 24 24">${p}</svg>`};
[...document.querySelectorAll('#bt .chip')].forEach(b=>ic(b,ST[b.dataset.k]));[...document.querySelectorAll('#ot .chip')].forEach(b=>ic(b,OC[+b.dataset.i]));
document.head.insertAdjacentHTML('beforeend','<style>#fullscreenBtn svg{width:22px;height:22px;pointer-events:none}</style>');
fullscreenBtn.innerHTML=FS1;const fo=fullscreenBtn.onclick,fsx=()=>fullscreenBtn.innerHTML=(document.fullscreenElement||document.webkitFullscreenElement)?FS2:FS1;
fullscreenBtn.onclick=function(){fo.call(this);setTimeout(fsx,250)};document.addEventListener('fullscreenchange',()=>setTimeout(fsx,30));document.addEventListener('webkitfullscreenchange',()=>setTimeout(fsx,30));
document.querySelector('svg defs').insertAdjacentHTML('beforeend','<symbol id="i-mic" viewBox="0 0 24 24"><rect x="9" y="3.5" width="6" height="10" rx="3"/><path d="M5.5 11.5a6.5 6.5 0 0013 0M12 18v3"/></symbol>');
document.querySelector('#dmain [data-p=set]').insertAdjacentHTML('beforebegin','<button class="ib" id="echoBtn" aria-label="Konuşmayı tekrarla" title="Konuşmanı tekrar etsin" aria-pressed="false"><svg><use href="#i-mic"/></svg></button>');
document.querySelector('.vol').insertAdjacentHTML('beforebegin','<label class="sw">Konuşmayı tekrarla<input type="checkbox" id="echo"><span></span></label>');
document.querySelector('.hint').textContent+=' Kapılara dokunarak odalar arasında gez. Gardıropa, piyanoya, balonlara, pencereye ve beşiğe dokun.';
const echoBtn=document.getElementById('echoBtn'),echoCk=document.getElementById('echo');
// ---------- odalar: boyalı arka plan + dokunulabilir eşyalar ----------
const G={salon:new T.Group(),oda:new T.Group(),banyo:new T.Group()};for(const n in G){G[n].visible=false;sc.add(G[n])}
const ln=(g,a,b,c,d)=>{g.beginPath();g.moveTo(a,b);g.lineTo(c,d);g.stroke()};
const bg=(w,f,wp,fp)=>{const c=document.createElement('canvas');c.width=c.height=512;const g=c.getContext('2d');g.fillStyle=w;g.fillRect(0,0,512,512);wp(g);g.fillStyle=f;g.fillRect(0,hz,512,195);fp(g);return new T.CanvasTexture(c)};
const BG={
salon:bg('#FFE6EE','#EBB987',g=>{for(let x=0;x<512;x+=48){g.fillStyle=x/48%2?'#FFD6E4':'#FFE6EE';g.fillRect(x,0,48,hz)}g.fillStyle='rgba(255,255,255,.6)';for(let y=22;y<hz;y+=44)for(let x=24;x<512;x+=96){g.beginPath();g.arc(x+((y/44|0)%2)*48,y,4,0,6.3);g.fill()}g.fillStyle='#fff';g.fillRect(0,hz-16,512,16)},g=>{g.strokeStyle='rgba(120,70,30,.28)';g.lineWidth=2;for(let y=hz+24,i=0;y<512;y+=24,i++){ln(g,0,y,512,y);for(let x=(i%2)*70;x<512;x+=140)ln(g,x,y,x,y+24)}}),
oda:bg('#E4DFFF','#F7DDC2',g=>{g.fillStyle='rgba(255,255,255,.85)';for(let i=0;i<46;i++){g.beginPath();g.arc((i*97)%512,(i*53)%300+8,2+i%3,0,6.3);g.fill()}g.fillStyle='#fff';g.fillRect(0,hz-16,512,16)},g=>{g.fillStyle='#FFC2D6';g.beginPath();g.ellipse(256,hz+95,215,72,0,0,6.3);g.fill();g.strokeStyle='#fff';g.lineWidth=5;g.setLineDash([12,10]);g.beginPath();g.ellipse(256,hz+95,195,58,0,0,6.3);g.stroke();g.setLineDash([])}),
banyo:bg('#D2F3FF','#8FD0F0',g=>{g.strokeStyle='#A9DDF2';g.lineWidth=3;for(let x=0;x<=512;x+=64)ln(g,x,0,x,hz);for(let y=0;y<=hz;y+=64)ln(g,0,y,512,y)},g=>{g.fillStyle='#A7DEF7';for(let i=0;i<8;i++)for(let j=0;j<3;j++)if((i+j)%2)g.fillRect(i*64,hz+j*65,64,65)})};
for(const n in G){const m=new T.Mesh(new T.PlaneGeometry(8,8),new T.MeshBasicMaterial({map:BG[n]}));m.position.set(0,-.7,-2.7);m.raycast=nr;G[n].add(m)}
const Gr=(k,p,t)=>{const g=gr(G[k],p);if(t)g.userData.t=t;return g};
const door=(k,x,to,c)=>{const g=Gr(k,[x,-.8,-2.45],'door');g.userData.to=to;M(box,c,[0,0,0],[.85,2.1,.1],.03,g);M(box,0xFFF1E0,[0,.42,.06],[.5,.7,.02],0,g);M(sph,0xF2C14E,[x>0?-.28:.28,-.1,.09],[.06,.06,.06],.05,g);M(cone,0xFFFFFF,[0,1.4,.05],[.2,.32,.1],.05,g).rotation.z=x>0?-PI/2:PI/2};
door('salon',-2.25,'oda',0xA78BFA);door('salon',2.25,'banyo',0x5CC8FF);door('oda',2.25,'salon',0xFF8FB8);door('banyo',-2.25,'out',0xFFB6C8);
// salon: pencere, çerçeveler, balonlar, oyuncak piyano
const win=Gr('salon',[-1.05,1.62,-2.5],'window');M(box,0xFFFFFF,[0,0,0],[1.6,1,.1],.03,win);
const pane=B(box,0x9EDCFF,[0,0,.06],[1.4,.82,.02],win),sun=B(sph,0xFFD84D,[-.38,.12,.08],[.15,.15,.02],win),moon=B(sph,0xFFF3B0,[.38,.12,.08],[.13,.13,.02],win);moon.visible=false;B(sph,0xFFFFFF,[.05,-.14,.08],[.26,.09,.02],win);M(box,0xFFFFFF,[0,0,.08],[.04,.82,.03],0,win);M(box,0xFFFFFF,[0,0,.08],[1.4,.04,.03],0,win);
[[1,0xFFB6C8],[1.75,0x9FD8FF]].forEach(([x,c])=>{const f=Gr('salon',[x,1.65,-2.5],'frame');M(box,0xB98B5E,[0,0,0],[.6,.75,.08],.03,f);B(box,0xFFF8F0,[0,0,.05],[.48,.63,.02],f);B(sph,c,[0,.05,.07],[.17,.2,.02],f)});
const bal=Gr('salon',[1.5,-.2,-2],'balloon');B(cyl,0xBBBBBB,[0,-.15,0],[.012,1.1,.012],bal);[[-.2,.5,0xFF6B8B],[.18,.68,0xFFD84D],[.28,.38,0x5CC8FF]].forEach(([x,y,c])=>M(sph,c,[x,y,0],[.25,.3,.25],.03,bal));
const pg=Gr('salon',[0,-2.15,1.5],'piano');M(box,0xFF8FB8,[0,-.05,0],[2.75,.5,1.05],.03,pg);M(box,0xFFFFFF,[0,.3,-.38],[2.5,.14,.2],.02,pg);const kg=gr(pg,[0,.27,.14]);kg.rotation.x=.35;
const K=KS.map((_,i)=>{const m=M(box,KC[i],[(i-3.5)*.325,0,0],[.29,.12,.9],.03,kg);m.userData={t:'key',k:i};return m});
const NS=['#FF6B8B','#FFB020','#46D9A3','#5CC8FF','#A78BFA'].map(c=>{const s=spr('♪',c);s.scale.setScalar(.6);s._a=0;return s});
// yatak odası: gardırop (kapılar açılır, kıyafetler içinde), beşik, ay lambası
const W=Gr('oda',[-1.45,-.45,-2.15],'ward'),wd=0xC99A6B;M(box,0x7A5230,[0,0,-.18],[1.76,2.8,.06],.02,W);M(box,wd,[-.9,0,0],[.1,2.9,.5],.03,W);M(box,wd,[.9,0,0],[.1,2.9,.5],.03,W);M(box,wd,[0,1.45,0],[1.9,.12,.5],.03,W);M(box,wd,[0,-1.45,0],[1.9,.12,.5],.03,W);
const d1=gr(W,[-.9,0,.25]),d2=gr(W,[.9,0,.25]);M(box,0xE0B382,[.43,0,0],[.86,2.8,.07],.03,d1);M(box,0xE0B382,[-.43,0,0],[.86,2.8,.07],.03,d2);M(sph,0xF2C14E,[.72,0,.06],[.06,.06,.06],.04,d1);M(sph,0xF2C14E,[-.72,0,.06],[.06,.06,.06],.04,d2);
const cg=gr(W,[0,0,.02]);cg.visible=false;
const CI=OF.slice(0,8).map((o,i)=>{const g=gr(cg,[i%2?.4:-.4,.98-(i>>1)*.66,0]);g.userData={t:'cloth',i};M(box,o.c,[0,0,0],[.52,.46,.1],.03,g);[-1,1].forEach(s=>{M(box,o.c,[s*.3,.13,0],[.2,.15,.09],.03,g).rotation.z=-s*.6});M(sph,o.k,[0,.22,.06],[.16,.08,.05],.04,g);B(box,0x999999,[0,.36,0],[.03,.12,.03],g);return g});
const cr=Gr('oda',[1.45,-1,-2.2],'bed');M(box,0xBFE0FF,[0,-.3,0],[1.2,.2,.8],.03,cr);M(box,0xFFB6C8,[.2,-.15,0],[.6,.1,.7],.03,cr);M(sph,0xFFFFFF,[-.35,-.12,0],[.22,.1,.28],.03,cr);[-.58,.58].forEach(x=>[-.38,.38].forEach(z=>M(box,0xE0B382,[x,0,z],[.08,1.1,.08],.03,cr)));M(box,0xE0B382,[0,.5,.4],[1.2,.07,.07],.03,cr);for(let i=-2;i<=2;i++)M(box,0xE0B382,[i*.24,0,.4],[.04,.8,.04],0,cr);
const lp=Gr('oda',[.35,1.75,-2.5],'lamp');B(cyl,0x999999,[0,.4,0],[.015,.8,.015],lp);M(sph,0xFFF3B0,[0,0,0],[.3,.3,.3],.03,lp);[[.35,-.1],[-.4,.15]].forEach(([x,y])=>M(sph,0xFFD84D,[x,y,0],[.07,.07,.07],.03,lp));
// banyo: ayna
const mi=Gr('banyo',[1.25,1.5,-2.5],'mirror');M(tor(.5,.07),0xFFFFFF,[0,0,0],[1,1.25,1],.03,mi);B(sph,0xCFF1FF,[0,0,-.02],[.5,.62,.02],mi);
// ---------- mantık ----------
let room='salon',bx=0,wo=0,wopen=false,tm=[],kd=new Float32Array(8),nt=0,ni=0,bk=0,ti=0;const NC=new T.Color(0x2A2F6B),HINT={salon:'Salon: piyanoya, balona, pencereye ve kapılara dokun',oda:'Yatak odası: gardıropa, beşiğe ve aya dokun',banyo:'Banyo: sünger, duş ve baloncuk'};
const TN=[[0,0,4,4,5,5,4,-1,3,3,2,2,1,1,0],[2,2,3,4,4,3,2,1,0,0,1,2,2,1,1],[2,1,0,1,2,2,2,-1,1,1,1,-1,2,4,4]];
const flash=()=>{const f=document.getElementById('flash');f.classList.remove('go');void f.offsetWidth;f.classList.add('go')};
const stopT=()=>{tm.forEach(clearTimeout);tm=[]};
function key(k){const f=nfreq(KS[k]);mbox(f,0,.12);mbox(f*2,0,.04);tone(f*2,f*2,.3,'triangle',.04);kd[k]=1;const s=NS[ni++%5];s._a=1;s.position.set((k-3.5)*.32,-1.5,1.8);P.la.v+=3;P.hop.v+=.8;P.head.v+=.4;vib(8)}
function play(){stopT();const s=TN[ti++%3];s.forEach((k,i)=>{if(k>=0)tm.push(setTimeout(()=>{key(k);P.tilt.v+=(i%2?1:-1)*1.5},i*420))});tm.push(setTimeout(()=>{giggle();pulse('LAUGH',2)},s.length*420+300));fx('love',s.length*.42);msg.textContent='Bebek piyano çalıyor'}
function show(k){room=k;for(const n in G)G[n].visible=n===k;nestG.visible=k!=='banyo';wopen=false;stopT();if(!BM)msg.textContent=HINT[k]}
function act(u){const k=u.t;
 if(k==='door'){dx=99;flash();u.to==='out'?BATH.exit():u.to==='banyo'?BATH.enter():show(u.to)}
 else if(k==='ward'){wopen=!wopen;tone(220,140,.3,'sawtooth',.05,0,0,700);noise(.2,500,.04);P.hop.v+=1.5;fx('wow',.8);msg.textContent=wopen?'Gardırop açıldı: bir kıyafete dokun':'Gardırop kapandı'}
 else if(k==='cloth'){wear(u.i);wopen=false}
 else if(k==='key')key(u.k);else if(k==='piano')play();
 else if(k==='balloon'){bk=1;boing();P.hop.v+=2;giggle();pulse('LAUGH',1.5)}
 else if(k==='window'||k==='lamp'){if(!RM.wn)CARE.sleep()}
 else if(k==='bed'){fx('yawn',1.8);yawn();pulse('SLEEP',4);P.head.v+=1}
 else if(k==='mirror'){kiss();fx('love',1.6);P.tilt.v+=3;pulse('LAUGH',1.5)}
 else if(k==='frame'){coo();fx('love',1.3);P.tilt.v+=2}
 vib(10)}
const RM={wn:0,show,
tap(e,only){ray(e);const L=RC.intersectObject(G[room],true).find(i=>i.object.isMesh&&vis(i.object)&&i.object.material.side!==T.BackSide);if(!L)return 0;let o=L.object;while(o&&!o.userData.t)o=o.parent;if(!o)return 0;if(only&&o.userData.t!=='door')return 0;
 const h=RC.intersectObjects(root.children,true).find(i=>i.object.isMesh&&vis(i.object)&&i.object.material.side!==T.BackSide&&i.object.material.opacity>.05);if(h&&h.distance<L.distance)return 0;act(o.userData);return 1},
update(dt){const k=1-exp(-dt*6);bx+=((wopen?.8:0)-bx)*k;wo+=((wopen?1:0)-wo)*k;root.position.x=bx;nestG.position.x=bx;
 if(room==='oda'){d1.rotation.y=-wo*1.9;d2.rotation.y=wo*1.9;cg.visible=wo>.55;CI.forEach((g,i)=>g.scale.setScalar(1+(i===OI?.14:0)));lp.scale.setScalar(1+nt*.12)}
 nt+=((CARE.night?1:0)-nt)*min(1,dt*3);
 if(room==='salon'){K.forEach((m,i)=>{kd[i]*=exp(-dt*9);m.position.y=-kd[i]*.07});bk*=exp(-dt*2.5);bal.rotation.z=sin(t*1.1)*.04+sin(t*22)*bk*.12;pane.material.color.setHex(0x9EDCFF).lerp(NC,nt);sun.visible=nt<.5;moon.visible=nt>=.5;
  NS.forEach(s=>{if(s._a>0){s._a-=dt*.9;s.position.y+=dt*.8;s.material.opacity=min(1,s._a*2)}else s.material.opacity=0})}}};
// ---------- kancalar: ana koda dokunmadan ----------
P.mouth={x:0,v:0,k:100,c:6};
const _tk=tick;tick=function(dt){_tk(dt);RM.update(dt)};
const _ou=OUT;OUT=function(){ECHM=performance.now()+1500;return _ou()};
const be=BATH.enter.bind(BATH),bxit=BATH.exit.bind(BATH);BATH.enter=function(){const w=BATH.on;be();if(!w&&BATH.on)show('banyo')};BATH.exit=function(){const w=BATH.on;bxit();if(w)show('salon')};
const od=cvs.onpointerdown,ou=cvs.onpointerup;
cvs.onpointerdown=e=>{RM.wn=CARE.night;if(BATH.on&&RM.tap(e,1)){unlock();return}od(e)};
cvs.onpointerup=e=>{if(!BATH.on&&drag&&dx<6&&RM.tap(e)){drag=0;return}ou(e)};
// ---------- konuşmayı tekrar eden bebek ----------
const ECH={on:0,rec:0,buf:[],n:0,nz:.008,sil:0,
async toggle(v){const me=this;if(v===undefined)v=!me.on;
 if(v&&!me.on){unlock();if(!AC||!navigator.mediaDevices||!navigator.mediaDevices.getUserMedia){msg.textContent='Bu cihazda mikrofon kullanılamıyor';me.sync(0);return}
  try{me.st=await navigator.mediaDevices.getUserMedia({audio:{echoCancellation:true,noiseSuppression:true,autoGainControl:true}})}catch(e){msg.textContent='Mikrofon izni verilmedi';me.sync(0);return}
  const s=AC.createMediaStreamSource(me.st),p=AC.createScriptProcessor(2048,1,1),z=AC.createGain();z.gain.value=0;s.connect(p);p.connect(z);z.connect(AC.destination);p.onaudioprocess=ev=>me.proc(ev.inputBuffer.getChannelData(0));me.p=p;me.s=s;me.on=1;msg.textContent='Bebek seni dinliyor, söylediğini tekrar edecek'}
 else if(!v&&me.on){me.on=0;me.rec=0;try{me.p.disconnect();me.s.disconnect();me.st.getTracks().forEach(x=>x.stop())}catch(e){}msg.textContent='Tekrarlama kapalı'}
 me.sync(me.on)},
sync(v){echoCk.checked=!!v;echoBtn.setAttribute('aria-pressed',!!v)},
proc(d){if(!this.on)return;let s=0;for(let i=0;i<d.length;i++)s+=d[i]*d[i];const r=Math.sqrt(s/d.length);
 if(performance.now()<ECHM){this.rec=0;this.buf=[];return}
 const th=max(.025,this.nz*3);
 if(r>th){if(!this.rec){this.rec=1;this.buf=[];this.n=0;if(!BATH.on)set('LISTEN',0,1)}this.sil=0}else if(this.rec)this.sil+=d.length/AC.sampleRate;else this.nz=min(.02,this.nz+(r-this.nz)*.03);
 if(this.rec){this.buf.push(new Float32Array(d));this.n+=d.length;if(this.sil>.65||this.n>AC.sampleRate*7)this.fin()}},
fin(){const sr=AC.sampleRate,n=this.n,dur=(n-this.sil*sr)/sr,bf=this.buf;this.rec=0;this.buf=[];this.n=0;this.sil=0;
 if(dur<.3){set(base,0,1);return}
 const ab=AC.createBuffer(1,n,sr),ch=ab.getChannelData(0);let o=0;for(const b of bf){ch.set(b,o);o+=b.length}
 const pr=rnd(1.35,1.6),s=AC.createBufferSource(),h=AC.createBiquadFilter(),g=AC.createGain(),out=OUT();if(!out)return;
 s.buffer=ab;s.playbackRate.value=pr;h.type='highshelf';h.frequency.value=2500;h.gain.value=5;g.gain.value=1.7;s.connect(h);h.connect(g);g.connect(out);
 const d=dur/pr,w=.4;s.start(AC.currentTime+w,0,dur);ECHM=performance.now()+(w+d)*1000+1100;
 setTimeout(()=>{fx('talk',d+.25);P.head.v+=2;P.hop.v+=1.5;pulse('LAUGH',d+.7)},w*1000);setTimeout(()=>{if(Math.random()<.45){giggle();P.hop.v+=1.5}},(w+d+.35)*1000)}};
echoBtn.onclick=()=>ECH.toggle();echoCk.onchange=e=>ECH.toggle(e.target.checked);
window.babyEcho=v=>ECH.toggle(v);window.babyRoom=n=>{if(n==='banyo')BATH.enter();else{if(BATH.on)BATH.exit();show(n)}};
show('salon');
})();