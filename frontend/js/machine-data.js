import { getPeriod } from './overview-data.js';

export function machinePeriod(value, from = '', to = '', now = new Date()) {
  if (value === 'all') return {};
  if (value === 'custom') return Object.fromEntries(Object.entries({ from, to }).filter(([, date]) => date));
  if (value === 'month') {
    const end = now.toISOString().slice(0, 10);
    return { from: `${end.slice(0, 7)}-01`, to: end };
  }
  return getPeriod(value === 'year' ? 'year' : 'quarter', now).current;
}

export async function fetchMachineStatistics(machine, period, signal) {
  const params = new URLSearchParams({ name: machine.name, number: machine.number, ...period });
  let response;
  try { response = await fetch(`/api/machines/statistics?${params}`, { signal, cache: 'no-store' }); }
  catch (error) {
    if (error.name === 'AbortError') throw error;
    throw new Error('Нет ответа от сервера. Проверьте подключение.');
  }
  const data = await response.json().catch(() => null);
  if (!response.ok) throw new Error(data?.message || `Не удалось получить статистику (HTTP ${response.status}).`);
  const fields = ['totalHours', 'totalKilometers', 'averageAlignmentRmsMm', 'averageLevelRmsMm'];
  if (!data || !Number.isSafeInteger(data.totalWorks) || data.totalWorks < 0
    || fields.some(key => data[key] != null && (!Number.isFinite(data[key]) || data[key] < 0))
    || !Array.isArray(data.weeklyKilometers) || data.weeklyKilometers.some(week => !/^\d{4}-\d{2}-\d{2}$/.test(week.weekStart)
      || !Number.isFinite(week.kilometers) || week.kilometers < 0)) {
    throw new Error('Сервер вернул неизвестный формат статистики машины.');
  }
  return data;
}
