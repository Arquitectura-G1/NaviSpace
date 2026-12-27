package ec.navispace.bootstrap;

import ec.navispace.application.discovery.PublicDiscovery;
import ec.navispace.infrastructure.discovery.JdbcDiscoveryReader;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;

@Configuration(proxyBeanMethods = false)
class DiscoveryConfiguration {
    @Bean
    PublicDiscovery publicDiscovery(JdbcClient jdbc) {
        return new PublicDiscovery(new JdbcDiscoveryReader(jdbc));
    }
}
