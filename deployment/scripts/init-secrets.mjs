import { randomBytes } from 'node:crypto';
import { constants } from 'node:fs';
import { copyFile, mkdir, writeFile } from 'node:fs/promises';

const root = new URL('../../', import.meta.url);

async function createIfAbsent(path, create) {
  try {
    await create(new URL(path, root));
    console.log(`Creado: ${path}`);
  } catch (error) {
    if (error.code !== 'EEXIST') throw error;
    console.log(`Conservado: ${path}`);
  }
}

await mkdir(new URL('.secrets/runtime/', root), { recursive: true, mode: 0o700 });
await createIfAbsent('.env', (destination) =>
  copyFile(new URL('.env.example', root), destination, constants.COPYFILE_EXCL),
);

for (const path of [
  '.secrets/db-admin',
  '.secrets/db-migrator',
  '.secrets/runtime/spring.datasource.password',
]) {
  await createIfAbsent(path, (file) =>
    writeFile(file, randomBytes(32).toString('hex'), { flag: 'wx', mode: 0o444 }),
  );
}
