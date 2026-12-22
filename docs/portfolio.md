# Evidence and interview notes

## Numerical verification

The [Python reference](../tests/evaluate.py) reads the compressed CSV files independently of Java and PostgreSQL. It computes numerators and denominators, applies sample thresholds, rounds with Decimal and ranks the expected groups. The test signs in and compares each returned label and metric value. It also checks guided examples, invalid input and independent session histories.

**Nine structured queries returned 55 group values** matching the reference. [Sample output](evaluation.json) includes the labels, measures and HTTP timings. For this test, the CSV files are the ground truth. Source projection errors would require a separate comparison with BTS.

## Model iteration

The local CPU run used Ollama with qwen2.5:3b. Each question was evaluated by comparing ordered result rows with its reference query. Equivalent filter orders are acceptable.

| Design | Matching questions | Evidence |
|---|---:|---|
| Free-form query text in JSON | 0/6 | [Initial results](model-baseline.json) |
| Classify metric and grouping, extract filters in Java | 5/6 | [Intermediate results](model-classifier.json) |
| Hide explicit calendar filters from the grouping classifier | 6/6 | [Retest](model-six.json) |
| Same design with three more prompts | 9/9 | [Expanded run](model.json) |

Initially the model substituted IAD for JFK. In another case it grouped by month because February appeared in an airline ranking. The revised design keeps codes and dates in the application and constrains the model output to enumerated choices. The grammar rejects unsupported output. This small regression set includes development questions. It does not estimate accuracy on arbitrary English.

## PostgreSQL experiment

The [optional JDBC experiment](../src/test/java/dev/lens/IndexExperimentTest.java) compares the same February ORD query with two session-local planner configurations. Each plan gets one warm-up, then ten alternating measured runs with EXPLAIN ANALYZE and buffer statistics. The result sets are checked before measurement. Parallel query and JIT are disabled for both configurations. The baseline disables index, index-only and bitmap scans.

| PostgreSQL 17 execution | Median |
|---|---:|
| Forced sequential scan | 95.17 ms |
| Normal planner with origin_date | 4.35 ms |

[Raw timings and plans](index-results.json) show a roughly 22× difference for this selective query on one Windows workstation. These are execution times on warm data. Network, inference, chart rendering and planning are excluded. Other workloads may favor sequential scans.

## Reproduction

- Start the Compose stack. Export LENS_PASSWORD to match the login. Install Python requests and run `python tests/evaluate.py`. Add `--model` only when Ollama is configured. The browser test uses Selenium and Chrome on port 18082.
- For a native app set SERVER_PORT in the Python shell to the app's port. Use a fresh analyst session. Evaluation output is written to evaluation.json and model.json locally.
- For the index experiment use the native setup from the README and an already imported database. Export DB_URL, DB_USER, DB_PASSWORD and BENCHMARK=yes. Run `mvn -Dtest=IndexExperimentTest test`. Results are written to index-results.json. The test is skipped in standard CI.

## Résumé bullets

- Built a Java 21 and PostgreSQL flight analytics application with a React dashboard, streaming 1.66 million BTS records into indexed tables.
- Implemented a lexer, parser and typed query compiler shared by structured queries and local LLM classification. Verified 55 aggregate values across nine queries against independent Python calculations.
- Measured a reduction in median database execution time from 95.17 ms to 4.35 ms for a filtered airport query using a composite index versus a forced sequential scan.

## Interview prompts

Why can model-generated SQL be risky even when a prompt requests only SELECT statements? How does the typed grammar restrict the set of possible reports? Why are cancelled flights included in some denominators and excluded from others? Why might PostgreSQL ignore an index for a quarter-wide aggregation? What new evaluation cases would reveal omitted filters?
