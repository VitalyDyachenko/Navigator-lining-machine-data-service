import test from 'node:test';
import assert from 'node:assert/strict';
import { machinePeriod, fetchMachineStatistics } from '../frontend/js/machine-data.js';

test('machine periods use calendar month, quarter and year, with inclusive UTC dates', () => {
  const now = new Date('2026-12-22T23:10:00Z');
  assert.deepEqual(machinePeriod('all', '', '', now), {});
  assert.deepEqual(machinePeriod('month', '', '', now), { from: '2026-12-01', to: '2026-12-22' });
  assert.deepEqual(machinePeriod('quarter', '', '', now), { from: '2026-10-01', to: '2026-12-22' });
  assert.deepEqual(machinePeriod('year', '', '', now), { from: '2026-01-01', to: '2026-12-22' });
  assert.deepEqual(machinePeriod('custom', '2025-01-01', ''), { from: '2025-01-01' });
  assert.deepEqual(machinePeriod('custom', '', '2025-02-01'), { to: '2025-02-01' });
});

const statistics = { totalHours: 0, totalKilometers: 0, totalWorks: 0, averageAlignmentRmsMm: 0,
  averageLevelRmsMm: null, weeklyKilometers: [{ weekStart: '2025-01-06', kilometers: 0 }] };
test('statistics sends exact machine pair and dates, preserving zero and absent RMS', async () => {
  const controller = new AbortController();
  globalThis.fetch = async (path, options) => {
    const url = new URL(path, 'http://localhost');
    assert.equal(url.pathname, '/api/machines/statistics');
    assert.equal(url.searchParams.get('name'), 'ВПР & П');
    assert.equal(url.searchParams.get('number'), '0');
    assert.equal(url.searchParams.get('from'), '2025-01-01');
    assert.equal(url.searchParams.has('to'), false);
    assert.equal(options.cache, 'no-store'); assert.equal(options.signal, controller.signal);
    return { ok: true, json: async () => statistics };
  };
  const data = await fetchMachineStatistics({ name: 'ВПР & П', number: 0 }, { from: '2025-01-01' }, controller.signal);
  assert.equal(data.averageAlignmentRmsMm, 0); assert.equal(data.averageLevelRmsMm, null);
});
test('invalid statistics is rejected rather than displayed as plausible data', async () => {
  for (const data of [{ ...statistics, totalWorks: -1 }, { ...statistics, totalKilometers: '12' },
    { ...statistics, weeklyKilometers: [{ weekStart: '2025-01-06', kilometers: -1 }] }]) {
    globalThis.fetch = async () => ({ ok: true, json: async () => data });
    await assert.rejects(fetchMachineStatistics({ name: 'ВПР', number: 1 }, {}), /формат/);
  }
});
test('machine API errors and aborts propagate to the caller', async () => {
  globalThis.fetch = async () => ({ ok: false, status: 503, json: async () => ({ message: 'Statistics offline' }) });
  await assert.rejects(fetchMachineStatistics({ name: 'ВПР', number: 1 }, {}), /Statistics offline/);
  globalThis.fetch = async () => { throw new DOMException('Aborted', 'AbortError'); };
  await assert.rejects(fetchMachineStatistics({ name: 'ВПР', number: 1 }, {}), { name: 'AbortError' });
});
