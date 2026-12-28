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
    for name in ['settingsBtn','openShopBtn','bonusBtn','openLeadersBtn','homeBtn']:
        page.locator('#'+name).tap()
        check(page, f"document.querySelector('#bottomNav [aria-current]').id==='{name}'")
    for lang in ['ru','kk','en']:
        page.evaluate("lang=>{state.lang=lang;applyLang();renderSectorPicker();}",lang)
        check(page, """[...document.querySelectorAll('#bottomNav button,#menuOverlay button')].every(b=>{
          const r=b.getBoundingClientRect();
          return b.scrollWidth<=b.clientWidth+1 && b.contains(document.elementFromPoint(r.x+r.width/2,r.y+r.height/2))
        })""")
    page.locator('#bonusBtn').tap()
    page.locator('#freeCashBtn').tap()
    check(page, "state.money===120 && !$('notice').hidden")
    page.locator('#homeBtn').tap()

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

def test_runs(page):
    check(page,"""()=>{
        state.mode='campaign'; state.selectedSector=1;
        startGame();
        for(let i=1;i<=5;i++){
            if(state.selectedSector!==i || state.screen!=='playing' || inWall(player.x,player.y))return false;
            stageKills=stageTarget;spiders=[];
            for(let j=0;j<8 && state.screen==='playing';j++){if(boss) boss.hp=0;update()}
            if(state.screen!=='victory') return false;
            vicNextBtn.click();
        }
        return state.screen==='menu' && state.completed && state.unlockedSector===5;
    }""")
    check(page,"""()=>{
        const sample=(night,swarm)=>{
            state.rank=1;state.xp=0;state.nightmare=night;state.selectedSector=1;startGame();
            const old=Math.random;Math.random=()=>0.1;spawnSpider(100,100);Math.random=old;
            const s=spiders[0], hp=s.hp; s.hp=0;swarmTimer=swarm;update();
            return [hp,s.spd,s.dmg,state.runMoney];
        };
        const normal=sample(false,0),hard=sample(true,0),bonus=sample(false,60);
        return hard[0]===54 && hard[1]>normal[1] && hard[2]===12 && bonus[3]===normal[3]*2;
    }""")
    check(page,"""()=>{
        state.mode='survival'; startGame();state.kills=29;update();
        if(state.wave!==3 || !boss)return false;
        boss.hp=0;update();update();
        return !boss && nextBossAt===56;
    }""")
    page.add_init_script("""window.runs=0;window.AndroidAds={
      setBannerVisible(){}, onRunFinished(){runs++},
      maybeShowInterstitial(){window.__onInterstitialClosed()},
      showRewarded(){window.__onAdRewardEarned()}
    }""")
    page.reload()
    check(page,"""()=>{
      state.mode='campaign';startGame();player.invuln=0;hurtPlayer(999);
      reviveBtn.click();player.invuln=0;hurtPlayer(999);restartBtn.click();
      winSector();vicNextBtn.click();return runs===2;
    }""")

if __name__=='__main__':
    with sync_playwright() as pw:
        browser=pw.chromium.launch(executable_path=os.getenv('CHROMIUM'))
        errors=[]
        for w,h in [(320,518),(360,590),(360,730),(412,835)]:
            page=browser.new_page(viewport=dict(width=w,height=h),has_touch=True,is_mobile=True,locale='ru-RU',offline=True)
            page.set_default_timeout(4000)
            page.on('pageerror',lambda e:errors.append(str(e)))
            page.on('request',lambda r:errors.append(r.url) if r.url.startswith('http') else None)
            test_menu(page)
            if h==730:
                test_inputs(page)
                test_save(page)
                test_runs(page)
            assert not errors,errors
            print(w,h,'OK')
            page.close()
        browser.close()
