package ec.navispace.bootstrap;

import ec.navispace.modules.spatial.api.SpatialReader;
import ec.navispace.modules.spatial.infrastructure.PostgisSpatialReader;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;

@Configuration(proxyBeanMethods = false)
class SpatialConfiguration {
    @Bean
    SpatialReader spatialReader(JdbcClient jdbc) {
        return new PostgisSpatialReader(jdbc);
    }
}
