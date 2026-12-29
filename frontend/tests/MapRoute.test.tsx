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

describe('acceso a la pantalla de ruta', () => {
  it('enlaza desde la página inicial a /mapa sin cambiar su contenido', () => {
    const page = renderRoute('/');
    expect(page).toContain('href="/mapa"');
    expect(page).toContain('<h1>Navi Space</h1>');
  });

  it('no carga la pantalla del mapa al renderizar la página inicial', () => {
    expect(renderRoute('/')).not.toContain('Ruta en la facultad');
  });
});
