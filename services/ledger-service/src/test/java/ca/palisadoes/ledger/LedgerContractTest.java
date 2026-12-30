// SPDX-FileCopyrightText: 2026 Jamie Rowe
// SPDX-License-Identifier: MIT
package ca.palisadoes.ledger;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ca.palisadoes.starter.ErrorResponses.Refused;
import ca.palisadoes.starter.PlatformAutoConfiguration;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Path;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * The provider side of the contract. payments-service tests its client against the same file, so neither side
 * can change the API alone.
 */
@WebMvcTest(properties = {"JWT_PUBLIC_KEY=classpath:/test.pub.pem", "palisadoes.messaging.enabled=false"})
@ImportAutoConfiguration(PlatformAutoConfiguration.class)
class LedgerContractTest {

    @Autowired MockMvc mvc;
    @MockitoBean LedgerService ledger;
    @MockitoBean AuditTrail audit;

    @TestFactory
    java.util.List<DynamicTest> honoursTheContract() throws Exception {
        doThrow(new Refused(HttpStatus.CONFLICT, "Insufficient funds")).when(ledger).hold(eq("poor"), any(), any());
        JsonNode contract = new ObjectMapper().readTree(Path.of("../../api-contracts/payments-to-ledger.json").toFile());
        var tests = new java.util.ArrayList<DynamicTest>();
        for (JsonNode call : contract) {
            tests.add(DynamicTest.dynamicTest(call.get("name").asText(), () ->
                    mvc.perform(request(HttpMethod.valueOf(call.get("method").asText()), call.get("path").asText())
                                    .with(jwt().authorities(new SimpleGrantedAuthority("SCOPE_write")))
                                    .contentType(MediaType.APPLICATION_JSON).content(call.get("body").toString()))
                            .andExpect(status().is(call.get("status").asInt()))));
        }
        return tests;
    }

    @Test
    void readersCannotWriteAndStrangersGetNothing() throws Exception {
        var hold = request(HttpMethod.PUT, "/holds/x").contentType(MediaType.APPLICATION_JSON)
                .content("{\"account\":\"a\",\"amount\":1}");
        mvc.perform(hold).andExpect(status().isUnauthorized());
        mvc.perform(request(HttpMethod.PUT, "/holds/x").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"account\":\"a\",\"amount\":1}")
                        .with(jwt().authorities(new SimpleGrantedAuthority("SCOPE_read"))))
                .andExpect(status().isForbidden());
    }
}
