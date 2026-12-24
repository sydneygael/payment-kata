# Payment state transitions
Version: v1

## Capture requires authorization
A NEW payment cannot be captured immediately. It must first be AUTHORIZED. Only an AUTHORIZED payment can move to
CAPTURED.

## Authorization
A NEW payment can move to AUTHORIZED. A payment that is already AUTHORIZED, CAPTURED or CANCELED cannot be authorized.

## Cancellation
A NEW or AUTHORIZED payment can move to CANCELED. A CAPTURED payment cannot be canceled.

## Terminal states
CAPTURED and CANCELED are terminal states. No further status change is possible from either of them, and the status
of a terminal payment is never edited by hand.
