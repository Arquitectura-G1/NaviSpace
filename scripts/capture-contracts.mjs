// Capture two local builds against the same isolated TEST-17 database.
import assert from 'node:assert/strict';
import { spawn } from 'node:child_process';
import { once } from 'node:events';
import { copyFile, mkdir, writeFile } from 'node:fs/promises';
import { join, resolve } from 'node:path';

const [, , baseline, candidate, output] = process.argv;
assert(output && candidate && baseline, 'Expected V1 root, V2 root and a new output directory');
assert(/^jdbc:postgresql:\/\/127\.0\.0\.1:\d+\/navispace_route_test(?:\?.*)?$/.test(process.env.NAVI_DB_JDBC_URL),
  'Use the local navispace_route_test fixture only');
assert.notEqual(resolve(baseline), resolve(candidate));
await mkdir(output);

async function capture(base) {
  const record = {};
  async function request(key, url, payload, expected = 200) {
    const options = payload ? {
      method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(payload)
    } : {};
    const response = await fetch(url, { ...options, redirect: 'error', signal: AbortSignal.timeout(15000) });
    const body = await response.json();
    assert.equal(response.status, expected, key + ' returned ' + response.status);
    record[key] = { status: response.status, body };
    console.log(key, response.status, body.status ?? '');
    return body;
  }
  function unique(page, predicate) {
    assert.equal(page.page.totalPages, 1, 'Expected one page in the isolated fixture');
    const matches = page.items.filter(predicate);
    assert.equal(matches.length, 1);
    return matches[0];
  }
  const root = base + '/api/v1/public/spaces';
  const space = unique(await request('listPublicSpaces', root), s => s.code === 'TEST-17');
  const path = root + '/' + encodeURIComponent(space.id);
  await request('getPublishedMap', path + '/map');
  const points = await request('listSelectablePoints', path + '/navigation-points');
  const origin = unique(points, p => p.name === 'Entrada de la facultad');
  await request('resolvePublicPoint', path + '/navigation-points/' + encodeURIComponent(origin.id));
  const search = path + '/search?kind=PLACE&q=';
  const lab = unique(await request('searchPublishedCatalog', search + 'Hidraulica'),
    p => p.name === 'Laboratorio de Hidráulica' && p.navigable);
  const isolated = unique(await request('isolatedSearch', search + 'aislado'),
    p => p.name === 'Destino aislado');
  const route = path + '/routes/calculate';
  const body = { originPointId: origin.id, destinationPlaceId: lab.placeId, mobilityCodes: [] };
  const found = await request('calculateRoute', route, body);
  assert.equal(found.status, 'ROUTE_FOUND');
  assert.notEqual(found.destinationAccessPointId, lab.placeId);
  unique(points, p => p.id === found.destinationAccessPointId);
  await request('samePoint', route, { ...body, originPointId: found.destinationAccessPointId });
  await request('disconnected', route, { ...body, destinationPlaceId: isolated.placeId });
  await request('stepFree', route, { ...body, mobilityCodes: ['STEP_FREE'] });
  await request('invalidSelection', route, { ...body, destinationPlaceId: origin.id }, 422);
  return record;
}

for (const [label, cwd] of [['v1', baseline], ['v2', candidate]]) {
  console.log(label);
  const dir = join(output, label);
  await mkdir(dir);
  for (const name of ['buildings', 'points', 'edges']) {
    const file = name + '.geojson';
    await copyFile(join(cwd, 'data/pilot/uce-fica', file), join(dir, file));
  }
  await copyFile(join(cwd, 'docs/api/openapi.yaml'), join(dir, 'openapi.yaml'));
  const app = spawn('java', ['-jar', 'backend/target/navispace.jar'], {
    cwd, env: { ...process.env, NAVI_BIND_ADDRESS: '127.0.0.1', NAVI_BACKEND_PORT: '0' },
    stdio: ['ignore', 'pipe', 'inherit']
  });
  try {
    const port = await new Promise((accept, reject) => {
      const timeout = setTimeout(() => reject(new Error('Startup timed out')), 60000);
      timeout.unref();
      app.once('error', reject);
      app.once('exit', code => reject(new Error('Server exited with code ' + code)));
      let tail = '';
      app.stdout.on('data', chunk => {
        tail = (tail + chunk).slice(-8192);
        const match = tail.match(/Tomcat started on port (\d+)/);
        if (match) {
          clearTimeout(timeout);
          accept(match[1]);
        }
      });
    });
    const result = await capture('http://127.0.0.1:' + port);
    await writeFile(join(output, label + '.json'), JSON.stringify(result, null, 2));
  } finally {
    if (app.pid && app.exitCode === null && app.kill()) await once(app, 'exit');
  }
}
