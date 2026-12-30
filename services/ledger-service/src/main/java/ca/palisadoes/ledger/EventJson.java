// SPDX-FileCopyrightText: 2026 Jamie Rowe
// SPDX-License-Identifier: MIT
package ca.palisadoes.ledger;

import ca.palisadoes.starter.PoisonMessage;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;

final class EventJson {

    private static final ObjectMapper JSON = new ObjectMapper();

    private EventJson() {}

    static String write(Map<String, ?> event) {
        try {
            return JSON.writeValueAsString(event);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Reads one required text field. Unknown fields are ignored, so producers can add new ones safely. */
    static String field(String payload, String name) {
        try {
            JsonNode value = JSON.readTree(payload).get(name);
            if (value == null || value.isNull()) {
                throw new PoisonMessage("Event has no " + name, null);
            }
            return value.asText();
        } catch (JsonProcessingException e) {
            throw new PoisonMessage("Event is not JSON", e);
        }
    }
}
