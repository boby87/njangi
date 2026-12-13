package com.njangi.gouvernance.config;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.web.client.RestClient;

@Configuration
public class SaasClientConfig {

    /**
     * Builder par défaut (non load-balancé) pour les appels directs (ex. Eureka DNS Docker).
     */
    @Bean
    @Primary
    public RestClient.Builder defaultRestClientBuilder() {
        return RestClient.builder();
    }

    /**
     * Builder load-balancé Eureka dédié aux appels inter-microservices (ex: http://ms-engagement).
     */
    @Bean("loadBalancedRestClientBuilder")
    @LoadBalanced
    public RestClient.Builder loadBalancedRestClientBuilder() {
        return RestClient.builder();
    }

    @Bean("engagementRestClient")
    public RestClient engagementRestClient(
            @Qualifier("loadBalancedRestClientBuilder") RestClient.Builder builder
    ) {
        return builder.build();
    }
}
