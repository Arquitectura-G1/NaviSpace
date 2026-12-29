import { useId, useState, type KeyboardEvent } from 'react';
import { createHttpSearchClient } from './httpSearchClient';
import { useRouteSelectors } from './useRouteSelectors';
import type { SearchState } from './searchState';
import {
  SEARCH_QUERY_MAX_LENGTH,
  type RouteSelection,
  type SearchClient,
  type SearchItem,
  type Uuid,
} from './types';
import './RouteSelectors.css';

const defaultClient = createHttpSearchClient();

export interface RouteSelectorsProps {
  readonly spaceId: Uuid | null;
  readonly onSelectionChange: (selection: RouteSelection) => void;
  /** Injectable for tests and examples; production uses the public HTTP client. */
  readonly client?: SearchClient;
}

export function RouteSelectors({ spaceId, onSelectionChange, client = defaultClient }: RouteSelectorsProps) {
  const selectors = useRouteSelectors({ spaceId, client, onSelectionChange });
  return (
    <RouteSelectorsView
      spaceId={spaceId}
      state={selectors.state}
      canLoadMore={selectors.canLoadMore}
      onQueryChange={selectors.setQuery}
      onSelectOrigin={selectors.selectOrigin}
      onSelectDestination={selectors.selectDestination}
      onLoadMore={selectors.loadMore}
      onRetry={selectors.retry}
      onRetryOrigins={selectors.retryOrigins}
    />
  );
}

export interface RouteSelectorsViewProps {
  readonly spaceId: Uuid | null;
  readonly state: SearchState;
  readonly canLoadMore: boolean;
  readonly onQueryChange: (text: string) => void;
  readonly onSelectOrigin: (pointId: Uuid | null) => void;
  readonly onSelectDestination: (item: SearchItem) => void;
  readonly onLoadMore: () => void;
  readonly onRetry: () => void;
  readonly onRetryOrigins: () => void;
}

/** Presentation only: renders a given state, so it can be tested without a DOM. */
export function RouteSelectorsView({
  spaceId,
  state,
  canLoadMore,
  onQueryChange: setQuery,
  onSelectOrigin: selectOrigin,
  onSelectDestination: selectDestination,
  onLoadMore: loadMore,
  onRetry: retry,
  onRetryOrigins: retryOrigins,
}: RouteSelectorsViewProps) {
  const ids = useId();
  const originId = `${ids}-origin`;
  const inputId = `${ids}-destination`;
  const listId = `${ids}-results`;
  const statusId = `${ids}-status`;
  const optionId = (index: number) => `${ids}-option-${index}`;

  const [open, setOpen] = useState(false);
  const [activeIndex, setActiveIndex] = useState(-1);

  const { origins, originPointId, destination } = state;
  const { items } = destination;
  const trimmed = destination.query.trim();
  const listVisible = open && items.length > 0;
  const activeId = listVisible && items[activeIndex] ? optionId(activeIndex) : undefined;

  function onQueryChange(text: string) {
    setQuery(text);
    setOpen(true);
    setActiveIndex(-1);
  }

  function choose(index: number) {
    const item = items[index];
    if (!item) return;
    selectDestination(item);
    setOpen(false);
    setActiveIndex(-1);
  }

  function onKeyDown(event: KeyboardEvent<HTMLInputElement>) {
    switch (event.key) {
      case 'ArrowDown':
        if (items.length === 0) return;
        event.preventDefault();
        setOpen(true);
        setActiveIndex((index) => (index + 1) % items.length);
        break;
      case 'ArrowUp':
        if (items.length === 0) return;
        event.preventDefault();
        setOpen(true);
        setActiveIndex((index) => (index <= 0 ? items.length - 1 : index - 1));
        break;
      case 'Enter':
        if (listVisible && activeId !== undefined) {
          event.preventDefault();
          choose(activeIndex);
        }
        break;
      case 'Escape':
        if (open) {
          event.preventDefault();
          setOpen(false);
          setActiveIndex(-1);
        }
        break;
    }
  }

  let message: string;
  switch (destination.status) {
    case 'loading':
      message = 'Buscando…';
      break;
    case 'empty':
      message = `No hay lugares navegables para «${trimmed}».`;
      break;
    case 'error':
      message = destination.errorOnNextPage
        ? 'No se pudo cargar la página siguiente.'
        : 'No se pudo completar la búsqueda.';
      break;
    case 'results':
      message = destination.loadingMore
        ? 'Cargando más resultados…'
        : destination.selected
          ? `Destino elegido: ${destination.selected.name}.`
          : `${items.length} resultados. Usa las flechas y Enter para elegir.`;
      break;
    default:
      message = spaceId === null ? 'Elige un espacio para buscar.' : 'Escribe el nombre de un lugar, por ejemplo Hidraulica.';
  }

  return (
    <div className="route-selectors">
      <div className="route-selectors__field">
        <label htmlFor={originId}>Punto de partida</label>
        <select
          id={originId}
          value={originPointId ?? ''}
          disabled={spaceId === null || origins.items.length === 0}
          onChange={(event) => selectOrigin(event.target.value || null)}
        >
          <option value="">Elige un punto de partida</option>
          {origins.items.map((point) => (
            <option key={point.id} value={point.id}>
              {point.name ?? 'Punto sin nombre'}
            </option>
          ))}
        </select>
        {origins.status === 'loading' && <p role="status">Cargando puntos de partida…</p>}
        {origins.status === 'error' && (
          <p role="alert">
            No se pudieron cargar los puntos de partida.{' '}
            <button type="button" onClick={retryOrigins}>
              Reintentar
            </button>
          </p>
        )}
      </div>

      <div className="route-selectors__field">
        <label htmlFor={inputId}>Destino</label>
        <input
          id={inputId}
          type="search"
          role="combobox"
          autoComplete="off"
          maxLength={SEARCH_QUERY_MAX_LENGTH}
          placeholder="Ej.: Hidraulica"
          value={destination.query}
          disabled={spaceId === null}
          aria-expanded={listVisible}
          aria-controls={listId}
          aria-autocomplete="list"
          aria-activedescendant={activeId}
          aria-describedby={statusId}
          onChange={(event) => onQueryChange(event.target.value)}
          onKeyDown={onKeyDown}
        />
        <ul id={listId} role="listbox" aria-label="Lugares encontrados" hidden={!listVisible}>
          {items.map((item, index) => (
            <li
              key={item.id}
              id={optionId(index)}
              role="option"
              aria-selected={destination.selected?.id === item.id}
              className={index === activeIndex ? 'is-active' : undefined}
              onMouseDown={(event) => event.preventDefault()}
              onClick={() => choose(index)}
            >
              <span className="route-selectors__name">{item.name}</span>
              <span className="route-selectors__meta">
                {item.category}
                {item.code ? ` · ${item.code}` : ''}
              </span>
            </li>
          ))}
        </ul>
        <p id={statusId} role="status">
          {message}
        </p>
        {destination.status === 'error' && (
          <button type="button" onClick={retry}>
            Reintentar
          </button>
        )}
        {destination.status === 'results' && canLoadMore && (
          <button type="button" onClick={loadMore}>
            Cargar más resultados
          </button>
        )}
      </div>
    </div>
  );
}
