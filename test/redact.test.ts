import assert from 'node:assert/strict';
import { test } from 'node:test';

import {
  buildViewUrl,
  isSensitiveParam,
  redactAllParams,
  sanitizeParams,
  withoutQuery,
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

test('redacts all parameters of a sensitive route', () => {
  const params = redactAllParams({ key: '12', from: 'email' });

  assert.deepEqual(params, { key: '[REDACTED]', from: '[REDACTED]' });
  assert.equal(
    buildViewUrl('reset/[key]', params),
    '/reset/[key]?key=%5BREDACTED%5D&from=%5BREDACTED%5D',
  );
});

test('removes the query and the fragment of an address', () => {
  assert.equal(withoutQuery('https://a.example/b?c=1#d'), 'https://a.example/b');
  assert.equal(withoutQuery('https://a.example/b#d?c=1'), 'https://a.example/b');
  assert.equal(withoutQuery('https://a.example/b'), 'https://a.example/b');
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
