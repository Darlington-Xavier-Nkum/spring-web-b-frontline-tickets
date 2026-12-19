# Frontline Tickets

Spring Boot API for events, ticket types and ticket claims. Requires Java 21 and Maven.

```sh
mvn verify
mvn spring-boot:run
```

Open [Swagger UI](http://localhost:8080/swagger-ui.html) for the full API.
The default H2 database is stored in `data/` relative to the launch directory.
Set `FRONTLINE_DB_URL` to select another H2 database. The default URL uses
`WRITE_DELAY=0` to flush each commit to disk.

Springdoc generates the contract from the running API. Regenerate the checked-in
copy from the project root with the server running.

```sh
curl -fsS http://localhost:8080/v3/api-docs | python3 -m json.tool --indent 2 > openapi.json
git diff -- openapi.json
```

## Claim one ticket

Generate a UUID once per purchase. Keep it if the response is lost.

```sh
curl -i http://localhost:8080/api/events/1/claims \
  -H 'Content-Type: application/json' \
  -H 'Idempotency-Key: 75aba6a7-ffbe-420d-9372-163d19e42c77' \
  -d '{"ticketTypeId":1,"buyerReference":"booking-18"}'
```

A first purchase returns `201` with the receipt URI in `Location`. Repeating the
command returns `200` with the same receipt. A fresh key buys another ticket.
See the [API design](api-design.md) and [OpenAPI contract](openapi.json).

## Design decisions

A buyer can purchase twice with identical details. The key distinguishes a new
purchase from a retry. The service looks up successful keys before checking
inventory, so a buyer can recover the last ticket's receipt after sellout.
A changed purchase under the same key or an exhausted tier conflicts with
current state (`409`). Invalid input gets `400`. Missing resources get `404`.

Issuance takes a database lock shared by all purchases, checks capacity and
inserts the receipt and key in one transaction. Event and ticket type row locks
keep the receipt consistent with concurrent catalogue edits. The shared lock
serializes unrelated purchases too, a throughput cost accepted for this small
platform. A unique constraint also protects purchase keys.

The event, category and price are copied onto the receipt at issue. Catalogue
deletions cannot erase purchase history. Each sale updates the category's
issue count in the same transaction as the receipt. A VIP tier can have its
own price and capacity through the existing ticket type endpoint.

## Availability

`GET /api/events/{eventId}/ticket-types/{typeId}/availability` returns
`capacity`, `issued` and `available`. The website can show which tiers still
have places before a buyer submits a claim. This count is a snapshot. Only a
successful claim secures a place.

## Test coverage

Run just the claim tests with `mvn -Dtest='Claim*Test' test`.

The suite exercises the original catalogue routes, receipt creation and
retrieval, validation errors, missing resources, conflicting keys, tier
isolation, capacity reductions and recovery after deletion. Two simultaneous
requests compete for one place with both matching and distinct keys. A separate
test closes and reopens a file database and checks the receipt and catalogue
IDs. Tests also cover transaction rollback and upgrades from text prices.
Power loss, sustained traffic and backup restoration are untested.
