# Frontend

Pantalla mínima de Navi Space con React, React Router, TypeScript estricto, Vite y CSS. MapLibre queda fijado como dependencia para la incorporación posterior de cartografía. Las llamadas que se incorporen usarán Fetch y las rutas normativas bajo `/api/v1`.

```sh
npm ci
npm run typecheck
npm test
npm run build
npm run dev
```

En PowerShell usa `npm.cmd`. Vite escucha en `127.0.0.1:5173`; `npm run preview` sirve una compilación en `127.0.0.1:4173`. La imagen edge copia el contenido de `dist/` a Caddy.

El lockfile está pendiente. OpenCode debe generarlo con Node 24.24.0 y npm 11.21.3 usando `npm install --package-lock-only --strict-peer-deps`, revisar su contenido y ejecutar las comprobaciones anteriores.
