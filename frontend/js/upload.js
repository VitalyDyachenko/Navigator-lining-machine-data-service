// Координация интерфейса, проверки папки и отправки комплекта.
import { getWorkFiles } from './work-files.js';
import { uploadWork } from './api.js';
import { saveAttempt, updateAttempt, getHistory } from './history.js';
import { view } from '../ui/upload-view.js';

function renderHistory() {
  const { rows, persisted } = getHistory();
  view.showHistory(rows, persisted);
}
async function submitFiles(files) {
  let row;
  try {
    const entries = getWorkFiles(files);
    row = { name: entries[0].file.name.slice(0, -4), date: new Date().toISOString(), files: 'Съёмка Проект Выправка', state: 'pending' };
    saveAttempt(row);
    renderHistory();
    view.setState('uploading');
    const result = await uploadWork(entries);
    updateAttempt(row, { state: 'ready', id: result.id });
    view.setState('success', `Комплект сохранён. Номер работы: ${result.id}.`);
  } catch (error) {
    if (row) updateAttempt(row, { state: 'error', message: error.message });
    view.setState('error', error.message);
  } finally {
    renderHistory();
  }
}
view.onFolderChange(() => {
  if (view.isBusy()) return;
  const files = view.getFiles();
  if (files.length) submitFiles(files);
});
view.onDrop(async entries => {
  if (entries.length !== 1 || !entries[0].isDirectory) {
    view.setState('error', 'Перетащите одну папку с комплектом .srv, .prm и .crm.');
    return;
  }
  view.setState('uploading');
  try {
    const reader = entries[0].createReader();
    const children = [];
    let batch;
    do {
      batch = await new Promise((resolve, reject) => reader.readEntries(resolve, reject));
      children.push(...batch);
    } while (batch.length);
    // Не смешиваем комплекты из вложенных папок: нужна одна папка работы.
    const files = await Promise.all(children.filter(entry => entry.isFile)
      .map(entry => new Promise((resolve, reject) => entry.file(resolve, reject))));
    await submitFiles(files);
  } catch {
    view.setState('error', 'Не удалось прочитать папку. Попробуйте кнопку «Выбрать папку».');
  }
});
renderHistory();
