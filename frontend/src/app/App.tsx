import { Link, Route, Routes } from 'react-router';
import { StartPage } from '../features/start/StartPage';

export function App() {
  return (
    <Routes>
      <Route path="/" element={<StartPage />} />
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
