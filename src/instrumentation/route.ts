interface RouteLike {
  name?: string;
  params?: unknown;
  state?: unknown;
}

interface StateLike {
  index?: number;
  routes?: RouteLike[];
}

/**
 * Returns the path of the open screen in all navigators, for example `home` or `orders/[id]`. Group names such as
 * `(tabs)` and a last `index` are left out, as in an address. Returns undefined when there is no state.
 */
export function getRoutePath(rootState: unknown): string | undefined {
  const names: string[] = [];
  let state = rootState as StateLike | undefined;

  while (state?.routes?.length) {
    const route: RouteLike =
      state.routes[state.index ?? state.routes.length - 1] ?? {};
    names.push(route.name ?? '');
    state = (route.state as StateLike | undefined) ?? nextScreen(route.params);
  }
  if (names.length === 0) return undefined;

  // Expo Router puts all screens in a route with the name `__root`.
  const parts = names
    .join('/')
    .split('/')
    .filter(part => part && part !== '__root' && !/^\(.*\)$/.test(part));
  if (parts.length > 1 && parts[parts.length - 1] === 'index') parts.pop();
  return parts.join('/') || 'index';
}

/** A navigator that did not draw yet has no state. Its params then tell which screen it will open. */
function nextScreen(params: unknown): StateLike | undefined {
  const next = params as { screen?: unknown; params?: unknown } | undefined;
  return typeof next?.screen === 'string'
    ? { routes: [{ name: next.screen, params: next.params }] }
    : undefined;
}
