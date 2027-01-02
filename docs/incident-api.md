# FaultLens REST API

The default local base URL is `http://127.0.0.1:8080`. Use JSON for the request and response. All examples use synthetic measurements. Generated IDs, labels and times are illustrative.

## Analyze one window

`POST /api/analyze` runs the model once. Send all six fields as finite JSON numbers. Four timing fields are in milliseconds and must be nonnegative. Pool utilization and error rate are percentages from 0 through 100. Missing values, quoted numbers and out-of-range inputs return HTTP 400 before persistence.

```sh
curl -i http://127.0.0.1:8080/api/analyze \
  -H 'Content-Type: application/json' \
  -d '{"apiP95Ms":1500,"sqlP95Ms":50,"paymentP95Ms":1300,"dbWaitP95Ms":10,"poolUsedPct":40,"errorPct":5}'
```

Example HTTP 200 response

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
    {
      "caseId": "train-179",
      "label": "PAYMENT_DELAY",
      "distance": 0.4511353157924591
    },
    {
      "caseId": "train-373",
      "label": "PAYMENT_DELAY",
      "distance": 0.6525620256985344
    },
    {
      "caseId": "train-309",
      "label": "PAYMENT_DELAY",
      "distance": 0.7489060743763436
    },
    {
      "caseId": "train-147",
      "label": "PAYMENT_DELAY",
      "distance": 1.0437191086314546
    },
    {
      "caseId": "train-209",
      "label": "PAYMENT_DELAY",
      "distance": 1.0458570511567118
    }
  ]
}
```

HEALTHY creates no incident. SLOW_SQL, PAYMENT_DELAY and POOL_SATURATION each create one OPEN incident when they receive a majority. If no label wins at least three votes, REVIEW creates an OPEN incident for investigation. A 2–2–1 split yields 40% agreement. REVIEW cannot be a training label. A database write failure is reported as an error.

The response keeps the original prediction contract. It does not include an incident ID. Separate non-healthy requests may create separate records. Do not infer a particular request's ID from the most recent row if several clients are writing.

## List incidents

`GET /api/incidents` returns HTTP 200 with a JSON array. An empty table returns `[]`. Results are ordered by creation time descending and then ID descending. Only six summary fields are selected. The list is currently unpaginated.

```json
[
  {
    "id": 19,
    "applicationName": "local-demo",
    "createdAt": "2027-01-01T16:05:10.960191Z",
    "predictedCause": "PAYMENT_DELAY",
    "agreementPercentage": 100.0,
    "status": "OPEN"
  }
]
```

## Read one incident

`GET /api/incidents/19` returns HTTP 200 for an existing ID. Substitute a real ID from history. The service reads the original measurements and evidence, counts stored labels for the vote map, and keeps the stored prediction. It does not execute KNN again.

```json
{
  "id": 19,
  "applicationName": "local-demo",
  "createdAt": "2027-01-01T16:05:10.960191Z",
  "predictedCause": "PAYMENT_DELAY",
  "agreementPercentage": 100.0,
  "status": "OPEN",
  "apiP95Ms": 1500,
  "sqlP95Ms": 50,
  "paymentP95Ms": 1300,
  "dbWaitP95Ms": 10,
  "poolUsedPct": 40,
  "errorPct": 5,
  "topVotes": 5,
  "totalNeighbors": 5,
  "votes": {
    "SLOW_SQL": 0,
    "HEALTHY": 0,
    "POOL_SATURATION": 0,
    "PAYMENT_DELAY": 5
  },
  "neighbors": [
    {
      "rank": 1,
      "caseId": "train-179",
      "label": "PAYMENT_DELAY",
      "distance": 0.4511353157924591
    },
    {
      "rank": 2,
      "caseId": "train-373",
      "label": "PAYMENT_DELAY",
      "distance": 0.6525620256985344
    },
    {
      "rank": 3,
      "caseId": "train-309",
      "label": "PAYMENT_DELAY",
      "distance": 0.7489060743763436
    },
    {
      "rank": 4,
      "caseId": "train-147",
      "label": "PAYMENT_DELAY",
      "distance": 1.0437191086314546
    },
    {
      "rank": 5,
      "caseId": "train-209",
      "label": "PAYMENT_DELAY",
      "distance": 1.0458570511567118
    }
  ]
}
```

## Errors

| HTTP | Meaning |
|---|---|
| 400 | Invalid JSON or metrics, or an ID outside the positive signed 64-bit integer range |
| 404 | A well-formed incident ID is absent |
| 500 | An unexpected server error occurred. Investigate the private application log. |

Example validation response

```json
{
  "status": 400,
  "error": "Bad Request",
  "message": "Request validation failed",
  "path": "/api/analyze",
  "fieldErrors": {
    "poolUsedPct": "Pool utilization cannot exceed 100"
  }
}
```

Example response for a missing ID

```json
{
  "status": 404,
  "error": "Not Found",
  "message": "Incident not found",
  "path": "/api/incidents/99",
  "fieldErrors": {}
}
```
