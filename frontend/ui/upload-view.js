// Отображение четырёх состояний макета и навигация. Сетевых запросов здесь нет.
const $ = selector => document.querySelector(selector);
const form = $('#upload-form');
const input = $('#work-folder');
const button = $('#choose-folder');
const title = $('#upload-heading');
const description = $('#upload-description');
const feedback = $('#upload-feedback');
const initialDescription = $('#page-description').innerHTML;
let busy = false;
const historyDownloads = new Map();
function updateHistoryDownload(id) {
  const button = document.querySelector(`[data-history-download="${id}"]`);
  if (!button) return;
  const state = historyDownloads.get(id);
  button.disabled = !!state?.busy;
  button.textContent = state?.busy ? 'Скачивание…' : 'Скачать файлы';
  const message = button.nextElementSibling;
  message.textContent = state?.message || '';
  message.classList.toggle('has-error', !!state?.error);
}
const states = {
  idle: ['Перетащите сюда папку с машины', 'Не нужно выбирать файлы по отдельности, форма принимает папку', 'Выбрать папку'],
  uploading: ['Папка выбрана, дождитесь загрузки', '', 'Загрузка…'],
  success: ['Папка загружена.', 'Информацию о всех загруженных работах можно посмотреть во вкладке «Просмотр»', 'Загрузка завершена'],
  error: ['Не удалось загрузить папку', '', 'Выбрать папку'],
};

export const view = {
  onHistoryDownload(handler) {
    $('#history-body').addEventListener('click', event => {
      const button = event.target.closest('[data-history-download]');
      if (button && !button.disabled) handler(Number(button.dataset.historyDownload));
    });
  },
  setHistoryDownload(id, busy, message, error = false) {
    historyDownloads.set(id, { busy, message, error });
    updateHistoryDownload(id);
  },
  setHistoryFilters({ from = '', to = '', status = '' }) {
    $('#history-from').value = from;
    $('#history-to').value = to;
    $('#history-status').value = status;
  },
  getFiles: () => [...input.files],
  isBusy: () => busy,
  onFolderChange: handler => input.addEventListener('change', handler),
  onDrop(handler) {
    let depth = 0;
    form.addEventListener('dragenter', event => { event.preventDefault(); if (!busy) { depth++; form.classList.add('drag-over'); } });
    form.addEventListener('dragover', event => { event.preventDefault(); if (event.dataTransfer) event.dataTransfer.dropEffect = busy ? 'none' : 'copy'; });
    form.addEventListener('dragleave', () => { if (--depth <= 0) { depth = 0; form.classList.remove('drag-over'); } });
    form.addEventListener('drop', event => {
      event.preventDefault(); depth = 0; form.classList.remove('drag-over');
      if (busy) return;
      // Получаем entries синхронно: после завершения события браузер закроет доступ.
      const entries = [...(event.dataTransfer?.items || [])].map(item => item.webkitGetAsEntry?.()).filter(Boolean);
      handler(entries);
    });
  },
  setState(state, message = '') {
    const texts = states[state];
    busy = state === 'uploading';
    form.dataset.state = state;
    form.setAttribute('aria-busy', String(busy));
    input.disabled = busy;
    button.disabled = busy || state === 'success';
    title.textContent = texts[0];
    description.textContent = state === 'error' ? 'Проверьте комплект и повторите загрузку. Подробности указаны ниже.' : texts[1];
    $('#button-label').textContent = texts[2];
    $('#button-background').hidden = state !== 'idle' && state !== 'error';
    $('#folder-help').hidden = state !== 'idle';
    $('#upload-limits').hidden = state !== 'idle';
    $('#result-actions').hidden = state !== 'success';
    feedback.hidden = !message;
    feedback.classList.toggle('error', state === 'error');
    feedback.textContent = message;
    if (state === 'success' || state === 'error') input.value = '';
  },
  onHistoryFilters(handler) {
    $('#history-filters').addEventListener('submit', event => {
      event.preventDefault();
      const from = $('#history-from').value;
      const to = $('#history-to').value;
      $('#history-to').setCustomValidity(from && to && to < from ? 'Конечная дата не может быть раньше начальной.' : '');
      if ($('#history-filters').reportValidity()) handler({ from, to, status: $('#history-status').value });
    });
    for (const id of ['#history-from', '#history-to']) $(id).addEventListener('input', () => $('#history-to').setCustomValidity(''));
  },
  onHistoryPage(handler) {
    $('#history-prev').addEventListener('click', () => handler(-1));
    $('#history-next').addEventListener('click', () => handler(1));
  },
  onHistoryRefresh(handler) { $('#history-refresh').addEventListener('click', handler); },
  setHistoryLoading() {
    $('#history-screen').setAttribute('aria-busy', 'true');
    $('.history-note').textContent = 'Получаем историю с сервера…';
    $('#empty-history').hidden = true;
    $('#history-prev').disabled = true;
    $('#history-next').disabled = true;
  },
  showHistoryError(message) {
    $('#history-screen').setAttribute('aria-busy', 'false');
    $('.history-note').textContent = message + ' Нажмите «Обновить», чтобы повторить запрос.';
    $('#history-body').replaceChildren();
    $('#history-page').textContent = '';
    $('#empty-history').hidden = true;
  },
  showHistory(result) {
    $('#history-screen').setAttribute('aria-busy', 'false');
    const body = $('#history-body');
    body.replaceChildren();
    const statuses = { DONE: ['ready', 'Готово'], ANALYZING: ['pending', 'Обрабатывается'], ERROR: ['error', 'Ошибка'] };
    for (const work of result.works) {
      const tr = document.createElement('tr');
      const cell = text => { const td = document.createElement('td'); td.textContent = text; tr.append(td); return td; };
      const name = cell(work.filename);
      const id = document.createElement('span');
      id.className = 'row-detail'; id.textContent = 'Работа №' + work.id; name.append(id);
      cell(new Intl.DateTimeFormat('ru-RU', { dateStyle: 'short', timeStyle: 'short' }).format(new Date(work.uploadTime)));
      cell(work.filename + '.srv, ' + work.filename + '.prm, ' + work.filename + '.crm');
      const state = cell('');
      const [style, label] = statuses[work.status];
      const badge = document.createElement('span');
      badge.className = 'badge ' + (style === 'ready' ? '' : style);
      const dot = document.createElement('img');
      dot.src = 'ui/' + style + '-dot.svg'; dot.width = 7; dot.height = 7; dot.alt = '';
      badge.append(dot, document.createTextNode(label)); state.append(badge);
      const detail = work.status === 'ERROR' ? work.statusDescription : '';
      if (detail) {
        const small = document.createElement('span'); small.className = 'row-detail'; small.textContent = detail; state.append(small);
      }
      const actions = cell('');
      const download = document.createElement('button');
      download.type = 'button'; download.className = 'quiet-button history-download';
      download.dataset.historyDownload = work.id;
      download.setAttribute('aria-label', `Скачать файлы работы №${work.id}`);
      const message = document.createElement('span');
      message.className = 'row-detail'; message.setAttribute('role', 'status');
      actions.append(download, message);
      body.append(tr);
      updateHistoryDownload(work.id);
    }
    $('#empty-history').hidden = result.works.length > 0;
    $('#empty-history').textContent = 'По выбранным условиям загрузок нет.';
    $('#history-page').textContent = result.totalPages ? 'Страница ' + (result.page + 1) + ' из ' + result.totalPages + ' · Всего работ: ' + result.totalElements : 'Всего работ: 0';
    $('#history-prev').disabled = result.page <= 0;
    $('#history-next').disabled = result.page + 1 >= result.totalPages;
    $('.history-note').textContent = 'История из базы данных. Время загрузки показано в вашем часовом поясе. Фильтры дат применяются по UTC.';
  },
};

button.addEventListener('click', () => input.click());
$('#choose-another').addEventListener('click', () => { view.setState('idle'); input.click(); });
form.addEventListener('submit', event => event.preventDefault());
function navigate() {
  const route = location.hash.split('?')[0];
  const history = route === '#history';
  const overview = route === '#overview';
  const works = route === '#works';
  const work = route === '#work';
  const machine = route === '#machine';
  const analyst = overview || works || work || machine;
  $('#history-screen').hidden = !history;
  $('#overview-screen').hidden = !overview;
  $('#works-screen').hidden = !works;
  $('#work-screen').hidden = !work;
  $('#machine-screen').hidden = !machine;
  $('#upload-screen').hidden = history || analyst;
  $('#analyst-navigation').hidden = !analyst;
  $('#upload-navigation').hidden = analyst;
  $('.brand').href = analyst ? '#overview' : '#upload';
  $('.brand').setAttribute('aria-label', analyst ? 'Навигатор — обзор' : 'Навигатор — загрузка');
  document.body.dataset.role = analyst ? 'analyst' : 'upload';
  document.querySelectorAll('[data-mode]').forEach(link => {
    if (link.dataset.mode === (analyst ? 'analyst' : 'upload')) link.setAttribute('aria-current', 'page');
    else link.removeAttribute('aria-current');
  });
  $('#page-title').textContent = machine ? 'Машины' : work ? 'Карточка работы' : works ? 'Работы' : overview ? 'Обзор' : history ? 'Просмотр загруженных работ' : 'Загрузка данных с машины';
  document.title = `${$('#page-title').textContent} — Навигатор`;
  if (machine) {
    $('#page-description').textContent = 'Наработка, объём выправки и результаты работ машины за выбранный период';
  } else if (work) {
    $('#page-description').textContent = 'Сведения о выправке, результаты анализа и исходные файлы';
  } else if (works) {
    $('#page-description').textContent = 'Выполненные работы, результаты анализа и состояния обработки загруженных комплектов';
  } else if (overview) {
    $('#page-description').textContent = 'Выполненные работы, обработка комплектов и последние загрузки';
  } else if (history) {
    $('#page-description').textContent = 'На этой странице вы можете увидеть информацию о ранее загруженных работах. Более подробная информация о работах доступна только из роли Аналитика.';
  } else {
    $('#page-description').innerHTML = initialDescription;
  }
  document.querySelectorAll('[data-screen]').forEach(link => {
    const active = link.dataset.screen === (machine ? 'machine' : works || work ? 'works' : overview ? 'overview' : history ? 'history' : 'upload');
    link.classList.toggle('active', active);
    if (active) link.setAttribute('aria-current', 'page'); else link.removeAttribute('aria-current');
  });
}
window.addEventListener('hashchange', navigate);
navigate();
