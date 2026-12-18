from __future__ import annotations

import math
import operator
from pathlib import Path
from typing import Any

import requests

from .exceptions import MLTrackerError
from .run import Run


class MLTracker:

    def __init__(
        self,
        base_url: str,
        username: str,
        password: str,
        timeout: float = 120.0,
    ):
        self.base_url = base_url.rstrip("/")
        self.timeout = timeout

        self._session = requests.Session()
        self._session.auth = (username, password)

        self._csrf_token: str | None = None
        self._csrf_header = "X-CSRF-TOKEN"

    def __enter__(self) -> MLTracker:
        return self

    def __exit__(self, exc_type, exc_value, traceback):
        self.close()

    def close(self) -> None:
        self._session.close()

    # HTTP client

    def _send(
        self,
        method: str,
        path: str,
        **kwargs,
    ) -> requests.Response:

        try:
            response = self._session.request(
                method=method,
                url=f"{self.base_url}{path}",
                timeout=self.timeout,
                allow_redirects=False,
                **kwargs,
            )

        except requests.RequestException as error:
            raise MLTrackerError(
                f"Cannot communicate with ML Tracker: {error}"
            ) from error

        if not 200 <= response.status_code < 300:
            message = response.reason

            try:
                payload = response.json()

                if isinstance(payload, dict):
                    message = (
                        payload.get("message")
                        or payload.get("error")
                        or message
                    )

            except ValueError:
                pass

            status_code = response.status_code

            response.close()

            raise MLTrackerError(
                f"HTTP {status_code}: {message}",
                status_code=status_code,
            )

        return response

    @staticmethod
    def _json(response: requests.Response) -> Any:
        try:
            return response.json()

        except ValueError as error:
            raise MLTrackerError(
                "Invalid JSON response from ML Tracker"
            ) from error

    def _ensure_csrf(self) -> None:
        if self._csrf_token is not None:
            return

        response = self._send(
            "GET",
            "/api/auth/csrf",
        )

        payload = self._json(response)

        if not isinstance(payload, dict):
            raise MLTrackerError("Invalid CSRF response")

        token = payload.get("token")

        if not isinstance(token, str) or not token:
            raise MLTrackerError(
                "Cannot obtain CSRF token"
            )

        self._csrf_token = token
        self._csrf_header = (
            payload.get("headerName")
            or "X-CSRF-TOKEN"
        )

    def _request(
        self,
        method: str,
        path: str,
        **kwargs,
    ) -> requests.Response:

        method = method.upper()
        headers = {}

        if method in {"POST", "PUT", "PATCH", "DELETE"}:
            self._ensure_csrf()
            headers[self._csrf_header] = self._csrf_token

        return self._send(
            method,
            path,
            headers=headers,
            **kwargs,
        )

    # Authentication API

    def me(self) -> dict:
        return self._json(
            self._request("GET", "/api/auth/me")
        )

    # Experiment API

    def create_experiment(
        self,
        name: str,
        description: str = "",
    ) -> dict:

        response = self._request(
            "POST",
            "/api/experiments",
            json={
                "name": name,
                "description": description,
            },
        )

        return self._json(response)

    def get_experiments(self) -> list[dict]:
        return self._json(
            self._request("GET", "/api/experiments")
        )

    def get_experiment(self, experiment_id: int) -> dict:
        return self._json(
            self._request(
                "GET",
                f"/api/experiments/{experiment_id}",
            )
        )

    # Run API

    def start_run(
        self,
        experiment_id: int,
        name: str,
    ) -> Run:

        response = self._request(
            "POST",
            f"/api/experiments/{experiment_id}/runs",
            json={"name": name},
        )

        payload = self._json(response)

        return Run(
            client=self,
            run_id=payload["id"],
            name=payload["name"],
            status=payload["status"],
        )

    def get_runs(self, experiment_id: int) -> list[dict]:
        return self._json(
            self._request(
                "GET",
                f"/api/experiments/{experiment_id}/runs",
            )
        )

    def get_run(self, run_id: int) -> dict:
        return self._json(
            self._request(
                "GET",
                f"/api/runs/{run_id}",
            )
        )

    def update_run_status(
        self,
        run_id: int,
        status: str,
    ) -> None:

        self._request(
            "PUT",
            f"/api/runs/{run_id}/status",
            json={"status": status},
        )

    # Parameter API

    def log_param(
        self,
        run_id: int,
        name: str,
        value: Any,
    ) -> None:

        self._request(
            "POST",
            f"/api/runs/{run_id}/parameters",
            json={
                "name": name,
                "value": str(value),
            },
        )

    def get_parameters(self, run_id: int) -> list[dict]:
        return self._json(
            self._request(
                "GET",
                f"/api/runs/{run_id}/parameters",
            )
        )

    # Metric API

    def log_metric(
        self,
        run_id: int,
        name: str,
        value: float,
        step: int = 0,
    ) -> None:

        value = float(value)

        if not math.isfinite(value):
            raise ValueError(
                "Metric value must be finite"
            )

        if isinstance(step, bool):
            raise ValueError(
                "Metric step must be an integer"
            )

        try:
            step = operator.index(step)

        except TypeError as error:
            raise ValueError(
                "Metric step must be an integer"
            ) from error

        if step < 0:
            raise ValueError(
                "Metric step cannot be negative"
            )

        self._request(
            "POST",
            f"/api/runs/{run_id}/metrics",
            json={
                "name": name,
                "value": value,
                "step": step,
            },
        )

    def get_metrics(
        self,
        run_id: int,
        name: str | None = None,
    ) -> list[dict]:

        params = {}

        if name is not None:
            params["name"] = name

        return self._json(
            self._request(
                "GET",
                f"/api/runs/{run_id}/metrics",
                params=params,
            )
        )

    def get_latest_metrics(self, run_id: int) -> list[dict]:
        return self._json(
            self._request(
                "GET",
                f"/api/runs/{run_id}/metrics/latest",
            )
        )

    # Artifact API

    def log_artifact(
        self,
        run_id: int,
        path: str | Path,
    ) -> dict:

        file_path = Path(path)

        with file_path.open("rb") as file:
            response = self._request(
                "POST",
                f"/api/runs/{run_id}/artifacts",
                files={
                    "file": (
                        file_path.name,
                        file,
                        "application/octet-stream",
                    )
                },
            )

        return self._json(response)

    def get_artifacts(self, run_id: int) -> list[dict]:
        return self._json(
            self._request(
                "GET",
                f"/api/runs/{run_id}/artifacts",
            )
        )

    def download_artifact(
        self,
        run_id: int,
        artifact_id: str,
        destination: str | Path,
    ) -> Path:

        destination = Path(destination)
        created = False

        try:
            with self._request(
                "GET",
                f"/api/runs/{run_id}/artifacts/"
                f"{artifact_id}/download",
                stream=True,
            ) as response:

                with destination.open("xb") as file:
                    created = True

                    for chunk in response.iter_content(
                        chunk_size=1024 * 1024
                    ):
                        if chunk:
                            file.write(chunk)

        except BaseException as error:
            if created:
                try:
                    destination.unlink(missing_ok=True)
                except OSError as cleanup_error:
                    error.add_note(
                        f"Cannot remove incomplete download: "
                        f"{cleanup_error}"
                    )

            raise

        return destination

    # Comparison API

    def compare_runs(
        self,
        run_ids: list[int],
        metric: str | None = None,
        direction: str | None = None,
    ) -> dict:

        params = {
            "runIds": ",".join(map(str, run_ids))
        }

        if metric is not None:
            params["metric"] = metric

        if direction is not None:
            params["direction"] = direction

        return self._json(
            self._request(
                "GET",
                "/api/comparisons/runs",
                params=params,
            )
        )

    def compare_history(
        self,
        run_ids: list[int],
        metric: str,
    ) -> dict:

        return self._json(
            self._request(
                "GET",
                "/api/comparisons/history",
                params={
                    "runIds": ",".join(map(str, run_ids)),
                    "metric": metric,
                },
            )
        )