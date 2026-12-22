import { fetchWorkHistory } from './api.js';
import { fetchWorkDownload, downloadFilename } from './work-data.js';

// История поступает с сервера; локальные попытки не являются работами в БД.
export function connectHistory(view) {
  let page = 0;
  let filters = {};
  let controller;
  let timer;
  const downloads = new Set();
  view.onHistoryDownload(async id => {
    if (downloads.has(id)) return;
    downloads.add(id);
    view.setHistoryDownload(id, true, 'Готовим ZIP…');
    try {
      const blob = await fetchWorkDownload(id, 'archive');
      const url = URL.createObjectURL(blob);
      const link = document.createElement('a');
      link.href = url;
      link.download = downloadFilename(id, '', 'archive');
      document.body.append(link); link.click(); link.remove();
      setTimeout(() => URL.revokeObjectURL(url), 1000);
      view.setHistoryDownload(id, false, 'ZIP передан браузеру для сохранения.');
    } catch (error) {
      view.setHistoryDownload(id, false, error.message, true);
    } finally { downloads.delete(id); }
  });
  const visible = () => location.hash.split('?')[0] === '#history' && !document.hidden;
  async function load() {
    clearTimeout(timer);
    controller?.abort();
    controller = new AbortController();
    const request = controller;
    view.setHistoryLoading();
    try {
      const result = await fetchWorkHistory({ ...filters, page }, request.signal);
      if (request !== controller) return;
      if (page > 0 && page >= result.totalPages) {
        page = Math.max(0, result.totalPages - 1);
        return load();
      }
      view.showHistory(result);
      if (visible() && result.works.some(work => work.status === 'ANALYZING')) timer = setTimeout(load, 5000);
    } catch (error) {
      if (error.name !== 'AbortError' && request === controller) view.showHistoryError(error.message);
    }
  }
  function activate() {
    clearTimeout(timer);
    if (visible()) load();
    else controller?.abort();
  }
  function applyRoute() {
    if (location.hash.split('?')[0] === '#history') {
      const params = new URLSearchParams(location.hash.split('?')[1] || '');
      if (params.size) {
        filters = Object.fromEntries(['from', 'to', 'status'].map(key => [key, params.get(key) || '']));
        page = 0;
        view.setHistoryFilters(filters);
      }
    }
    activate();
  }
  view.onHistoryFilters(values => { filters = values; page = 0; load(); });
  view.onHistoryPage(direction => { page = Math.max(0, page + direction); load(); });
  view.onHistoryRefresh(load);
  window.addEventListener('hashchange', applyRoute);
  document.addEventListener('visibilitychange', activate);
  applyRoute();
  return { refresh: () => { page = 0; if (visible()) load(); } };
}
