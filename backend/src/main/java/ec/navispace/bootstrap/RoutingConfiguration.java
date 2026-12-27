package ec.navispace.bootstrap;

import ec.navispace.application.navigation.NavigationGraphRepository;
import ec.navispace.application.navigation.RouteCalculation;
import ec.navispace.domain.navigation.service.PedestrianRouter;
import ec.navispace.infrastructure.navigation.PostgisNavigationGraphRepository;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;

@Configuration(proxyBeanMethods = false)
class RoutingConfiguration {
    @Bean
    NavigationGraphRepository navigationGraphRepository(JdbcClient jdbc) {
        return new PostgisNavigationGraphRepository(jdbc);
    }

    @Bean
    RouteCalculation routeCalculation(NavigationGraphRepository repository) {
        return new RouteCalculation(repository, new PedestrianRouter(), Clock.systemUTC());
    }
}
