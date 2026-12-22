import { fetchWorks, fetchWorkOptions } from './works-data.js';
import { fetchMachineStatistics, machinePeriod } from './machine-data.js';
import { rememberWork } from './work-data.js';

const $ = id => document.getElementById(`machine-${id}`);
const number = value => value == null ? '' : new Intl.NumberFormat('ru-RU', { maximumFractionDigits: 4 }).format(value);
const date = value => value ? value.slice(0, 10).split('-').reverse().join('.') : '';
function node(tag, value, className = '') { const element = document.createElement(tag); element.textContent = value; element.className = className; return element; }

export function connectMachine() {
  let listController;
  let controller;
  let machine;
  let period = {};
  let page = 0;
  let lastRoute;
  const visible = () => location.hash.split('?')[0] === '#machine' && !document.hidden;

  function showDates() {
    $('from-field').hidden = $('to-field').hidden = $('period').value !== 'custom';
    $('from').disabled = $('to').disabled = $('period').value !== 'custom';
  }
  function saveRoute() {
    const params = new URLSearchParams({ name: machine.name, number: machine.number, period: $('period').value });
    if ($('period').value === 'custom') for (const [key, value] of Object.entries(period)) params.set(key, value);
    lastRoute = `#machine?${params}`;
    history.replaceState(null, '', lastRoute);
  }
  function renderStatistics(data) {
    for (const [id, key] of [['hours', 'totalHours'], ['kilometers', 'totalKilometers'], ['count', 'totalWorks'], ['alignment', 'averageAlignmentRmsMm'], ['level', 'averageLevelRmsMm']]) {
      $(id).textContent = number(data[key]); $(id).parentElement.hidden = data[key] == null;
    }
    $('kpis').hidden = false;
    $('weekly').replaceChildren();
    const weeks = [...data.weeklyKilometers].sort((a, b) => a.weekStart.localeCompare(b.weekStart));
    const max = weeks.reduce((value, week) => Math.max(value, week.kilometers), 1);
    for (const week of weeks) {
      const item = node('li', '', 'machine-week');
      const label = node('span', `С ${date(week.weekStart)}`);
      const track = node('span', '', 'machine-bar-track'); track.setAttribute('aria-hidden', 'true');
      const bar = node('span', '', 'machine-bar'); bar.style.width = `${week.kilometers / max * 100}%`; track.append(bar);
      item.append(label, track, node('strong', `${number(week.kilometers)} км`));
      $('weekly').append(item);
    }
    $('weekly-panel').hidden = weeks.length === 0;
  }
  function renderWorks(data) {
    $('works-body').replaceChildren();
    for (const work of data.works) {
      const row = node('tr', '', 'works-row');
      const link = node('a', `${date(work.date)} ${work.date?.slice(11, 16) || ''}`, 'work-open');
      link.href = `#work?id=${work.id}`; link.setAttribute('aria-label', `Открыть карточку работы №${work.id}`);
      link.addEventListener('click', () => rememberWork(work, location.hash));
      const cell = node('td', ''); cell.append(link, node('span', `Работа №${work.id}`, 'row-detail')); row.append(cell);
      row.append(node('td', [work.peregon, work.trackNumber == null ? '' : `путь ${work.trackNumber}`].filter(Boolean).join(', ')));
      for (const key of ['metersPerHour', 'alignmentRmsMm', 'levelRmsMm']) row.append(node('td', number(work[key]), 'works-number'));
      row.addEventListener('click', event => { if (!event.target.closest('a,button')) { rememberWork(work, location.hash); location.hash = link.getAttribute('href'); } });
      $('works-body').append(row);
    }
    $('works-empty').hidden = data.works.length > 0;
    $('page').textContent = data.totalPages ? `Страница ${data.page + 1} из ${data.totalPages} · Всего: ${data.totalElements}` : 'Всего: 0';
    $('prev').disabled = data.page <= 0; $('next').disabled = data.page + 1 >= data.totalPages;
    $('works-message').textContent = '';
  }
  async function load() {
    controller?.abort();
    const request = controller = new AbortController();
    $('screen').setAttribute('aria-busy', 'true');
    $('message').textContent = 'Получаем статистику машины…'; $('message').classList.remove('has-error');
    $('kpis').hidden = $('weekly-panel').hidden = true;
    $('works-body').replaceChildren(); $('works-empty').hidden = true; $('page').textContent = '';
    $('prev').disabled = $('next').disabled = true;
    $('works-message').textContent = 'Получаем работы…';
    $('name').textContent = `${machine.name} №${machine.number}`;
    $('range').textContent = period.from || period.to ? `По дате выправки: ${period.from ? date(period.from) : 'с начала истории'} — ${period.to ? date(period.to) : 'по последнюю работу'}` : 'Все выполненные работы машины за весь период';
    $('all-works').href = `#works?${new URLSearchParams({ machineName: machine.name, machineNumber: machine.number, ...period })}`;
    $('content').hidden = false;
    const results = await Promise.allSettled([
      fetchMachineStatistics(machine, period, request.signal),
      fetchWorks({ machineName: machine.name, machineNumber: machine.number, ...period }, page, request.signal),
    ]);
    if (request !== controller || request.signal.aborted) return;
    const errors = [];
    if (results[0].status === 'fulfilled') renderStatistics(results[0].value);
    else errors.push(`Статистика: ${results[0].reason.message}`);
    if (results[1].status === 'fulfilled') {
      const data = results[1].value;
      if (page > 0 && data.works.length === 0) { page = Math.max(0, data.totalPages - 1); return load(); }
      renderWorks(data);
    } else { errors.push(`Работы: ${results[1].reason.message}`); $('works-message').textContent = 'Не удалось получить работы. Нажмите «Обновить».'; }
    $('message').classList.toggle('has-error', errors.length > 0);
    $('message').textContent = errors.length ? `${errors.join(' ')} Нажмите «Обновить».` : 'Данные загружены с сервера. Период применяется по дате выправки.';
    $('screen').setAttribute('aria-busy', 'false');
  }
  async function activate() {
    controller?.abort(); listController?.abort();
    if (!visible()) return;
    const request = listController = new AbortController();
    $('content').hidden = true; $('apply').disabled = true; $('select').disabled = true;
    $('message').classList.remove('has-error'); $('message').textContent = 'Получаем список машин…';
    const params = new URLSearchParams(location.hash.split('?')[1] || '');
    if (lastRoute !== location.hash) page = 0;
    try {
      const machines = await fetchWorkOptions('machines', request.signal);
      if (request !== listController || request.signal.aborted) return;
      $('select').replaceChildren();
      if (!machines.length) { $('select').append(new Option('Машин пока нет', '')); $('message').textContent = 'Машины появятся после успешной обработки первого комплекта.'; return; }
      for (const item of machines) $('select').append(new Option(`${item.name} №${item.number}`, JSON.stringify(item)));
      machine = params.has('name') || params.has('number') ? machines.find(item => item.name === params.get('name') && String(item.number) === params.get('number')) : machines[0];
      $('select').disabled = $('apply').disabled = false;
      if (!machine) { $('select').selectedIndex = -1; $('message').textContent = 'Машина из ссылки не найдена. Выберите машину из списка.'; return; }
      $('select').value = JSON.stringify(machine);
      const value = params.get('period'); $('period').value = ['all', 'month', 'quarter', 'year', 'custom'].includes(value) ? value : 'all';
      $('from').value = params.get('from') || ''; $('to').value = params.get('to') || ''; $('to').setCustomValidity(''); showDates();
      if ($('period').value === 'custom' && $('from').value && $('to').value && $('from').value > $('to').value) { $('message').textContent = 'Начало периода не может быть позже его окончания.'; return; }
      period = machinePeriod($('period').value, $('from').value, $('to').value); saveRoute(); load();
    } catch (error) { if (error.name !== 'AbortError' && request === listController) { $('message').textContent = `${error.message} Нажмите «Обновить».`; $('message').classList.add('has-error'); } }
  }
  $('filters').addEventListener('submit', event => {
    event.preventDefault();
    if (!$('select').value) return;
    const from = $('from').value, to = $('to').value;
    $('to').setCustomValidity($('period').value === 'custom' && from && to && from > to ? 'Конечная дата не может быть раньше начальной.' : '');
    if (!$('filters').reportValidity()) return;
    machine = JSON.parse($('select').value); period = machinePeriod($('period').value, from, to); page = 0; saveRoute(); load();
  });
  $('period').addEventListener('change', () => { $('to').setCustomValidity(''); showDates(); });
  for (const id of ['from', 'to']) $(id).addEventListener('input', () => $('to').setCustomValidity(''));
  $('refresh').addEventListener('click', activate);
  for (const [id, delta] of [['prev', -1], ['next', 1]]) $(id).addEventListener('click', () => { page += delta; load(); });
  window.addEventListener('hashchange', activate);
  document.addEventListener('visibilitychange', activate);
  activate();
}
