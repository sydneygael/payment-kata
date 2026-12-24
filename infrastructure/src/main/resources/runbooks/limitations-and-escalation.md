# Limitations and escalation
Version: v1

## Known limitations
The application has no provider integration, idempotency key, timestamps, reconciliation events or event history.
Questions about when something happened or why a provider declined cannot be answered from the available evidence.

## Safe read-only checks
Read the current status again, confirm the payment identifier with the requester, and review the recorded items and
total. None of these checks changes the payment.

## Escalation
Escalate to a human payment owner when the expected status differs from the recorded status, or when a requester asks
for a capture, cancellation or refund.
