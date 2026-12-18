from __future__ import annotations

from pathlib import Path
from typing import Any, TYPE_CHECKING

if TYPE_CHECKING:
    from .client import MLTracker


class Run:

    TERMINAL_STATUSES = {
        "FINISHED",
        "FAILED",
        "CANCELLED",
    }

    def __init__(
        self,
        client: MLTracker,
        run_id: int,
        name: str,
        status: str = "RUNNING",
    ):
        self.client = client

        self.id = run_id
        self.name = name
        self.status = status

    def __enter__(self) -> Run:
        self._ensure_running()
        return self

    def __exit__(
        self,
        exc_type,
        exc_value,
        traceback,
    ) -> bool:

        if self.status in self.TERMINAL_STATUSES:
            return False

        if exc_type is None:
            self.finish("FINISHED")
            return False

        if issubclass(exc_type, KeyboardInterrupt):
            status = "CANCELLED"

        else:
            status = "FAILED"

        try:
            self.finish(status)

        except Exception as status_error:
            if exc_value is not None:
                exc_value.add_note(
                    f"ML Tracker could not update run status: "
                    f"{status_error}"
                )

        return False

    def _ensure_running(self) -> None:
        if self.status != "RUNNING":
            raise RuntimeError(
                f"Run {self.id} is not running"
            )

    def log_param(
        self,
        name: str,
        value: Any,
    ) -> None:

        self._ensure_running()

        self.client.log_param(
            self.id,
            name,
            value,
        )

    def log_params(
        self,
        parameters: dict[str, Any],
    ) -> None:

        self._ensure_running()

        for name, value in parameters.items():
            self.log_param(name, value)

    def log_metric(
        self,
        name: str,
        value: float,
        step: int = 0,
    ) -> None:

        self._ensure_running()

        self.client.log_metric(
            self.id,
            name,
            value,
            step,
        )

    def log_metrics(
        self,
        metrics: dict[str, float],
        step: int = 0,
    ) -> None:

        self._ensure_running()

        for name, value in metrics.items():
            self.log_metric(name, value, step)

    def log_artifact(
        self,
        path: str | Path,
    ) -> dict:

        self._ensure_running()

        return self.client.log_artifact(
            self.id,
            path,
        )

    def finish(
        self,
        status: str = "FINISHED",
    ) -> None:

        if status not in self.TERMINAL_STATUSES:
            raise ValueError(
                f"Invalid terminal status: {status}"
            )

        if self.status == status:
            return

        self._ensure_running()

        self.client.update_run_status(
            self.id,
            status,
        )

        self.status = status