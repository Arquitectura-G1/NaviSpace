import type { SpaceSummary } from './spaceTypes';

/** Where the screen stands while it resolves the pilot space. */
export type SpaceResolutionState =
  | { readonly phase: 'loading'; readonly requestId: number }
  | { readonly phase: 'found'; readonly requestId: number; readonly space: SpaceSummary }
  | { readonly phase: 'notFound'; readonly requestId: number }
  | { readonly phase: 'failed'; readonly requestId: number };

export type SpaceResolutionAction =
  | { readonly type: 'started'; readonly requestId: number }
  | { readonly type: 'resolved'; readonly requestId: number; readonly space: SpaceSummary | null }
  | { readonly type: 'failed'; readonly requestId: number };

export const initialSpaceResolution: SpaceResolutionState = { phase: 'loading', requestId: 0 };

/** Answers that belong to an older request are ignored, so a late reply cannot overwrite the new one. */
export function spaceResolutionReducer(
  state: SpaceResolutionState,
  action: SpaceResolutionAction,
): SpaceResolutionState {
  if (action.type === 'started') {
    return { phase: 'loading', requestId: action.requestId };
  }
  if (action.requestId !== state.requestId) {
    return state;
  }
  if (action.type === 'failed') {
    return { phase: 'failed', requestId: action.requestId };
  }
  return action.space === null
    ? { phase: 'notFound', requestId: action.requestId }
    : { phase: 'found', requestId: action.requestId, space: action.space };
}
