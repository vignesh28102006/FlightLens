# FlightLens · December 22–27, 2026
Build a reproducible flight analytics portfolio project with two ways to ask the same question.

| Target | Work | Evidence |
|---|---|---|
| Dec 22 | Source three months of public domestic flight data | Archive hashes and independent record counts |
| Dec 23 | Stream into PostgreSQL, define measures | Atomic imports, null handling and indexes |
| Dec 24 | Tokenizer, parser, typed query tree and SQL compiler | Reject unsupported requests and bind values |
| Dec 25 | Natural language, local model and metric documentation | Show the interpreted query and assumptions |
| Dec 26 | React charts, saved session history, Docker | Browser and isolation tests |
| Dec 27 | Independent answer checks and release | Timings, limitations, résumé bullets and tagged source |

Keep the repository private. No public deployment or paid API. Never send flight rows to the model. The same compiler must validate typed and generated queries. Measure model translation separately from database correctness.

## Release review

Completed December 22. [CI](https://github.com/vignesh28102006/FlightLens/actions/runs/51126458782) rebuilt the Compose application, checked numerical values and rankings, and exercised Chrome. Local checks covered nine model questions and the indexed query experiment. See [evidence](docs/portfolio.md).

The v1 implementation uses direct Ollama structured inference, JDBC COPY and a bounded query language. Metric definitions are stored alongside their SQL expressions. No external model API, vector database, distributed cache or cloud service is required. Multi-user account provisioning, additional quarters, richer language support and broader evaluation remain future work.
