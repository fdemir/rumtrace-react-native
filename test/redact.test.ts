import assert from 'node:assert/strict';
import { test } from 'node:test';

import {
  buildViewUrl,
  isSensitiveParam,
  sanitizeParams,
} from '../src/instrumentation/redact.ts';

test('redacts sensitive route parameters', () => {
  const params = { accessToken: 'abc', id: '12', filter: { a: 1 } };

  assert.deepEqual(sanitizeParams(params), {
    accessToken: '[REDACTED]',
    id: '12',
    filter: '[OBJECT]',
  });
  assert.equal(
    buildViewUrl('m/[id]', params),
    '/m/[id]?accessToken=%5BREDACTED%5D&id=12&filter=%5BOBJECT%5D',
  );
});

test('recognizes sensitive names whatever the letter case', () => {
  for (const name of [
    'API_KEY',
    'Password',
    'clientSecret',
    'Cookie',
    'code',
    'auth_state',
    'session_id',
  ]) {
    assert.ok(isSensitiveParam(name), name);
  }
});

test('keeps ordinary params', () => {
  for (const name of ['id', 'title', 'author', 'genreId', 'year', 'state_name']) {
    assert.ok(!isSensitiveParam(name), name);
  }
  assert.equal(buildViewUrl('m/[id]', { id: '7', image: undefined }), '/m/[id]?id=7');
  assert.equal(buildViewUrl('home'), '/home');
});
