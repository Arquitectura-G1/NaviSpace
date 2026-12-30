package ec.navispace.bootstrap;

import ec.navispace.modules.spatial.application.PublicCatalog;
import ec.navispace.modules.spatial.infrastructure.PostgisPublicCatalog;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;

@Configuration(proxyBeanMethods = false)
class PublicCatalogConfiguration {
    @Bean
    PublicCatalog publicCatalog(JdbcClient jdbc) {
        return new PublicCatalog(new PostgisPublicCatalog(jdbc));
    }
}
