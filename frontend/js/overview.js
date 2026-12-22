import { fetchOverview, getPeriod } from './overview-data.js';
import { overviewView } from '../ui/overview-view.js';
import { connectPeriodSelect } from '../ui/period-select.js';

export function connectOverview() {
  connectPeriodSelect(document.querySelector('#overview-period'));
  let controller;
  let timer;
  const visible = () => location.hash.split('?')[0] === '#overview' && !document.hidden;
  async function load() {
    clearTimeout(timer);
    controller?.abort();
    controller = new AbortController();
    const request = controller;
    const period = getPeriod(overviewView.period());
    overviewView.loading(period);
    try {
      const result = await fetchOverview(period, request.signal);
      if (request !== controller) return;
      overviewView.render(result, period);
      if (visible() && result.pending.data?.totalElements > 0) timer = setTimeout(load, 15000);
    } catch (error) {
      if (error.name !== 'AbortError' && request === controller) overviewView.error(error.message);
    }
  }
  function activate() {
    clearTimeout(timer);
    if (visible()) load();
    else controller?.abort();
  }
  overviewView.onChange(load);
  window.addEventListener('hashchange', activate);
  document.addEventListener('visibilitychange', activate);
  activate();
}
