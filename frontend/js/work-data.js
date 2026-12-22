import { fetchWorks } from './works-data.js';
import { fetchWorkHistory } from './api.js';

let context;
export function rememberWork(work, returnTo) { context = { work, returnTo }; }
export function workContext(id) { return context?.work.id === id ? context : null; }
export function workId(hash) {
  const value = new URLSearchParams(hash.split('?')[1] || '').get('id');
  return /^[1-9]\d*$/.test(value || '') && Number.isSafeInteger(Number(value)) ? Number(value) : null;
}

// В API нет получения строки таблицы по ID. При прямом открытии карточки
// ищем выполненную работу постранично; обычный переход использует выбранную строку.
export async function findWorkSummary(id, signal) {
  const cached = workContext(id)?.work;
  if (cached?.date) return cached;
  let page = 0;
  while (true) {
    const data = await fetchWorks({}, page, signal, 200);
    const work = data.works.find(item => item.id === id);
    if (work) return work;
    if (++page >= data.totalPages) return null;
  }
}

export async function findWorkUpload(id, signal) {
  const cached = workContext(id)?.work;
  if (cached?.uploadTime) return cached;
  let page = 0;
  while (true) {
    const data = await fetchWorkHistory({ page, size: 200 }, signal);
    const work = data.works.find(item => item.id === id);
    if (work) return work;
    if (++page >= data.totalPages) return null;
  }
}

export async function fetchWorkInfo(id, signal) {
  const response = await request(`/api/workfiles/${id}/info`, signal);
  const data = await response.json().catch(() => null);
  if (data?.id !== id || typeof data.filename !== 'string' || !data.filename) throw new Error('Не удалось прочитать имя комплекта.');
  return data;
}

async function request(path, signal) {
  let response;
  try { response = await fetch(path, { signal, cache: 'no-store' }); }
  catch (error) {
    if (error.name === 'AbortError') throw error;
    throw new Error('Нет ответа от сервера. Проверьте подключение.');
  }
  if (!response.ok) {
    const data = await response.json().catch(() => null);
    throw new Error(data?.message || (response.status === 404 ? 'Работа не найдена.' : `Ошибка сервера (HTTP ${response.status}).`));
  }
  return response;
}

export async function fetchWorkDownload(id, type, signal) {
  if (!['archive', 'srv', 'prm', 'crm'].includes(type)) throw new Error('Неизвестный тип файла.');
  const response = await request(`/api/workfiles/${id}/${type}`, signal);
  return response.blob();
}

export function downloadFilename(id, basename, type) {
  if (type === 'archive') return `work-${id}.zip`;
  const safe = (basename || `work-${id}`).replace(/\\/g, '/').split('/').pop().replace(/[<>:"|?*\x00-\x1f]/g, '_');
  return `${safe || `work-${id}`}.${type}`;
}
