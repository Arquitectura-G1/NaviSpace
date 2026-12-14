import { renderToStaticMarkup } from 'react-dom/server';
import { MemoryRouter } from 'react-router';
import { describe, expect, it } from 'vitest';
import { App } from '../src/app/App';

function renderRoute(path: string) {
  return renderToStaticMarkup(
    <MemoryRouter initialEntries={[path]}>
      <App />
    </MemoryRouter>,
  );
}

describe('rutas de Navi Space', () => {
  it('identifica el piloto en la página inicial', () => {
    const page = renderRoute('/');
    expect(page).toContain('<h1>Navi Space</h1>');
    expect(page).toContain('Universidad Central del Ecuador');
  });

  it('permite volver al inicio desde una ruta desconocida', () => {
    const page = renderRoute('/ruta-desconocida');
    expect(page).toContain('<h1>Página no encontrada</h1>');
    expect(page).toContain('href="/"');
  });
});
