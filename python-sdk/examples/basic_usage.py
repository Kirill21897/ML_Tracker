import os

from getpass import getpass
from pathlib import Path
from tempfile import TemporaryDirectory
from uuid import uuid4

from mltracker import MLTracker


def main():
    password = (
        os.getenv("MLTRACKER_PASSWORD")
        or getpass("ML Tracker password: ")
    )

    with MLTracker(
        base_url=os.getenv(
            "MLTRACKER_URL",
            "http://localhost:8080",
        ),
        username=os.getenv(
            "MLTRACKER_USERNAME",
            "ml_tester",
        ),
        password=password,
    ) as tracker:

        print("Current user:", tracker.me())

        experiment = tracker.create_experiment(
            name=f"Python SDK Test {uuid4().hex[:8]}",
            description="SDK integration testing",
        )

        print("Experiment:", experiment)

        with tracker.start_run(
            experiment_id=experiment["id"],
            name="CatBoost baseline",
        ) as run:

            run.log_params({
                "iterations": 1000,
                "learning_rate": 0.03,
                "depth": 6,
            })

            for step in range(10):
                run.log_metrics(
                    {
                        "accuracy": 0.70 + step * 0.02,
                        "loss": 1.0 / (step + 1),
                    },
                    step=step,
                )

            with TemporaryDirectory() as directory:
                path = Path(directory) / "report.txt"

                path.write_text(
                    "Python SDK artifact test",
                    encoding="utf-8",
                )

                artifact = run.log_artifact(path)

                downloaded = tracker.download_artifact(
                    run.id,
                    artifact["id"],
                    Path(directory) / "downloaded_report.txt",
                )

                assert downloaded.read_bytes() == path.read_bytes()

                print("Artifact uploaded and verified")

        print("Run status:", tracker.get_run(run.id)["status"])
        print("Parameters:", tracker.get_parameters(run.id))
        print("Metrics:", tracker.get_latest_metrics(run.id))
        print("Artifacts:", tracker.get_artifacts(run.id))


if __name__ == "__main__":
    main()