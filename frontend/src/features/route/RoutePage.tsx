import { useState } from 'react';
import { CampusMap } from '../map/CampusMap';
import { RouteSelectors } from '../search/RouteSelectors';
import { createHttpRouteClient } from './httpRouteClient';
import { createHttpSpaceClient } from './httpSpaceClient';
import './RoutePage.css';
import { RoutePageView } from './RoutePageView';
import { PILOT_SPACE_CODE } from './spaceResolution';
import { useRouteCalculation } from './useRouteCalculation';
import { useSpaceResolution } from './useSpaceResolution';

/** Public screen: resolves the space, composes selectors and map, and calculates the route. */
export function RoutePage() {
  const [spaceClient] = useState(() => createHttpSpaceClient());
  const [routeClient] = useState(() => createHttpRouteClient());

  const { state: space, retry: retrySpace } = useSpaceResolution({
    client: spaceClient,
    code: PILOT_SPACE_CODE,
  });
  const spaceId = space.phase === 'found' ? space.space.id : null;

  const route = useRouteCalculation({ spaceId, client: routeClient });

  return (
    <RoutePageView
      space={space}
      onRetrySpace={retrySpace}
      outcome={route.state.outcome}
      avoidSteps={route.state.avoidSteps}
      canCalculate={route.canCalculate}
      onAvoidStepsChange={route.setAvoidSteps}
      onCalculate={route.calculate}
      selectors={<RouteSelectors spaceId={spaceId} onSelectionChange={route.onSelectionChange} />}
      map={<CampusMap spaceId={spaceId} routeGeometry={route.routeGeometry} />}
    />
  );
}
