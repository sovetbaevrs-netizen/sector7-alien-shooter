"""Run the 400-stage progression against the real game in offline Chromium."""
import os
from playwright.sync_api import sync_playwright
from smoke import URL, check

def test_routes(page):
    print("Testing migration",flush=True)
    page.goto(URL)
    page.wait_for_selector('#splash',state='detached')
    page.add_init_script("""if(!sessionStorage.seeded){
      sessionStorage.seeded=1;
      const old={mode:'hunt',selectedSector:9,unlockedSector:12,money:990,
        roy2:{stars:{1:3,8:2}},lifeStock:{count:4,nextAt:Date.now()+900000}};
      localStorage.setItem("sector7_ultimate_v5",JSON.stringify(old));
    }""")
    page.reload()
    check(page,"state.mode==='hunt' && state.selectedSector===1 && state.unlockedSector===1")
    page.evaluate("modeCampaignBtn.click()")
    check(page,"state.selectedSector===9 && state.unlockedSector===12 && meta.stars[8]===2 && lifeBank.count===4 && state.money===990")
    page.add_init_script("if(!sessionStorage.fresh){sessionStorage.fresh=1;localStorage.clear()}")
    page.reload()
    page.wait_for_selector('#splash',state='detached')
    page.evaluate("state.sound=false;SFX.enabled=false;window.layouts=new Set()")
    for mode in page.evaluate("Object.keys(modes)"):
        print(mode,flush=True)
        page.evaluate("""mode=>{
          openHub('modes');
          document.querySelector('[data-act="mode:'+mode+'"]').click();
          if(state.mode!==mode||state.unlockedSector!==1||state.selectedSector!==1)throw Error('route leak');
          openHub('missions');
          if(document.querySelectorAll('#hub [data-sec]:disabled').length!==49)throw Error('locks');
          document.querySelector('#hub [data-sec="1"]').click();
          if(state.mode!==mode)throw Error('wrong mode');
          playBtn.click();
          let last,seen=new Set();
          for(let i=1;i<=50;i++){
            const fail=why=>{throw Error(mode+' S'+i+' '+why)};
            if(run.n!==i||state.screen!=='playing'||state.mode!==mode)fail('wrong level');
            const hash=JSON.stringify(WALLS);
            if(layouts.has(hash)||last?.terrain===run.terrain)fail('same map');
            layouts.add(hash);seen.add(run.terrain);
            if(!clearAt(player.x,player.y,player.r)||spiders.some(s=>!clearAt(s.x,s.y,s.r)))fail('blocked spawn');
            const flow=flowTo(player,18);
            const points=[...vents,...run.nodes,...nests,...barrels,...crates,{x:540,y:180},{x:846,y:342}];
            for(const p of points)if(flow.cost[flow.k(p)]<0)fail('unreachable '+p.x+','+p.y);
            const sc=rankScale();
            if(last&&!(sc.hp>last.hp&&sc.dmg>last.dmg&&sc.spd>last.spd))fail('difficulty');
            last={...sc,terrain:run.terrain};
            switch(run.op){
              case 'guard':run.ticks=stageTarget*60;break;
              case 'scan':for(const p of [...run.nodes]){Object.assign(player,p);director()}break;
              case 'nest':nests=[];break;
              case 'survival':state.kills=stageTarget;break;
              case 'last':if(run.ammo<stageTarget*Math.ceil(30*sc.hp/16))fail('ammo');break;
            }
            stageKills=stageTarget;
            for(let j=0;j<20&&!run.exit;j++){
              director();
              if(boss){
                if(!clearAt(boss.x,boss.y,boss.r))fail('boss spawn');
                if(flowTo(reactor,boss.r).cost[flow.k(boss)]<0)fail('boss path');
                boss.hp=0;run.intro=0;combatStep();run.slow=0;
              }
            }
            if(!run.exit)fail('no exit');
            if(run.op==='survival'&&run.bosses!==stageTarget/28)fail('waves');
            if(run.op==='hunt'&&run.bosses!==10+Math.floor((i-1)/12))fail('boss count');
            run.door=44;director();run.flow=null;
            const exitFlow=flowTo(reactor,12);
            if(exitFlow.cost[exitFlow.k({x:540,y:62})]<0)fail('exit blocked');
            player.x=540;player.y=62;director();
            if(state.screen!=='victory'||!meta.routes[mode].stars[i])fail('no stars');
            if(state.unlockedSector!==Math.min(50,i+1))fail('unlock');
            vicNextBtn.click();
          }
          if(seen.size!==10||state.screen!=='menu')throw Error('route incomplete');
        }""",mode)
        print(mode,'50 OK',flush=True)
    check(page,'layouts.size===400 && lifeBank.count===5')
    page.reload()
    check(page,"Object.values(meta.routes).every(r=>r.open===50&&r.selected===50&&Object.keys(r.stars).length===50)")
    page.evaluate("hubAction('mode:endless');startGame();state.kills=196;director()")
    check(page,"stageTarget===Infinity && !!boss && !run.exit")
    page.evaluate("toBase();hubAction('mode:survival')")
    check(page,"!endless && state.selectedSector===50")

if __name__=='__main__':
    with sync_playwright() as pw:
        browser=pw.chromium.launch(executable_path=os.getenv('CHROMIUM'))
        page=browser.new_page(viewport={'width':360,'height':730},is_mobile=True,has_touch=True,offline=True)
        errors=[]
        page.on('pageerror',lambda e:errors.append(str(e)))
        test_routes(page)
        assert not errors,errors
        browser.close()
