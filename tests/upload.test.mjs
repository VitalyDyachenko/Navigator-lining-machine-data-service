import test from 'node:test';
import assert from 'node:assert/strict';
import { uploadWork } from '../frontend/js/api.js';

test('parser errors explain invalid contents without questioning the origin of the files', async t => {
  const diagnostics = t.mock.method(console, 'error', () => {});
  for (const message of ['SRV file parsing error', 'Parsing validation error', 'Unsupported machine type: 999']) {
    globalThis.fetch = async () => new Response(JSON.stringify({ code: 'PARSER_EXCEPTION', message, traceId: 'parser-request' }), { status: 400 });
    await assert.rejects(uploadWork([]), error => {
      assert.match(error.message, /^Некорректное содержимое файлов\./);
      assert.doesNotMatch(error.message, /Код запроса|parser-request/);
      assert.doesNotMatch(error.message, /настоящий|формат файлов|SRV file|Parsing validation|Unsupported machine/);
      return true;
    });
  }
  assert.equal(diagnostics.mock.callCount(), 3);
  assert.deepEqual(diagnostics.mock.calls[0].arguments[1], { code: 'PARSER_EXCEPTION', traceId: 'parser-request' });
});

test('file validation errors explain the format checks separately from parsing errors', async () => {
  for (const message of ["Invalid file content for 'surveyFile': expected .srv (NavSRV), got 'NavCRM'", 'Empty file', 'Work filenames must match']) {
    globalThis.fetch = async () => new Response(JSON.stringify({ code: 'INVALID_WORK_FILES', message }), { status: 400 });
    await assert.rejects(uploadWork([]), error => {
      assert.match(error.message, /^Комплект не прошёл проверку формата файлов\./);
      assert.match(error.message, /не пустые.*одинаковые имена.*содержимое соответствует/);
      assert.doesNotMatch(error.message, /настоящий|не смог разобрать|Invalid file|Empty file|Work filenames must match/);
      return true;
    });
  }
});

test('other upload failures retain server details or HTTP fallback and log the request ID separately', async t => {
  const diagnostics = t.mock.method(console, 'error', () => {});
  globalThis.fetch = async () => new Response(JSON.stringify({ code: 'OTHER_ERROR', message: 'Сервис временно недоступен.', traceId: 'request-2' }), { status: 503 });
  await assert.rejects(uploadWork([]), { message: 'Сервис временно недоступен.' });
  assert.deepEqual(diagnostics.mock.calls[0].arguments[1], { code: 'OTHER_ERROR', traceId: 'request-2' });
  globalThis.fetch = async () => new Response('Bad gateway', { status: 502 });
  await assert.rejects(uploadWork([]), /Сервер отклонил загрузку \(HTTP 502\)\./);
});
