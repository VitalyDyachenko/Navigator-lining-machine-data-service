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
