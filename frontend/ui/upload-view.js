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
const states = {
  idle: ['Перетащите сюда папку с машины', 'Не нужно выбирать файлы по отдельности, форма принимает папку', 'Выбрать папку'],
  uploading: ['Папка выбрана, дождитесь загрузки', '', 'Загрузка…'],
  success: ['Папка загружена.', 'Информацию о всех загруженных работах можно посмотреть во вкладке «Просмотр»', 'Загрузка завершена'],
  error: ['Не удалось загрузить папку', '', 'Выбрать папку'],
};

export const view = {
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
  showHistory(rows, persisted = true) {
    const body = $('#history-body');
    body.replaceChildren();
    for (const row of rows) {
      const tr = document.createElement('tr');
      const cell = text => { const td = document.createElement('td'); td.textContent = text; tr.append(td); return td; };
      const name = cell(row.name);
      if (row.id != null) { const small = document.createElement('span'); small.className = 'row-detail'; small.textContent = `Работа №${row.id}`; name.append(small); }
      cell(new Intl.DateTimeFormat('ru-RU').format(new Date(row.date)));
      cell(row.files);
      const state = cell('');
      const badge = document.createElement('span');
      badge.className = `badge ${row.state === 'ready' ? '' : row.state}`;
      const dot = document.createElement('img');
      dot.src = `ui/${row.state === 'ready' ? 'ready' : row.state === 'pending' ? 'pending' : 'error'}-dot.svg`;
      dot.width = 7; dot.height = 7; dot.alt = '';
      badge.append(dot, document.createTextNode(row.state === 'ready' ? 'Готово' : row.state === 'pending' ? 'Загрузка' : 'Ошибка'));
      state.append(badge);
      if (row.message) { const small = document.createElement('span'); small.className = 'row-detail'; small.textContent = row.message; state.append(small); }
      body.append(tr);
    }
    $('#empty-history').hidden = rows.length > 0;
    $('.history-note').textContent = persisted
      ? 'История загрузок этого браузера. Общий список работ из базы пока недоступен через API.'
      : 'История текущего сеанса: браузер не разрешил сохранить её после закрытия страницы.';
  },
};

button.addEventListener('click', () => input.click());
$('#choose-another').addEventListener('click', () => { view.setState('idle'); input.click(); });
form.addEventListener('submit', event => event.preventDefault());
function navigate() {
  const history = location.hash === '#history';
  $('#history-screen').hidden = !history;
  $('#upload-screen').hidden = history;
  $('#page-title').textContent = history ? 'Просмотр загруженных работ' : 'Загрузка данных с машины';
  if (history) {
    $('#page-description').textContent = 'На этой странице вы можете увидеть информацию о ранее загруженных работах. Более подробная информация о работах доступна только из роли Аналитика.';
  } else {
    $('#page-description').innerHTML = initialDescription;
  }
  document.querySelectorAll('[data-screen]').forEach(link => {
    const active = link.dataset.screen === (history ? 'history' : 'upload');
    link.classList.toggle('active', active);
    if (active) link.setAttribute('aria-current', 'page'); else link.removeAttribute('aria-current');
  });
}
window.addEventListener('hashchange', navigate);
navigate();
