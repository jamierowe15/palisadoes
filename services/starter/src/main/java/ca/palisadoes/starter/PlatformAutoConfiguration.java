// SPDX-FileCopyrightText: 2026 Jamie Rowe
// SPDX-License-Identifier: MIT
package ca.palisadoes.starter;

import java.net.http.HttpClient;
import java.time.Duration;
import org.apache.kafka.common.TopicPartition;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.kafka.KafkaAutoConfiguration;
import org.springframework.boot.autoconfigure.security.servlet.SecurityAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.support.ExponentialBackOffWithMaxRetries;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.client.RestClient;

/** What every service shares. Adding the starter to a service switches all of it on; any part can be replaced by a bean. */
@AutoConfiguration(before = {SecurityAutoConfiguration.class, KafkaAutoConfiguration.class})
@EnableMethodSecurity
@Import(ErrorResponses.class)
public class PlatformAutoConfiguration {

    /** Closed unless opened: reading and writing need different scopes, and only health is public. */
    @Bean
    @ConditionalOnMissingBean
    SecurityFilterChain api(HttpSecurity http) throws Exception {
        return http
                .csrf(csrf -> csrf.disable()) // no cookies, so nothing for a forged request to ride on
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(a -> a
                        .requestMatchers("/actuator/health/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/**").hasAuthority("SCOPE_read")
                        .anyRequest().hasAuthority("SCOPE_write"))
                .oauth2ResourceServer(o -> o.jwt(Customizer.withDefaults()))
                .build();
    }

    /** Calls to sister services: signed in, traced, and never waiting forever. */
    @Bean
    @ConditionalOnMissingBean
    ServiceClients serviceClients(ObjectProvider<RestClient.Builder> builders, @Value("${palisadoes.service-token:}") String token) {
        var factory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).connectTimeout(Duration.ofSeconds(1)).build());
        factory.setReadTimeout(Duration.ofSeconds(3));
        return baseUrl -> builders.getIfAvailable(RestClient::builder).requestFactory(factory).baseUrl(baseUrl)
                .defaultHeaders(h -> h.setBearerAuth(token)).build();
    }

    @FunctionalInterface
    public interface ServiceClients {
        RestClient to(String baseUrl);
    }

    @Configuration(proxyBeanMethods = false)
    @EnableScheduling
    @ConditionalOnProperty(name = "palisadoes.messaging.enabled", matchIfMissing = true)
    static class Messaging {

        @Bean
        Outbox outbox(JdbcClient jdbc) {
            return new Outbox(jdbc);
        }

        @Bean
        OutboxRelay outboxRelay(JdbcClient jdbc, KafkaTemplate<String, String> kafka) {
            return new OutboxRelay(jdbc, kafka);
        }

        /**
         * Both services declare every topic, because either may start first. If a listener subscribes to a topic
         * that does not exist, Kafka creates it with one partition, and events on the others go unheard for minutes.
         */
        @Bean
        KafkaAdmin.NewTopics topics() {
            return new KafkaAdmin.NewTopics(
                    TopicBuilder.name("ledger.redemptions").partitions(6).build(),
                    TopicBuilder.name("ledger.redemptions.dead").partitions(1).build(),
                    TopicBuilder.name("chain.redemptions").partitions(6).build(),
                    TopicBuilder.name("chain.redemptions.dead").partitions(1).build());
        }

        /**
         * Trouble that may pass is retried with growing waits. A message that can never work goes straight to the
         * dead-letter topic, so it does not block the healthy messages behind it.
         */
        @Bean
        DefaultErrorHandler kafkaErrorHandler(KafkaTemplate<String, String> kafka) {
            var backOff = new ExponentialBackOffWithMaxRetries(4);
            backOff.setInitialInterval(200);
            backOff.setMultiplier(3);
            var deadLetters = new DeadLetterPublishingRecoverer(kafka,
                    (message, error) -> new TopicPartition(message.topic() + ".dead", -1));
            var handler = new DefaultErrorHandler(deadLetters, backOff);
            handler.addNotRetryableExceptions(PoisonMessage.class);
            return handler;
        }
    }
}
