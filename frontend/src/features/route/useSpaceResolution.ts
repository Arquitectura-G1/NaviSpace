import { useCallback, useEffect, useReducer, useRef } from 'react';
import { findSpaceByCode } from './spaceResolution';
import { initialSpaceResolution, spaceResolutionReducer } from './spaceResolutionState';
import type { SpaceClient } from './spaceTypes';

export interface UseSpaceResolutionOptions {
  readonly client: SpaceClient;
  readonly code: string;
}

/** Resolves the space for `code` on mount and again on `retry`; never picks another space. */
export function useSpaceResolution({ client, code }: UseSpaceResolutionOptions) {
  const [state, dispatch] = useReducer(spaceResolutionReducer, initialSpaceResolution);
  const requestCounter = useRef(0);
  const abortRef = useRef<AbortController | null>(null);
  const clientRef = useRef(client);
  useEffect(() => {
    clientRef.current = client;
  });

  const resolve = useCallback(() => {
    abortRef.current?.abort();
    const controller = new AbortController();
    abortRef.current = controller;
    requestCounter.current += 1;
    const requestId = requestCounter.current;
    dispatch({ type: 'started', requestId });

    findSpaceByCode({ client: clientRef.current, code, signal: controller.signal }).then(
      (lookup) => {
        if (!controller.signal.aborted) {
          dispatch({ type: 'resolved', requestId, lookup });
        }
      },
      () => {
        if (!controller.signal.aborted) {
          dispatch({ type: 'failed', requestId });
        }
      },
    );
  }, [code]);

  useEffect(() => {
    resolve();
    return () => abortRef.current?.abort();
  }, [resolve]);

  return { state, retry: resolve };
}
