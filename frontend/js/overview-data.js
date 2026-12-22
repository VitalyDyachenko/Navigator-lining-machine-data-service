import { fetchWorkHistory } from './api.js';

const day = 86400000;
const iso = date => date.toISOString().slice(0, 10);

// Квартал и год — текущие календарные периоды до сегодняшнего дня включительно.
// Сравнение всегда с предыдущим интервалом такой же длительности.
export function getPeriod(value, now = new Date()) {
  const end = new Date(Date.UTC(now.getUTCFullYear(), now.getUTCMonth(), now.getUTCDate()));
  let start;
  if (value === 'quarter') start = new Date(Date.UTC(end.getUTCFullYear(), Math.floor(end.getUTCMonth() / 3) * 3, 1));
  else if (value === 'year') start = new Date(Date.UTC(end.getUTCFullYear(), 0, 1));
  else start = new Date(end.getTime() - 29 * day);
  const days = Math.round((end - start) / day) + 1;
  return {
    current: { from: iso(start), to: iso(end) },
    previous: { from: iso(new Date(start.getTime() - days * day)), to: iso(new Date(start.getTime() - day)) },
    days,
  };
}

async function getJSON(path, params, signal) {
  let response;
  try { response = await fetch(`${path}?${new URLSearchParams(params)}`, { signal, cache: 'no-store' }); }
  catch (error) {
    if (error.name === 'AbortError') throw error;
    throw new Error('Нет ответа от сервера. Проверьте подключение.');
  }
  const data = await response.json().catch(() => null);
  if (!response.ok) throw new Error(data?.message || `Сервер вернул HTTP ${response.status}.`);
  if (data === null) throw new Error('Сервер вернул некорректный ответ.');
  return data;
}

// Ограничиваем число одновременных запросов при большом парке машин или списке работ.
async function mapLimited(items, task) {
  const results = new Array(items.length);
  let next = 0;
  await Promise.all(Array.from({ length: Math.min(4, items.length) }, async () => {
    while (next < items.length) {
      const index = next++;
      results[index] = await task(items[index]);
    }
  }));
  return results;
}

async function workPage(period, page, size, signal) {
  const result = await getJSON('/api/works', { ...period, page, size }, signal);
  if (!Array.isArray(result.works) || !Number.isSafeInteger(result.totalElements) || result.totalElements < 0
    || !Number.isInteger(result.totalPages) || result.totalPages < 0 || result.page !== page
    || result.works.some(work => !Number.isSafeInteger(work.id) || work.id <= 0
      || ['alignmentRmsMm', 'levelRmsMm'].some(key => work[key] != null && (!Number.isFinite(work[key]) || work[key] < 0)))) {
    throw new Error('Неизвестный формат списка выполненных работ.');
  }
  return result;
}

export function averageRms(works, key) {
  const values = works.map(work => work[key]).filter(value => Number.isFinite(value) && value >= 0);
  return { value: values.length ? values.reduce((sum, value) => sum + value, 0) / values.length : null, count: values.length };
}

async function completedSummary(period, signal) {
  const first = await workPage(period, 0, 200, signal);
  const rest = await mapLimited(Array.from({ length: Math.max(0, first.totalPages - 1) }, (_, index) => index + 1),
    page => workPage(period, page, 200, signal));
  const works = [first, ...rest].flatMap(page => page.works);
  // При одновременном завершении анализа состав страниц может измениться.
  if (works.length !== first.totalElements || new Set(works.map(work => work.id)).size !== works.length
    || rest.some(page => page.totalElements !== first.totalElements)) {
    throw new Error('Список работ изменился во время подсчёта. Нажмите «Обновить».');
  }
  return { count: first.totalElements, alignment: averageRms(works, 'alignmentRmsMm'), level: averageRms(works, 'levelRmsMm') };
}

async function distances(period, signal) {
  const result = await getJSON('/api/machines', {}, signal);
  if (!Array.isArray(result.machines) || result.machines.some(machine => typeof machine.name !== 'string'
    || !Number.isSafeInteger(machine.number) || machine.number < 0)) throw new Error('Неизвестный формат списка машин.');
  const machines = [...new Map(result.machines.map(machine => [JSON.stringify([machine.name, machine.number]), machine])).values()];
  const jobs = machines.flatMap(machine => ['current', 'previous'].map(key => ({ machine, key })));
  const stats = await mapLimited(jobs, async ({ machine, key }) => {
    const data = await getJSON('/api/machines/statistics', { ...period[key], name: machine.name, number: machine.number }, signal);
    if (!Number.isFinite(data.totalKilometers) || data.totalKilometers < 0) throw new Error('Некорректная длина в статистике машины.');
    return { key, kilometers: data.totalKilometers };
  });
  return stats.reduce((total, item) => { total[item.key] += item.kilometers; return total; }, { current: 0, previous: 0 });
}

export async function fetchOverview(period, signal) {
  const tasks = {
    completed: completedSummary(period.current, signal),
    previous: workPage(period.previous, 0, 1, signal).then(result => result.totalElements),
    distance: distances(period, signal),
    pending: fetchWorkHistory({ ...period.current, status: 'ANALYZING', size: 1 }, signal),
    errors: fetchWorkHistory({ ...period.current, status: 'ERROR', size: 1 }, signal),
    done: fetchWorkHistory({ ...period.current, status: 'DONE', size: 1 }, signal),
    recent: fetchWorkHistory({ ...period.current, size: 3 }, signal),
  };
  const results = await Promise.allSettled(Object.values(tasks));
  if (signal?.aborted) throw new DOMException('Запрос отменён', 'AbortError');
  return Object.fromEntries(Object.keys(tasks).map((key, index) => [key, results[index].status === 'fulfilled'
    ? { data: results[index].value } : { error: results[index].reason.message }]));
}
