// Координация интерфейса, проверки папки и отправки комплекта.
import { getWorkFiles } from './work-files.js';
import { uploadWork } from './api.js';
import { connectHistory } from './history.js';
import { view } from '../ui/upload-view.js';
import { connectOverview } from './overview.js';
import { connectWorks } from './works.js';
import { connectWork } from './work.js';
import { connectMachine } from './machine.js';

const history = connectHistory(view);
connectOverview();
connectWorks();
connectWork();
connectMachine();
async function submitFiles(files) {
  try {
    const entries = getWorkFiles(files);
    view.setState('uploading');
    const result = await uploadWork(entries);
    view.setState('success', `Комплект сохранён. Номер работы: ${result.id}.`);
    history.refresh();
  } catch (error) {
    view.setState('error', error.message);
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
