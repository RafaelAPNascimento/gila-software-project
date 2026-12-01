# Known issues and limitations

## Known issues

| Issue | Impact or workaround |
| --- | --- |
| The frontend can briefly return a gateway error during startup. | Wait for the backend health endpoint to report `UP`, then reload the page. |
| The browser uses JavaScript numbers for API IDs and amounts. | Values beyond JavaScript's safe integer range can lose precision in the frontend. Backend checkout prices and totals use exact decimal arithmetic. |
| Stock restoration can overflow the stock column if an import raises available stock near the integer limit while a payment is in flight. | The decline transaction rolls back and the order remains pending. |
| **Medium** — A stray quote inside an unquoted CSV field can be accepted as text. | If the parsed rows pass product validation, the importer can commit them. The API contract requires structurally malformed files to be rejected before any write. |

## Accepted limitations

- A timeout or ambiguous payment outcome leaves the order pending and stock reserved. There is no automatic reconciliation or reservation expiry. An interruption between reservation and finalization can also leave a pending order.
- Payment replay data is held in memory in the mock and is lost on restart. Backend checkout idempotency keys are persisted. Reusing a key returns the original order even if the payload changes.
- CSV imports can partially commit before an unexpected failure. Re-uploading a file adds stock again for existing SKUs. The API returns counts and stores row errors internally. There is no import history or downloadable error report.
- Cart prices are estimates. Checkout uses the current catalog prices. Customer emails are deduplicated without verifying identity.
- Authentication, order history, email notifications, refunds, and deleted-product restoration are outside this delivery scope.
