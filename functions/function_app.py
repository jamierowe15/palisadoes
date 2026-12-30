# SPDX-FileCopyrightText: 2026 Jamie Rowe
# SPDX-License-Identifier: MIT
"""Three small functions, one for each kind of Azure message. The decisions live in rules.py, which needs no cloud."""
import logging

import azure.functions as func

import rules

app = func.FunctionApp()


@app.service_bus_queue_trigger(arg_name="message", queue_name="payment-notices", connection="NOTICES")
def payment_notice(message: func.ServiceBusMessage) -> None:
    """An exception returns the message to the queue. After three tries Service Bus dead-letters it, and an alert fires."""
    notice = rules.read_notice(message.get_body())
    logging.info("NOTICE id=%s delivery=%s", notice["id"], message.delivery_count)


@app.event_grid_trigger(arg_name="event")
def statement_arrived(event: func.EventGridEvent) -> None:
    logging.info("STATEMENT accepted=%s subject=%s", rules.is_statement(event.subject), event.subject)


@app.event_hub_message_trigger(arg_name="events", event_hub_name="audit", connection="AUDIT",
                               cardinality=func.Cardinality.MANY)
def audit_stream(events: list[func.EventHubEvent]) -> None:
    summary = rules.count_by_action(event.get_body() for event in events)
    logging.info("AUDIT events=%s refused=%s", sum(summary.values()), summary["refused"])
