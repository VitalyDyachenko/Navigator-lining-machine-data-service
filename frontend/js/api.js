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
      INVALID_WORK_FILES: 'Комплект не прошёл проверку формата файлов. Проверьте, что файлы .srv, .prm и .crm не пустые, имеют одинаковые имена до расширения и содержимое соответствует их формату.',
      PARSER_EXCEPTION: 'Некорректное содержимое файлов. Сервер не смог разобрать данные комплекта. Проверьте файлы и повторите загрузку.',
    };
    // Для известных ошибок показываем одно понятное сообщение вместо смеси
    // пользовательского текста и технической диагностики парсера.
    const message = messages[result?.code] || result?.message || `Сервер отклонил загрузку (HTTP ${response.status}).`;
    if (result?.traceId) console.error('Ошибка загрузки комплекта', { code: result.code, traceId: result.traceId });
    throw new Error(message);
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
    response = await fetch(`/api/works/statuses?${params}`, { signal, cache: 'no-store' });
  } catch (error) {
    if (error.name === 'AbortError') throw error;
    throw new Error('Не удалось получить историю. Проверьте подключение к серверу.');
  }
  const result = await response.json().catch(() => null);
  if (!response.ok) {
    const message = response.status === 404
      ? 'Сервер не поддерживает новый API истории (/api/works/statuses). Обновите бэкенд.'
      : result?.message || `Не удалось получить историю (HTTP ${response.status}).`;
    const trace = result?.traceId ? ` Код запроса: ${result.traceId}.` : '';
    throw new Error(message + trace);
  }
  if (!Array.isArray(result?.works) || !Number.isInteger(result.page) || !Number.isInteger(result.totalPages)
    || result.page < 0 || result.totalPages < 0
    || !Number.isSafeInteger(result.totalElements) || result.totalElements < 0
    || result.works.some(work => !Number.isSafeInteger(work.id) || work.id <= 0
      || typeof work.filename !== 'string' || !Number.isFinite(Date.parse(work.uploadTime))
      || (work.statusDescription != null && typeof work.statusDescription !== 'string')
      || !['ANALYZING', 'DONE', 'ERROR'].includes(work.status))) {
    throw new Error('Сервер вернул историю в неизвестном формате.');
  }
  return result;
}
