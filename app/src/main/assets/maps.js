// A 5×5 network. Each edge is either a passage or a blocking span.
// The eastern cache replaces cell 9, with its entrance facing cell 8.
const terrains=[
  {name:'Руины|Қирандылар|Ruins',style:'ruin',base:'#26372e',edge:'#859b82',density:.35},
  {name:'Лабиринт|Лабиринт|Maze',style:'maze',base:'#243142',edge:'#74c6ea',density:1},
  {name:'Острова|Аралдар|Islands',style:'water',base:'#254238',edge:'#68e7d2',density:.86},
  {name:'Депо|Депо|Rail yard',style:'rail',base:'#342f27',edge:'#ffc56a',density:.75},
  {name:'Цитадель|Қамал|Citadel',style:'ring',base:'#31263d',edge:'#da91ff',density:.94},
  {name:'Ущелье|Шатқал|Ravine',style:'rock',base:'#3c2c25',edge:'#ec9a6b',density:.65},
  {name:'Льдины|Мұздар|Ice floes',style:'ice',base:'#274050',edge:'#a0edff',density:.81},
  {name:'Ангары|Ангарлар|Hangars',style:'hangar',base:'#29353a',edge:'#efdc93',density:.66},
  {name:'Лава|Лава|Lava',style:'lava',base:'#362124',edge:'#ff9042',density:.9},
  {name:'Соты|Ұялар|Hive',style:'hive',base:'#382235',edge:'#ed79ac',density:.93}
];
function makeRoom(){
  if(!run||state.screen!=='playing')return [];
  const rng=randomSource(run.seed), map=terrains[run.terrain],style=map.style;
  const spans=[],walls=[],parent=Array.from({length:25},(_,i)=>i);
  const root=i=>parent[i]===i?i:(parent[i]=root(parent[i]));
  const channel=['water','ice','lava'].includes(style);
  const vertical=rng()<.5;
  run.bridges=[];
  for(let a=0;a<25;a++)for(const step of [1,5]){
    const b=a+step,v=step===1;
    if(b>24||a===9||b===9||v&&b%5===0)continue;
    const x=108+a%5*216+(v?108:0),y=108+Math.floor(a/5)*216+(v?0:108);
    const lane=v?x:y;
    let weight=rng();
    // Keep the boss approach and the generator spawn open.
    if(a===7||b===7||(a===1&&b===6)||(a===3&&b===8)||(a===12&&b===17))weight=-5;
    else if(style==='rail'||style==='rock')weight+=v===vertical?1:0;
    else if(style==='ring')weight+=Math.max(Math.abs(x-540),Math.abs(y-540))===324?1:0;
    else if(style==='water')weight+=lane===432||lane===648?1:0;
    else if(style==='ice')weight+=lane===216||lane===864?1:0;
    else if(style==='lava')weight+=v!==vertical?1:0;
    spans.push({a,b,v,x,y,weight});
  }
  // Kruskal leaves a path between all 24 rooms even before breaking any cover.
  spans.sort((a,b)=>a.weight-b.weight);
  for(const {a,b,v,x,y,weight} of spans){
    const connected=root(a)===root(b);
    parent[root(a)]=root(b);
    if(weight<0||!connected||rng()>map.density){
      if(channel)run.bridges.push({x,y,v});
      continue;
    }
    const w=channel?78:style==='maze'?32:style==='rock'?74:46;
    const length=channel?290:style==='ruin'?110:style==='hangar'?156:238;
    const width=v?w:length,height=v?length:w;
    const weak=!channel&&style!=='maze'&&rng()<.22;
    walls.push({x:x-width/2,y:y-height/2,w:width,h:height,kind:channel?'channel':weak?'weak':'bulkhead',hp:weak?85+run.n:Infinity});
  }
  // Compact cover sits between routes, never across the centre of a passage.
  for(let x=216;x<1080;x+=216)for(let y=216;y<1080;y+=216){
    if(x===864&&y<=432||rng()>(channel?.18:style==='ruin'?.92:.55))continue;
    const size=48+Math.floor(rng()*32);
    if(walls.some(w=>x>=w.x&&x<=w.x+w.w&&y>=w.y&&y<=w.y+w.h))continue;
    walls.push({x:x-size/2,y:y-size/2,w:size,h:size,kind:'weak',hp:60+run.n});
  }
  walls.push({x:897,y:292,w:156,h:20,kind:'wall'},{x:897,y:422,w:156,h:20,kind:'wall'},
    {x:897,y:312,w:20,h:110,kind:'cache',hp:65});
  return walls.concat(run.doors);
}

// Bake terrain and static structures into the floor texture once per run.
function paintTerrain(g){
  const map=terrains[run.terrain],rng=randomSource(run.seed+91);
  const {style,edge,base}=map;
  g.save();
  g.fillStyle=base;g.globalAlpha=.8;g.fillRect(0,0,1080,1080);
  g.globalAlpha=.25;g.strokeStyle=edge;g.lineWidth=1.5;
  for(let x=108;x<1080;x+=216)for(let y=108;y<1080;y+=216){
    g.save();g.translate(x,y);
    if(style==='rail'){
      for(let i of [-23,23])g.fillRect(i,-108,4,216);
      for(let i=-105;i<108;i+=18)g.strokeRect(-30,i,60,4);
    }else if(style==='hive'||style==='ring'){
      const count=style==='ring'?8:6;
      for(const r of [62,71]){
        g.beginPath();
        for(let i=0;i<count;i++)g.lineTo(r*Math.cos(i*6.283/count),r*Math.sin(i*6.283/count));
        g.closePath();g.stroke();
      }
    }else if(['maze','hangar'].includes(style)){
      for(let i=0;i<4;i++){g.rotate(Math.PI/2);g.beginPath();g.moveTo(44,68);g.lineTo(68,68);g.lineTo(68,44);g.stroke();}
      if(style==='hangar'){g.font='900 34px monospace';g.fillStyle=edge;g.fillText(String((x-108)/216+5*(y-108)/216+1).padStart(2,'0'),-20,12);}
    }else{
      for(let i=0;i<28;i++){
        g.fillStyle=i%2?edge:'#080b12';g.fillRect(rng()*216-108,rng()*216-108,1+rng()*7,1+rng()*3);
      }
    }
    g.restore();
  }
  g.globalAlpha=1;
  for(const {x,y,v} of run.bridges){
    g.save();g.translate(x,y);if(!v)g.rotate(Math.PI/2);
    g.fillStyle='#121d20';g.fillRect(-58,-55,116,110);
    for(let i=-56;i<56;i+=10){
      g.fillStyle=style==='water'?'#856547':'#48535d';g.fillRect(i,-52,8,104);
      g.fillStyle='#fff3';g.fillRect(i,-52,2,104);
    }
    for(let i of [-54,50]){g.fillStyle=edge;g.fillRect(-60,i,120,4);}
    g.restore();
  }
  for(const w of WALLS){
    if(!['channel','bulkhead'].includes(w.kind))continue;
    const water=w.kind==='channel';
    g.save();g.translate(w.x+w.w/2,w.y+w.h/2);
    if(w.w<w.h)g.rotate(Math.PI/2);
    const a=Math.max(w.w,w.h)/2,b=Math.min(w.w,w.h)/2;
    g.fillStyle=water?({water:'#08516b',ice:'#0b3650',lava:'#842c17'})[style]:'#19202a';
    g.fillRect(-a,-b,a*2,b*2);
    if(water){
      for(let i=0;i<70;i++){
        const x=rng()*(2*a-26)-a,y=rng()*(2*b-10)-b;
        g.strokeStyle=i%3?'#ffffff28':edge;g.lineWidth=1+rng()*2;
        g.beginPath();g.moveTo(x,y);g.quadraticCurveTo(x+8,y+5,x+12+rng()*13,y);g.stroke();
      }
    }else{
      g.fillStyle='#ffffff18';g.fillRect(-a+4,-b+4,a*2-8,b*2-8);
      for(let i=-a+10;i<a-5;i+=28){
        g.fillStyle='#050c1299';g.fillRect(i,-b+4,3,b*2-8);
        g.fillStyle=edge;g.fillRect(i,-b+6,4,3);
      }
    }
    g.strokeStyle=edge;g.lineWidth=water?3:1.4;g.strokeRect(-a,-b,a*2,b*2);
    g.restore();
  }
  g.restore();
}
