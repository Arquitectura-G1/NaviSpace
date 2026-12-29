package ec.navispace.bootstrap;

import ec.navispace.application.discovery.PublicDiscovery;
import ec.navispace.application.discovery.PublicDiscoveryQueries;
import ec.navispace.infrastructure.discovery.SpatialDiscoveryReader;
import ec.navispace.modules.discovery.api.DiscoveryQueries;
import ec.navispace.modules.spatial.api.SpatialReader;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class DiscoveryConfiguration {
    @Bean
    PublicDiscovery publicDiscovery(SpatialReader spatial) {
        return new PublicDiscovery(new SpatialDiscoveryReader(spatial));
    }

    @Bean
    DiscoveryQueries discoveryQueries(PublicDiscovery discovery) {
        return new PublicDiscoveryQueries(discovery);
    }
}
