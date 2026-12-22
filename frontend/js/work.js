import { fetchWorkEvaluation } from './works-data.js';
import { workId, workContext, findWorkSummary, findWorkUpload, fetchWorkInfo, fetchWorkDownload, downloadFilename } from './work-data.js';

const $ = id => document.getElementById(`work-${id}`);
const text = (id, value) => { $(id).textContent = value; };
const field = (id, value) => { text(id, value ?? ''); $(id).parentElement.hidden = value == null || value === ''; };
const number = value => value == null ? '' : new Intl.NumberFormat('ru-RU', { maximumFractionDigits: 4 }).format(value);
const states = { DONE: ['Анализ завершён', ''], ERROR: ['Ошибка обработки', 'error'], ANALYZING: ['Обрабатывается', 'pending'] };
const date = value => value ? value.slice(0, 10).split('-').reverse().join('.') + ' ' + value.slice(11, 16) : '';

export function connectWork() {
  let controller;
  let downloadController;
  let timer;
  let id;
  let info;
  const downloads = [...document.querySelectorAll('[data-work-download]')];
  const visible = () => location.hash.split('?')[0] === '#work' && !document.hidden;

  function stop() { clearTimeout(timer); controller?.abort(); downloadController?.abort(); }
  function clear() {
    $('content').hidden = true;
    $('screen').setAttribute('aria-busy', 'false');
    for (const key of ['date', 'machine', 'track', 'upload-time', 'speed', 'alignment', 'level']) field(key, '');
    $('rms-panel').hidden = $('files-panel').hidden = true;
    text('filename', 'Комплект работы'); text('status-description', ''); text('download-message', '');
    text('files-description', ''); info = null;
    downloads.forEach(button => { button.disabled = true; });
  }
  async function load() {
    clearTimeout(timer); controller?.abort();
    const request = controller = new AbortController();
    $('screen').setAttribute('aria-busy', 'true');
    text('message', 'Получаем сведения о работе…');
    $('message').classList.remove('has-error');
    try {
      // Ошибка отдельного источника не скрывает уже рассчитанные оценки.
      const initial = await Promise.allSettled([fetchWorkEvaluation(id, request.signal), fetchWorkInfo(id, request.signal)]);
      if (request !== controller || request.signal.aborted) return;
      if (initial[0].status === 'rejected') throw initial[0].reason;
      const evaluation = initial[0].value;
      const details = await Promise.allSettled([
        evaluation.status === 'DONE' ? findWorkSummary(id, request.signal) : Promise.resolve(null),
        findWorkUpload(id, request.signal),
      ]);
      if (request !== controller || request.signal.aborted) return;
      const summary = details[0].status === 'fulfilled' ? details[0].value : null;
      const upload = details[1].status === 'fulfilled' ? details[1].value : null;
      const errors = [...initial.slice(1), ...details].filter(result => result.status === 'rejected').map(result => result.reason.message);
      info = initial[1].status === 'fulfilled' ? initial[1].value : null;
      const [label, style] = states[evaluation.status];
      $('status').className = `badge ${style}`; text('status', label);
      text('status-description', evaluation.statusDescription || (evaluation.status === 'ANALYZING' ? 'Файлы сохранены. Ожидается результат анализа.' : ''));
      $('status-description').hidden = !$('status-description').textContent;
      text('number', `Работа №${id}`);
      text('filename', info?.filename || upload?.filename || `Комплект №${id}`);
      field('date', date(summary?.date));
      field('machine', summary ? [summary.machine, summary.machineNumber == null ? '' : `№${summary.machineNumber}`].filter(Boolean).join(' ') : '');
      field('track', summary ? [summary.peregon, summary.trackNumber == null ? '' : `путь ${summary.trackNumber}`].filter(Boolean).join(', ') : '');
      field('speed', number(summary?.metersPerHour));
      field('upload-time', upload?.uploadTime ? new Intl.DateTimeFormat('ru-RU', { dateStyle: 'short', timeStyle: 'short' }).format(new Date(upload.uploadTime)) + ' (местное время)' : '');
      $('metadata').hidden = [...$('metadata').children].every(element => element.hidden);
      for (const [element, key] of [['alignment', 'alignmentRmsMm'], ['level', 'levelRmsMm']]) {
        const value = evaluation.status === 'DONE' ? evaluation[key] : null;
        field(element, value == null ? '' : `${number(value)} мм`);
      }
      $('rms-panel').hidden = $('alignment').parentElement.hidden && $('level').parentElement.hidden;
      $('files-panel').hidden = !info;
      text('files-description', info ? `${info.filename}.srv · ${info.filename}.prm · ${info.filename}.crm` : '');
      downloads.forEach(button => { button.disabled = !info || !!downloadController; });
      $('content').hidden = false;
      $('message').classList.toggle('has-error', errors.length > 0);
      text('message', errors.length ? `Часть сведений недоступна. ${errors.join(' ')} Нажмите «Обновить».`
        : evaluation.status === 'ANALYZING' ? 'Результат анализа обновляется каждые 15 секунд.' : 'Сведения загружены с сервера.');
      if (visible() && evaluation.status === 'ANALYZING') timer = setTimeout(load, 15000);
    } catch (error) {
      if (error.name !== 'AbortError' && request === controller) {
        $('content').hidden = true;
        text('message', `${error.message} Нажмите «Обновить», чтобы повторить запрос.`);
        $('message').classList.add('has-error');
      }
    } finally { if (request === controller) $('screen').setAttribute('aria-busy', 'false'); }
  }
  function activate() {
    stop();
    if (!visible()) return;
    id = workId(location.hash);
    clear();
    $('back').href = workContext(id)?.returnTo || '#works';
    $('refresh').disabled = !id;
    if (!id) { text('message', 'В адресе указан некорректный номер работы. Вернитесь к списку и выберите работу.'); return; }
    document.getElementById('page-title').textContent = `Работа №${id}`;
    document.title = `Работа №${id} — Навигатор`;
    load();
  }
  for (const button of downloads) button.addEventListener('click', async () => {
    if (!id || !info || downloadController) return;
    const request = downloadController = new AbortController();
    const type = button.dataset.workDownload;
    const filename = downloadFilename(id, info.filename, type);
    downloads.forEach(item => { item.disabled = true; });
    $('download-message').classList.remove('has-error'); text('download-message', 'Готовим файл к скачиванию…');
    try {
      const blob = await fetchWorkDownload(id, type, request.signal);
      if (request.signal.aborted) return;
      const url = URL.createObjectURL(blob);
      const link = document.createElement('a'); link.href = url; link.download = filename;
      document.body.append(link); link.click(); link.remove();
      setTimeout(() => URL.revokeObjectURL(url), 1000);
      text('download-message', `Файл «${filename}» передан браузеру для сохранения.`);
    } catch (error) {
      if (error.name !== 'AbortError') { text('download-message', error.message); $('download-message').classList.add('has-error'); }
    } finally {
      if (downloadController === request) { downloadController = null; downloads.forEach(item => { item.disabled = !info; }); }
    }
  });
  $('refresh').addEventListener('click', load);
  window.addEventListener('hashchange', activate);
  document.addEventListener('visibilitychange', () => { if (!visible()) stop(); else if (id) load(); });
  activate();
}
