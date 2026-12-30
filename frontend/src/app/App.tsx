import { lazy, Suspense } from 'react';
import { Link, Route, Routes } from 'react-router';
import { StartPage } from '../features/start/StartPage';

// Loaded on demand: the map screen pulls in MapLibre, which the start page does not need.
const RoutePage = lazy(() =>
  import('../features/route/RoutePage').then((module) => ({ default: module.RoutePage })),
);

export function App() {
  return (
    <Routes>
      <Route path="/" element={<StartPage />} />
      <Route
        path="/mapa"
        element={
          <Suspense
            fallback={
              <main>
                <p role="status">Cargando…</p>
              </main>
            }
          >
            <RoutePage />
          </Suspense>
        }
      />
      <Route
        path="*"
        element={
          <main>
            <h1>Página no encontrada</h1>
            <Link to="/">Volver al inicio</Link>
          </main>
        }
      />
    </Routes>
  );
}
