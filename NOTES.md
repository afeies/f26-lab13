# Lab 13 notes

## Milestone 1: scan triage

`mvn compile spotbugs:check` reports three findings:

1. **PATH_TRAVERSAL_IN, `Receipts.java:46` (`read`) — REAL.** `fileName` is the raw tail of the URL in `GET /api/receipts/<file>` (`ServiceMain.handleReceipt`, `getRequestURI().getPath().substring(...)`), so any kiosk/network client controls it; `getPath()` decodes `%2F`, so `..%2F..%2F<file>` escapes the receipt directory and nothing checks that the resolved path stays inside it.
2. **PATH_TRAVERSAL_IN, `Receipts.java:40` (`write`) — FALSE POSITIVE.** Its only caller (`ServiceMain.handleWalkup`) passes `result.requestId()`, which the server generates itself in `WalkupService.newRequestId()` as `"wr-"` + 8 hex chars of a UUID; no request field reaches the file name, and `dir` comes from the operator-set `RECEIPT_DIR` env var, not from a user.
3. **PREDICTABLE_RANDOM, `TrafficRunner.java:53` — FALSE POSITIVE.** That `Random` only shuffles demo names and picks rooms/durations for the load-generator dev tool; it isn't part of the service and produces no secret, token or ID (request ids come from `UUID.randomUUID()`, which is a SecureRandom).

## Milestone 2: exploit, fix, verify

Only finding 1 (receipt read, `Receipts.java:46`) is real, so that is the one exploited and fixed.

### Request

```
curl -si 'localhost:8099/api/receipts/..%2Fpom.xml'
```

(Service started with `PORT=8099 java -jar target/campusreserve-walkup.jar` from the repo root, so
the receipt dir is `./receipts` and `../pom.xml` is the project's `pom.xml`.)

### Before the fix: 200, returns a file from outside `receipts/`

```
HTTP/1.1 200 OK
Date: Fri, 04 Dec 2026 17:37:55 GMT
Content-type: text/plain; charset=utf-8
Content-length: 2635

<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0"
         xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
         xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 http://maven.apache.org/xsd/maven-4.0.0.xsd">
  <modelVersion>4.0.0</modelVersion>

  <groupId>edu.cmu.cs214</groupId>
  <artifactId>campusreserve-walkup</artifactId>
  <version>1.0.0</version>
  <packaging>jar</packaging>

  ... (rest of pom.xml, 2635 bytes total)
```

### After the fix: 404

```
HTTP/1.1 404 Not Found
Date: Fri, 04 Dec 2026 17:38:34 GMT
Content-type: application/json
Content-length: 27

{"error":"no such receipt"}
```

A real receipt (`curl -si localhost:8099/api/receipts/wr-927d4071.txt`) still returns `200` with the
receipt text after the fix, and a deeper `..%2F..%2F..%2F..%2F..%2F..%2Fetc%2Fpasswd` also gets `404`.

### The fix

`Receipts` now keeps its directory as an absolute, normalized `Path`, and both `read` and `write`
go through a `resolve(fileName)` helper. The helper resolves the name against that directory,
normalizes it, and throws `NoSuchFileException` unless the result sits *directly* inside the
directory. That rules out `../x`, `a/../../x`, and absolute paths. `ServiceMain.handleReceipt`
already maps `IOException` to `404 no such receipt`, so the handler didn't need to change.

Regression tests (both fail on the old code and pass on the new):
- `ReceiptsTest.readRefusesNamesOutsideItsDirectory`: `../secret.txt`, `sub/../../secret.txt`,
  and an absolute path to a file planted next to the receipt dir all throw.
- `ServiceMainTest.receiptPathCannotLeaveTheReceiptDirectory`: plants `secret.txt` beside the
  receipt dir and checks that `GET /api/receipts/..%2Fsecret.txt` is a 404 and doesn't leak it.
  (The test's receipt dir is now a `receipts/` subfolder of the temp dir so there is something to
  traverse to.)

`mvn package`: 28 tests, 0 failures. `mvn compile spotbugs:check` now reports only the
`PREDICTABLE_RANDOM` false positive. Both `PATH_TRAVERSAL_IN` findings are gone, but that's only
because the code no longer calls `Paths.get(String...)`. The scanner doesn't understand the
containment check. The 404 above is what shows the fix works.
