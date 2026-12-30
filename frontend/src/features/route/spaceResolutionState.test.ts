import { describe, expect, it } from 'vitest';
import {
  initialSpaceResolution,
  spaceResolutionReducer,
  type SpaceResolutionState,
} from './spaceResolutionState';
import type { SpaceSummary } from './spaceTypes';

const space: SpaceSummary = {
  id: '11111111-1111-4111-8111-111111111111',
  name: 'Facultad de Ingeniería',
  code: 'UCE-FICA',
  description: null,
};

function started(requestId: number): SpaceResolutionState {
  return spaceResolutionReducer(initialSpaceResolution, { type: 'started', requestId });
}

describe('spaceResolutionReducer', () => {
  it('starts in loading', () => {
    expect(initialSpaceResolution.phase).toBe('loading');
  });

  it('stores the resolved space', () => {
    const state = spaceResolutionReducer(started(1), {
      type: 'resolved',
      requestId: 1,
      lookup: { kind: 'found', space },
    });

    expect(state).toEqual({ phase: 'found', requestId: 1, space });
  });

  it('reports notFound when the code is missing, without choosing another space', () => {
    const state = spaceResolutionReducer(started(1), {
      type: 'resolved',
      requestId: 1,
      lookup: { kind: 'notFound' },
    });

    expect(state).toEqual({ phase: 'notFound', requestId: 1 });
  });

  it('reports ambiguous when several spaces share the code, without choosing one', () => {
    const state = spaceResolutionReducer(started(1), {
      type: 'resolved',
      requestId: 1,
      lookup: { kind: 'ambiguous' },
    });

    expect(state).toEqual({ phase: 'ambiguous', requestId: 1 });
  });

  it('ignores a late ambiguous answer from an older request', () => {
    const retrying = spaceResolutionReducer(started(1), { type: 'started', requestId: 2 });

    expect(
      spaceResolutionReducer(retrying, {
        type: 'resolved',
        requestId: 1,
        lookup: { kind: 'ambiguous' },
      }),
    ).toBe(retrying);
  });

  it('reports a failure so the screen can offer a retry', () => {
    const state = spaceResolutionReducer(started(1), { type: 'failed', requestId: 1 });

    expect(state.phase).toBe('failed');
  });

  it('goes back to loading on retry and drops the previous outcome', () => {
    const failed = spaceResolutionReducer(started(1), { type: 'failed', requestId: 1 });

    expect(spaceResolutionReducer(failed, { type: 'started', requestId: 2 })).toEqual({
      phase: 'loading',
      requestId: 2,
    });
  });

  it('ignores a late answer from an older request', () => {
    const retrying = spaceResolutionReducer(
      spaceResolutionReducer(started(1), { type: 'failed', requestId: 1 }),
      { type: 'started', requestId: 2 },
    );

    expect(
      spaceResolutionReducer(retrying, {
        type: 'resolved',
        requestId: 1,
        lookup: { kind: 'found', space },
      }),
    ).toBe(retrying);
    expect(spaceResolutionReducer(retrying, { type: 'failed', requestId: 1 })).toBe(retrying);
  });
});
