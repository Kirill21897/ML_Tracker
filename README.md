<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/assets/hero-dark.png">
    <source media="(prefers-color-scheme: light)" srcset="docs/assets/hero-light.png">
    <img alt="ML Tracker — self-hosted experiment tracking: log runs from Python, compare up to 20 side by side and see the best one at a glance." src="docs/assets/hero-light.png" width="100%">
  </picture>
</p>

<p align="center">
  <a href="#quick-start">Quick start</a> ·
  <a href="#python-sdk">Python SDK</a> ·
  <a href="#screenshots">Screenshots</a> ·
  <a href="#tech-stack">Tech stack</a>
</p>

# ML Tracker

Self-hosted experiment tracking for ML engineers. Log parameters, metrics and artifacts from a few lines of Python, then compare runs side by side and pick the model worth shipping.

## Why

Training a model is rarely one attempt. You try a different learning rate, another architecture, stronger augmentation — and after a dozen attempts nobody remembers which settings gave the 0.94 accuracy, where its checkpoint is, or whether the run from Tuesday crashed halfway.

ML Tracker keeps that record for you. Your training script reports what it is doing; the web UI shows every attempt, its learning curves and files, and ranks attempts against each other by the metric you care about. It runs on your own machine: one Java process, a file-based database, no cloud account.

## How it works

The whole app is built around six ideas:

| Concept | What it is | Example |
| --- | --- | --- |
| **Experiment** | A folder for one problem you are working on. | `image-classifier-v2` |
| **Run** | One attempt inside an experiment — usually one execution of a training script. Has a status: `RUNNING`, then `FINISHED`, `FAILED` or `CANCELLED`. | `resnet50-lr1e-3` |
| **Parameter** | A setting the run used. Logged once and never changed. | `learning_rate = 1e-3` |
| **Metric** | A number measured during training, recorded per **step** (epoch, iteration), so it forms a curve. | `val_accuracy = 0.94` at step 50 |
| **Artifact** | A file the run produced, stored on the server. | `checkpoint.pt`, `confusion_matrix.png` |
| **Comparison** | 2–20 runs ranked by one metric, with their curves and parameter differences side by side. | best `val_accuracy` among 6 runs |

A typical day looks like this:

1. Your training script creates a run and logs parameters, metrics after every epoch, and the model file at the end.
2. You open the web UI and watch the curves while it trains (pages refresh live).
3. When several runs are done, you select them, choose the target metric and see which one wins, by how much, and which parameters differ.

Each user sees only their own experiments. A finished run is frozen: it can no longer be changed, so results cannot be edited after the fact.

## Quick start

**You need:** Java 21. For the Python part, Python 3.11+ and [uv](https://docs.astral.sh/uv/) (or plain `pip`).

**1. Start the server** from the repository root:

```bash
./mvnw spring-boot:run
```

The first start downloads dependencies and takes a minute. When the log shows `Started MlTrackerApplication`, open **http://localhost:8080**.

**2. Create an account.** Click *Create account*; the password must be 12–72 characters. You are signed in right away and land on an empty Overview.

**3. Fill it with demo data** (optional, takes about a minute). In a second terminal, with the server still running:

```bash
cd python-sdk
uv sync
uv run python examples/seed_demo.py
```

The script registers user **`demo`** / **`DemoPassword123!`** and creates four experiments: runs in every status, learning curves, parameters, files, a tie for first place and a run without the target metric — enough to see every screen in action. Sign out and sign in as `demo`.

**4. Stop the server** with `Ctrl+C`. Your data stays in `./data/` and is there next time. Delete that folder to start from scratch.

## Python SDK

The SDK lives in [`python-sdk/`](python-sdk/). Install it into the environment where your training code runs:

```bash
pip install -e path/to/ML_Tracker/python-sdk
```

Then add a few lines to your script:

```python
from mltracker import MLTracker

with MLTracker("http://localhost:8080", username="me", password="my-password-123") as tracker:
    experiment = tracker.create_experiment(name="image-classifier-v2")

    with tracker.start_run(experiment_id=experiment["id"], name="resnet50-lr1e-3") as run:
        run.log_params({"model": "resnet50", "learning_rate": 1e-3, "batch_size": 64})

        for epoch in range(50):
            train_loss, val_accuracy = train_one_epoch()          # your code
            run.log_metrics({"train_loss": train_loss, "val_accuracy": val_accuracy}, step=epoch)

        run.log_artifact("checkpoint.pt")
```

The `with` block manages the run status for you: it becomes `FINISHED` when the block ends normally, `FAILED` if your code raises an exception, and `CANCELLED` on `Ctrl+C`.

Don't hard-code the password in real scripts — read it from an environment variable or `getpass()`. More: [`python-sdk/README.md`](python-sdk/README.md) and the in-app **Python SDK Guide** page. Runnable examples are in [`python-sdk/examples/`](python-sdk/examples/).

## Using the web UI

| Page | What you do there |
| --- | --- |
| **Overview** | Totals, runs by status, recent runs and experiments. |
| **Experiments** | Create, rename and delete experiments. Inside one: the list of runs with search, status filter, sorting and the latest value of the key metric. Tick runs and press *Compare selected*. |
| **Run** | Four tabs. *Overview*: summary. *Parameters*: add and search. *Metrics*: latest values, learning curves (accuracy and loss on separate charts), log a value by hand. *Artifacts*: drag-and-drop upload with progress, download. *Finish* or *Cancel* a running run. |
| **Compare** | Pick 2–20 runs from any experiments, then get a ranking by the chosen metric (maximize or minimize), the winner and its margin over the next run, a bar chart, all curves on one chart, and tables of metrics and parameters with an *Only differences* filter. |
| **Python SDK Guide** | Copy-paste snippets for connecting your scripts. |
| **Account** | Your profile. |

How the ranking treats edge cases: runs with equal values share a place (1, 1, 3); a run that never logged the metric is shown as `N/A` and placed last rather than treated as zero.

## Screenshots

<table>
  <tr>
    <td width="50%"><img src="docs/screenshots/overview.png" alt="Overview: totals, recent runs and runs by status"><br><sub><b>Overview</b> — everything you tracked at a glance.</sub></td>
    <td width="50%"><img src="docs/screenshots/experiment.png" alt="Experiment page: runs with status filter and key metrics"><br><sub><b>Experiment</b> — all runs, filtered by status.</sub></td>
  </tr>
  <tr>
    <td width="50%"><img src="docs/screenshots/run-metrics.png" alt="Run metrics: latest values and learning curves"><br><sub><b>Run · Metrics</b> — live learning curves, the best point marked.</sub></td>
    <td width="50%"><img src="docs/screenshots/compare.png" alt="Comparison: ranking, winner card and bar chart"><br><sub><b>Compare</b> — ranking, winner and the gap to the next run.</sub></td>
  </tr>
</table>

## REST API

Everything the UI and the SDK do goes through a JSON API under `/api`. It uses **HTTP Basic** authentication. Requests that change data (`POST`, `PUT`, `DELETE`) also need a CSRF token: call `GET /api/auth/csrf` once, keep the session cookie, and send the returned token in the header named by `headerName`. The SDK does all of this for you.

| Method | Path | Purpose |
| --- | --- | --- |
| `GET` | `/api/health` | Server is up (no login needed). |
| `GET` | `/api/auth/csrf` | CSRF token for write requests. |
| `POST` | `/api/auth/register` | Create a user: `username`, `displayName`, `password`. |
| `GET` | `/api/auth/me` | The current user. |
| `GET` `POST` | `/api/experiments` | List / create experiments. |
| `GET` `PUT` `DELETE` | `/api/experiments/{id}` | Read / rename / delete (with all runs and files). |
| `GET` `POST` | `/api/experiments/{id}/runs` | List / start runs. |
| `GET` | `/api/runs/{id}` | One run. |
| `PUT` | `/api/runs/{id}/status` | Finish a run: `FINISHED`, `FAILED` or `CANCELLED`. |
| `GET` `POST` | `/api/runs/{id}/parameters` | List / log a parameter. |
| `GET` `POST` | `/api/runs/{id}/metrics` | All values, or one metric's history with `?name=`; log a value. |
| `GET` | `/api/runs/{id}/metrics/latest` | The last value of every metric. |
| `GET` `POST` | `/api/runs/{id}/artifacts` | List / upload a file (multipart, field `file`). |
| `GET` | `/api/runs/{id}/artifacts/{artifactId}/download` | Download a file. |
| `GET` | `/api/comparisons/runs?runIds=1,2,3&metric=val_accuracy&direction=MAXIMIZE` | Rank runs by a metric. |
| `GET` | `/api/comparisons/history?runIds=1,2,3&metric=val_accuracy` | That metric's curves for all the runs. |

Example:

```bash
curl -u me:my-password-123 http://localhost:8080/api/experiments
```

**Rules the server enforces** (and how errors look):

- Names of experiments, runs, parameters and metrics: up to 128 characters; parameter values up to 4096; experiment description up to 2000.
- A parameter is set once. Logging the same value again is accepted; a different value is rejected with `409 Conflict`. The same goes for a metric value at a step that already has one.
- Metric steps are whole numbers starting at 0.
- Artifacts: up to 100 MB each.
- A run that is `FINISHED`, `FAILED` or `CANCELLED` cannot be changed (`409`).
- Someone else's experiment or run answers `404`, as if it did not exist.

## Configuration

Settings live in [`src/main/resources/application.properties`](src/main/resources/application.properties). Override any of them at start-up, for example:

```bash
./mvnw spring-boot:run -Dspring-boot.run.arguments="--server.port=8081"
```

| Property | Default | Meaning |
| --- | --- | --- |
| `server.port` | `8080` | HTTP port. |
| `server.address` | `127.0.0.1` | Only this machine can connect. Set `0.0.0.0` to open it to the network — and put HTTPS in front, since logins travel with every request. |
| `spring.datasource.url` | `jdbc:h2:file:./data/mltracker` | Database file (H2). The schema is created automatically. |
| `mltracker.artifacts.directory` | `./data/artifacts` | Where uploaded files are stored. |
| `spring.servlet.multipart.max-file-size` | `100MB` | Upload limit per file. |

**Back up** by copying the `data/` folder while the server is stopped.

## Tech stack

- **Backend:** Java 21, Spring Boot 4 (Web MVC, Security, Validation, JDBC), H2 database, Flyway migrations.
- **Web UI:** server-rendered Thymeleaf pages, plain JavaScript modules, Chart.js. No Node.js build step.
- **Python SDK:** Python 3.11+, `requests`.

## Project structure

```
ML_Tracker/
├── src/main/java/com/mltracker/app/
│   ├── user, auth            accounts, sign-in, security config
│   ├── experiment, run       experiments and runs
│   ├── parameter, metric     logged values
│   ├── artifact              file upload and storage
│   ├── comparison            ranking and metric history across runs
│   └── web                   controllers for the HTML pages
├── src/main/resources/
│   ├── templates/            Thymeleaf pages
│   ├── static/               CSS, JavaScript, icons, Chart.js
│   └── db/migration/         database schema (Flyway)
├── src/test/                 integration tests
├── python-sdk/               Python client, examples, tests
└── docs/                     images for this README
```

Each backend module owns its own tables and talks to the others only through a small `*Api` interface, so modules can change independently.

## Development

```bash
./mvnw test                                    # backend + web UI tests
cd python-sdk && uv run --extra dev pytest -v  # SDK tests
./mvnw package                                 # builds target/ml-tracker-0.0.1-SNAPSHOT.jar
java -jar target/ml-tracker-0.0.1-SNAPSHOT.jar # run the built jar
```
