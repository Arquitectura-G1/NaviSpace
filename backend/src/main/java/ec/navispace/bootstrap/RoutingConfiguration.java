package ec.navispace.bootstrap;

import ec.navispace.modules.navigation.api.NavigationQueries;
import ec.navispace.modules.navigation.application.NavigationGraphRepository;
import ec.navispace.modules.navigation.application.RouteCalculation;
import ec.navispace.modules.navigation.domain.service.PedestrianRouter;
import ec.navispace.modules.navigation.infrastructure.SpatialNavigationGraphRepository;
import ec.navispace.modules.spatial.api.SpatialReader;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class RoutingConfiguration {
    @Bean
    NavigationGraphRepository navigationGraphRepository(SpatialReader spatial) {
        return new SpatialNavigationGraphRepository(spatial);
    }

    @Bean
    NavigationQueries routeCalculation(NavigationGraphRepository repository) {
        return new RouteCalculation(repository, new PedestrianRouter(), Clock.systemUTC());
    }
}
