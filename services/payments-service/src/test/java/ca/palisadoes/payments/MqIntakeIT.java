// SPDX-FileCopyrightText: 2026 Jamie Rowe
// SPDX-License-Identifier: MIT
package ca.palisadoes.payments;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;

import java.time.Duration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jms.core.JmsTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Runs against a real IBM MQ queue manager (the free developer image). */
@SpringBootTest(properties = {"JWT_PUBLIC_KEY=classpath:/test.pub.pem", "spring.temporal.test-server.enabled=true"})
@Testcontainers
class MqIntakeIT {

    @Container
    static final GenericContainer<?> MQ = new GenericContainer<>("icr.io/ibm-messaging/mq:latest")
            .withEnv("LICENSE", "accept").withEnv("MQ_QMGR_NAME", "QM1").withEnv("MQ_APP_PASSWORD", "passw0rd")
            .withExposedPorts(1414)
            .waitingFor(Wait.forLogMessage(".*Started web server.*|.*AMQ5806I.*", 1).withStartupTimeout(Duration.ofMinutes(3)));

    @DynamicPropertySource
    static void address(DynamicPropertyRegistry registry) {
        registry.add("ibm.mq.conn-name", () -> MQ.getHost() + "(" + MQ.getMappedPort(1414) + ")");
    }

    @Autowired JmsTemplate jms;
    @MockitoBean Payments payments;

    @BeforeEach
    void shortWaits() {
        jms.setReceiveTimeout(20_000);
    }

    private static String pacs008(String id) {
        return """
                <Document><GrpHdr><MsgId>M-%1$s</MsgId></GrpHdr><CdtTrfTxInf><PmtId><EndToEndId>%1$s</EndToEndId></PmtId>
                <IntrBkSttlmAmt Ccy="CAD">12.00</IntrBkSttlmAmt><Dbtr><Nm>Nadia</Nm></Dbtr><DbtrAcct><Id>ACC-1</Id></DbtrAcct>
                <Cdtr><Nm>Nadia</Nm></Cdtr><CdtrAcct><Id>0x%2$s</Id></CdtrAcct></CdtTrfTxInf></Document>"""
                .formatted(id, "1".repeat(40));
    }

    @Test
    void goodMessageStartsAPayment() {
        jms.convertAndSend(MqIntake.IN, pacs008("good"));
        await().atMost(Duration.ofSeconds(30)).untilAsserted(() ->
                verify(payments).submit(argThat(r -> r != null && r.id().equals("good") && r.amount() == 1200)));
    }

    @Test
    void poisonGoesStraightToTheBackoutQueue() {
        jms.convertAndSend(MqIntake.IN, "poison");
        assertEquals("poison", jms.receiveAndConvert(MqIntake.BACKOUT));
        verify(payments, never()).submit(argThat(r -> r != null && r.id().equals("poison")));
    }

    @Test
    void messageThatKeepsFailingIsRetriedThenBackedOutAndTheSenderIsTold() {
        when(payments.submit(argThat(r -> r != null && r.id().equals("stuck")))).thenThrow(new IllegalStateException("down"));
        jms.convertAndSend(MqIntake.IN, pacs008("stuck"));
        String status = (String) jms.receiveAndConvert(MqIntake.STATUS);
        assertNotNull(status);
        assertTrue(status.contains("RJCT") && status.contains("stuck"));
        verify(payments, times(3)).submit(argThat(r -> r != null && r.id().equals("stuck")));
        assertNotNull(jms.receiveAndConvert(MqIntake.BACKOUT));
    }
}
