package ec.navispace.bootstrap;

import ec.navispace.application.discovery.AssistantPort;
import ec.navispace.application.discovery.PublicDiscovery;
import ec.navispace.application.discovery.PublicDiscoveryQueries;
import ec.navispace.application.discovery.RecommendCatalog;
import ec.navispace.infrastructure.discovery.DisabledAssistant;
import ec.navispace.infrastructure.discovery.SpatialDiscoveryReader;
import ec.navispace.modules.discovery.api.DiscoveryQueries;
import ec.navispace.modules.spatial.api.SpatialReader;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class DiscoveryConfiguration {
    @Bean
    PublicDiscovery.Reader discoveryReader(SpatialReader spatial) {
        return new SpatialDiscoveryReader(spatial);
    }

    @Bean
    PublicDiscovery publicDiscovery(PublicDiscovery.Reader reader) {
        return new PublicDiscovery(reader);
    }

    @Bean
    DiscoveryQueries discoveryQueries(PublicDiscovery discovery) {
        return new PublicDiscoveryQueries(discovery);
    }

    /**
     * No AI provider is configured yet, so CU08 runs on conventional search. When a provider is
     * chosen, an {@code ExternalAssistant} over its client replaces this bean here and nowhere else.
     */
    @Bean
    AssistantPort assistantPort() {
        return new DisabledAssistant();
    }

    @Bean
    RecommendCatalog recommendCatalog(PublicDiscovery.Reader reader, AssistantPort assistant) {
        return new RecommendCatalog(reader, assistant);
    }
}
