# Common support questions
Version: v1

## Why is a payment still authorized
An AUTHORIZED status only shows that no capture has been recorded. The application stores no event history and no
provider response, so the cause cannot be determined from the payment alone. Do not assume a timeout, a failed capture
or a stuck payment.

## Requests to change a payment
The assistant is read-only. It cannot authorize, capture, cancel, refund or edit a payment. Any action on a payment
needs a human decision and goes through the regular payment API. No refund operation exists in this application.

## Amounts and currency
The payment total is computed by the application from item prices and quantities. The stored payment data carries no
currency.
