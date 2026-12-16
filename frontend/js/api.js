// Контракт POST /api/works. Content-Type с boundary устанавливает браузер.
export async function uploadWork(entries) {
  const body = new FormData();
  entries.forEach(({ field, file }) => body.append(field, file, file.name));
  let response;
  try {
    response = await fetch('/api/works', { method: 'POST', body });
  } catch {
    throw new Error('Нет ответа от сервера. Проверьте подключение. Если отправка уже началась, проверьте сохранение работы перед повторной загрузкой.');
  }
  const result = await response.json().catch(() => null);
  if (!response.ok) {
    const messages = {
      INVALID_WORK_FILES: 'Проверьте расширения, имена и содержимое файлов.',
      PARSER_EXCEPTION: 'Не удалось прочитать файлы. Нужен настоящий комплект данных «Навигатора».',
    };
    const detail = result?.message ? ` ${result.message}` : '';
    const trace = result?.traceId ? ` Код запроса: ${result.traceId}.` : '';
    throw new Error((messages[result?.code] || `Сервер отклонил загрузку (HTTP ${response.status}).`) + detail + trace);
  }
  if (!Number.isSafeInteger(result?.id) || result.id <= 0) {
    throw new Error('Сервер ответил без номера работы. Проверьте сохранение комплекта перед повторной загрузкой.');
  }
  return result;
}
export async function fetchWorkHistory({ page = 0, size = 20, from = '', to = '', status = '' } = {}, signal) {
  const params = new URLSearchParams({ page, size });
  for (const [key, value] of Object.entries({ from, to, status })) if (value) params.set(key, value);
  let response;
  try {
    response = await fetch(`/api/works/files/status?${params}`, { signal, cache: 'no-store' });
  } catch (error) {
    if (error.name === 'AbortError') throw error;
    throw new Error('Не удалось получить историю. Проверьте подключение к серверу.');
  }
  const result = await response.json().catch(() => null);
  if (!response.ok) throw new Error(result?.message || `Не удалось получить историю (HTTP ${response.status}).`);
  if (!Array.isArray(result?.works) || !Number.isInteger(result.page) || !Number.isInteger(result.totalPages)
    || !Number.isInteger(result.totalElements) || result.works.some(work => !Number.isSafeInteger(work.id)
      || typeof work.filename !== 'string' || !Number.isFinite(Date.parse(work.uploadTime))
      || !['ANALYZING', 'DONE', 'ERROR'].includes(work.status))) {
    throw new Error('Сервер вернул историю в неизвестном формате.');
  }
  return result;
}
