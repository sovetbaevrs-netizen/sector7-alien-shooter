const hubNames={
  challenges:'Задания|Тапсырмалар|Challenges',season:'Сезонный пропуск|Маусымдық жолдама|Season pass',
  chest:'Сундук • 4 часа|Сандық • 4 сағат|Supply • 4 hours',career:'Карьера|Мансап|Career',
  codex:'Коллекция|Жинақ|Collection',history:'История боёв|Ұрыстар тарихы|Run history',
  achievements:'Достижения|Жетістіктер|Achievements',modes:'Режимы|Режимдер|Modes',missions:'Карта миссий|Миссия картасы|Mission map',
  kit:'Снаряжение|Жабдық|Loadout',tune:'Мастерская|Шеберхана|Workshop',shake:'Тряска камеры|Камера дірілі|Camera shake'
};
const statKeys=['totalKills','bossKills','nestsBroken','barrelsBlown','wins','plays','hardWins','caches','crit','combo'];
const statTitles=['Убийства|Жойылған жау|Kills','Боссы|Басты жаулар|Bosses','Гнёзда|Ұялар|Nests','Бочки|Бөшкелер|Barrels','Победы|Жеңіс|Wins','Бои|Ұрыс|Runs','Победы в Кошмаре|Үрейдегі жеңістер|Nightmare wins','Тайники|Құпиялар|Caches','Критические удары|Сыни соққы|Critical hits','Серия|Тізбек|Combo'];
const statSteps=[25,1,2,2,1,3,1,1,10,2];
const rows=(label,sub,button='')=>`<div class="item"><div>${label}<small>${sub}</small></div>${button}</div>`;
const button=(title,code,off=false)=>`<button data-act="${code}" ${off?'disabled':''}>${title}</button>`;
const hTitle=id=>tr(hubNames[id]);
let pageId='',weaponId=0;
function missionName(){
  const {terrain,n}=spec();
  return (endless?'∞':String(n).padStart(2,'0')+' / 50')+' · '+tr(terrains[terrain].name);
}
function renderSectorPicker(){
  const level=spec(),{region,n}=level,isCampaign=state.mode==='campaign';
  $('mission').textContent=missionName();
  $('orders').textContent=orders(level)+(state.mode==='daily'&&meta.lastMission!==todayLocal()?' • +$450':'');
  $('plot').textContent=isCampaign?tr(regions[region][0])+' · '+briefing(n):tr(modes[state.mode])+' · '+tr(regions[region][0]);
  $('modeCampaignBtn').setAttribute('aria-pressed',isCampaign);
  $('modeSurvivalBtn').setAttribute('aria-pressed',!isCampaign);
  $('modeSurvivalBtn').textContent=hTitle('modes')+' ▾';
  $('nightmareBtn').setAttribute('aria-pressed',state.nightmare);
  $('mapBtn').textContent=hTitle('missions')+'   '+Object.values(meta.routes[state.mode].stars).reduce((a,b)=>a+b,0)+' / 150 ★';
  $('mapBtn').hidden=false;
  $('sectorPicker').classList.toggle('hidden',endless);
  $('sectorPicker').innerHTML=SECTORS.slice(region*5,region*5+5).map(s=>levelButton(s.id)).join('');
  $('playSectorNum').textContent=endless?'∞':'S'+n;
  $('titleRank').textContent=tr(titles[Math.min(7,Math.floor((state.rank-1)/3))]);
  document.body.style.setProperty('--accent',regions[region][2]);
}
function levelButton(n){
  const locked=n>state.unlockedSector;
  return `<button data-sec="${n}" class="stage ${!endless&&state.selectedSector===n?'current':''}" ${locked?'disabled':''}>${n}<small>${locked?'▪':('★'.repeat(meta.routes[state.mode].stars[n]||0)||'·')}</small></button>`;
}
function refreshPeriods(){
  const day=dayNumber();
  for(const [group,id] of [['daily',day],['weekly',Math.floor((day+3)/7)],['season',Math.floor(day/30)]]){
    if(meta[group].id!==id)meta[group]={id,base:{...state.stats},paid:{}};
  }
}
function claimRow(label,have,need,pool,key,reward){
  const done=pool[key],enough=have>=need;
  const index=claimActions.length;
  claimActions.push(()=>{
    if(pool[key]||!enough)return;
    pool[key]=true;state.money+=reward;save();SFX.reward();updateHUD();openHub(pageId);
  });
  return rows(label,`${Math.min(need,have)} / ${need}`,button(done?'✓':'$'+reward,'claim:'+index,done||!enough));
}
let claimActions=[];
function challenges(){
  return ['daily','weekly'].map((id,j)=>{
    const period=meta[id];
    return `<h3>${j?tr('На неделю|Аптаға|Weekly'):tr('Сегодня|Бүгін|Today')}</h3>`+
      [0,4,8].map((i,k)=>claimRow(tr(statTitles[i]),state.stats[statKeys[i]]-period.base[statKeys[i]],[20,1,8][k]*(j?6:1),period.paid,k,(k+1)*(j?350:80))).join('');
  }).join('');
}
function achievements(){
  return Array.from({length:100},(_,i)=>{
    const k=i%10,level=Math.floor(i/10)+1;
    const key='badge'+i;
    const target=statSteps[k]*level;
    const legacy=MEDALS.find(m=>m.stat===statKeys[k]&&Math.ceil(m.target/statSteps[k])===level);
    if(legacy&&state.claimedMedals.includes(legacy.id))meta.claims[key]=true;
    return claimRow(tr(statTitles[k])+' · '+level,state.stats[statKeys[k]],target,meta.claims,key,45+25*level);
  }).join('');
}
function season(){
  const p=meta.season,points=state.stats.totalKills-p.base.totalKills+20*(state.stats.wins-p.base.wins);
  return `<p>${tr('Бесплатный сезон • день|Тегін маусым • күн|Free season • day')} ${dayNumber()%30+1}/30<br>${tr('Убийство +1 • Победа +20|Жау +1 • Жеңіс +20|Kill +1 • Win +20')}</p>`+
  Array.from({length:30},(_,i)=>claimRow('◆ '+(i+1),points,(i+1)*20,p.paid,i,80+i*20)).join('');
}
function freeChest(){
  if(Date.now()<meta.chest)return notifyUser('⏱ '+Math.ceil((meta.chest-Date.now())/60000)+' min');
  meta.chest=Date.now()+14400000;state.money+=160;meta.mines++;state.gear.grenades++;
  save();SFX.reward();updateHUD();notifyUser('+$160 • ✹ +1 • 💣 +1');
}
function codex(){
  return [...species.map(s=>s[0]),...queens].map((name,i)=>rows(meta.seen[i]?tr(name):'???',
    i<15?'HP '+species[i][1]+' · DMG '+species[i][3]:'BOSS '+(i-14),
    `<b style="color:${i<15?species[i][5]:regions[i-15][2]}">× ${meta.seen[i]||0}</b>`)).join('');
}
function runHistory(){
  return meta.runs.map(r=>rows(`${tr(modes[r.mode])} · S${r.n}  ${'★'.repeat(r.stars)}`,
    `${r.date} · ${r.seconds}s · ${r.kills} ☠ · +${r.xp} XP<br>${r.shots} ➶ · CRIT ${r.crits} · COMBO ${r.peak} · −${r.taken} HP`)).join('')||t('empty');
}
function equipment(){
  return `<h3>${tr('Способность|Қабілет|Ability')}</h3><div class="choices">`+
    powers.map((name,i)=>button((meta.power===i?'✓ ':'')+tr(name),'power:'+i)).join('')+'</div>'+
    kit.map((name,i)=>{const lv=meta[slots[i]];return rows(tr(name)+' '+lv+'/5',['−5% DMG','+18 HP','+16 DMG'][i],
      button(lv===5?'MAX':'$'+(lv+1)*180,'gear:'+i,lv>=5));}).join('')+
    rows('✹ '+tr('Мины|Миналар|Mines')+' ×'+meta.mines,'+3',button('$80','mines'))+
    rows('╳ '+tr('Лазерная ловушка|Лазерлік тұзақ|Laser trap')+' ×'+meta.lasers,'+2',button('$110','lasers'));
}
function bench(){
  const i=weaponId,w=WEAPONS[i],lv=meta.guns[i]||1;
  return `<h3 style="color:${rarity[tier(i)]}">${t('guns')[i]} • ${rarityLabel(i)}</h3>`+
    rows('LV '+lv+' / 20','DMG '+Math.round(w.dmg*(1+(lv-1)*.08))+' · +8%',button(lv===20?'MAX':'$'+lv*55,'level',lv>=20))+
    mods.map((name,k)=>{
      const has=meta.mods[i]&(1<<k);
      return rows(tr(name),['+85 m · +12% CRIT','+50% '+t('ammo'),'+14% DMG'][k],
        button(has?'✓':'$'+[220,180,250][k],'mod:'+k,has||(i===0&&k===1)));
    }).join('')+button(tr('Экипировать|Қолға алу|Equip'),'equip');
}
function rarityLabel(i){return tr(['Обычное|Қалыпты|Common','Редкое|Сирек|Rare','Эпическое|Эпикалық|Epic','Легендарное|Аңызға айналған|Legendary'][tier(i)]);}
function openHub(id){
  if(pageId!==id||$('hub').hidden)$('hubContent').scrollTop=0;
  pageId=id;claimActions=[];refreshPeriods();
  const views={
    modes:()=>Object.keys(modes).map(k=>{
      const route=meta.routes[k],completed=Object.keys(route.stars).length;
      const sub=completed+' / 50 · S'+route.selected+' · '+tr(terrains[spec(route.selected,k).terrain].name);
      return rows(tr(modes[k]),sub,button(!endless&&state.mode===k?'✓':'→','mode:'+k));
    }).join('')+rows(tr(modes.survival),tr(tasks.survival),button(endless?'✓':'∞','mode:endless')),
    missions:()=>regions.map(([name],i)=>`<h3>${i+1} / ${tr(name)}</h3><div class="chapters">${Array.from({length:5},(_,j)=>levelButton(i*5+j+1)).join('')}</div>`).join(''),
    challenges,season,achievements,history:runHistory,codex,kit:equipment,tune:bench,
    career:()=>titles.map((title,i)=>rows(tr(title),t('rank')+' '+(1+3*i),state.rank>=1+i*3?'✓':'—')).join('')
  };
  $('hubTitle').textContent=hTitle(id);
  $('hubContent').innerHTML=views[id]();
  $('hub').hidden=false;
  if(id==='missions')$('hubContent').querySelector('.current')?.scrollIntoView({block:'center'});
}
function closeHub(){
  $('hub').hidden=true;
  if(!$('shopOverlay').classList.contains('hidden'))renderShop();
}
function hubAction(code){
  const [cmd,raw]=code.split(':'),i=Number(raw),j=weaponId;
  const buy=(cost,f)=>{
    if(state.money<cost)return notifyUser(tr('Недостаточно средств|Қаражат жетпейді|Insufficient funds'));
    state.money-=cost;f();save();SFX.pickup();updateHUD();renderWeaponBar();openHub(pageId);
  };
  if(cmd==='mode'){selectRoute(raw==='endless'?'survival':raw,raw==='endless');closeHub();renderSectorPicker();save();}
  if(cmd==='claim')claimActions[i]?.();
  if(cmd==='power'){meta.power=i;save();openHub('kit');}
  if(cmd==='gear'&&meta[slots[i]]<5)buy((meta[slots[i]]+1)*180,()=>meta[slots[i]]++);
  if(cmd==='mines')buy(80,()=>meta.mines+=3);
  if(cmd==='lasers')buy(110,()=>meta.lasers+=2);
  if(cmd==='level'&&(meta.guns[j]||1)<20)buy((meta.guns[j]||1)*55,()=>meta.guns[j]=(meta.guns[j]||1)+1);
  if(cmd==='mod'&&!(meta.mods[j]&(1<<i)))buy([220,180,250][i],()=>{
    meta.mods[j]=(meta.mods[j]||0)|(1<<i);
    if(i===1){WEAPONS[j].maxAmmo=maxAmmoFor(j);WEAPONS[j].ammo=WEAPONS[j].maxAmmo;}
  });
  if(cmd==='equip'){state.weaponIdx=j;save();renderWeaponBar();closeHub();}
}
function decorateShop(){
  if(state.shopTab!=='weapons')return;
  [...$('shopBody').children].forEach((row,i)=>{
    const w=WEAPONS[i],info=row.firstElementChild;
    row.style.borderLeft='3px solid '+rarity[tier(i)];
    info.firstElementChild.style.color=rarity[tier(i)];
    if(w.unlocked){
      const b=document.createElement('button');
      b.className='bench';b.textContent='⚙ '+hTitle('tune')+' · '+(meta.guns[i]||1);
      b.onclick=()=>{weaponId=i;openHub('tune');};info.appendChild(b);
    }else info.lastElementChild.textContent=rarityLabel(i)+' · '+w.dmg+' DMG';
  });
}
function syncLabels(){
  for(const el of document.querySelectorAll('[data-hub]'))el.textContent=hTitle(el.dataset.hub);
  $('shakeBtn').textContent=hTitle('shake')+'  •  '+t(meta.shake?'on':'off');
  $('chestBtn').textContent=hTitle('chest');
}
function setupHub(){
  refreshPeriods();syncLabels();
  $('shakeBtn').onclick=()=>{meta.shake=!meta.shake;syncLabels();save();};
  $('chestBtn').onclick=freeChest;
  $('hubClose').onclick=closeHub;
  for(const b of document.querySelectorAll('[data-hub]'))b.onclick=()=>openHub(b.dataset.hub);
  document.addEventListener('click',e=>{
    const b=e.target.closest('[data-sec],[data-act]');
    if(!b||b.disabled)return;
    if(b.dataset.sec){state.selectedSector=Number(b.dataset.sec);endless=false;closeHub();save();renderSectorPicker();}
    else hubAction(b.dataset.act);
  });
  $('tools').querySelectorAll('button').forEach(el=>{
    el.onpointerdown=e=>{e.preventDefault();useTool(el.id);};
    el.onclick=e=>{if(e.detail===0)useTool(el.id);};
  });
}

// A centered camera can fit between the shop title and the wallet.
// Fall back to the full safe inset for wide notches or missing bounds.
let cameraBox = null;
function fitShopHeader(){
  const shop = $('shopOverlay');
  if (!shop.offsetWidth) return;
  const [title, wallet] = shop.firstElementChild.children;
  const fits = cameraBox && cameraBox.top <= 46 &&
    title.getBoundingClientRect().right + 6 <= cameraBox.left &&
    wallet.getBoundingClientRect().left - 6 >= cameraBox.right;
  shop.classList.toggle('camera-between', Boolean(fits));
}
window.setTopCutout = (top, left, right) => {
  const scale = window.devicePixelRatio || 1;
  document.documentElement.style.setProperty('--native-top', Math.ceil(top / scale) + 'px');
  cameraBox = top > 0 && right > left ?
    {top:top / scale, left:left / scale, right:right / scale} : null;
  fitShopHeader();
  syncCanvasSize();
};
window.addEventListener('resize', fitShopHeader);
