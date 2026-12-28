// ROY 7 • operation catalogue. Triples are Russian, Kazakh and English.
const tr = text => text.split('|')[LANGS.indexOf(state.lang)] || text.split('|')[0];
const modes = {
  campaign:'Кампания|Науқан|Campaign',survival:'Выживание|Аман қалу|Survival',
  guard:'Оборона базы|Базаны қорғау|Base defense', hunt:'Охота на боссов|Басты жаулар|Boss rush',
  last:'Последний патрон|Соңғы оқ|Last round',dark:'Полная темнота|Қараңғылық|Blackout',
  daily:'Миссия дня|Күн миссиясы|Daily mission',swarm:'Рой|Үйір|Swarm'
};
const tasks = {
  purge:'Зачистите периметр|Аумақты тазалаңыз|Clear the perimeter',
  scan:'Активируйте три узла|Үш торапты іске қосыңыз|Activate three relays',
  nest:'Уничтожьте гнёзда|Ұяларды жойыңыз|Destroy the nests',
  guard:'Защитите генератор|Генераторды қорғаңыз|Defend the generator',
  boss:'Выманите и убейте босса|Басты жауды жойыңыз|Draw out and kill the boss',
  hunt:'Уничтожьте 10 боссов подряд|10 басты жауды жеңіңіз|Defeat ten bosses in sequence',
  last:'24 врага • 90 патронов|24 жау • 90 оқ|24 enemies • 90 rounds',
  dark:'25 врагов • только фонарь|25 жау • тек қолшам|25 enemies • flashlight only',
  swarm:'Уничтожьте 220 особей|220 жауды жойыңыз|Eliminate 220 swarmers',
  survival:'Держитесь как можно дольше|Мүмкіндігінше ұзақ шыдаңыз|Stay alive as long as you can',
  exit:'К выходу|Шығу жолы|Extract', pass:'Путь открыт|Жол ашық|Route clear'
};
const regions=[
 ['Больница|Аурухана|Hospital','Найдите источник сигнала из изолятора.|Оқшаулағыштағы сигналды табыңыз.|Trace the signal from isolation.','#54f7d4','#112927'],
 ['Военная база|Әскери база|Garrison','Верните контроль над узлом связи.|Байланыс торабын қайтарыңыз.|Recapture the command uplink.','#c6e985','#212b1f'],
 ['Метро|Метро|Subway','Откройте путь к последнему поезду.|Соңғы пойызға жол ашыңыз.|Reach the last train.','#ffb854','#282222'],
 ['Орбитальная станция|Ғарыш станциясы|Orbital station','Запустите аварийный маяк на орбите.|Орбитадағы маякты іске қосыңыз.|Restart the orbital beacon.','#96cbff','#16243c'],
 ['Заражённый город|Залалданған қала|Infected city','Уведите рой от колонны беженцев.|Үйірді босқындардан алыстатыңыз.|Draw the swarm away from the convoy.','#ff886b','#301d21'],
 ['Лаборатория|Зертхана|Laboratory','Достаньте формулу антидота.|Уға қарсы дәрінің формуласын табыңыз.|Recover the antidote formula.','#ee92ff','#2b1c36'],
 ['Завод|Зауыт|Foundry','Перекройте заражённую магистраль.|Зақымдалған құбырды жабыңыз.|Seal the contaminated pipeline.','#ff9940','#30251c'],
 ['Ледяная база|Мұз базасы|Ice outpost','Разморозьте резервный сервер.|Қосалқы серверді жібітіңіз.|Thaw the backup server.','#88f3ff','#173441'],
 ['Пещеры|Үңгірлер|Caverns','Проследите за миграцией роя.|Үйірдің ізін табыңыз.|Follow the migration trail.','#cdacff','#292039'],
 ['Логово королевы|Патшайымның ұясы|Queen’s lair','Уничтожьте ядро колонии.|Колония өзегін жойыңыз.|Eliminate the colony core.','#ff4d81','#35152a']
];
const species=[
 ['Ползун|Жорғалаушы|Crawler',30,1.75,8,12,'#88df77'],
 ['Охотник|Аңшы|Hunter',76,1.38,13,17,'#f87171'],
 ['Камикадзе|Камикадзе|Bomber',23,2.45,16,12,'#fb923c'],
 ['Плевун|Түкіргіш|Spitter',45,1.24,10,13,'#dbff5c'],
 ['Крылан|Қанатты|Flier',45,2.02,9,12,'#70d9ff'],
 ['Призрак|Елес|Phantom',42,1.94,11,12,'#c4b5fd'],
 ['Панцирник|Сауытты|Armored',130,0.95,17,19,'#cbd5e1'],
 ['Отравитель|Улаушы|Venom',70,1.48,10,14,'#7cfa38'],
 ['Выводок|Балапан|Hatchling',14,2.2,5,8,'#ffdf84'],
 ['Рывок|Серпін|Charger',68,1.52,13,15,'#2dd4bf'],
 ['Лекарь|Емші|Healer',86,1.23,9,15,'#66ffdf'],
 ['Расщепитель|Бөлінгіш|Splitter',100,1.22,13,17,'#f472b6'],
 ['Снайпер|Мерген|Sniper',65,1.15,15,13,'#ff576a'],
 ['Пиявка|Сүлік|Leech',90,1.77,12,15,'#e879f9'],
 ['Титан|Алып|Titan',210,0.92,20,21,'#ffcc44']
];
const queens=[
 'Сестра ноль|Нөлінші әпке|Patient Zero','Бастион|Қамал|Bastion','Экспресс|Экспресс|Express',
 'Орбита|Орбита|Orbit','Чумная мать|Індет анасы|Plague Mother','Химера|Химера|Chimera',
 'Печь|Пеш|Furnace','Иней|Қырау|Frost','Эхо|Жаңғырық|Echo','Королева|Патшайым|Queen'
];
const perks=[
 ['🔥','Зажигание|Тұтану|Incendiary','Горение 2 с|2 с жанады|Burn for 2s'],
 ['❄','Заморозка|Мұздату|Frost','Замедляет врага|Жауды баяулатады|Slow on hit'],
 ['ϟ','Цепная молния|Тізбекті найзағай|Chain lightning','Разряд между целями|Нысандарға ток өтеді|Arcs to nearby targets'],
 ['◈','Щит|Қалқан|Shield','Заряд каждые 10 с|Әр 10 с заряд|Recharges every 10s'],
 ['♥','Вампиризм|Қан сору|Leech','Лечение за убийства|Жеңіс үшін ем|Heal on kills'],
 ['✹','Разрывные пули|Жарылғыш оқ|Explosive','Урон по площади|Аумаққа зақым|Splash damage'],
 ['➹','Рикошет|Серпілген оқ|Ricochet','Отскок от стен|Қабырғадан серпіледі|Bounce off walls'],
 ['◎','Двойной выстрел|Қос ату|Multishot','Дополнительный снаряд|Қосымша оқ|Additional projectile'],
 ['⊕','Магнит|Магнит|Magnet','Радиус сбора +90|Жинау аумағы +90|Pickup range +90'],
 ['➤','Ракеты|Зымырандар|Missiles','Самонаведение|Автоматты көздеу|Homing rockets']
];
const powers=['ЭМИ|ЭМИ|EMP','Щит|Қалқан|Shield','Мороз|Аяз|Frost'];
const titles=['Новобранец|Сарбаз|Recruit','Ефрейтор|Ефрейтор|Corporal','Сержант|Сержант|Sergeant','Лейтенант|Лейтенант|Lieutenant','Капитан|Капитан|Captain','Майор|Майор|Major','Полковник|Полковник|Colonel','Генерал|Генерал|General'];
const chapterOf=n=>Math.floor((n-1)/5);
const operations=['purge','scan','nest','guard','boss'];
const dayNumber=()=>Math.floor(Date.parse(todayLocal()+'T00:00:00Z')/86400000);
function spec(){
  const m=state.mode,d=dayNumber(),n=state.selectedSector;
  const region=m==='daily'?d%10:chapterOf(n);
  const op=m==='daily'?operations[d%5]:m==='campaign'?operations[(n-1)%5]:m;
  return {op,region,n,layout:m==='daily'?d:n};
}
function randomSource(seed){
  let x=seed>>>0;
  return ()=>{x=(Math.imul(x,1664525)+1013904223)>>>0;return x/4294967296;};
}
function content(){
  SECTORS.length=0;
  for(let n=1;n<=50;n++){
    const i=chapterOf(n);
    SECTORS.push({id:n,target:12+Math.floor(n*.62),bosses:+(n%5===0),nests:2+Math.floor(i/3),
      barrels:4+i%4,reward:130+32*n,spawnRate:Math.max(15,43-Math.floor(.6*n)),hpMult:1+(n-1)*.034,walls:[]});
  }
  const extra=[
    ['Viper',24,6,1,140,'venom'],['Pulse',45,14,2,84,'shock'],['Meteor',92,33,1,40,'blast'],
    ['Tundra',31,10,1,140,'ice'],['Hornet',10,3,1,300,'crit'],['Cobra',18,21,8,66,'venom'],
    ['Volt',53,15,1,120,'shock'],['Saber',46,8,1,120,'pierce'],['Nova',23,14,4,90,'blast'],
    ['Ember',16,4,2,200,'fire'],['Spectre',115,22,1,50,'crit'],['Rift',39,10,2,100,'pierce'],
    ['Helix',22,5,2,220,'ice'],['Hammer',170,32,1,40,'blast'],['Arc-7',42,7,2,165,'shock'],
    ['Sol',55,6,1,200,'fire'],['Avalanche',36,16,6,126,'ice'],['Omega',160,16,1,96,'pierce']
  ];
  extra.forEach(([name,dmg,rate,pellets,maxAmmo,effect],j)=>{
    const i=WEAPONS.length;
    WEAPONS.push({id:'g'+i,name,short:name,dmg,rate,pellets,spread:pellets>2?.42:.07,spd:13,
      color:['#beff80','#89ccff','#ffc579','#67e8f9','#ff74b9'][j%5],ammo:maxAmmo,maxAmmo,
      ammoPrice:40+5*j,price:440+j*105,effect,pierce:effect==='pierce',unlocked:false});
    labels.guns.forEach(list=>list.push(name));
  });
  for(let i=8;i<=30;i++){
    const money=i%5===0?500+i*15:100+10*i;
    DAILY_REWARDS.push({day:i,money,label:'$'+money});
  }
  labels.dailyTitle=['Бонус за вход • 30 дней','Күнделікті бонус • 30 күн','Daily rewards • 30 days'];
}
const rarity=['#cdded2','#65dcff','#d5a3ff','#ffc04f'];
const tier=i=>i>=21?3:i>=13?2:i>=6?1:0;
const mods=['Прицел|Көздеуіш|Scope','Магазин|Оқжатар|Magazine','Глушитель|Бәсеңдеткіш|Suppressor'];
const kit=['Шлем|Дулыға|Helmet','Бронепластины|Сауыт|Plates','Боевой дрон|Жауынгер дрон|Attack drone'];
const slots=['helmet','plate','drone'];
const maxAmmoFor=i=>Math.round(WEAPONS[i].baseAmmo*(meta.mods[i]&2?1.5:1));
function readMeta(d){
  const defaults={stars:{},guns:{},mods:{},seen:{},claims:{},daily:{},weekly:{},season:{},runs:[],chest:0,
    mines:3,lasers:2,power:0,helmet:0,plate:0,drone:0,shake:true};
  const m=Object.assign(defaults,d?.roy2||{});
  if(d?.completed&&!d.roy2)state.unlockedSector=6;
  if(!d?.roy2)state.completed=false;
  WEAPONS.forEach((w,i)=>{w.baseAmmo=w.maxAmmo;if(m.mods[i]&2)w.maxAmmo=Math.round(w.baseAmmo*1.5);});
  return m;
}
let meta, run=null;


// Each chapter starts with a distress call and ends with a named target.
// Between them the relays, nests and defense objectives advance the story.
const briefings=[
 [
  'Включите связь с тремя палатами.|Үш палатамен байланыс орнатыңыз.|Reconnect three wards.',
  'Вентиляция разносит споры по палатам.|Желдеткіш спораларды таратып жатыр.|Spores are spreading through the vents.',
  'Удержите питание операционной.|Ота бөлмесін қуатпен қамтыңыз.|Keep the operating room online.'
 ],[
  'Найдите частоту военного конвоя.|Әскери колоннаның жиілігін табыңыз.|Find the convoy frequency.',
  'Расчистите ангары для конвоя.|Колоннаға жол ашу үшін ангарларды тазалаңыз.|Clear the hangars for the convoy.',
  'Прикройте запуск бронепоезда.|Бронды пойызды қорғаңыз.|Cover the armored train as it leaves.'
 ],[
  'Переведите стрелки на запасной путь.|Пойызды қосалқы жолға бұрыңыз.|Switch the train to the bypass.',
  'Выводок перегородил тоннель.|Төлдер туннельді бөгеп тастады.|The brood has sealed the tunnel.',
  'Не дайте погаснуть огням платформы.|Перрон шамдарын қорғаңыз.|Keep the platform lights on.'
 ],[
  'Сведите три антенны в одну сеть.|Үш антеннаны бір желіге қосыңыз.|Link the three antennas.',
  'Рой проник в шлюзы станции.|Үйір станция шлюздеріне кірді.|The swarm is inside the airlocks.',
  'Защитите маяк до конца передачи.|Хабар жіберілгенше маякты қорғаңыз.|Keep the beacon broadcasting.'
 ],[
  'Включите сирены в пустых кварталах.|Бос аудандарда дабыл қосыңыз.|Trigger the sirens in the empty blocks.',
  'Освободите проезд к мосту.|Көпірге апаратын жолды ашыңыз.|Clear the approach to the bridge.',
  'Удержите мост до прохода колонны.|Колонна өткенше көпірді қорғаңыз.|Hold the bridge for the convoy.'
 ],[
  'Соберите три части формулы.|Формуланың үш бөлігін жинаңыз.|Recover three formula fragments.',
  'Уничтожьте заражённые культуры.|Зақымдалған дақылдарды жойыңыз.|Destroy the contaminated cultures.',
  'Дождитесь синтеза первой дозы.|Алғашқы доза дайын болғанша күтіңіз.|Protect the first dose during synthesis.'
 ],[
  'Перекройте три аварийных клапана.|Үш апаттық клапанды жабыңыз.|Close the emergency valves.',
  'Очистите шахты у плавильных печей.|Пеш жанындағы шахталарды тазалаңыз.|Clear the furnace shafts.',
  'Прикройте перезапуск конвейера.|Конвейерді қайта іске қосуға көмектесіңіз.|Cover the conveyor restart.'
 ],[
  'Подайте ток на три обогревателя.|Үш жылытқышқа ток беріңіз.|Restore power to the heaters.',
  'Рой оттаял вместе с оборудованием.|Мұз еріп, үйір оянды.|The thaw has awakened the swarm.',
  'Защитите сервер до выгрузки карты.|Карта жүктелгенше серверді қорғаңыз.|Keep the server online for the map transfer.'
 ],[
  'Запустите подземные датчики.|Жерасты датчиктерін іске қосыңыз.|Activate the underground sensors.',
  'Откройте проход к нижнему ярусу.|Төменгі қабатқа жол ашыңыз.|Break through to the lower caverns.',
  'Сохраните питание подъёмника.|Көтергіштің қуат көзін қорғаңыз.|Keep the lift powered.'
 ],[
  'Определите координаты королевы.|Патшайымның орнын анықтаңыз.|Triangulate the queen’s position.',
  'Отрежьте королеву от выводка.|Патшайымды төлдерінен оқшаулаңыз.|Cut the queen off from her brood.',
  'Защитите распылитель антидота.|У қайтарғыш бүріккішін қорғаңыз.|Protect the antidote disperser.'
 ]
];
function briefing(n){
  const region=chapterOf(n),step=(n-1)%5;
  if(step===0)return tr(regions[region][1]);
  if(step===4)return tr('Цель операции|Операция мақсаты|Priority target')+' • '+tr(queens[region]);
  return tr(briefings[region][step-1]);
}
