# Ticket claims

One claim issues one ticket for one ticket type. The client generates a 36-character hyphenated UUID for
each purchase attempt and keeps it through retries.

| Request | Result |
| --- | --- |
| `POST /api/events/{eventId}/claims` | Send an `Idempotency-Key` UUID header and a JSON body with a positive integer `ticketTypeId` and a nonblank `buyerReference` of up to 128 characters. A new claim returns `201 Created` with its receipt and `Location: /api/claims/{claimId}`. |
| `GET /api/claims/{claimId}` | Return the original receipt with `200 OK`, including after the event or ticket type changes or is removed. |

The receipt records the claim ID, buyer reference, issue time, event ID, event
name, venue, start time, ticket type ID, category name and price at issue.
Receipts are immutable. If issued claims reach or exceed the current capacity,
availability is zero. Lowering capacity preserves existing receipts and retries.

After validating input, check the key before checking the catalogue or capacity.
The length limit applies to new purchases. Existing receipts accept their original reference.
Keys are global across claims. The same key, event ID, ticket type ID and buyer
reference return the original receipt and Location with `200 OK`. Compare the
parsed IDs and the buyer reference exactly. Reusing a successful key with
different inputs returns `409 Conflict`. A new key represents a new purchase.

A missing event, ticket type belonging to another event, missing ticket type or
unknown claim returns `404 Not Found`. A sold-out category returns `409 Conflict`.
Invalid fields or a missing or malformed key return `400 Bad Request` with
field-level details. Errors use the existing timestamp, status, error, message
and fields structure. Rejected requests do not issue a ticket or reserve a key.

Record the key and receipt together in durable storage. Capacity checks and
issuance must be atomic for competing buyers. Retain stable catalogue IDs
across restarts so new events and categories cannot inherit earlier sales.

**Acceptance example.** With one place left, a successful claim uses it. If the
response is lost, repeating the request returns the same claim ID and issue
time. A second buyer with a fresh key receives a sold-out conflict. History
contains one receipt, including after a restart.
