import os
import json
import joblib

from getpass import getpass
from pathlib import Path
from tempfile import TemporaryDirectory
from uuid import uuid4

from sklearn.datasets import load_wine
from sklearn.ensemble import RandomForestClassifier
from sklearn.linear_model import LogisticRegression
from sklearn.metrics import accuracy_score, f1_score
from sklearn.model_selection import train_test_split
from sklearn.pipeline import make_pipeline
from sklearn.preprocessing import StandardScaler

from mltracker import MLTracker


def main():
    X, y = load_wine(return_X_y=True)

    X_train, X_test, y_train, y_test = train_test_split(
        X,
        y,
        test_size=0.25,
        random_state=42,
        stratify=y,
    )

    models = {
        "Random Forest": (
            RandomForestClassifier(
                n_estimators=100,
                max_depth=5,
                random_state=42,
            ),
            {
                "n_estimators": 100,
                "max_depth": 5,
            },
        ),

        "Logistic Regression": (
            make_pipeline(
                StandardScaler(),
                LogisticRegression(
                    C=1.0,
                    max_iter=1000,
                    random_state=42,
                ),
            ),
            {
                "C": 1.0,
                "max_iter": 1000,
                "scaler": "StandardScaler",
            },
        ),
    }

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

        experiment = tracker.create_experiment(
            name=f"Wine Classification {uuid4().hex[:8]}",
            description="Random Forest vs Logistic Regression",
        )

        run_ids = []

        for name, (model, parameters) in models.items():

            with tracker.start_run(
                experiment_id=experiment["id"],
                name=name,
            ) as run:

                run.log_params(parameters)

                run.log_params({
                    "dataset": "wine",
                    "test_size": 0.25,
                    "random_state": 42,
                })

                model.fit(X_train, y_train)

                predictions = model.predict(X_test)

                accuracy = accuracy_score(
                    y_test,
                    predictions,
                )

                f1 = f1_score(
                    y_test,
                    predictions,
                    average="macro",
                )

                run.log_metrics({
                    "accuracy": accuracy,
                    "f1_macro": f1,
                })

                with TemporaryDirectory() as directory:
                    model_path = Path(directory) / "model.joblib"

                    joblib.dump(model, model_path)

                    run.log_artifact(model_path)

                    report_path = Path(directory) / "report.json"

                    report_path.write_text(
                        json.dumps(
                            {
                                "model": name,
                                "accuracy": float(accuracy),
                                "f1_macro": float(f1),
                            },
                            indent=4,
                        ),
                        encoding="utf-8",
                    )

                    run.log_artifact(report_path)

                run_ids.append(run.id)

                print(f"\nModel: {name}")
                print(f"Accuracy: {accuracy:.4f}")
                print(f"F1 Macro: {f1:.4f}")

            print(f"Run {run.id}: {run.status}")

        comparison = tracker.compare_runs(
            run_ids=run_ids,
            metric="f1_macro",
            direction="MAXIMIZE",
        )

        print("\nComparison Results:")

        print(
            json.dumps(
                comparison,
                indent=4,
                ensure_ascii=False,
            )
        )


if __name__ == "__main__":
    main()