"""Fill ML Tracker with demo data for the web UI.

Creates (or reuses) a demo user and adds experiments with runs in every
status, learning curves, parameters and artifacts, so that every screen of
the web UI has something to show: overview, experiments, run tabs and the
comparison dashboard (including a tie for the best value and runs that never
logged the target metric).

Usage (server must be running):

    python examples/seed_demo.py

Environment variables:

    MLTRACKER_URL           default http://localhost:8080
    MLTRACKER_USERNAME      default demo
    MLTRACKER_PASSWORD      default DemoPassword123!
    MLTRACKER_DISPLAY_NAME  default Demo User
"""

from __future__ import annotations

import math
import os
import random
import struct
import sys
import zlib
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path
from tempfile import TemporaryDirectory

import requests

try:
    from mltracker import MLTracker, MLTrackerError
except ImportError:  # running from a checkout without `pip install -e .`
    sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "src"))
    from mltracker import MLTracker, MLTrackerError


BASE_URL = os.getenv("MLTRACKER_URL", "http://localhost:8080").rstrip("/")
USERNAME = os.getenv("MLTRACKER_USERNAME", "demo")
PASSWORD = os.getenv("MLTRACKER_PASSWORD", "DemoPassword123!")
DISPLAY_NAME = os.getenv("MLTRACKER_DISPLAY_NAME", "Demo User")

rng = random.Random(42)


# ----------------------------------------------------------------------
# Account
# ----------------------------------------------------------------------

def ensure_user() -> None:
    """Register the demo user unless the credentials already work."""
    check = requests.get(f"{BASE_URL}/api/auth/me", auth=(USERNAME, PASSWORD), timeout=30)
    if check.status_code == 200:
        print(f"Using existing user '{USERNAME}'")
        return

    with requests.Session() as session:
        csrf = session.get(f"{BASE_URL}/api/auth/csrf", timeout=30).json()
        response = session.post(
            f"{BASE_URL}/api/auth/register",
            json={"username": USERNAME, "displayName": DISPLAY_NAME, "password": PASSWORD},
            headers={csrf.get("headerName", "X-CSRF-TOKEN"): csrf["token"]},
            timeout=30,
        )
    if response.status_code not in (200, 201):
        sys.exit(
            f"Cannot register '{USERNAME}' (HTTP {response.status_code}): {response.text}\n"
            "If the user exists with another password, set MLTRACKER_PASSWORD."
        )
    print(f"Registered user '{USERNAME}'")


# ----------------------------------------------------------------------
# Curves
# ----------------------------------------------------------------------

def rising(step: int, start: float, end: float, speed: float, noise: float = 0.003) -> float:
    value = end - (end - start) * math.exp(-step / speed)
    return round(value + rng.uniform(-noise, noise), 4)


def falling(step: int, start: float, end: float, speed: float, noise: float = 0.01) -> float:
    value = end + (start - end) * math.exp(-step / speed)
    return round(max(value + rng.uniform(-noise, noise), 0.0001), 4)


def classifier_curves(steps: int, final_acc: float, final_loss: float, speed: float = 7.0,
                      skip: set[int] | None = None) -> list[tuple[int, dict]]:
    points = []
    for step in range(steps):
        if skip and step in skip:
            continue
        val_acc = rising(step, 0.45, final_acc, speed)
        points.append((step, {
            "val_accuracy": val_acc,
            "train_accuracy": round(min(val_acc + 0.03 + step * 0.0004, 0.999), 4),
            "val_loss": falling(step, 1.6, final_loss, speed * 0.8),
            "train_loss": falling(step, 1.8, final_loss * 0.6, speed * 0.7),
            "f1_macro": round(val_acc - 0.006 + rng.uniform(-0.002, 0.002), 4),
            "lr": float(f"{3e-4 * 0.5 * (1 + math.cos(math.pi * step / max(steps, 1))):.3g}"),
        }))
    # Pin the final value so ties are exact in the comparison.
    last_step, last = points[-1]
    last["val_accuracy"] = final_acc
    return points


# ----------------------------------------------------------------------
# Artifact files
# ----------------------------------------------------------------------

def png(path: Path, size: int = 64) -> Path:
    """A small valid PNG: a diagonal confusion-matrix-like gradient."""
    rows = b"".join(
        b"\x00" + bytes(
            v for x in range(size)
            for v in ((255, 236, 200) if x == y else (230 - (abs(x - y) * 3) % 80,) * 3)
        )
        for y in range(size)
    )

    def chunk(kind: bytes, data: bytes) -> bytes:
        return struct.pack(">I", len(data)) + kind + data + struct.pack(">I", zlib.crc32(kind + data))

    path.write_bytes(
        b"\x89PNG\r\n\x1a\n"
        + chunk(b"IHDR", struct.pack(">IIBBBBB", size, size, 8, 2, 0, 0, 0))
        + chunk(b"IDAT", zlib.compress(rows))
        + chunk(b"IEND", b"")
    )
    return path


def binary(path: Path, megabytes: float) -> Path:
    path.write_bytes(rng.randbytes(int(megabytes * 1_000_000)))
    return path


def text(path: Path, content: str) -> Path:
    path.write_text(content, encoding="utf-8")
    return path


def csv_predictions(path: Path, rows: int = 400) -> Path:
    lines = ["id,label,predicted,confidence"]
    for i in range(rows):
        label = rng.randrange(40)
        predicted = label if rng.random() < 0.92 else rng.randrange(40)
        lines.append(f"{i},{label},{predicted},{rng.uniform(0.5, 1):.4f}")
    return text(path, "\n".join(lines) + "\n")


def train_log(path: Path, points: list[tuple[int, dict]], failed: bool = False) -> Path:
    lines = [f"step {s:>3}  " + "  ".join(f"{k}={v}" for k, v in m.items()) for s, m in points]
    if failed:
        lines += [
            "Traceback (most recent call last):",
            '  File "train.py", line 118, in <module>',
            "    loss.backward()",
            "torch.OutOfMemoryError: CUDA out of memory. Tried to allocate 2.00 GiB",
        ]
    return text(path, "\n".join(lines) + "\n")


# ----------------------------------------------------------------------
# Runs
# ----------------------------------------------------------------------

def log_run(experiment_id: int, name: str, params: dict,
            points: list[tuple[int, dict]], files: list[Path], status: str) -> str:
    # One client per thread: a requests.Session is not thread-safe.
    with MLTracker(base_url=BASE_URL, username=USERNAME, password=PASSWORD) as tracker:
        run = tracker.start_run(experiment_id=experiment_id, name=name)
        run.log_params(params)
        for step, metrics in points:
            run.log_metrics(metrics, step=step)
        for path in files:
            run.log_artifact(path)
        if status != "RUNNING":
            run.finish(status)
    return f"  {name:<24} {status:<9} {len(points):>3} steps, {len(params)} params, {len(files)} files"


def seed(tracker: MLTracker, root: Path) -> None:
    jobs: list[tuple] = []

    def job(experiment_id, name, params, points, files, status):
        jobs.append((experiment_id, name, params, points, files, status))

    def folder(name: str) -> Path:
        path = root / name
        path.mkdir(exist_ok=True)
        return path

    existing = {e["name"] for e in tracker.get_experiments()}
    if "image-classifier-v2" in existing:
        sys.exit(f"Demo data already exists for '{USERNAME}'. Use another MLTRACKER_USERNAME to seed again.")

    base = {"pretrained": "imagenet", "optimizer": "adamw", "scheduler": "cosine",
            "warmup_steps": 500, "image_size": 224, "random_seed": 42}

    # --- Image classification: every status, a tie and a run without val_accuracy
    exp = tracker.create_experiment(
        name="image-classifier-v2",
        description="ResNet and ViT fine-tuning on the 40-class product catalog",
    )
    print(f"Experiment {exp['name']}", flush=True)

    p = classifier_curves(50, 0.9412, 0.2203)
    job(exp["id"], "resnet50-lr1e-3",
            {**base, "model": "resnet50", "learning_rate": "1e-3", "batch_size": 64, "epochs": 50, "weight_decay": 0.01},
            p, [binary(root / "checkpoint-step50.pt", 2.4), png(root / "confusion_matrix.png"),
                csv_predictions(root / "predictions_val.csv"), train_log(root / "train.log", p)], "FINISHED")

    p = classifier_curves(40, 0.9412, 0.2391, speed=6)
    job(exp["id"], "vit-small-lr5e-4",
            {**base, "model": "vit_small", "learning_rate": "5e-4", "batch_size": 128, "epochs": 40, "weight_decay": 0.05},
            p, [binary(root / "vit-small-final.safetensors", 1.8), png(root / "attention_map.png")], "FINISHED")

    p = classifier_curves(38, 0.9317, 0.2476, skip={22})
    job(exp["id"], "resnet50-lr3e-4",
            {**base, "model": "resnet50", "learning_rate": "3e-4", "batch_size": 64, "epochs": 50,
             "weight_decay": 0.01, "augmentation": "randaug-n2-m9", "label_smoothing": 0.1},
            p, [binary(root / "checkpoint-step38.pt", 2.2), text(root / "train_config.yaml",
                "model: resnet50\nlearning_rate: 3e-4\nbatch_size: 64\nepochs: 50\n")], "RUNNING")

    p = classifier_curves(45, 0.9254, 0.2618)
    job(exp["id"], "resnet34-aug-strong",
            {**base, "model": "resnet34", "learning_rate": "1e-3", "batch_size": 64, "epochs": 45,
             "augmentation": "trivialaugment"},
            p, [binary(root / "resnet34.pt", 1.2)], "FINISHED")

    p = [(s, {"train_loss": falling(s, 1.9, 0.9, 4)}) for s in range(12)]
    job(exp["id"], "effnet-b0-baseline",
            {**base, "model": "efficientnet_b0", "learning_rate": "1e-3", "batch_size": 256, "epochs": 30},
            p, [train_log(root / "error.log", p, failed=True)], "FAILED")

    p = classifier_curves(18, 0.8890, 0.3402)
    job(exp["id"], "mobilenet-v3-small",
            {**base, "model": "mobilenet_v3_small", "learning_rate": "1e-3", "batch_size": 128, "epochs": 30},
            p, [], "CANCELLED")

    # --- Tabular: different metrics (AUC, logloss)
    exp = tracker.create_experiment(
        name="churn-prediction",
        description="Gradient boosting on monthly subscriber features",
    )
    print(f"Experiment {exp['name']}", flush=True)
    for name, depth, lr, auc, status in [
        ("catboost-baseline", 6, 0.03, 0.8865, "FINISHED"),
        ("catboost-depth8", 8, 0.03, 0.8912, "FINISHED"),
        ("lgbm-dart", 31, 0.05, 0.8794, "CANCELLED"),
    ]:
        p = [(s, {"val_auc": rising(s, 0.70, auc, 8, 0.002), "val_logloss": falling(s, 0.62, 0.31, 7, 0.004),
                  "train_logloss": falling(s, 0.6, 0.22, 6, 0.004)}) for s in range(0, 100, 4)]
        files = [text(folder(name) / "feature_importance.json",
                      '{"tenure": 0.31, "monthly_charges": 0.22, "contract": 0.19, "support_calls": 0.12}\n')]
        job(exp["id"], name,
                {"iterations": 1000, "depth": depth, "learning_rate": lr, "l2_leaf_reg": 3, "random_seed": 42},
                p, files, status)

    # --- Forecasting: lower-is-better metrics only
    exp = tracker.create_experiment(
        name="sales-forecast",
        description="Weekly demand forecasting, LSTM vs Prophet",
    )
    print(f"Experiment {exp['name']}", flush=True)
    for name, mae, status in [("lstm-2layer", 12.4, "FINISHED"), ("prophet-weekly", 14.1, "FINISHED"),
                              ("lstm-attention", 11.8, "RUNNING")]:
        p = [(s, {"val_mae": falling(s, 40, mae, 6, 0.3), "val_rmse": falling(s, 55, mae * 1.4, 6, 0.4)})
             for s in range(30)]
        job(exp["id"], name, {"horizon_weeks": 8, "lookback_weeks": 52, "model": name.split("-")[0]},
                p, [text(folder(name) / "forecast.csv", "week,store,forecast\n2026-12-21,17,412.5\n")], status)

    # --- Empty experiment: the "No runs yet" state
    tracker.create_experiment(name="text-embeddings", description="Sentence embeddings for search (not started)")
    print("Experiment text-embeddings (no runs)")

    # Runs upload in parallel: each call is an HTTP request, sequential takes minutes.
    print(f"Logging {len(jobs)} runs…")
    with ThreadPoolExecutor(max_workers=6) as pool:
        for line in pool.map(lambda args: log_run(*args), jobs):
            print(line)


def main() -> None:
    try:
        requests.get(f"{BASE_URL}/api/health", timeout=10).raise_for_status()
    except requests.RequestException:
        sys.exit(f"ML Tracker is not reachable at {BASE_URL}. Start the server first.")

    ensure_user()
    with MLTracker(base_url=BASE_URL, username=USERNAME, password=PASSWORD) as tracker, \
            TemporaryDirectory() as directory:
        try:
            seed(tracker, Path(directory))
        except MLTrackerError as error:
            sys.exit(f"Seeding failed: {error}")

    print(f"\nDone. Open {BASE_URL}/login and sign in as '{USERNAME}' / '{PASSWORD}'.")


if __name__ == "__main__":
    main()
