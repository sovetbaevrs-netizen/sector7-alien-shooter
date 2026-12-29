// Floor details are baked once per mission. Dynamic light, particles and signals stay on the main canvas.
function drawRoom(){
  if(!run||state.screen!=='playing')return;
  const g=fctx,accent=regions[run.region][2],rng=randomSource(run.seed);
  paintTerrain(g);
  g.save();g.strokeStyle=accent;g.fillStyle=accent;g.lineWidth=2;
  for(let i=0;i<8;i++){
    g.save();g.translate(85+i%4*300,i<4?155:920);g.globalAlpha=.22;
    switch(run.region){
      case 0:g.fillRect(-6,-22,12,44);g.fillRect(-22,-6,44,12);break;
      case 1:for(let k=0;k<6;k++)g.fillRect(k*9-22,-17,4,34);break;
      case 2:g.fillRect(-20,-95,3,180);g.fillRect(20,-95,3,180);for(let y=-90;y<90;y+=20)g.fillRect(-29,y,58,3);break;
      case 3:for(let j=1;j<5;j++){g.beginPath();g.arc(0,0,j*10,0,6.29);g.stroke();}break;
      case 4:g.rotate(.3);for(let j=0;j<4;j++)g.fillRect(-40,j*15-30,80,7);break;
      case 5:for(let k=0;k<3;k++){g.rotate(2.094);g.beginPath();g.arc(0,15,12,0,6.29);g.stroke();}break;
      case 6:g.rotate(-.72);for(let j=0;j<9;j++)g.fillRect(j*12-50,-23,6,46);break;
      case 7:for(let j=0;j<6;j++){g.rotate(1.047);g.fillRect(0,0,2,50);g.fillRect(-10,28,22,2);}break;
      case 8:for(let j=0;j<23;j++){g.beginPath();g.arc(rng()*96-48,rng()*96-48,1+rng()*8,0,6.29);g.fill();}break;
      case 9:for(let j=0;j<12;j++){g.rotate(.524);g.beginPath();g.moveTo(0,0);g.quadraticCurveTo(12,25,0,50);g.stroke();}
    }
    g.restore();
  }
  g.globalAlpha=.38;
  for(const vent of vents){
    g.fillStyle='#010504';g.fillRect(vent.x-21,vent.y-20,42,40);
    g.strokeRect(vent.x-21,vent.y-20,42,40);
    g.fillStyle=accent;for(let j=-15;j<=15;j+=6)g.fillRect(vent.x-18,vent.y+j,36,2);
  }
  g.restore();
}
function disc(p,r,c){
  ctx.fillStyle=c;ctx.beginPath();ctx.arc(p.x,p.y,r,0,Math.PI*2);ctx.fill();
}
function navPoints(){
  if(run.exit)return [{x:540,y:61}];
  if(run.op==='scan')return run.nodes;
  if(run.op==='nest')return nests;
  if(run.op==='guard')return [reactor];
  if(boss)return [boss];
  if(['swarm','purge','last','dark'].includes(run.op)&&stageTarget-stageKills<=3)return spiders.slice(0,3);
  return [];
}
function floorFX(){
  if(state.screen!=='playing')return;
  ctx.save();
  const hue=regions[run.region][2];
  if(!state.ecoGfx){
    for(const w of WALLS){
      if(w.kind==='channel'||w.kind==='bulkhead')continue;
      const x=w.x+w.w/2,y=w.y+w.h/2;
      const dx=(x-player.x)/15,dy=(y-player.y)/15;
      ctx.fillStyle='#0007';
      for(let j=1;j<=3;j++)ctx.fillRect(w.x+dx*j/3,w.y+dy*j/3,w.w,w.h);
    }
    for(const v of vents){
      ctx.fillStyle=Math.sin(time*2)>0?hue:'#ff6b44';ctx.fillRect(v.x-8,v.y-24,16,3);
    }
  }
  for(const h of run.hazards){
    ctx.globalAlpha=.24;disc(h,h.r,h.color);ctx.globalAlpha=.9;
    for(let j=0;j<6;j++)disc({x:h.x+Math.cos(time+j)*h.r*.68,y:h.y+Math.sin(time+j)*h.r*.68},3,h.color);
  }
  ctx.globalAlpha=1;
  for(const trap of run.traps){
    if(trap.mine){disc(trap,9,'#fa7236');disc(trap,4,'#fff');}
    else {ctx.save();ctx.translate(trap.x,trap.y);ctx.rotate(trap.angle);ctx.fillStyle='#ff3a67';ctx.fillRect(-2,-135,4,270);ctx.fillStyle='white';ctx.fillRect(-.5,-135,1,270);ctx.restore();}
  }
  if(run.secret){ctx.fillStyle='#facc15';ctx.fillRect(973,355,20,20);ctx.fillStyle='#151900';ctx.font='bold 15px monospace';ctx.fillText('$',979,370);}
  for(const p of navPoints()){
    ctx.strokeStyle='#bafe15';ctx.lineWidth=2;
    ctx.beginPath();ctx.arc(p.x,p.y,34+Math.sin(time*3)*4,0,6.29);ctx.stroke();
    if(p.kind==null&&!nests.includes(p)){
      disc(p,19,'#0a2322');ctx.fillStyle='#c4ff00';ctx.font='bold 23px monospace';ctx.textAlign='center';
      ctx.fillText(run.exit?'↑':run.op==='guard'?'ϟ':'◆',p.x,p.y+8);
    }
  }
  ctx.restore();
}
function drawUnit(s,big){
  if(s.x<cam.x-68||s.y<cam.y-68||s.x>cam.x+VW+68||s.y>cam.y+VH+68)return;
  ctx.save();
  if(s.delay>0){ctx.translate(s.x,s.y);ctx.scale(1-s.delay/26,1-s.delay/26);ctx.translate(-s.x,-s.y);}
  if(s.kind===5&&distance(s,player)>112&&Math.cos(s.phase)>0)ctx.globalAlpha=.12;
  if(run.op==='swarm'&&!big){
    disc(s,7,'#d97842');disc({x:s.x+2,y:s.y-2},3,'#fff5af');
    ctx.fillStyle='#efa349';for(let j=-1;j<=1;j++)ctx.fillRect(s.x-9,s.y+j*4,18,1);
  }else drawSpider(s,big);
  ctx.translate(s.x,s.y);ctx.rotate(s.angle);
  if(s.kind===4){ctx.fillStyle='#aef0ff99';for(let i of [-1,1]){ctx.beginPath();ctx.ellipse(-6,i*12,18,3+2*Math.sin(s.phase*2),i*.5,0,6.29);ctx.fill();}}
  if(big||s.kind===6||s.kind===14){
    ctx.strokeStyle=s.eye;ctx.lineWidth=big?4:2;
    for(let j=-1;j<=1;j++){ctx.beginPath();ctx.arc(j*6,0,s.r*.68,.9,5.38);ctx.stroke();}
  }
  if(big){
    for(let j=0;j<s.id+3;j++){ctx.rotate(6.283/(s.id+3));ctx.fillStyle=s.eye;ctx.fillRect(s.r*.9,-3,s.r*.35,6);}
  }
  if(s.armor>0||s.cold>0||s.stun>0){ctx.strokeStyle='#78eaff';ctx.beginPath();ctx.arc(0,0,s.r+6,0,6.29);ctx.stroke();}
  if(s.burn>0)for(let j=0;j<3;j++)disc({x:Math.cos(time*4+j)*11,y:-8-j*3},6-j,'#ff853b');
  ctx.restore();
}
function foregroundFX(){
  if(state.screen!=='playing')return;
  ctx.save();
  for(const w of WALLS){
    if(!['cache','weak','gate'].includes(w.kind))continue;
    const gate=w.kind==='gate';
    ctx.fillStyle=gate?'#bafa12':w.kind==='cache'?'#ffcd42':'#d98f54';
    if(gate&&run.exit){
      const size=Math.max(0,60-1.33*run.door);
      ctx.fillRect(w.x,w.y,size,24);ctx.fillRect(w.x+120-size,w.y,size,24);
    }else{
      for(let i=4;i<w.w-4;i+=12)ctx.fillRect(w.x+i,w.y+4,5,5);
      ctx.font='bold 15px monospace';ctx.textAlign='center';ctx.fillText(gate?'▲':w.kind==='cache'?'$':'×',w.x+w.w/2,w.y+w.h/2+6);
    }
  }
  for(const m of run.marks)disc(m,2.7,'#080908');
  if(run.shield) {ctx.strokeStyle='#baff69';ctx.lineWidth=2;ctx.beginPath();ctx.arc(player.x,player.y,24,0,6.29);ctx.stroke();}
  if(meta.drone){disc(run.drone,10,'#537890');disc(run.drone,6,'#8de3ff');}
  for(const r of run.rockets){disc(r,6,'#ff932b');disc(r,3,'#fff');}
  if(!state.ecoGfx)for(const r of rings){
    for(let j=0;j<7;j++){
      const a=j*.899;
      ctx.globalAlpha=r.life*.5;
      disc({x:r.x+Math.sin(a)*r.r*.5,y:r.y+Math.cos(a)*r.r*.5-25*(1-r.life)},6+12*(1-r.life),'#888b93');
      disc({x:r.x+Math.sin(a)*r.r,y:r.y+Math.cos(a)*r.r},3*r.life,'#ffac36');
    }
  }
  ctx.globalAlpha=1;ctx.textAlign='center';
  for(const n of run.numbers){
    ctx.globalAlpha=Math.min(1,n.life/10);ctx.font=n.crit?'900 20px monospace':'bold 14px monospace';
    ctx.fillStyle=n.crit?'#ffca48':'#fff';ctx.fillText(n.value+(n.crit?'!':''),n.x,n.y);
  }
  ctx.restore();
}
function screenFX(){
  if(state.screen==='menu'){
    ctx.save();
    for(let j=0;j<40;j++){
      ctx.globalAlpha=.45+.4*Math.sin(time+j);ctx.fillStyle=j%4?'#bcff68':'#61ecd1';
      ctx.fillRect((j*193+18*Math.sin(time+j))%VW,VH-((j*113+time*(5+j%8))%VH),2,2);
    }
    ctx.restore();return;
  }
  if(state.screen!=='playing')return;
  ctx.save();
  const x=player.x-cam.x,y=player.y-cam.y;
  if(run.op==='dark'){
    ctx.fillStyle='#010306f6';ctx.beginPath();ctx.rect(0,0,VW,VH);
    const a=player.angle-.48,b=player.angle+.48;
    ctx.moveTo(x+350*Math.cos(a),y+350*Math.sin(a));ctx.arc(x,y,350,a,b);
    ctx.arc(x,y,46,b,a+Math.PI*2);ctx.closePath();
    ctx.fill('evenodd');
    const glow=ctx.createRadialGradient(x,y,0,x,y,58);
    glow.addColorStop(0,'#c3ff9077');glow.addColorStop(1,'transparent');disc({x,y},58,glow);
  }
  for(const p of navPoints()){
    rctx.fillStyle='#fff';rctx.fillRect(p.x*70/1080-2,p.y*70/1080-2,5,5);
    if(distance(player,p)<100)continue;
    ctx.save();ctx.translate(x,y);ctx.rotate(bearing(player,p));ctx.fillStyle='#c3ff08';
    ctx.beginPath();ctx.moveTo(76,0);ctx.lineTo(61,-7);ctx.lineTo(61,7);ctx.fill();ctx.restore();
  }
  if(run.intro>0){
    ctx.fillStyle='#06090d';ctx.fillRect(0,0,VW,44);ctx.fillRect(0,VH-44,VW,44);
    ctx.fillStyle='#fff';ctx.textAlign='center';ctx.font='900 22px monospace';ctx.fillText(boss?.name||'',VW/2,VH-15);
  }
  ctx.restore();
}
