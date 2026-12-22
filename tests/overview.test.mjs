import test from 'node:test';
import assert from 'node:assert/strict';
import { getPeriod, averageRms, fetchOverview } from '../frontend/js/overview-data.js';

test('calendar periods, leap day and equally long comparison interval', () => {
  const now = new Date('2026-12-21T18:00:00Z');
  const thirty = getPeriod('30', now);
  assert.deepEqual(thirty.current, { from: '2026-11-22', to: '2026-12-21' });
  assert.deepEqual(thirty.previous, { from: '2026-10-23', to: '2026-11-21' });
  assert.equal(getPeriod('quarter', now).current.from, '2026-10-01');
  assert.equal(getPeriod('year', now).current.from, '2026-01-01');
  assert.equal(getPeriod('30', new Date('2024-03-01T00:00:00Z')).current.from, '2024-02-01');
});

test('RMS excludes missing results, includes zero, and counts each metric separately', () => {
  const works = [{ alignmentRmsMm: 0, levelRmsMm: null }, { alignmentRmsMm: 2, levelRmsMm: 6 }, {}];
  assert.deepEqual(averageRms(works, 'alignmentRmsMm'), { value: 1, count: 2 });
  assert.deepEqual(averageRms(works, 'levelRmsMm'), { value: 6, count: 1 });
  assert.deepEqual(averageRms([], 'alignmentRmsMm'), { value: null, count: 0 });
});

const period = getPeriod('30', new Date('2026-12-21T18:00:00Z'));
function fixture({ badStatistics = false, changedPage = false } = {}) {
  const calls = [];
  const works = Array.from({ length: 201 }, (_, index) => ({ id: index + 1, alignmentRmsMm: index === 200 ? 0 : 2, levelRmsMm: index === 200 ? null : 4 }));
  globalThis.fetch = async (path, options) => {
    const url = new URL(path, 'http://localhost');
    const params = url.searchParams;
    calls.push(url);
    assert.equal(options.cache, 'no-store');
    let data;
    if (url.pathname === '/api/works') {
      const previous = params.get('from') === period.previous.from;
      const page = Number(params.get('page'));
      data = { works: previous ? works.slice(0, 1) : works.slice(page * 200, page * 200 + 200), page,
        totalElements: previous ? 10 : changedPage && page === 1 ? 202 : 201, totalPages: previous ? 10 : 2 };
    } else if (url.pathname === '/api/machines') {
      data = { machines: [{ name: 'ВПР & П', number: 1 }, { name: 'Дуоматик', number: 2 }] };
    } else if (url.pathname === '/api/machines/statistics') {
      if (badStatistics && params.get('number') === '2') return { ok: false, status: 503, json: async () => ({ message: 'Statistics offline' }) };
      const previous = params.get('from') === period.previous.from;
      data = { totalKilometers: previous ? 5 : Number(params.get('number')) * 10 };
    } else if (url.pathname === '/api/works/statuses') {
      const status = params.get('status') || 'DONE';
      const total = status === 'ERROR' ? 0 : status === 'ANALYZING' ? 2 : 5;
      data = { works: total ? [{ id: 1, filename: '#test', uploadTime: '2026-12-21T12:00:00Z', status }] : [], page: 0, size: Number(params.get('size')), totalElements: total, totalPages: total ? 1 : 0 };
    } else throw Error('Unexpected API ' + path);
    return { ok: true, json: async () => data };
  };
  return calls;
}

test('overview combines all pages, machine statistics, separate status counts and comparison', async () => {
  const original = globalThis.fetch;
  try {
    const calls = fixture();
    const result = await fetchOverview(period);
    assert.equal(result.completed.data.count, 201);
    assert.equal(result.completed.data.alignment.count, 201);
    assert.equal(result.completed.data.alignment.value, 400 / 201);
    assert.equal(result.completed.data.level.count, 200);
    assert.deepEqual(result.distance.data, { current: 30, previous: 10 });
    assert.equal(result.pending.data.totalElements, 2);
    assert.equal(result.errors.data.totalElements, 0);
    assert.equal(result.done.data.totalElements, 5);
    assert.equal(result.previous.data, 10);
    assert.ok(calls.some(url => url.pathname === '/api/works' && url.searchParams.get('page') === '1'));
    assert.ok(calls.some(url => url.searchParams.get('name') === 'ВПР & П'));
  } finally { globalThis.fetch = original; }
});

test('partial failure does not turn unavailable kilometers into zero or discard other data', async () => {
  const original = globalThis.fetch;
  try {
    fixture({ badStatistics: true });
    const result = await fetchOverview(period);
    assert.match(result.distance.error, /Statistics offline/);
    assert.equal(result.distance.data, undefined);
    assert.equal(result.completed.data.count, 201);
    assert.equal(result.errors.data.totalElements, 0);
  } finally { globalThis.fetch = original; }
});

test('changing pagination is reported instead of displaying an incomplete average', async () => {
  const original = globalThis.fetch;
  try {
    fixture({ changedPage: true });
    const result = await fetchOverview(period);
    assert.match(result.completed.error, /изменился/);
    assert.equal(result.completed.data, undefined);
  } finally { globalThis.fetch = original; }
});

test('canceled overview is not rendered as a server failure', async () => {
  const original = globalThis.fetch;
  try {
    fixture();
    const controller = new AbortController(); controller.abort();
    await assert.rejects(fetchOverview(period, controller.signal), { name: 'AbortError' });
  } finally { globalThis.fetch = original; }
});
