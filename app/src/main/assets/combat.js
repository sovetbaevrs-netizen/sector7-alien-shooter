const distance=(a,b)=>Math.hypot(a.x-b.x,a.y-b.y);
const bearing=(a,b)=>Math.atan2(b.y-a.y,b.x-a.x);
const visible=(a,b,r=0)=>hasLOS(a.x,a.y,b.x,b.y,r);
const circle=(p,r,color)=>rings.push({x:p.x,y:p.y,r:4,maxR:r,color,life:1});
const reactor={x:540,y:540};
const vents=[{x:95,y:95},{x:985,y:985},{x:95,y:985},{x:985,y:95},{x:540,y:985}];
const fanfare=new Audio('victory.mp3');
function newRun(){
  refreshPeriods();fanfare.pause();
  const level=spec(),{op,layout}=level;
  const goal=objectives(level);
  run={...level,seed:Math.imul(layout,2654435761)>>>0,bossCount:goal.bosses,
    ticks:0,combo:0,peak:0,until:0,mult:1,crits:0,hits:0,shots:0,taken:0,slow:0,freeze:0,
    shield:0,charge:0,ice:0,ammo:goal.ammo,points:0,level:1,perks:Array(perks.length).fill(0),
    traps:[],fuses:[],hazards:[],numbers:[],rockets:[],drone:{...reactor},intro:0,
    bosses:0,door:0,exit:false,core:400,secrets:0,secret:true,xp:0,statsAdded:false,
    nodes:op==='scan'?[{x:90,y:540},{x:990,y:540},{x:540,y:960}]:[],
    doors:[{x:480,y:94,w:120,h:24,kind:'gate'}], marks:[],kills:0,boost:0};
  stageTarget=goal.target;
  bossesLeft=goal.bosses;
  player.y=op==='guard'?605:540;
  $('tools').hidden=false;
  $('objective').hidden=false;
  $('tutorialToast').classList.add('hidden');
  updateTools();
}
function setupProps(){
  crates=[{x:310,y:310,hp:30,kind:'ammo'},{x:765,y:765,hp:30,kind:'med'}];
  barrels=[[320,540],[760,540],[540,300],[540,780],[320,765],[765,310]].map(([x,y])=>({x,y,hp:25,dead:false}));
  nests=[];if(!run||state.screen!=='playing')return;
  if(run.op==='swarm')for(let i=0;i<Math.min(220,stageTarget);i++)spawnSpider(undefined,undefined,8);
  if(run.op==='nest'||run.op==='survival'){
    const count=run.op==='survival'?2:stageTarget;
    const hp=100+run.n*3;
    nests=vents.slice(0,count).map(p=>({...p,hp,maxHp:hp,cd:155,pulse:1}));
  }
}
function damageWall(w,dmg){
  if(!Number.isFinite(w.hp)||w.hp<=0)return;
  w.hp-=dmg;
  if(w.hp<=0){
    WALLS=WALLS.filter(x=>x!==w);run.flow=run.bossFlow=null;burst(w.x+w.w/2,w.y+w.h/2,'#f59e0b',18);
    if(w.kind==='cache')notifyUser(tr('Тайник открыт|Жасырын бөлме ашылды|Cache opened'));
  }
}
function spawnSpider(ox,oy,kind){
  if(!run||spiders.length>=245)return;
  const horde=run.op==='swarm';
  const index=kind??(horde?8:Math.floor(Math.random()*Math.min(15,4+run.region*2+Math.floor(state.kills/15))));
  const [name,hp,speed,damage,r,color]=species[index];
  const port=vents[Math.floor(Math.random()*vents.length)];
  const p=ox!=null?{x:ox,y:oy}:horde?
    {x:108+Math.floor(Math.random()*5)*216,y:Math.random()<.5?108:972}:port;
  const sc=rankScale(),wave=run.op==='survival'?1+Math.min(3,(state.wave-1)*.08):1;
  const life=Math.ceil(hp*sc.hp*wave*(horde?.6:1));
  const spread=horde?94:18;
  let x=p.x+(Math.random()-.5)*spread,y=p.y+(Math.random()-.5)*spread;
  if(!clearAt(x,y,r)){
    if(clearAt(p.x,p.y,r)){x=p.x;y=p.y;}
    else {x=port.x;y=port.y;}
  }
  spiders.push({x,y,kind:index,type:index===2?'kamikaze':'spider',r,
    hp:life,maxHp:life,spd:speed*sc.spd*(horde?.7:1),dmg:Math.round(damage*sc.dmg),
    leg:color,body:'#17232c',eye:color,phase:Math.random()*6,angle:0,cd:30+Math.random()*65,
    money:horde?2:Math.round((7+index)*sc.money),xp:horde?2:9+index,delay:horde?0:25,burn:0,cold:0,stun:0});
}
function spawnBoss(){
  const id=run.op==='hunt'||run.op==='survival'?run.bosses%10:run.region;
  const sc=rankScale(),tier=run.bosses;
  const hp=Math.round((440+(run.op==='boss'?id:tier)*70+tier*42)*sc.hp);
  const radius=29+(run.n-1)*.30+Math.min(4,tier*.4);
  boss={x:540,y:180,r:radius,hp,maxHp:hp,spd:(1.02+id*.04)*sc.spd,phase:0,angle:0,
    kind:15+id,id,cd:85-Math.floor(run.n*.5),fireCd:58-Math.floor(run.n*.35),stun:0,cold:0,burn:0,delay:0,dmg:Math.round((19+Math.min(8,tier))*sc.dmg),
    money:150+id*30,xp:80,eye:regions[id][2],name:tr(queens[id])};
  $('bossName').textContent=boss.name;$('bossHud').classList.remove('hidden');run.intro=64;
  SFX.screech(); resetInput(); showBanner('⚠ '+boss.name);
}
function spray(s,count,offset=0,speed=3.3){
  for(let i=0;i<count;i++){
    const a=bearing(s,player)+offset+i*2*Math.PI/count;
    acidOrbs.push({x:s.x,y:s.y,vx:Math.cos(a)*speed,vy:Math.sin(a)*speed,life:230});
  }
}
function hazard(p,color,ttl,r=62){
  run.hazards.push({x:p.x,y:p.y,color,life:ttl,r});
}
function bossMove(s){
  if(--s.fireCd<=0){spray(s,1);s.fireCd=80-Math.floor(run.n*.62);}
  if(--s.cd>0)return;
  s.cd=(s.hp<s.maxHp*.5?95:145)-Math.floor(run.n*.72);
  switch(s.id){
    case 0:for(let i=0;i<3;i++)spawnSpider(s.x,s.y,8);break;
    case 1:s.armor=62;break;
    case 2:s.dash=26;s.heading=bearing(s,player);break;
    case 3:spray(s,12,s.phase,2.8);break;
    case 4:hazard(player,'#bafa38',168,79);break;
    case 5:{
      const x=1080-player.x,y=1080-player.y;
      if(clearAt(x,y,s.r)){s.x=x;s.y=y;}
      else {s.x=540;s.y=180;}
    }circle(s,70,s.eye);break;
    case 6:for(let i=-2;i<=2;i++)hazard({x:player.x+i*86,y:player.y},'#ff7132',130,47);break;
    case 7:run.ice=90;spray(s,6);break;
    case 8:for(const a of [-.28,0,.28])spray(s,1,a,6);spawnSpider(s.x,s.y,5);break;
    case 9:spray(s,10,s.phase);spawnSpider(s.x,s.y,4);s.dash=16;s.heading=bearing(s,player);break;
  }
}
// Shared distance map keeps large groups moving around cover, even off screen.
function flowTo(goal,radius=18){
  const k=p=>Math.max(0,Math.min(29,Math.floor(p.y/36)))*30+Math.max(0,Math.min(29,Math.floor(p.x/36)));
  const cache=radius>22?'bossFlow':'flow';
  if(run[cache]?.key===k(goal)&&run[cache].radius===radius)return run[cache];
  const cost=new Int16Array(900).fill(-1),q=[k(goal)];
  const center=index=>({x:18+index%30*36,y:18+Math.floor(index/30)*36});
  for(let i=0;i<900;i++){
    const p=center(i);
    if(!clearAt(p.x,p.y,radius))cost[i]=-2;
  }
  // A large boss must aim at the nearest free tile if the player hugs a wall.
  if(cost[q[0]]===-2){
    let best=Infinity;
    for(let i=0;i<900;i++)if(cost[i]===-1){
      const d=distance(goal,center(i));
      if(d<best){best=d;q[0]=i;}
    }
  }
  cost[q[0]]=0;
  for(let j=0;j<q.length;j++)for(const n of [q[j]-1,q[j]+1,q[j]-30,q[j]+30]){
    if(Math.abs(q[j]%30-n%30)<=1&&cost[n]===-1){q.push(n);cost[n]=cost[q[j]]+1;}
  }
  return run[cache]={key:k(goal),cost,center,k,radius};
}
function steer(s,goal,flow){
  const i=flow.k(s);
  let best=flow.cost[i]>=0?flow.cost[i]:999,next=-1;
  for(const n of [i+1,i-1,i+30,i-30]){
    if(Math.abs(i%30-n%30)<=1&&flow.cost[n]>=0&&flow.cost[n]<best){best=flow.cost[n];next=n;}
  }
  return next>=0?bearing(s,flow.center(next)):bearing(s,goal);
}
function moveMob(s,goal,flow){
  if(s.delay>0){s.delay--;return;}
  if(s.burn>0&&--s.burn%15===0)s.hp-=4+run.perks[0]*4;
  if(s.hp<=0)return;
  if(s.stun>0){s.stun--;return;}
  s.phase+=.18;
  const d=distance(s,goal),id=s.kind;
  let speed=s.spd;
  if(s.cold>0){s.cold--;speed*=.36;}
  if(s.armor>0)s.armor--;
  if(s===boss)bossMove(s);
  else if(--s.cd<=0){
    s.cd=100;
    if(id===3||id===12){if(visible(s,player))spray(s,1,0,id===12?6.6:3.7);}
    if(id===7)hazard(s,'#a3e635',135,40);
    if(id===9){s.heading=bearing(s,goal);s.dash=19;}
    if(id===10){circle(s,120,s.eye);for(const a of spiders)if(a!==s&&distance(a,s)<120)a.hp=Math.min(a.maxHp,a.hp+20);}
    if(id===14&&d<110){circle(s,110,s.eye);hurtPlayer(s.dmg);}
  }
  if([3,12].includes(id)&&goal===player&&d<(id===3?185:260)&&visible(s,goal))speed=0;
  if(s.dash>0){s.dash--;speed*=3.4;s.angle=s.heading;}
  else s.angle=id===4||d<55||visible(s,goal,s.r)?bearing(s,goal):steer(s,goal,flow);
  s.x+=Math.cos(s.angle)*speed;s.y+=Math.sin(s.angle)*speed;
  if(id!==4)collideWalls(s,s.r);
  if(distance(s,player)<s.r+13){
    const before=player.hp;hurtPlayer(s.dmg);
    if(before>player.hp&&id===13)s.hp=Math.min(s.maxHp,s.hp+25);
    if(id===2)s.hp=0;
  }
  if(goal===reactor&&d<38&&run.ticks%30===0)run.core=Math.max(0,run.core-s.dmg);
}
function hit(s,raw,effect,proc=true){
  if(s.hp<=0)return;
  const p=run.perks;
  const crit=Math.random()<(effect==='crit'?.45:.09)+(meta.mods[state.weaponIdx]&1?.12:0);
  const damage=Math.max(1,Math.round(raw*(crit?2:1)*(s.armor>0?.2:s.kind===6?.6:1)));
  if(crit){run.crits++;state.stats.crit++;}
  s.hp-=damage;run.hits++;
  if(run.numbers.length<24)run.numbers.push({x:s.x,y:s.y-13,value:damage,crit,life:32});
  if(p[0]||effect==='fire'||effect==='venom')s.burn=120;
  if(p[1]||effect==='ice')s.cold=40+25*p[1];
  if(proc&&(p[2]||effect==='shock')){
    let start=s;
    const seen=new Set([s]);
    for(let i=0;i<Math.max(1,p[2]);i++){
      const other=spiders.find(a=>a.hp>0&&!seen.has(a)&&distance(start,a)<165);
      if(!other)break;
      rails.push({x1:start.x,y1:start.y,x2:other.x,y2:other.y,life:1});
      hit(other,raw*.45,'',false);seen.add(other);start=other;
    }
  }
  if(proc&&(p[5]||effect==='blast')){
    const radius=50+p[5]*16;
    circle(s,radius,'#ffac4b');
    for(const o of spiders)if(o!==s&&distance(s,o)<radius)o.hp-=raw*.35;
  }
}
function fireControl(){
  const p=run.perks,w=WEAPONS[state.weaponIdx],mod=meta.mods[state.weaponIdx]||0;
  const nearby=[...spiders,...nests];if(boss)nearby.unshift(boss);
  let target=null,range=rangeCalc()+(mod&1?85:0);
  range=Math.min(range,w.rail?450:w.spd*(w.flame?34:48));
  for(const s of nearby){
    const d=distance(player,s);
    if(s.hp<=0||s.delay>0||d>=range||!visible(player,s))continue;
    if(s.kind===5&&d>112&&Math.cos(s.phase)>0)continue;
    target=s;range=d;
  }
  if(!target&&run.op!=='last'){
    for(const w of WALLS){
      if(!Number.isFinite(w.hp))continue;
      const q={x:Math.min(w.x+w.w,Math.max(w.x,player.x)),y:Math.min(w.y+w.h,Math.max(w.y,player.y))};
      if(distance(q,player)<135&&visible(player,q)){target=q;break;}
    }
  }
  if(player.fireCd>0)player.fireCd--;
  if(!target){if(joy.active)player.angle=Math.atan2(joy.y,joy.x);return 1;}
  player.angle=bearing(player,target);
  const dm=dmgMultCalc()*(1+((meta.guns[state.weaponIdx]||1)-1)*.08)*(mod&4?1.14:1);
  if(player.fireCd>0||run.op==='last'&&run.ammo<=0)return dm;
  if(w.ammo<=0){state.weaponIdx=0;renderWeaponBar();return dm;}
  player.fireCd=w.rate;run.shots++;if(run.op==='last')run.ammo--;
  if(w.ammo!==Infinity){w.ammo--;queueSave();const el=document.querySelector('[data-w="'+state.weaponIdx+'"] div:last-child');if(el)el.textContent=w.ammo;}
  muzzleFlash=mod&4?1:3;recoil=4;
  if(!(mod&4))SFX.shoot(w.id);
  if(w.rail){
    SFX.railgun();shake=7;
    const x=Math.cos(player.angle),y=Math.sin(player.angle);
    rails.push({x1:player.x,y1:player.y,x2:player.x+x*450,y2:player.y+y*450,life:1});
    for(const s of nearby){
      const dx=s.x-player.x,dy=s.y-player.y,along=dx*x+dy*y;
      if(along>=0&&along<450&&Math.abs(dx*y-dy*x)<(s.r||18)+8)hit(s,w.dmg*dm*(1+.4*p[7]),w.effect);
    }
    for(const wall of [...WALLS])if(Number.isFinite(wall.hp)){
      for(let d=0;d<450;d+=8)if(inside(player.x+x*d,player.y+y*d,wall)){damageWall(wall,w.dmg*dm);break;}
    }
  }else{
    for(let j=0;j<w.pellets+p[7];j++){
      const a=player.angle+(Math.random()-.5)*w.spread,sp=w.spd;
      bullets.push({x:player.x,y:player.y,vx:Math.cos(a)*sp,vy:Math.sin(a)*sp,dmg:w.dmg*dm,
        color:w.color,pierce:w.pierce,flame:w.flame,effect:w.effect,bounce:p[6],life:w.flame?34:48});
    }
    shells.push({x:player.x,y:player.y,vx:Math.cos(player.angle+1.5)*2,vy:Math.sin(player.angle+1.5)*2,life:1});
  }
  return dm;
}
const inside=(x,y,w)=>x>=w.x&&x<=w.x+w.w&&y>=w.y&&y<=w.y+w.h;
function projectiles(){
  const group=[...spiders,...nests];if(boss)group.push(boss);
  for(const b of bullets){
    const x=b.x,y=b.y;b.x+=b.vx;b.y+=b.vy;b.life--;
    const wall=WALLS.find(w=>w.kind!=='channel'&&inside(b.x,b.y,w));
    if(wall){
      if(run.marks.length>=80)run.marks.shift();run.marks.push({x:b.x,y:b.y});
      damageWall(wall,b.dmg);
      if(b.bounce>0){b.bounce--;if(x<wall.x||x>wall.x+wall.w)b.vx*=-1;else b.vy*=-1;b.x=x;b.y=y;}
      else b.life=0;
      continue;
    }
    for(const s of group){
      if(s.hp<=0||s.delay>0||b.struck?.has(s)||distance(b,s)>(s.r||19)+(b.flame?10:5))continue;
      hit(s,b.dmg,b.effect);if(!b.pierce&&!b.flame){b.life=0;break;}
      if(!b.struck)b.struck=new Set();b.struck.add(s);
    }
    if(b.life<=0)continue;
    for(const a of [...barrels,...crates]){
      if(a.dead||a.hp<=0||distance(b,a)>15)continue;
      a.hp-=b.dmg;b.life=0;
      if(a.hp<=0){
        if(a.kind)pickups.push({...a,type:a.kind,life:900});
        else {a.dead=true;state.stats.barrelsBlown++;explodeAt(a.x,a.y,135,165);}
      }
      break;
    }
  }
  crates=crates.filter(c=>c.hp>0);barrels=barrels.filter(b=>!b.dead);
  bullets=bullets.filter(b=>b.life>0);
  acidOrbs=acidOrbs.filter(o=>{
    o.x+=o.vx;o.y+=o.vy;if(inWall(o.x,o.y)||--o.life<=0)return false;
    if(distance(o,player)<18){hurtPlayer(Math.round(12*rankScale().dmg));return false;}return true;
  });
}


function updateTools(){
  $('powerBtn').textContent=run?.charge>0?Math.ceil(run.charge/60)+'s':tr(powers[meta.power]);
  $('mineBtn').textContent='✹ '+meta.mines;$('laserBtn').textContent='╳ '+meta.lasers;
}
function useTool(id){
  if(!run||state.screen!=='playing'||state.paused)return;
  if(id==='powerBtn'){
    if(run.charge>0)return;
    run.charge=720;
    const p=meta.power;circle(player,310,['#60a5fa','#bef264','#a5f3fc'][p]);
    if(p===1)run.shield+=3;
    else for(const s of boss?[...spiders,boss]:spiders){
      if(distance(player,s)>360)continue;
      s.stun=(p===0?55:180)*(s===boss?.5:1);
      if(p===0)s.hp-=100;else s.cold=230;
    }
  }else{
    const mine=id==='mineBtn',key=mine?'mines':'lasers';
    if(!meta[key])return notifyUser(tr('Купите в магазине|Дүкеннен алыңыз|Restock in the shop'));
    meta[key]--;run.traps.push({mine,x:player.x,y:player.y,ttl:mine?3600:900,angle:player.angle});save();
  }
  updateTools();SFX.pickup();
}
function helpers(){
  const all=boss?[boss,...spiders]:spiders;
  if(run.charge>0&&--run.charge%60===0)updateTools();
  if(run.perks[3]&&run.ticks%600===0)run.shield=Math.max(run.shield,run.perks[3]);
  if(run.perks[9]&&run.ticks%Math.round(160/run.perks[9])===0&&all.length)run.rockets.push({x:player.x,y:player.y,life:140});
  run.rockets=run.rockets.filter(r=>{
    const s=all[0];if(!s)return false;
    const a=bearing(r,s);r.x+=Math.cos(a)*7;r.y+=Math.sin(a)*7;
    if(distance(r,s)<20){explodeAt(r.x,r.y,90,105);return false;}return --r.life>0;
  });
  if(meta.drone){
    const d=run.drone;
    d.x=player.x+Math.cos(time)*47;d.y=player.y+Math.sin(time)*47;
    if(run.ticks%(37-5*meta.drone)===0){
      const s=all.find(x=>distance(d,x)<320&&visible(d,x));
      if(s){hit(s,16*meta.drone);rails.push({x1:d.x,y1:d.y,x2:s.x,y2:s.y,life:.7});}
    }
  }
  run.traps=run.traps.filter(a=>{
    if(a.mine&&all.some(s=>distance(s,a)<58)){explodeAt(a.x,a.y,140,270);return false;}
    if(!a.mine&&a.ttl%12===0)for(const s of all){
      if(distance(a,s)<135&&Math.abs((s.x-a.x)*Math.cos(a.angle)+(s.y-a.y)*Math.sin(a.angle))<s.r+6)hit(s,38);
    }
    return --a.ttl>0;
  });
  run.hazards=run.hazards.filter(h=>{
    if(distance(player,h)<h.r&&h.life%25===0)hurtPlayer(7);
    return --h.life>0;
  });
  if(run.ice>0)run.ice--;
  run.numbers=run.numbers.filter(x=>{x.y-=.65;return --x.life>0;});
  if(run.secret&&!WALLS.some(w=>w.kind==='cache')&&distance(player,{x:983,y:365})<55){
    run.secret=false;run.secrets++;run.runLoot=125;state.runMoney+=125;state.stats.caches++;meta.mines++;
    notifyUser(tr('Тайник|Қор|Cache')+' +$125 • ✹ +1');updateTools();save();updateHUD();
  }
}
function kill(s,big=false){
  const now=run.ticks;
  run.combo=now<=run.until?run.combo+1:1;
  run.until=now+155;
  run.mult=run.combo>=20?10:run.combo>=10?5:run.combo>=6?3:run.combo>=3?2:1;
  run.peak=Math.max(run.peak,run.combo);
  state.stats.combo=Math.max(state.stats.combo,run.peak);
  meta.seen[s.kind]=(meta.seen[s.kind]||0)+1;
  state.kills++;run.kills++;stageKills++;state.stats.totalKills++;
  state.runMoney+=s.money*run.mult*(swarmTimer>0?2:1);
  run.points+=s.xp;run.xp+=s.xp;
  if(run.perks[4])player.hp=Math.min(player.maxHp,player.hp+run.perks[4]*2);
  addXp(s.xp);splatter(s.x,s.y,s.eye,4,true);
  if(big){
    run.bosses++;state.stats.bossKills++;run.slow=65;run.intro=0;
    explodeAt(s.x,s.y,150,120);$('bossHud').classList.add('hidden');
    player.hp=Math.min(player.maxHp,player.hp+30);
  }else{
    if(s.kind===2)explodeAt(s.x,s.y,90,62);
    if(s.kind===11&&run.op!=='swarm')for(let j=0;j<2;j++)spawnSpider(s.x,s.y,8);
    if(run.op!=='swarm'||run.combo%6===0)SFX.squish();
    if(Math.random()<.18)pickups.push({x:s.x,y:s.y,type:Math.random()<.3?'med':Math.random()<.5?'money':'ammo',life:640});
  }
  updateHUD();
}
function grantRandomPerk(){
  const available=perks.map((_,i)=>i).filter(i=>run.perks[i]<4);
  if(!available.length)return;
  const index=available[Math.floor(Math.random()*available.length)];
  run.perks[index]++;
  if(index===3)run.shield++;
}
function renderPausedPerks(){
  const list=$('activePerks');
  list.replaceChildren();
  run.perks.forEach((level,i)=>{
    if(!level)return;
    const [icon,name,effect]=perks[i];
    const row=document.createElement('div');
    row.textContent=icon+' '+tr(name)+' ×'+level;
    const detail=document.createElement('small');
    detail.textContent=tr(effect);
    row.append(detail);
    list.append(row);
  });
  list.hidden=!list.childElementCount;
  list.scrollTop=0;
}
function beginExit(){
  if(run.exit)return;
  run.exit=true;run.door=1;spiders=[];acidOrbs=[];nests=[];run.hazards=[];
  bullets=[];run.rockets=[];run.numbers=[];combatHUD();
  showBanner('↑ '+tr(tasks.exit));SFX.pickup();updateHUD();
}
function objectiveLeft(){
  if(run.exit)return '↑';
  if(run.op==='guard')return Math.max(0,stageTarget-Math.floor(run.ticks/60))+'s';
  if(run.op==='scan')return run.nodes.length;
  if(run.op==='nest')return nests.length;
  if(run.op==='survival')return endless?state.kills:boss?'☠':Math.max(0,stageTarget-state.kills);
  if(run.op==='hunt')return run.bossCount-run.bosses;
  if(run.op==='boss'&&boss)return '☠';
  return Math.max(0,stageTarget-stageKills);
}
function director(){
  const op=run.op;
  if(run.exit){
    if(run.door<50)run.door++;
    if(run.door===45)WALLS=WALLS.filter(w=>w.kind!=='gate');
    if(run.door>=45&&distance(player,{x:540,y:62})<47)winSector();
    return;
  }
  if(op==='guard'){
    if(run.core<=0){failRun();return;}
    if(run.ticks>=stageTarget*60)return beginExit();
  }
  if(op==='scan'){
    run.nodes=run.nodes.filter(n=>{
      if(distance(player,n)>46)return true;
      circle(n,86,'#2dd4bf');SFX.reward();return false;
    });
    if(!run.nodes.length)return beginExit();
  }
  if(op==='nest'&&!nests.length)return beginExit();
  if(op==='last'&&run.ammo<=0&&!bullets.length&&stageKills<stageTarget){failRun();return;}
  if(op==='survival'){
    const wave=1+Math.floor(state.kills/14);
    if(wave!==state.wave){state.wave=wave;showBanner(t('wave')+' '+wave);updateHUD();}
    if(!boss&&state.kills>=nextBossAt&&nextBossAt<=stageTarget){nextBossAt+=28;spawnBoss();}
    if(state.kills>=stageTarget){
      if(!boss&&run.slow===0&&nextBossAt>stageTarget)beginExit();
      return;
    }
  }
  if(op==='hunt'||op==='boss'&&stageKills>=stageTarget){
    if(!boss&&bossesLeft>0&&run.slow===0){bossesLeft--;spawnBoss();}
    else if(!boss&&bossesLeft===0&&run.slow===0)beginExit();
    return;
  }
  const quota=['purge','swarm','last','dark'].includes(op);
  if(quota&&stageKills>=stageTarget)return beginExit();
  if(op==='swarm'){
    while(spiders.length<220&&stageKills+spiders.length<stageTarget)spawnSpider(undefined,undefined,8);
    return;
  }
  if(--spawnCd<=0&&spiders.length<32&&(!quota||stageKills+spiders.length<stageTarget)){
    spawnSpider(undefined,undefined,op==='last'?0:undefined);
    const gap=SECTORS[run.n-1].spawnRate;
    spawnCd=Math.round((op==='guard'?gap*.72:op==='survival'?Math.max(12,gap-state.wave*3):gap)*(swarmTimer>0?.52:1));
  }
}
function combatStep(){
  run.ticks++;
  if(run.ticks>run.until)run.mult=1;
  director();
  if(state.screen!=='playing')return;
  if(run.ticks%10===1)combatHUD();
  if(run.exit){
    run.drone.x=player.x-32;run.drone.y=player.y;
    return;
  }
  for(const n of nests){n.pulse+=.06;if(--n.cd<0&&spiders.length<28){spawnSpider(n.x,n.y);n.cd=220;}}
  while(run.fuses.length&&run.fuses[0].tick<=run.ticks){
    const b=run.fuses.shift();explodeAt(b.x,b.y,135,160);
  }
  helpers();
  if(state.screen!=='playing')return;
  projectiles();
  if(state.screen!=='playing')return;
  nests=nests.filter(n=>{
    if(n.hp>0)return true;
    state.stats.nestsBroken++;state.runMoney+=45;run.xp+=35;run.points+=35;addXp(35);burst(n.x,n.y,'#a3e635');return false;
  });
  const goal=run.op==='guard'?reactor:player,flow=flowTo(goal);
  const live=[],batch=spiders.slice();
  for(const s of batch){
    moveMob(s,goal,flow);
    if(state.screen!=='playing')return;
    if(s.hp<=0)kill(s);else live.push(s);
  }
  spiders=live.concat(spiders.slice(batch.length));
  if(boss){
    moveMob(boss,player,flowTo(player,boss.r));
    if(state.screen!=='playing')return;
    const pct=Math.max(0,Math.ceil(boss.hp*100/boss.maxHp));
    $('bossHpFill').style.width=pct+'%';$('bossHpText').textContent=pct+'%';
    if(boss.hp<=0){kill(boss,true);boss=null;}
  }
  const threshold=45+run.level*18;
  if(run.points>=threshold&&!run.intro&&!run.slow&&run.level<24&&!(run.op==='nest'&&!nests.length)){
    run.points-=threshold;run.level++;grantRandomPerk();combatHUD();
  }
}
function combatHUD(){
  const op=run.op;
  $('hudLeft').textContent=objectiveLeft();
  const text=run.exit?tr(tasks.exit)+' ↑':op==='guard'?'⚡ '+Math.ceil(run.core/4)+'%':op==='last'?t('ammo')+' '+run.ammo:(op==='hunt'||op==='boss'&&boss)?'☠ '+run.bosses+'/'+run.bossCount:op==='survival'?t('wave')+' '+state.wave:'LV '+run.level+' • '+run.points+'/'+(45+run.level*18);
  $('objective').textContent=text+(run.mult>1?'  ×'+run.mult:'')+(run.shield?'  ◈'+run.shield:'');
}
function failRun(){run.failed=true;run.shield=0;player.invuln=0;hurtPlayer(100000);}
function finishReport(win){
  const r=run;
  const seconds=Math.round(r.ticks/60);
  const stars=win?1+Number(!state.revived&&r.taken<player.maxHp*.7)+Number(seconds<95+5*r.region&&!state.revived):0;
  if(win){
    const best=meta.routes[state.mode].stars;
    best[r.n]=Math.max(best[r.n]||0,stars);
  }
  if(win&&state.mode==='daily'&&meta.lastMission!==todayLocal()){
    meta.lastMission=todayLocal();state.runMoney+=450;
  }
  if(!r.statsAdded){
    state.stats.plays++;r.statsAdded=true;
    meta.runs.unshift({mode:state.mode,n:r.n});meta.runs.length=Math.min(30,meta.runs.length);
  }
  if(win){state.stats.wins++;if(state.nightmare)state.stats.hardWins++;}
  Object.assign(meta.runs[0],{win,stars,seconds,kills:state.kills,peak:r.peak,crits:r.crits,taken:r.taken,shots:r.shots,date:todayLocal(),xp:r.xp});
  const el=win?$('starsWin'):$('statsLoss');
  el.innerHTML=`<strong>${'★'.repeat(stars)}${win?'☆'.repeat(3-stars):''}</strong><div>${seconds}s · COMBO ${r.peak} · CRIT ${r.crits} · +${r.xp} XP</div>`;
  if(win&&state.sound){fanfare.currentTime=0;fanfare.play().catch(()=>SFX.reward());}
  $('tools').hidden=true;$('objective').hidden=true;$('tutorialToast').classList.add('hidden');
  $('waveBanner').classList.add('hidden');
}
