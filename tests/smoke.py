"""Run with Python + playwright. CHROMIUM may specify a local Chromium binary."""
import os
from pathlib import Path
from playwright.sync_api import sync_playwright

URL = (Path(__file__).resolve().parents[1] / 'app/src/main/assets/index.html').as_uri()

def check(page, expression):
    assert page.evaluate(expression), expression

def test_menu(page):
    page.goto(URL)
    page.wait_for_selector('#splash',state='hidden')
    check(page, "document.title==='ROY 7' && !HAS_ANDROID")
    check(page,"lifeBank.count===5 && $('baseLives').querySelector('.lifeAd').hidden")
    for name in ['settingsBtn','openShopBtn','bonusBtn','openLeadersBtn','homeBtn']:
        page.locator('#'+name).tap()
        check(page, f"document.querySelector('#bottomNav [aria-current]').id==='{name}'")
    for lang in ['ru','kk','en']:
        page.evaluate("lang=>{state.lang=lang;applyLang();renderSectorPicker();}",lang)
        check(page, """[...document.querySelectorAll('#bottomNav button,#menuOverlay button:not([hidden])')].every(b=>{
          const r=b.getBoundingClientRect();
          return b.scrollWidth<=b.clientWidth+1 && b.contains(document.elementFromPoint(r.x+r.width/2,r.y+r.height/2))
        })""")
    page.locator('#bonusBtn').tap()
    page.locator('#freeCashBtn').tap()
    check(page, "state.money===120 && !$('notice').hidden")
    page.locator('#homeBtn').tap()

def test_lives(page):
    page.add_init_script("""window.fakeTime=1800000000000;Date.now=()=>fakeTime;
        window.AndroidAds={setBannerVisible(){},onRunFinished(){},
          showRewarded(key){window.lastVideo=key},
          maybeShowInterstitial(){__onInterstitialClosed()}};
        window.loseRun=()=>{run.shield=0;player.invuln=0;hurtPlayer(999);hurtPlayer(999)};""")
    page.reload()
    page.wait_for_selector('#splash',state='detached')
    check(page,"""()=>{
        setAdOptions(false,true);
        startGame();winSector();toBase();
        if(lifeBank.count!==5)return false;
        for(let i=4;i>=0;i--){
            startGame();loseRun();
            if(state.screen!=='gameover'||lifeBank.count!==i||!reviveBtn.checkVisibility())return false;
            if(i)menuBtn.click();
        }
        return restartBtn.disabled&&playBtn.disabled&&$('lossLives').querySelector('.lifeAd').checkVisibility();
    }""")
    page.locator('#lossLives .lifeAd').tap()
    check(page,"lastVideo==='refill_lives' && AdManager.activeAd && lifeBank.count===0")
    page.evaluate("__onAdRewardCancelled();__onAdRewardEarned();menuBtn.click();startGame();openShopBtn.click();shopPlayBtn.click()")
    check(page,"state.screen==='menu' && lifeBank.count===0 && !AdManager.activeAd && $('homeBtn').hasAttribute('aria-current')")
    page.reload()
    page.wait_for_selector('#splash',state='detached')
    check(page,"playBtn.disabled && lifeBank.count===0 && !$('baseLives').querySelector('.lifeAd').checkVisibility()")
    page.evaluate("fakeTime+=899999;renderLives()")
    check(page,"lifeBank.count===0 && lifeBank.remaining()==='00:01'")
    page.evaluate("fakeTime++;renderLives()")
    check(page,"lifeBank.count===1 && !playBtn.disabled")
    page.evaluate("backgroundGame();fakeTime+=1830000;foregroundGame()")
    check(page,"lifeBank.count===3 && lifeBank.remaining()==='14:30'")
    page.evaluate('setAdOptions(false,true)')
    page.locator('#baseLives .lifeAd').tap()
    page.evaluate('__onAdRewardEarned()')
    check(page,"lifeBank.count===5 && lifeBank.snapshot().nextAt===0 && $('baseLives').querySelector('.lifeAd').hidden")
    page.evaluate("startGame();loseRun();__onAdRewardEarned()")
    check(page,"lifeBank.count===4")
    page.locator('#reviveBtn').tap()
    page.evaluate("__onAdRewardEarned()")
    check(page,"lastVideo==='revive' && state.screen==='playing' && lifeBank.count===5")
    page.evaluate("loseRun()")
    check(page,"!reviveBtn.checkVisibility() && lifeBank.count===4")
    page.evaluate("menuBtn.click();startGame();pauseBtn.click();pauseExitBtn.click()")
    check(page,"lifeBank.count===4 && state.screen==='menu'")
    page.evaluate("fakeTime+=86400000;renderLives()")
    check(page,"lifeBank.count===5 && lifeBank.snapshot().nextAt===0")

def test_cutout(page):
    # 720 × 1600 physical pixels with a 68 px high camera area.
    page.evaluate("setTopCutout(68,316,404);openShopBtn.click()")
    check(page, """() => {
        const shop=$('shopOverlay'), close=$('closeShopBtn');
        return shop.getBoundingClientRect().top===0 && close.getBoundingClientRect().top===12 &&
            shop.classList.contains('camera-between') &&
            $('bottomNav').getBoundingClientRect().bottom===innerHeight;
    }""")
    for bounds in ['68,0,124','68,118,602','68,0,0']:
        page.evaluate('setTopCutout('+bounds+')')
        check(page, """$('shopOverlay').getBoundingClientRect().top===0 &&
            $('closeShopBtn').getBoundingClientRect().top===34""")
    page.locator('#closeShopBtn').tap()
    check(page, "$('menuOverlay').firstElementChild.getBoundingClientRect().top>=34")
    page.evaluate('startGame()')
    check(page, "$('pauseBtn').getBoundingClientRect().top>=34")
    page.evaluate('toBase();setTopCutout(0,0,0);openShopBtn.click()')
    check(page, "$('closeShopBtn').getBoundingClientRect().top===12")
    page.locator('#closeShopBtn').tap()

def test_inputs(page):
    page.locator('#playBtn').tap()
    check(page,"state.screen==='playing' && !$('bottomNav').checkVisibility()")
    session=page.context.new_cdp_session(page)
    def point(name, pid, dx=0):
        r=page.locator('#'+name).bounding_box()
        return dict(x=r['x']+r['width']/2+dx,y=r['y']+r['height']/2,id=pid)
    stick=point('joyBase',1,38)
    grenade=point('btnGrenade',2)
    for kind,points in [('touchStart',[stick]),('touchStart',[stick,grenade]),('touchEnd',[])]:
        session.send('Input.dispatchTouchEvent',dict(type=kind,touchPoints=points))
        page.wait_for_timeout(100)
    check(page,'player.x>540 && state.gear.grenades===1 && !joy.active')
    page.locator('#btnGrenade').tap()
    check(page,'state.gear.grenades===0')
    page.evaluate('backgroundGame();foregroundGame()')
    check(page,'state.paused')
    page.locator('#pauseExitBtn').tap()
    check(page,"state.screen==='menu'")

def test_save(page):
    page.evaluate("""settingsBtn.click();langBtn.click();gfxBtn.click();soundToggle.click();fpsBtn.click();
        openShopBtn.click();document.querySelector('[data-buy="1"]').click();""")
    check(page,'state.money===10 && WEAPONS[1].ammo===72')
    page.reload()
    check(page,"state.screen==='menu' && state.lang==='ru' && state.ecoGfx && !state.sound && !state.fps && WEAPONS[1].ammo===72")
    page.evaluate("startGame();WEAPONS[1].ammo=19;backgroundGame()")
    page.reload()
    check(page,"WEAPONS[1].ammo===19 && !state.paused && state.screen==='menu'")
    page.evaluate("grantDaily(1);grantDaily(1)")
    check(page,"state.money===90 && state.dailyDay===1")

def test_progression(page):
    page.add_init_script("""if(!sessionStorage.seeded){
      sessionStorage.seeded=1;
      localStorage.setItem('sector7_ultimate_v5',JSON.stringify({completed:true,unlockedSector:5,
      selectedSector:5,lang:'ru',money:50000,sound:false,claimedMedals:['b1'],
      stats:{bossKills:1},unlockedWeapons:['smg','shotgun'],ammo:{shotgun:53}}))}""")
    page.reload()
    check(page,"""()=>{
      if(state.completed||state.unlockedSector!==6||WEAPONS[1].ammo!==53)return false;
      if(WEAPONS.length!==25||DAILY_REWARDS.length!==30||species.length!==15)return false;
      for(const id of ['history','codex','modes','missions','career','kit','season','challenges','achievements']){
        openHub(id);
        if(!$('hubContent').textContent.trim())throw new Error(id);
      }
      if(claimActions.length!==100||!meta.claims.badge1)return false;
      closeHub();openShopBtn.click();
      document.querySelectorAll('.bench')[1].click();
      for(let i=0;i<22;i++)hubAction('level');
      for(let i=0;i<3;i++)hubAction('mod:'+i);
      hubAction('equip');homeBtn.click();
      freeChest();const cash=state.money;freeChest();
      return state.money===cash&&meta.chest>Date.now()&&meta.guns[1]===20;
    }""")
    page.reload()
    check(page,"meta.mods[1]===7 && WEAPONS[1].ammo===108 && WEAPONS[1].maxAmmo===108")
    page.add_init_script("localStorage.clear()")
    page.reload()

def test_runs(page):
    check(page,"""()=>{
        state.mode='campaign';state.selectedSector=1;state.sound=false;SFX.enabled=false;
        startGame();
        for(let i=1;i<=50;i++){
            if(state.selectedSector!==i || state.screen!=='playing' || inWall(player.x,player.y))
                throw new Error('Mission '+i);
            switch(run.op){
              case 'scan':for(const p of [...run.nodes]){Object.assign(player,p);update()}break;
              case 'nest':for(const n of nests)n.hp=0;update();break;
              case 'guard':run.ticks=stageTarget*60-1;break;
              case 'boss':
                stageKills=stageTarget;
                for(let j=0;j<=Math.floor((i-1)/20);j++){
                  update();
                  if(boss.id!==i/5-1)throw new Error('Wrong boss');
                  draw();run.intro=0;boss.hp=0;update();run.slow=0;
                }
                break;
              case 'purge':stageKills=stageTarget;break;
            }
            update();draw();
            if(!run.exit||state.screen!=='playing')throw new Error('Missing exit '+i);
            player.x=540;player.y=135;keys.KeyW=true;
            for(let j=0;j<75&&state.screen==='playing';j++)update();
            keys.KeyW=false;
            if(state.screen!=='victory'||!meta.stars[i])throw new Error('Evacuation '+i);
            vicNextBtn.click();
        }
        return state.screen==='menu' && state.completed && state.unlockedSector===50 &&
          meta.runs.length===30 && state.stats.wins===50 && state.stats.bossKills===18;
    }""")
    check(page,"""()=>{
        const sample=(night,swarm)=>{
            state.rank=1;state.xp=0;state.nightmare=night;state.selectedSector=1;startGame();
            spawnSpider(100,100,0);
            const s=spiders[0], hp=s.hp; s.hp=0;swarmTimer=swarm;update();
            return [hp,s.spd,s.dmg,state.runMoney];
        };
        const normal=sample(false,0),hard=sample(true,0),bonus=sample(false,60);
        return hard[0]===54 && hard[1]>normal[1] && hard[2]===12 && bonus[3]===normal[3]*2;
    }""")
    check(page,"""()=>{
        state.mode='survival'; startGame();state.kills=29;update();
        if(state.wave!==3 || !boss)return false;
        run.intro=0;boss.hp=0;update();
        return !boss && nextBossAt===56;
    }""")
    check(page,"""()=>{
        for(const mode of Object.keys(modes)){
            state.mode=mode;startGame();update();draw();
            if(mode==='swarm'&&spiders.length!==220)return false;
            if(mode==='last'){run.ammo=0;update();if(state.screen!=='gameover')return false;}
            if(mode==='guard'){run.core=0;update();if(state.screen!=='gameover')return false;}
            if(mode==='daily'){
              const map=JSON.stringify(WALLS);winSector();if(state.lastVicReward!==650)return false;
              startGame();if(JSON.stringify(WALLS)!==map)return false;
              winSector();if(state.lastVicReward!==200)return false;
            }
            if(mode==='hunt'){
              for(let i=0;i<10;i++){
                if(boss?.id!==i)throw new Error('Rush '+i);
                run.intro=0;boss.cd=1;update();draw();
                boss.hp=0;update();run.slow=0;update();
              }
              if(!run.exit)return false;
            }
            toBase();
        }
        return true;
    }""")
    check(page,"""()=>{
        state.mode='campaign';startGame();
        const x=player.x;
        joy.active=true;joy.x=1;joy.y=0;
        run.points=70;update();const ticks=run.ticks;update();
        if(run.level!==2||run.ticks!==ticks+1||!joy.active||player.x<=x||state.paused)return false;
        if($('perks')||run.perks.reduce((a,b)=>a+b)!==1)return false;
        pauseBtn.click();
        if(!state.paused||activePerks.hidden||activePerks.childElementCount!==1)return false;
        resumeBtn.click();
        if(state.paused)return false;
        meta.power=1;useTool('powerBtn');useTool('mineBtn');useTool('laserBtn');
        if(run.shield<3||run.traps.length!==2)return false;
        damageWall(WALLS.find(w=>w.kind==='cache'),100);
        player.x=983;player.y=365;update();update();
        if(run.secrets!==1||state.runMoney!==125)return false;
        for(let i=0;i<15;i++)spawnSpider(810,365,i);
        for(const s of spiders)s.delay=0;
        run.perks.fill(1);meta.drone=1;
        for(let i=0;i<100&&state.screen==='playing';i++){
          update();
          if(i%20===0)draw();
        }
        if(!run.shots)return false;
        run.perks.fill(4);run.perks[3]=3;
        const shield=run.shield;
        grantRandomPerk();grantRandomPerk();
        return run.shield===shield+1&&run.perks.every(level=>level===4);
    }""")
    page.add_init_script("""window.runs=0;window.AndroidAds={
      setBannerVisible(visible,records){window.slot=visible?(records?"native_feed":"banner_home"):"off"}, onRunFinished(){runs++},
      maybeShowInterstitial(){window.__onInterstitialClosed()},
      showRewarded(){window.__onAdRewardEarned()}
    }""")
    page.reload()
    page.wait_for_selector('#splash',state='detached')
    check(page,"""()=>{
      if(slot!=='banner_home'||document.getElementById('privacyAdsBtn'))return false;
      openLeadersBtn.click();if(slot!=='native_feed')return false;
      settingsBtn.click();if(slot!=='off'||!googleConsentBtn.hidden)return false;
      homeBtn.click();if(slot!=='banner_home')return false;
      let paid=0;
      setAdOptions(false,true);
      AdManager.showRewarded('free_cash','test',()=>paid++);
      __onAdRewardEarned();
      if(paid!==1||AdManager.activeAd)return false;
      setAdOptions(false,false);
      if(!document.body.classList.contains('no-video'))return false;
      setAdOptions(false,true);
      state.mode='campaign';startGame();if(slot!=='off')return false;player.invuln=0;hurtPlayer(999);
      reviveBtn.click();player.invuln=0;hurtPlayer(999);restartBtn.click();
      winSector();vicNextBtn.click();return runs===2;
    }""")

if __name__=='__main__':
    with sync_playwright() as pw:
        browser=pw.chromium.launch(executable_path=os.getenv('CHROMIUM'))
        errors=[]
        for w,h in [(320,518),(360,590),(360,730),(360,800),(412,835)]:
            page=browser.new_page(viewport=dict(width=w,height=h),has_touch=True,is_mobile=True,locale='ru-RU',offline=True,
                                  device_scale_factor=2 if h==800 else 1)
            page.set_default_timeout(4000)
            page.on('pageerror',lambda e:errors.append(str(e)))
            page.on('request',lambda r:errors.append(r.url) if r.url.startswith('http') else None)
            test_menu(page)
            if h==590:
                test_lives(page)
            if h==800:
                test_cutout(page)
            if h==730:
                test_inputs(page)
                test_save(page)
                test_progression(page)
                test_runs(page)
            assert not errors,errors
            print(w,h,'OK')
            page.close()
        browser.close()
