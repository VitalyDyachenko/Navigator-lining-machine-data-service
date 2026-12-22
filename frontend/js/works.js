import { fetchWorks, fetchWorkOptions } from './works-data.js';
import { fetchWorkHistory } from './api.js';
import { rememberWork } from './work-data.js';

const $ = id => document.getElementById(id);
const statusNames = { DONE: 'Готово', ANALYZING: 'Обрабатывается', ERROR: 'Ошибка обработки' };
const number = value => value == null ? 'Нет данных' : new Intl.NumberFormat('ru-RU', { maximumFractionDigits: 4 }).format(value);
// Дата выправки не содержит часового пояса: сохраняем дату и время из файлов.
function date(value, uploaded = false) {
  if (!value) return 'Нет данных';
  if (uploaded) return new Intl.DateTimeFormat('ru-RU', { dateStyle: 'short', timeStyle: 'short' }).format(new Date(value));
  return value.slice(0, 10).split('-').reverse().join('.') + ' ' + value.slice(11, 16);
}
function node(tag, text, className = '') {
  const element = document.createElement(tag);
  element.textContent = text;
  element.className = className;
  return element;
}

export function connectWorks() {
  let page = 0;
  let filters = {};
  let uploads = false;
  let controller;
  let optionsController;
  let timer;
  let lastRoute;
  const visible = () => location.hash.split('?')[0] === '#works' && !document.hidden;

  function readFilters() {
    const machine = JSON.parse($('works-machine').value || '{}');
    const track = JSON.parse($('works-track').value || '{}');
    return { from: $('works-from').value, to: $('works-to').value,
      machineName: machine.name, machineNumber: machine.number, peregonName: track.peregon,
      trackNumber: track.trackNumber, sort: $('works-sort').value, status: $('works-status').value };
  }

  async function loadOptions() {
    optionsController?.abort();
    const request = optionsController = new AbortController();
    const results = await Promise.allSettled(['machines', 'tracks'].map(kind => fetchWorkOptions(kind, request.signal)));
    if (request !== optionsController || request.signal.aborted) return;
    const errors = [];
    results.forEach((result, index) => {
      const select = $(index === 0 ? 'works-machine' : 'works-track');
      if (result.status === 'rejected') { errors.push(result.reason.message); return; }
      const previous = select.value;
      select.replaceChildren(node('option', index === 0 ? 'Все машины' : 'Все участки'));
      select.firstChild.value = '';
      for (const item of result.value) {
        const option = node('option', index === 0 ? `${item.name} №${item.number}` : `${item.peregon}, путь ${item.trackNumber}`);
        option.value = JSON.stringify(item);
        select.append(option);
      }
      select.value = previous;
      if (select.selectedIndex < 0) select.value = '';
      if (index === 0 && filters.machineName != null && filters.machineNumber != null) {
        const match = [...select.options].find(option => option.value && JSON.parse(option.value).name === filters.machineName
          && String(JSON.parse(option.value).number) === String(filters.machineNumber));
        if (match) select.value = match.value;
      }
    });
    $('works-options-message').textContent = errors.join(' ') + (errors.length ? ' Для повтора нажмите «Обновить».' : '');
  }

  function renderTable(result) {
    const labels = uploads ? ['Работа (имя файлов)', 'Дата загрузки', 'Состояние обработки', 'Результат']
      : ['Дата выправки', 'Машина', 'Участок', 'Скорость, м/ч', 'Рихтовка RMS, мм', 'Уровень RMS, мм'];
    const heading = document.createElement('tr');
    labels.forEach(label => heading.append(node('th', label)));
    $('works-head').replaceChildren(heading);
    $('works-body').replaceChildren();
    for (const work of result.works) {
      const row = document.createElement('tr');
      row.className = 'works-row';
      const action = node('a', uploads ? work.filename : date(work.date), 'work-open');
      action.href = `#work?id=${work.id}`;
      action.addEventListener('click', () => rememberWork(work, location.hash));
      action.setAttribute('aria-label', `Открыть карточку работы №${work.id}`);
      const first = document.createElement('td'); first.append(action, node('span', `Работа №${work.id}`, 'row-detail')); row.append(first);
      if (uploads) {
        row.append(node('td', date(work.uploadTime, true)));
        const state = document.createElement('td');
        state.append(node('span', statusNames[work.status], `badge ${work.status === 'ERROR' ? 'error' : work.status === 'ANALYZING' ? 'pending' : ''}`));
        if (work.status === 'ERROR' && work.statusDescription) state.append(node('span', work.statusDescription, 'row-detail'));
        row.append(state, node('td', 'Открыть оценку →'));
      } else {
        row.append(node('td', [work.machine, work.machineNumber == null ? '' : `№${work.machineNumber}`].filter(Boolean).join(' ') || 'Нет данных'));
        row.append(node('td', [work.peregon, work.trackNumber == null ? '' : `путь ${work.trackNumber}`].filter(Boolean).join(', ') || 'Нет данных'));
        for (const key of ['metersPerHour', 'alignmentRmsMm', 'levelRmsMm']) row.append(node('td', number(work[key]), 'works-number'));
      }
      row.addEventListener('click', event => {
        if (event.target.closest('a,button')) return;
        rememberWork(work, location.hash);
        location.hash = action.getAttribute('href');
      });
      $('works-body').append(row);
    }
    $('works-empty').hidden = result.works.length > 0;
    $('works-page').textContent = result.totalPages ? `Страница ${result.page + 1} из ${result.totalPages} · Всего: ${result.totalElements}` : 'Всего: 0';
    $('works-prev').disabled = result.page <= 0;
    $('works-next').disabled = result.page + 1 >= result.totalPages;
  }

  async function load() {
    clearTimeout(timer);
    controller?.abort();
    const request = controller = new AbortController();
    $('works-screen').setAttribute('aria-busy', 'true');
    $('works-message').textContent = 'Получаем работы…';
    $('works-message').classList.remove('has-error');
    $('works-prev').disabled = $('works-next').disabled = true;
    $('works-body').replaceChildren();
    $('works-empty').hidden = true;
    $('works-page').textContent = '';
    try {
      const result = uploads ? await fetchWorkHistory({ from: filters.from, to: filters.to, status: filters.status, page, size: 20 }, request.signal)
        : await fetchWorks(filters, page, request.signal);
      if (request !== controller) return;
      if (page > 0 && result.works.length === 0) { page = Math.max(0, result.totalPages - 1); return load(); }
      renderTable(result);
      const polling = uploads && (!filters.status || filters.status === 'ANALYZING');
      $('works-message').textContent = `Обновлено в ${new Intl.DateTimeFormat('ru-RU', { timeStyle: 'short' }).format(new Date())}`
        + (polling ? ' · Автообновление каждые 15 секунд' : '');
      if (visible() && polling) timer = setTimeout(load, 15000);
    } catch (error) {
      if (error.name !== 'AbortError' && request === controller) {
        $('works-message').textContent = `${error.message} Нажмите «Обновить», чтобы повторить запрос.`;
        $('works-message').classList.add('has-error');
      }
    } finally { if (request === controller) $('works-screen').setAttribute('aria-busy', 'false'); }
  }

  function activate() {
    clearTimeout(timer);
    controller?.abort(); optionsController?.abort();
    if (!visible()) return;
    if (lastRoute === location.hash) { if (!uploads) loadOptions(); load(); return; }
    lastRoute = location.hash;
    const params = new URLSearchParams(location.hash.split('?')[1] || '');
    uploads = params.get('view') === 'uploads'; page = 0;
    $('works-filters').reset();
    $('works-to').setCustomValidity('');
    for (const key of ['from', 'to', 'status']) $( `works-${key}`).value = params.get(key) || '';
    for (const element of document.querySelectorAll('[data-completed-filter]')) element.hidden = uploads;
    $('works-status-filter').hidden = !uploads;
    $('works-from-label').textContent = uploads ? 'С даты загрузки (UTC)' : 'С даты выправки';
    $('works-to-label').textContent = uploads ? 'По дату загрузки (UTC)' : 'По дату выправки';
    $('works-note').textContent = uploads ? 'Дата загрузки показана в местном времени. Фильтры дат — по UTC. Нажмите строку, чтобы открыть результат.'
      : 'Только выполненные работы. Период — по дате выправки в файлах. Нажмите строку, чтобы открыть оценку.';
    for (const [id, active] of [['works-completed-tab', !uploads], ['works-uploads-tab', uploads]]) {
      if (active) $(id).setAttribute('aria-current', 'page'); else $(id).removeAttribute('aria-current');
    }
    filters = readFilters();
    if (!uploads && params.has('machineName') && /^\d+$/.test(params.get('machineNumber') || '')) {
      filters.machineName = params.get('machineName'); filters.machineNumber = params.get('machineNumber');
    }
    if (!uploads) loadOptions(); else $('works-options-message').textContent = '';
    load();
  }
  $('works-filters').addEventListener('submit', event => {
    event.preventDefault();
    const from = $('works-from').value, to = $('works-to').value;
    $('works-to').setCustomValidity(from && to && from > to ? 'Конечная дата не может быть раньше начальной.' : '');
    if (!$('works-filters').reportValidity()) return;
    filters = readFilters(); page = 0; load();
  });
  for (const key of ['from', 'to']) $(`works-${key}`).addEventListener('input', () => $('works-to').setCustomValidity(''));
  $('works-reset').addEventListener('click', () => { $('works-filters').reset(); $('works-to').setCustomValidity(''); filters = readFilters(); page = 0; load(); });
  $('works-refresh').addEventListener('click', () => { if (!uploads) loadOptions(); load(); });
  for (const [id, delta] of [['works-prev', -1], ['works-next', 1]]) $(id).addEventListener('click', () => { page += delta; load(); });
  window.addEventListener('hashchange', activate);
  document.addEventListener('visibilitychange', () => {
    if (document.hidden) { clearTimeout(timer); controller?.abort(); optionsController?.abort(); }
    else if (visible()) { load(); }
  });
  activate();
}
