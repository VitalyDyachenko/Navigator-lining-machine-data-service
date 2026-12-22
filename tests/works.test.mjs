import test from 'node:test';
import assert from 'node:assert/strict';
import { worksParams, fetchWorks, fetchWorkEvaluation, fetchWorkOptions } from '../frontend/js/works-data.js';

test('filters preserve paired machine/track identity and send exactly one RMS sort', () => {
  const params = worksParams({ from: '2026-01-01', to: '2026-12-21', machineName: 'ВПР & П', machineNumber: 0,
    peregonName: 'А – Б', trackNumber: '02', sort: 'levelRmsMm:desc', status: 'ERROR' }, 2);
  assert.equal(params.get('machineNumber'), '0');
  assert.equal(params.get('machineName'), 'ВПР & П');
  assert.equal(params.get('trackNumber'), '02');
  assert.equal(params.get('page'), '2');
  assert.equal(params.get('size'), '20');
  assert.equal(params.get('levelRmsMmSort'), 'desc');
  assert.equal(params.has('alignmentRmsMmSort'), false);
  assert.equal(params.has('status'), false);
  assert.deepEqual([...worksParams({ sort: 'invalid' }).keys()], ['page', 'size']);
});

const mock = data => { globalThis.fetch = async (path, options) => {
  assert.equal(options.cache, 'no-store');
  return { ok: true, json: async () => data };
}; };
test('work pages preserve missing and zero results, reject incorrect pagination and RMS', async () => {
  const data = { page: 0, totalPages: 1, totalElements: 1, works: [{ id: 1, date: '2026-01-01T12:00:00', alignmentRmsMm: 0, levelRmsMm: null }] };
  mock(data);
  assert.equal((await fetchWorks({}, 0)).works[0].alignmentRmsMm, 0);
  await assert.rejects(fetchWorks({}, 1), /формат/);
  mock({ ...data, works: [{ id: 1, alignmentRmsMm: -1 }] });
  await assert.rejects(fetchWorks({}, 0), /формат/);
});
test('evaluation supports all statuses and independent missing RMS', async () => {
  for (const status of ['DONE', 'ERROR', 'ANALYZING']) {
    mock({ status, alignmentRmsMm: 0 });
    assert.equal((await fetchWorkEvaluation(7)).status, status);
  }
  mock({ status: 'UNKNOWN' });
  await assert.rejects(fetchWorkEvaluation(7), /формат/);
});
test('lookup lists use backend field names and preserve track numbers as strings', async () => {
  mock({ machines: [{ name: 'ВПР', number: 0 }] });
  assert.equal((await fetchWorkOptions('machines'))[0].number, 0);
  mock({ tracks: [{ peregon: 'А – Б', trackNumber: '02' }] });
  assert.equal((await fetchWorkOptions('tracks'))[0].trackNumber, '02');
});
test('network failures, cancellation and server errors remain distinguishable', async () => {
  globalThis.fetch = async () => { throw new DOMException('Aborted', 'AbortError'); };
  await assert.rejects(fetchWorks({}, 0), { name: 'AbortError' });
  globalThis.fetch = async () => { throw new Error('offline'); };
  await assert.rejects(fetchWorks({}, 0), /Нет ответа/);
  globalThis.fetch = async () => ({ ok: false, status: 404, json: async () => ({ message: 'Работа не найдена', traceId: 'test-trace' }) });
  await assert.rejects(fetchWorkEvaluation(1), /Работа не найдена.*test-trace/);
});
