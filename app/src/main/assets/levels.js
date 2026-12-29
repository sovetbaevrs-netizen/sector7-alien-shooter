// The active route is mirrored in state for the HUD and the legacy save fields.
function loadRoutes(){
  const old=meta.routes;
  meta.routes={};
  const level=v=>Number.isInteger(v)?Math.min(50,Math.max(1,v)):1;
  for(const id of Object.keys(modes)){
    // In 2.1.3 even a save made in an arcade mode stored the campaign here.
    const data=old?.[id]??(id==='campaign'?{selected:state.selectedSector,open:state.unlockedSector,stars:meta.stars}:{});
    const open=level(data.open),stars={};
    for(let i=1;i<=open;i++){
      const score=data.stars?.[i];
      if(Number.isInteger(score)&&score>0)stars[i]=Math.min(3,score);
    }
    meta.routes[id]={open,selected:Math.min(open,level(data.selected)),stars};
  }
  meta.stars=meta.routes.campaign.stars;
  selectRoute(state.mode);
}
let endless=false;
function selectRoute(mode,unlimited=false){
  const route=meta.routes[mode];
  state.mode=mode;
  state.selectedSector=route.selected;
  state.unlockedSector=route.open;
  endless=mode==='survival'&&unlimited;
}
function rememberRoute(){
  const route=meta.routes[state.mode];
  route.open=state.unlockedSector;
  route.selected=state.selectedSector;
}
function spec(n=state.selectedSector,mode=state.mode){
  const day=mode==='daily'?dayNumber():0;
  const index=Object.keys(modes).indexOf(mode);
  const op=mode==='daily'||mode==='campaign'?operations[(n-1+day)%5]:mode;
  const layout=(Math.imul(day,7919)+index*100+n)>>>0;
  const terrain=(n-1+Math.floor((n-1)/10)*2+index*3+day)%terrains.length;
  return {op,n,layout,terrain,region:chapterOf(n)};
}
function objectives({n,op,region}){
  const step=n-1,sec=SECTORS[step];
  const bosses=op==='hunt'?10+Math.floor(step/12):op==='boss'?1+Math.floor(step/20):0;
  const target=({swarm:220+step*2,hunt:bosses,last:24+Math.floor(step/3),dark:25+step,
    guard:30+step,survival:endless?Infinity:28*(1+Math.floor(step/12)),
    scan:3,nest:sec.nests,boss:Math.round(sec.target*.55)})[op]??sec.target;
  // Keep a limited magazine, but allow an unmodified starter gun to finish.
  const ammo=op==='last'?Math.max(90,Math.ceil(1.2*target*Math.ceil(30*sec.hpMult*(state.nightmare?1.8:1)/WEAPONS[0].dmg))):0;
  return {target,bosses,ammo};
}
function orders(level){
  const {op}=level,{target,bosses,ammo}=objectives(level);
  switch(op){
    case 'last':return '☠ '+target+'  ·  '+t('ammo')+' '+ammo;
    case 'survival':return endless?tr(tasks.survival):tr('Переживите волны|Толқындарға төтеп беріңіз|Survive waves')+' ×'+target/14+'  ·  ☠ ×'+target/28;
    case 'boss':case 'hunt':return tr('Уничтожьте боссов|Басты жауларды жеңіңіз|Defeat bosses')+' ×'+bosses;
    case 'guard':return tr(tasks.guard)+' · '+target+tr(' с| с|s');
    case 'swarm':case 'dark':case 'purge':return tr(tasks[op])+' · '+target;
    case 'nest':return tr(tasks.nest)+' ×'+target;
    default:return tr(tasks[op]);
  }
}
