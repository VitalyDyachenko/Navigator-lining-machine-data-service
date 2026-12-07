// История только этого браузера: текущий API не предоставляет общий список работ.
const key = 'navigator-upload-history-v1';
let persisted = true;
let rows = [];
try {
  const saved = JSON.parse(localStorage.getItem(key) || '[]');
  if (Array.isArray(saved)) rows = saved.filter(row => row && typeof row.name === 'string'
    && typeof row.files === 'string' && Number.isFinite(Date.parse(row.date))
    && ['ready', 'pending', 'error'].includes(row.state)).slice(0, 100);
} catch { persisted = false; }
// Прерванный запрос нельзя объявлять неуспешным: сервер мог успеть сохранить работу.
for (const row of rows) {
  if (row.state === 'pending') {
    row.state = 'error';
    row.message = 'Страница была закрыта. Результат запроса неизвестен — проверьте работу перед повторной загрузкой.';
  }
}
export function saveAttempt(row) {
  rows.unshift(row);
  rows = rows.slice(0, 100);
  persist();
}
export function updateAttempt(row, changes) {
  Object.assign(row, changes);
  persist();
}
function persist() {
  try { localStorage.setItem(key, JSON.stringify(rows)); } catch { persisted = false; }
}
export function getHistory() { return { rows, persisted }; }
