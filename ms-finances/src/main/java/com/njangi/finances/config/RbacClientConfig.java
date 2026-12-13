package com.njangi.finances.config;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.web.client.RestClient;

@Configuration
public class RbacClientConfig {

    /**
     * Builder par défaut (non load-balancé) afin que les clients internes comme Eureka
     * résolvent directement http://eureka-server:8761 via DNS Docker.
     */
    @Bean
    @Primary
    public RestClient.Builder defaultRestClientBuilder() {
        return RestClient.builder();
    }

    /**
     * Builder load-balancé Eureka dédié aux appels inter-microservices (ex: http://ms-gouvernance).
     */
    @Bean("loadBalancedRestClientBuilder")
    @LoadBalanced
    public RestClient.Builder loadBalancedRestClientBuilder() {
        return RestClient.builder();
    }

    @Bean("gouvernanceRestClient")
    public RestClient gouvernanceRestClient(
            @Qualifier("loadBalancedRestClientBuilder") RestClient.Builder builder
    ) {
        return builder.build();
    }

    @Bean("identiteRestClient")
    public RestClient identiteRestClient(
            @Qualifier("loadBalancedRestClientBuilder") RestClient.Builder builder
    ) {
        return builder.build();
    }

    @Bean("engagementRestClient")
    public RestClient engagementRestClient(
            @Qualifier("loadBalancedRestClientBuilder") RestClient.Builder builder
    ) {
        return builder.build();
    }
}
