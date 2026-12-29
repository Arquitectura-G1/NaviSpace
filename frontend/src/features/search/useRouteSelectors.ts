import { useCallback, useEffect, useReducer, useRef, useState } from 'react';
import { createSearchController, createSelectionEmitter } from './searchController';
import {
  createInitialState,
  nextPageToLoad,
  searchReducer,
  selectRouteSelection,
  type SearchState,
} from './searchState';
import type { RouteSelection, SearchClient, SearchItem, Uuid } from './types';

export interface UseRouteSelectorsOptions {
  readonly spaceId: Uuid | null;
  readonly client: SearchClient;
  readonly onSelectionChange?: (selection: RouteSelection) => void;
}

export function useRouteSelectors({ spaceId, client, onSelectionChange }: UseRouteSelectorsOptions) {
  const [state, dispatch] = useReducer(searchReducer, spaceId, createInitialState);

  // Latest values for the controller, so its handlers stay stable and never read a stale render.
  const stateRef = useRef<SearchState>(state);
  stateRef.current = state;
  const clientRef = useRef(client);
  const onChangeRef = useRef(onSelectionChange);
  useEffect(() => {
    clientRef.current = client;
    onChangeRef.current = onSelectionChange;
  });

  const [controller] = useState(() =>
    createSearchController({ getState: () => stateRef.current, dispatch, getClient: () => clientRef.current }),
  );
  const [emitSelection] = useState(() => createSelectionEmitter(() => onChangeRef.current));

  useEffect(() => {
    controller.start(spaceId);
    return () => controller.stop();
  }, [controller, spaceId]);

  // Origins may span several pages: keep loading until the list is complete.
  const { status: originsStatus, page: originsPage } = state.origins;
  useEffect(() => {
    controller.continueOrigins();
  }, [controller, originsStatus, originsPage, state.spaceId]);

  const { originPointId, destinationPlaceId } = selectRouteSelection(state);
  useEffect(() => {
    emitSelection({ originPointId, destinationPlaceId });
  }, [emitSelection, originPointId, destinationPlaceId]);

  const selectOrigin = useCallback((pointId: Uuid | null) => {
    dispatch({ type: 'originSelected', pointId });
  }, []);

  const selectDestination = useCallback((item: SearchItem) => {
    dispatch({ type: 'destinationSelected', item });
  }, []);

  return {
    state,
    selection: { originPointId, destinationPlaceId } satisfies RouteSelection,
    canLoadMore: nextPageToLoad(state) !== null,
    setQuery: controller.setQuery,
    selectOrigin,
    selectDestination,
    loadMore: controller.loadMore,
    retry: controller.retry,
    retryOrigins: controller.retryOrigins,
  };
}
