import { Link } from 'react-router';

export function StartPage() {
  return (
    <main>
      <h1>Navi Space</h1>
      <p>Entorno inicial del piloto de navegación de la Universidad Central del Ecuador.</p>
      <p>
        <Link to="/mapa">Calcular una ruta en la facultad</Link>
      </p>
    </main>
  );
}
