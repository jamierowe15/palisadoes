// SPDX-FileCopyrightText: 2026 Jamie Rowe
// SPDX-License-Identifier: MIT
package ca.palisadoes.payments;

import java.util.List;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class PaymentsApplication {

    @ConfigurationProperties("palisadoes")
    public record Settings(String ledgerUrl, String chainUrl, long approvalAbove, List<String> sanctioned) {}

    public static void main(String[] args) {
        SpringApplication.run(PaymentsApplication.class, args);
    }
}
