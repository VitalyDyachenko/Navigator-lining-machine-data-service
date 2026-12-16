import { fetchWorkHistory } from './api.js';

// История поступает с сервера; локальные попытки не являются работами в БД.
export function connectHistory(view) {
  let page = 0;
  let filters = {};
  let controller;
  let timer;
  const visible = () => location.hash === '#history' && !document.hidden;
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
  view.onHistoryFilters(values => { filters = values; page = 0; load(); });
  view.onHistoryPage(direction => { page = Math.max(0, page + direction); load(); });
  view.onHistoryRefresh(load);
  window.addEventListener('hashchange', activate);
  document.addEventListener('visibilitychange', activate);
  activate();
  return { refresh: () => { page = 0; if (visible()) load(); } };
}
