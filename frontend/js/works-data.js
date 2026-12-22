const statuses = ['ANALYZING', 'DONE', 'ERROR'];
const metrics = ['alignmentRmsMm', 'levelRmsMm'];

export function worksParams(filters = {}, page = 0, size = 20) {
  const params = new URLSearchParams({ page, size });
  for (const key of ['from', 'to', 'machineName', 'machineNumber', 'peregonName', 'trackNumber']) {
    if (filters[key] !== undefined && filters[key] !== '') params.set(key, filters[key]);
  }
  if (/^(alignmentRmsMm|levelRmsMm):(asc|desc)$/.test(filters.sort || '')) {
    const [metric, direction] = filters.sort.split(':');
    params.set(`${metric}Sort`, direction);
  }
  return params;
}

async function get(path, signal) {
  let response;
  try { response = await fetch(path, { signal, cache: 'no-store' }); }
  catch (error) {
    if (error.name === 'AbortError') throw error;
    throw new Error('Нет ответа от сервера. Проверьте подключение.');
  }
  const data = await response.json().catch(() => null);
  if (!response.ok) throw new Error((data?.message || `Ошибка сервера (HTTP ${response.status}).`) + (data?.traceId ? ` Код запроса: ${data.traceId}.` : ''));
  if (!data) throw new Error('Сервер вернул некорректный ответ.');
  return data;
}

const validMetrics = work => metrics.every(key => work[key] == null || (Number.isFinite(work[key]) && work[key] >= 0));

export async function fetchWorks(filters, page, signal, size = 20) {
  const data = await get(`/api/works?${worksParams(filters, page, size)}`, signal);
  if (!Array.isArray(data.works) || data.page !== page || !Number.isInteger(data.totalPages) || data.totalPages < 0
    || !Number.isSafeInteger(data.totalElements) || data.totalElements < 0
    || data.works.some(work => !Number.isSafeInteger(work.id) || work.id <= 0 || !validMetrics(work)
      || (work.date != null && !/^\d{4}-\d{2}-\d{2}T/.test(work.date))
      || (work.metersPerHour != null && !Number.isFinite(work.metersPerHour)))) {
    throw new Error('Сервер вернул неизвестный формат таблицы работ.');
  }
  return data;
}

export async function fetchWorkEvaluation(id, signal) {
  const data = await get(`/api/works/${id}/evaluation`, signal);
  if (!statuses.includes(data.status) || !validMetrics(data)) throw new Error('Неизвестный формат оценки работы.');
  return data;
}

export async function fetchWorkOptions(kind, signal) {
  const data = await get(`/api/${kind}`, signal);
  const items = data[kind];
  if (!Array.isArray(items) || items.some(item => kind === 'machines'
    ? typeof item.name !== 'string' || !Number.isSafeInteger(item.number) || item.number < 0
    : typeof item.peregon !== 'string' || typeof item.trackNumber !== 'string')) {
    throw new Error(`Не удалось прочитать справочник ${kind === 'machines' ? 'машин' : 'участков'}.`);
  }
  return items;
}
