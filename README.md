![FlightLens cover with a flight path plotted on a chart.](.github/assets/project-cover.jpg)

# FlightLens

[![Verify](https://github.com/vignesh28102006/FlightLens/actions/workflows/verify.yml/badge.svg)](https://github.com/vignesh28102006/FlightLens/actions)

Explore **1,658,259 US domestic flight records** from January–March 2024. Choose a question, write a short analytics query, or ask a local language model. Every answer shows its query, metric definition, group counts and execution time. Export the chart values as CSV.

Java 21 · Spring Boot · PostgreSQL 17 · React · TypeScript · Ollama · Docker Compose

![Cancellation rates by reporting airline](docs/dashboard.png)

## Try it locally

Install Docker with Compose. Copy .env.example to .env and set DB_PASSWORD and LENS_PASSWORD to different random alphanumeric strings of at least 16 characters. Keep .env private. Leave OLLAMA_URL blank to start with the guided and structured modes.

```sh
docker compose up --build
```

Open [localhost:18082](http://127.0.0.1:18082) and sign in as **analyst** with LENS_PASSWORD. The first launch imports three compressed monthly extracts. Use `docker compose down` to stop. PostgreSQL persists across restarts.

### Three-minute demo

1. Review the default cancellation ranking. The MIN 1000 clause removes small groups. Check the denominator and export the CSV.
2. Select **Query language** and enter `FLIGHTS BY AIRLINE WHERE ORIGIN=ORD AND MONTH=2024-02 LIMIT 5`. Reporting carrier UA leads with 6,498 scheduled departures. Inspect the [execution plans](docs/index-results.json).
3. Run `WEATHER BY MONTH`. January has 10.27% of the month's attributed delay minutes assigned to weather. This calculation counts minutes across five causes.
4. Open **Recent queries** to rerun an analysis. The ten-entry history belongs to the current session.

### Optional local AI

Use an Ollama server with qwen2.5:3b installed. Set OLLAMA_URL to the endpoint reachable from the application. For a native Java process on the same machine use http://127.0.0.1:11434. For Docker Desktop use http://host.docker.internal:11434 if the host service permits connections from the container. Keep the model endpoint private. Restart the app after changing configuration.

Choose **Local AI** and ask “List the top five airlines by number of flights departing ORD in February 2024.” Use uppercase airport and airline codes. Review the generated query. The classifier receives the question and task instructions. PostgreSQL executes the calculation. No database rows are passed to inference. The configured model can misunderstand a metric, overlook a filter or select a different grouping. This is a bounded analytics assistant.

## How it works

```mermaid
flowchart LR
    BTS[Monthly BTS archives] --> Extract[Python CSV projection]
    Extract --> Import[Java streaming COPY]
    Import --> DB[(PostgreSQL)]
    UI[React dashboard] --> Mode{Input}
    Mode -->|Natural language| Model[Local classification and explicit filters]
    Mode -->|Guided or typed| Parser[Lexer and parser]
    Model --> Parser
    Parser --> Tree[Typed query tree]
    Tree --> Compile[Validation and bound SQL]
    Compile --> DB
    DB --> Chart[Chart and CSV]
```

The importer streams compressed rows into PostgreSQL under a transaction and records the imported filenames. A lock serializes competing imports. Existing monthly files are skipped. To refresh a snapshot use a fresh database or implement a migration for changed months. The application serves one analyst login with isolated browser sessions. It is a portfolio demo for trusted local use.

## Data provenance

[US Bureau of Transportation Statistics, Reporting Carrier On-Time Performance](https://transtats.bts.gov/TableInfo.asp?QO_fu146_anzr=b0-gvzr&V0s1_b0yB=D&gnoyr_VQ=FGJ) provides monthly records for reporting carriers. The [source manifest](data/source.txt) records archive URLs, row counts and SHA-256 digests.

| 2024 month | Records |
|---|---:|
| January | 547,271 |
| February | 519,221 |
| March | 591,767 |

Run `python data/fetch.py` with Python 3 and curl in a separate checkout to reconstruct the 13-column projections. Compare the reported hashes before replacing a snapshot. The [rebuild workflow](.github/workflows/data.yml) also produces downloadable extracts. Coverage is historical and limited to this quarter.

## Engineering evidence

- [Language grammar, measures and API](docs/language.md)
- [Evaluation, query plans, interview prompts and résumé bullets](docs/portfolio.md)
- [Plan and scope](PLAN.md)
- [CI checks](.github/workflows/verify.yml)

For native development use Node 22, JDK 21, Maven 3.9 and PostgreSQL 17. Set DB_URL to the JDBC connection string, DB_USER, DB_PASSWORD and LENS_PASSWORD in your environment. Run `npm ci --prefix ui`, `npm run build --prefix ui`, `mvn verify` and `mvn spring-boot:run`. Native Spring defaults to port 8080. Set SERVER_PORT if needed.
