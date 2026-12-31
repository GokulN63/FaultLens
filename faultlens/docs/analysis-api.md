# FaultLens AI prediction API

Send six measurements from the same observation window to `POST /api/analyze`. FaultLens returns a probable cause and the five most similar training cases. The endpoint performs inference in memory and does not save incidents.

## Try a prediction

Start the application with Java 21, MySQL and the development environment configured. From the repository root, run `cd faultlens` and then `./mvnw spring-boot:run` in a shell with the development variables already exported. In a second terminal, check the service.

```bash
curl -i http://127.0.0.1:8080/actuator/health
```

A healthy local instance returns HTTP 200 with `{"status":"UP"}`. Send this synthetic payment example to exercise the model.

```bash
curl -i -X POST http://127.0.0.1:8080/api/analyze \
  -H 'Content-Type: application/json' \
  -H 'Accept: application/json' \
  -d '{
    "apiP95Ms": 1500,
    "sqlP95Ms": 50,
    "paymentP95Ms": 1300,
    "dbWaitP95Ms": 10,
    "poolUsedPct": 40,
    "errorPct": 5
  }'
```

### Request fields

All six fields are required. Use finite JSON numbers. Zero is valid. Missing fields, null values, quoted numbers, booleans and out-of-range values are rejected. P95 is the 95th percentile. A payment P95 of 1,300 ms means roughly 95% of observed payment calls took at most 1,300 ms.

| Field | Measurement | Accepted values |
| --- | --- | --- |
| `apiP95Ms` | End-to-end API response time, P95 | ≥ 0 ms |
| `sqlP95Ms` | SQL execution time, P95 | ≥ 0 ms |
| `paymentP95Ms` | Payment service response time, P95 | ≥ 0 ms |
| `dbWaitP95Ms` | Time waiting for a database connection, P95 | ≥ 0 ms |
| `poolUsedPct` | Percentage of connection pool capacity in use | 0–100 inclusive |
| `errorPct` | Percentage of requests that failed | 0–100 inclusive |

Send `5` for 5% errors. Sending `0.05` represents 0.05%.

### Observed HTTP 200 response

This response came from the running local application for the request above.

```json
{
  "cause": "PAYMENT_DELAY",
  "topVotes": 5,
  "totalNeighbors": 5,
  "agreementPercentage": 100.0,
  "votes": {
    "SLOW_SQL": 0,
    "HEALTHY": 0,
    "POOL_SATURATION": 0,
    "PAYMENT_DELAY": 5
  },
  "neighbors": [
    {"caseId": "train-179", "label": "PAYMENT_DELAY", "distance": 0.4511353157924591},
    {"caseId": "train-373", "label": "PAYMENT_DELAY", "distance": 0.6525620256985344},
    {"caseId": "train-309", "label": "PAYMENT_DELAY", "distance": 0.7489060743763436},
    {"caseId": "train-147", "label": "PAYMENT_DELAY", "distance": 1.0437191086314546},
    {"caseId": "train-209", "label": "PAYMENT_DELAY", "distance": 1.0458570511567118}
  ]
}
```

All five cases carry the payment delay label. Payment latency is high while SQL execution and database wait times are much lower. This makes payment processing a useful place to investigate. The measurements alone cannot establish causation.

## Read the evidence

The model standardizes each feature using statistics fitted on the training set. It ranks cases by Euclidean distance in that standardized space and selects the five closest. Smaller distances indicate more similar measurements. Distance has no time unit.

| Response field | Meaning |
| --- | --- |
| `cause` | Majority label, or `REVIEW` when no label receives three votes |
| `topVotes` | Largest vote count among the training labels |
| `totalNeighbors` | Number of cases used for this decision, currently 5 |
| `agreementPercentage` | `100 × topVotes / totalNeighbors` |
| `votes` | Counts for `HEALTHY`, `SLOW_SQL`, `PAYMENT_DELAY` and `POOL_SATURATION`, including zeros |
| `neighbors` | Five cases ordered by distance. Each has a training case ID, label and distance |

**Handle REVIEW as a successful analysis.** For a synthetic example, send the following body with the same headers.

```json
{
  "apiP95Ms": 700,
  "sqlP95Ms": 250,
  "paymentP95Ms": 300,
  "dbWaitP95Ms": 50,
  "poolUsedPct": 80,
  "errorPct": 4
}
```

The reference training data gives two votes for `SLOW_SQL`, two for `POOL_SATURATION` and one for `PAYMENT_DELAY`. The expected response is HTTP 200 with `cause` set to `REVIEW`, `topVotes` equal to 2 and 40% agreement. A dashboard should show the split and flag the case for investigation. `REVIEW` is a decision and never appears as a training label.

Agreement describes this group of neighbors. A calibrated probability would estimate how likely the proposed cause is to be correct. The API does not provide one. Accuracy requires comparing predictions against known labels on separate held-out data.

## Handle invalid requests

Change only `apiP95Ms` to `-1500` and `poolUsedPct` to `150` in the payment example. The local application returned HTTP 400 with both field errors in one response.

```json
{
  "status": 400,
  "error": "Bad Request",
  "message": "Request validation failed",
  "path": "/api/analyze",
  "fieldErrors": {
    "poolUsedPct": "Pool utilization cannot exceed 100",
    "apiP95Ms": "API response time must be zero or greater"
  }
}
```

| HTTP status | Meaning | Client action |
| --- | --- | --- |
| 200 | Analysis completed, including `REVIEW` | Display the probable cause and evidence |
| 400 | Invalid fields, malformed or empty JSON, or wrong value type | Check the body and correct any entries in `fieldErrors` |
| 404 | Unknown route | Check the endpoint path |
| 405 | Unsupported HTTP method | Use POST for analysis |
| 415 | Unsupported content type | Set `Content-Type: application/json` |
| 500 | Unexpected application error | Record the time and endpoint for investigation. Keep internal details out of client messages |

## Verification

Run `./mvnw clean verify` inside the `faultlens` module with the test environment exported and the separate MySQL database `faultlens_test_db` available. Keep credentials outside version control.

The December 31, 2026 build passed 114 tests with zero failures, errors or skips. The 62 new tests covered the analysis service (3), controller (2), request validation (42), exception handling (7) and HTTP integration (8). The 52 existing tests also passed.

For a manual check, import `FaultLens-Day4.postman_collection.json` into Postman, use `http://127.0.0.1:8080` as `baseUrl` and run all 15 requests against the development server. Expect five HTTP 200 responses, eight HTTP 400 responses, one HTTP 405 and one HTTP 415. Check each response against its assertions. These counts describe the expected run.
