// nextAt is an absolute deadline so progress survives backgrounding and restarts.
const lifeBank = (() => {
  const max = 5, interval = 15 * 60 * 1000;
  let count = max, nextAt = 0;
  function tick(now = Date.now()) {
    if (count === max) { nextAt = 0; return false; }
    if (!nextAt || nextAt > now + interval) {
      nextAt = now + interval;
      return true;
    }
    if (now < nextAt) return false;
    const earned = 1 + Math.floor((now - nextAt) / interval);
    count = Math.min(max, count + earned);
    nextAt = count === max ? 0 : nextAt + earned * interval;
    return true;
  }
  return {
    max, tick,
    get count() { return count; },
    snapshot() { return { count, nextAt }; },
    load(data) {
      if (!Number.isInteger(data?.count) || data.count < 0 || data.count > max) return;
      count = data.count;
      nextAt = Number.isSafeInteger(data.nextAt) && data.nextAt > 0 ? data.nextAt : 0;
      tick();
    },
    lose() {
      const now = Date.now();
      tick(now);
      if (count === max) nextAt = now + interval;
      count = Math.max(0, count - 1);
    },
    restore(amount) {
      tick();
      count = Math.min(max, count + amount);
      if (count === max) nextAt = 0;
    },
    remaining() {
      const sec = Math.max(0, Math.ceil((nextAt - Date.now()) / 1000));
      return String(Math.floor(sec / 60)).padStart(2,'0') + ':' + String(sec % 60).padStart(2,'0');
    }
  };
})();

function setupLives() {
  for (const row of document.querySelectorAll('.lifeRow')) {
    const hearts = '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M12 21 3.2 12C-2 6.6 5.7-1.1 11 4.4l1 1.1 1-1.1C18.3-1.1 26 6.6 20.8 12Z"/></svg>';
    row.innerHTML = '<div class="lifeStock"><div class="hearts">'+hearts.repeat(lifeBank.max)+'</div><b></b></div><span class="lifeClock"></span><button type="button" class="lifeAd" data-i18n="refillLives" hidden></button>';
    row.querySelector('.lifeAd').onclick = refillLives;
  }
  setInterval(() => {
    if (!document.hidden && state.screen !== 'playing' && lifeBank.count < lifeBank.max) renderLives();
  }, 1000);
}

function renderLives() {
  if (lifeBank.tick()) save();
  const count = lifeBank.count, full = count === lifeBank.max;
  const time = full ? '' : lifeBank.remaining();
  for (const row of document.querySelectorAll('.lifeRow')) {
    row.classList.toggle('emptyStock', !count);
    row.querySelectorAll('svg').forEach((heart, i) => heart.classList.toggle('filled',i<count));
    row.querySelector('b').textContent = count + '/' + lifeBank.max;
    row.querySelector('.lifeStock').setAttribute('aria-label', t('lives')+' '+count+' / '+lifeBank.max);
    row.querySelector('.lifeClock').textContent = full ? t('lives') : '+1 · '+time;
    row.querySelector('.lifeAd').hidden = full || !HAS_ANDROID;
  }
  $('playBtn').disabled = $('restartBtn').disabled = !count;
  $('playLabel').hidden = !!count;
  $('playMission').hidden = !count;
}

function canStartRun() {
  renderLives();
  if (lifeBank.count) return true;
  notifyUser(t('emptyLives')+' · +1 '+lifeBank.remaining());
  return false;
}

function refillLives() {
  if (!HAS_ANDROID || document.body.classList.contains('no-video') || AdManager.activeAd) return;
  renderLives();
  if (lifeBank.count === lifeBank.max || !['menu','gameover'].includes(state.screen)) return;
  AdManager.showRewarded('refill_lives', t('refillLives'), () => {
    lifeBank.restore(lifeBank.max);
    save();
    renderLives();
    notifyUser(t('livesRestored'));
  });
}
