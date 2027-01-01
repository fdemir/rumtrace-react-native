import assert from 'node:assert/strict';
import { test } from 'node:test';

import { getRoutePath } from '../src/instrumentation/route.ts';

const tab = (name: string, screen = 'index') => ({
  routes: [
    {
      name: '__root',
      state: {
        routes: [
          {
            name: '(tabs)',
            state: {
              index: 1,
              routes: [
                { name: 'other' },
                { name, state: { routes: [{ name: screen }] } },
              ],
            },
          },
        ],
      },
    },
  ],
});

test('gives each tab its own path', () => {
  assert.equal(getRoutePath(tab('home')), 'home');
  assert.equal(getRoutePath(tab('orders')), 'orders');
  assert.equal(getRoutePath(tab('orders', '[id]')), 'orders/[id]');
});

test('reads the open screen of a stack', () => {
  const routes = [{ name: '(tabs)' }, { name: 'item/[id]' }];

  assert.equal(getRoutePath({ routes }), 'item/[id]');
  assert.equal(getRoutePath({ index: 1, routes }), 'item/[id]');
  assert.equal(getRoutePath({ routes: [{ name: 'index' }] }), 'index');
});

test('finds the screen of a navigator that has no state yet', () => {
  const params = { screen: 'reset/[key]', params: { key: '1' } };

  assert.equal(getRoutePath({ routes: [{ name: '(modal)', params }] }), 'reset/[key]');
});

test('accepts a missing state', () => {
  assert.equal(getRoutePath(undefined), undefined);
  assert.equal(getRoutePath({ routes: [] }), undefined);
});
