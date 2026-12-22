# FlightLens language and measures

The application accepts exactly one grouped aggregation. Natural-language translation is optional. The model provides a proposed query, never SQL or result rows.

```text
query  := metric BY field [WHERE predicate {AND predicate}] [MIN n] [ASC | DESC] [LIMIT n]
predicate := field = value
metric := FLIGHTS | DEPARTURE | ARRIVAL | LATE | CANCELLATION | WEATHER
field  := AIRLINE | ORIGIN | DESTINATION | MONTH
```

Keywords and values are case insensitive. Use unquoted carrier codes such as AA or 9E, three-letter airport codes and months from 2024-01 through 2024-03. A field may occur in at most one filter. Valid but absent codes yield no rows. MIN accepts 1–2,000,000 and limits groups by source row count. LIMIT accepts 1–50 and defaults to 10. Groups sort by rounded metric, highest first by default, then by label. Null results sort last. MONTH is a grouping dimension and still ranks by value.

| Query | Interpretation |
|---|---|
| FLIGHTS BY MONTH | Count all scheduled flights, including cancellations |
| CANCELLATION BY AIRLINE MIN 1000 | Percent cancelled among carriers with 1,000+ scheduled flights |
| ARRIVAL BY MONTH WHERE AIRLINE=AA | Average signed arrival delay in minutes for AA |
| DEPARTURE BY ORIGIN MIN 1000 ASC LIMIT 5 | Lowest signed mean departure delay among qualifying origins |
| LATE BY DESTINATION WHERE ORIGIN=JFK | Percent arriving at least 15 minutes late among records with arrival delay |
| WEATHER BY MONTH | Weather minutes divided by total minutes across the five reported causes |
| FLIGHTS BY AIRLINE WHERE ORIGIN=ORD AND MONTH=2024-02 LIMIT 5 | Five reporting carriers with the most scheduled departures from ORD in February |

The Records column counts filtered records before a measure excludes null arrival or departure values. WEATHER restricts its input to rows with all five cause fields populated, so its record count reflects only those rows. A zero denominator gives a null result. Weather share is a share of attributed minutes, not a share of flights. Early arrivals and departures have negative delays. Reporting carriers can differ from ticketing brands.

## HTTP interface

Use an authenticated analyst session. GET /api/session returns a CSRF token, model configuration flag, three monthly counts, guided examples and up to ten recent requests for that session. Send the token in X-CSRF-TOKEN on POST /api/query with Content-Type application/json.

```json
{"mode":"query","input":"FLIGHTS BY AIRLINE WHERE ORIGIN=ORD AND MONTH=2024-02 LIMIT 5"}
```

The response contains the interpreted query, source, metric, unit, definition, rows and database execution time. Guided mode matches the published question catalog. Model mode sends the question and grammar to the configured Ollama endpoint. It rejects invalid translations with 400. Unavailable inference returns 503. A syntactically valid translation can still misinterpret a question. Check the displayed query, especially filters and sort order.

The query parser tokenizes the full input, builds a typed syntax tree and checks limits. The compiler selects expressions from enums and binds filters through JDBC. A read-only transaction has a 12-second timeout. New query features require explicit grammar and compiler changes.
