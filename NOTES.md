# Lab 13 notes

## Milestone 1: scan triage

`mvn compile spotbugs:check` reports three findings:

1. **PATH_TRAVERSAL_IN, `Receipts.java:46` (`read`) — REAL.** `fileName` is the raw tail of the URL in `GET /api/receipts/<file>` (`ServiceMain.handleReceipt`, `getRequestURI().getPath().substring(...)`), so any kiosk/network client controls it; `getPath()` decodes `%2F`, so `..%2F..%2F<file>` escapes the receipt directory and nothing checks that the resolved path stays inside it.
2. **PATH_TRAVERSAL_IN, `Receipts.java:40` (`write`) — FALSE POSITIVE.** Its only caller (`ServiceMain.handleWalkup`) passes `result.requestId()`, which the server generates itself in `WalkupService.newRequestId()` as `"wr-"` + 8 hex chars of a UUID; no request field reaches the file name, and `dir` comes from the operator-set `RECEIPT_DIR` env var, not from a user.
3. **PREDICTABLE_RANDOM, `TrafficRunner.java:53` — FALSE POSITIVE.** That `Random` only shuffles demo names and picks rooms/durations for the load-generator dev tool; it isn't part of the service and produces no secret, token or ID (request ids come from `UUID.randomUUID()`, which is a SecureRandom).
