import test from 'node:test';
import assert from 'node:assert/strict';
import { workId, findWorkSummary, findWorkUpload, fetchWorkInfo, fetchWorkDownload, downloadFilename, rememberWork, workContext } from '../frontend/js/work-data.js';

test('direct card links only accept positive safe work IDs', () => {
  assert.equal(workId('#work?id=4'), 4);
  for (const value of ['', '#work', '#work?id=-1', '#work?id=0', '#work?id=1e2', '#work?id=9007199254740993']) assert.equal(workId(value), null);
});

test('direct link finds summary and upload across pages; selected row avoids unnecessary listing', async () => {
  const calls = [];
  globalThis.fetch = async path => {
    const url = new URL(path, 'http://localhost'); calls.push(url);
    const page = Number(url.searchParams.get('page'));
    assert.equal(url.searchParams.get('size'), '200');
    const item = url.pathname.endsWith('statuses')
      ? { id: 501, filename: 'Комплект', uploadTime: '2026-12-22T00:00:00Z', status: 'DONE' }
      : { id: 501, date: '2025-01-02T00:00:00' };
    return { ok: true, json: async () => ({ page, totalPages: 2, totalElements: 201, works: page === 1 ? [item] : [] }) };
  };
  assert.equal((await findWorkSummary(501)).id, 501);
  assert.equal((await findWorkUpload(501)).filename, 'Комплект');
  assert.equal(calls.length, 4);
  assert.equal(await findWorkSummary(999), null);
  rememberWork({ id: 501, date: '2025-01-02T00:00:00' }, '#works?view=uploads&status=DONE');
  globalThis.fetch = () => { throw new Error('Should use selected row'); };
  assert.equal((await findWorkSummary(501)).id, 501);
  assert.equal(workContext(501).returnTo, '#works?view=uploads&status=DONE');
});

test('file metadata validates work identity and keeps source filenames', async () => {
  globalThis.fetch = async () => ({ ok: true, json: async () => ({ id: 4, filename: '#83000235' }) });
  assert.equal((await fetchWorkInfo(4)).filename, '#83000235');
  await assert.rejects(fetchWorkInfo(5), /имя комплекта/);
});

test('downloads use correct API paths, binary body, errors and cancellation', async () => {
  const calls = [];
  const blob = new Blob(['fixture']);
  globalThis.fetch = async (path, options) => {
    calls.push(path); assert.equal(options.cache, 'no-store');
    return { ok: true, blob: async () => blob };
  };
  for (const type of ['archive', 'srv', 'prm', 'crm']) assert.equal(await fetchWorkDownload(4, type), blob);
  assert.deepEqual(calls, ['archive', 'srv', 'prm', 'crm'].map(type => `/api/workfiles/4/${type}`));
  await assert.rejects(fetchWorkDownload(4, 'exe'), /тип файла/);
  globalThis.fetch = async () => ({ ok: false, status: 404, json: async () => ({ message: 'Работа не найдена' }) });
  await assert.rejects(fetchWorkDownload(4, 'archive'), /Работа не найдена/);
  globalThis.fetch = async () => { throw new DOMException('Aborted', 'AbortError'); };
  await assert.rejects(findWorkUpload(999), { name: 'AbortError' });
});

test('download names preserve Cyrillic and strip source directory components', () => {
  assert.equal(downloadFilename(4, 'Папка\\Комплект', 'srv'), 'Комплект.srv');
  assert.equal(downloadFilename(4, '../Комплект', 'prm'), 'Комплект.prm');
  assert.equal(downloadFilename(4, '#83000235', 'crm'), '#83000235.crm');
  assert.equal(downloadFilename(4, 'Комплект', 'archive'), 'work-4.zip');
});
