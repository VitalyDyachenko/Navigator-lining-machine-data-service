const $ = selector => document.querySelector(selector);
const number = (value, decimals = 0) => new Intl.NumberFormat('ru-RU', { maximumFractionDigits: decimals }).format(value);
const date = value => value.split('-').reverse().join('.');
const set = (id, value) => { $(`#overview-${id}`).textContent = value; };
const statuses = { DONE: ['ready', 'Готово'], ANALYZING: ['pending', 'Обрабатывается'], ERROR: ['error', 'Ошибка'] };

function historyLink(period, status = '') {
  return `#works?${new URLSearchParams({ view: 'uploads', ...period, status })}`;
}

function difference(id, current, previous, percent = false) {
  const node = $(`#overview-${id}`);
  node.className = '';
  if (!Number.isFinite(current) || !Number.isFinite(previous)) { node.textContent = 'Сравнение недоступно'; return; }
  const delta = current - previous;
  if (Math.abs(delta) < 0.000001) { node.textContent = 'Без изменений'; return; }
  if (percent && previous === 0) { node.textContent = 'Нет базы для сравнения'; return; }
  const amount = percent ? delta / previous * 100 : delta;
  node.textContent = `${amount > 0 ? '+' : '−'}${number(Math.abs(amount), percent ? 1 : 0)}${percent ? '%' : ''} к прошлому периоду`;
  node.className = amount > 0 ? 'positive' : 'negative';
}

function renderRecent(result) {
  const list = $('#overview-recent');
  list.replaceChildren();
  if (result.error || result.data.works.length === 0) {
    const empty = document.createElement('li');
    empty.className = 'overview-empty';
    empty.textContent = result.error ? 'Не удалось получить последние загрузки.' : 'За выбранный период комплектов нет.';
    list.append(empty);
    return;
  }
  for (const work of result.data.works) {
    const item = document.createElement('li');
    const time = document.createElement('time');
    time.dateTime = work.uploadTime;
    time.textContent = new Intl.DateTimeFormat('ru-RU', { dateStyle: 'short', timeStyle: 'short' }).format(new Date(work.uploadTime));
    const name = document.createElement('strong'); name.textContent = work.filename;
    const detail = document.createElement('p'); detail.textContent = `Работа №${work.id} · .srv / .prm / .crm`;
    const [style, label] = statuses[work.status];
    const badge = document.createElement('span'); badge.className = `badge ${style === 'ready' ? '' : style}`;
    badge.textContent = label;
    item.append(time, name, detail, badge);
    if (work.status === 'ERROR' && work.statusDescription) {
      const reason = document.createElement('p'); reason.className = 'recent-error'; reason.textContent = work.statusDescription; item.append(reason);
    }
    list.append(item);
  }
}

export const overviewView = {
  period: () => $('#overview-period').value,
  onChange(handler) {
    $('#overview-period').addEventListener('change', handler);
    $('#overview-refresh').addEventListener('click', handler);
  },
  loading(period) {
    $('#overview-screen').setAttribute('aria-busy', 'true');
    set('range', `${date(period.current.from)} — ${date(period.current.to)}`);
    set('comparison', `Сравнение с ${date(period.previous.from)} — ${date(period.previous.to)}: предыдущие ${period.days} дн. той же длительности.`);
    for (const id of ['completed', 'distance', 'pending', 'errors', 'alignment', 'level', 'pending-badge', 'errors-badge', 'done-badge']) set(id, '—');
    for (const id of ['completed-change', 'distance-change', 'alignment-count', 'level-count']) set(id, '');
    set('error-detail', 'Причина доступна в истории загрузок.');
    set('message', 'Получаем данные обзора…');
    $('#overview-message').classList.remove('has-error');
    $('#overview-recent').replaceChildren();
    for (const [id, status] of [['errors-link', 'ERROR'], ['pending-link', 'ANALYZING'], ['done-link', 'DONE'], ['history-link', '']]) {
      $(`#overview-${id}`).href = historyLink(period.current, status);
    }
  },
  error(message) {
    $('#overview-screen').setAttribute('aria-busy', 'false');
    set('message', `${message} Нажмите «Обновить», чтобы повторить запрос.`);
    $('#overview-message').classList.add('has-error');
  },
  render(result) {
    $('#overview-screen').setAttribute('aria-busy', 'false');
    const completed = result.completed.data;
    if (completed) {
      set('completed', number(completed.count));
      for (const [key, metric] of [['alignment', completed.alignment], ['level', completed.level]]) {
        set(key, metric.value === null ? 'Нет данных' : `${number(metric.value, 4)} мм`);
        set(`${key}-count`, `Рассчитано: ${number(metric.count)} из ${number(completed.count)}`);
      }
    }
    const distance = result.distance.data;
    if (distance) set('distance', `${number(distance.current, 3)} км`);
    difference('completed-change', completed?.count, result.previous.data);
    difference('distance-change', distance?.current, distance?.previous, true);
    for (const key of ['pending', 'errors', 'done']) {
      const data = result[key].data;
      if (data) {
        if (key !== 'done') set(key, number(data.totalElements));
        set(`${key}-badge`, `${number(data.totalElements)} компл.`);
      }
    }
    const errors = result.errors.data;
    if (errors) set('error-detail', errors.totalElements === 0 ? 'Ошибок обработки за этот период нет.'
      : errors.works[0]?.statusDescription || 'Причина доступна в истории загрузок.');
    renderRecent(result.recent);
    const names = { completed: 'работы и RMS', previous: 'сравнение количества работ', distance: 'километры', pending: 'очередь', errors: 'ошибки обработки', done: 'готовые комплекты', recent: 'последние загрузки' };
    const failed = Object.entries(result).filter(([, value]) => value.error);
    $('#overview-message').classList.toggle('has-error', failed.length > 0);
    set('message', failed.length ? `Не удалось получить: ${failed.map(([key]) => names[key]).join(', ')}. ${failed[0][1].error} Нажмите «Обновить».`
      : `Обновлено в ${new Intl.DateTimeFormat('ru-RU', { timeStyle: 'short' }).format(new Date())}${result.pending.data.totalElements > 0 ? ' · Автообновление каждые 15 секунд' : ''}`);
  },
};
