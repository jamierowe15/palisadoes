// SPDX-FileCopyrightText: 2026 Jamie Rowe
// SPDX-License-Identifier: MIT
package ca.palisadoes.chain;

import java.time.Duration;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.context.annotation.Bean;
import org.web3j.protocol.Web3j;
import org.web3j.protocol.http.HttpService;

@SpringBootApplication
@ConfigurationPropertiesScan
public class GatewayApplication {

    @ConfigurationProperties("palisadoes.chain")
    public record Settings(String rpcUrl, String token, int confirmations, Duration stuckAfter,
                           String pkcs11Config, String pkcs11Pin, String localKey) {}

    public static void main(String[] args) {
        SpringApplication.run(GatewayApplication.class, args);
    }

    @Bean(destroyMethod = "shutdown")
    Web3j web3j(Settings settings) {
        return Web3j.build(new HttpService(settings.rpcUrl()));
    }

    @Bean
    TransactionSigner signer(Settings settings) throws Exception {
        return TransactionSigner.from(settings);
    }
}
