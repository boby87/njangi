package com.njangi.engagement.config;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.web.client.RestClient;

/**
 * Important Spring Boot 4 / Spring Cloud 2025 :
 * - @Primary RestClient.Builder NON load-balanced pour Eureka Client (sinon Eureka essaie
 *   de résoudre "eureka-server" via le LoadBalancer -> deadlock "No instances available for eureka-server").
 * - @Qualifier("eurekaRestClientBuilder") @LoadBalanced réservé aux appels inter-services lb://.
 */
@Configuration
public class RestClientConfig {

    @Bean
    @Primary
    public RestClient.Builder restClientBuilder() {
        return RestClient.builder();
    }

    @Bean("eurekaRestClientBuilder")
    @LoadBalanced
    public RestClient.Builder eurekaRestClientBuilder() {
        return RestClient.builder();
    }

    @Bean("eurekaRestClient")
    public RestClient eurekaRestClient(@Qualifier("eurekaRestClientBuilder") RestClient.Builder builder) {
        return builder.build();
    }
}
