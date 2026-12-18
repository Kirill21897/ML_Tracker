# ML Tracker Python SDK

Python SDK for the ML Tracker machine learning
experiment tracking platform.

## Features

- Experiment management
- Run lifecycle management
- Parameter logging
- Metric logging
- Artifact upload and download
- Experiment comparison
- HTTP Basic authentication and CSRF handling

## Requirements

- Python 3.11+
- uv
- Running ML Tracker backend
- Registered ML Tracker account

## Development installation

```bash
uv sync --extra dev --extra examples
```

## Basic usage

```python
from getpass import getpass
from mltracker import MLTracker

with MLTracker(
    base_url="http://localhost:8080",
    username="ml_tester",
    password=getpass("Password: ")
) as tracker:

    experiment = tracker.create_experiment(
        name="My Experiment"
    )

    with tracker.start_run(
        experiment_id=experiment["id"],
        name="Baseline"
    ) as run:

        run.log_params({
            "iterations": 1000,
            "learning_rate": 0.03
        })

        run.log_metric("accuracy", 0.94, step=0)
```

## Examples

```bash
uv run python examples/basic_usage.py
uv run --extra examples python examples/train_model.py
```

## Testing

```bash
uv run --extra dev pytest -v
```

## Building

```bash
uv build
```