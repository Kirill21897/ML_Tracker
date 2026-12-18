import json

from unittest.mock import Mock

import pytest
import requests

from mltracker import MLTracker, MLTrackerError


def make_response(
    status_code: int = 200,
    payload=None,
    content: bytes | None = None,
):
    response = requests.Response()

    response.status_code = status_code
    response.reason = "Test response"

    if content is not None:
        response._content = content

    elif payload is not None:
        response._content = json.dumps(payload).encode("utf-8")

    else:
        response._content = b""

    response._content_consumed = True

    return response


def csrf_response():
    return make_response(
        200,
        {
            "token": "test-csrf-token",
            "headerName": "X-CSRF-TOKEN",
        },
    )


def run_response():
    return make_response(
        201,
        {
            "id": 10,
            "name": "Test Run",
            "status": "RUNNING",
        },
    )


@pytest.fixture
def client(monkeypatch):
    with MLTracker(
        base_url="http://localhost:8080",
        username="test_user",
        password="test_password",
    ) as tracker:

        request_mock = Mock()

        monkeypatch.setattr(
            tracker._session,
            "request",
            request_mock,
        )

        yield tracker, request_mock


def test_get_current_user(client):
    tracker, request_mock = client

    request_mock.return_value = make_response(
        200,
        {
            "id": 1,
            "username": "test_user",
        },
    )

    result = tracker.me()

    assert result["username"] == "test_user"
    assert request_mock.call_count == 1

    assert request_mock.call_args.kwargs["method"] == "GET"


def test_create_experiment_with_csrf(client):
    tracker, request_mock = client

    request_mock.side_effect = [
        csrf_response(),
        make_response(
            201,
            {
                "id": 1,
                "name": "Test Experiment",
            },
        ),
    ]

    experiment = tracker.create_experiment(
        "Test Experiment"
    )

    assert experiment["id"] == 1
    assert request_mock.call_count == 2

    post_request = request_mock.call_args.kwargs

    assert post_request["headers"]["X-CSRF-TOKEN"] == (
        "test-csrf-token"
    )


def test_reuse_csrf_token(client):
    tracker, request_mock = client

    request_mock.side_effect = [
        csrf_response(),
        make_response(204),
        make_response(204),
    ]

    tracker.log_param(1, "depth", 6)
    tracker.log_metric(1, "f1", 0.89, 0)

    assert request_mock.call_count == 3

    parameter_request = request_mock.call_args_list[1].kwargs

    assert parameter_request["json"] == {
        "name": "depth",
        "value": "6",
    }


def test_run_finishes_successfully(client):
    tracker, request_mock = client

    request_mock.side_effect = [
        csrf_response(),
        run_response(),
        make_response(204),
    ]

    with tracker.start_run(1, "Test Run") as run:
        assert run.status == "RUNNING"

    assert run.status == "FINISHED"

    assert request_mock.call_args.kwargs["json"] == {
        "status": "FINISHED"
    }


def test_run_fails_on_exception(client):
    tracker, request_mock = client

    request_mock.side_effect = [
        csrf_response(),
        run_response(),
        make_response(204),
    ]

    with pytest.raises(ValueError):

        with tracker.start_run(1, "Test Run") as run:
            raise ValueError("Training failed")

    assert run.status == "FAILED"

    assert request_mock.call_args.kwargs["json"] == {
        "status": "FAILED"
    }


def test_run_cancelled_on_keyboard_interrupt(client):
    tracker, request_mock = client

    request_mock.side_effect = [
        csrf_response(),
        run_response(),
        make_response(204),
    ]

    with pytest.raises(KeyboardInterrupt):

        with tracker.start_run(1, "Test Run") as run:
            raise KeyboardInterrupt()

    assert run.status == "CANCELLED"

    assert request_mock.call_args.kwargs["json"] == {
        "status": "CANCELLED"
    }


def test_log_metric(client):
    tracker, request_mock = client

    request_mock.side_effect = [
        csrf_response(),
        make_response(204),
    ]

    tracker.log_metric(
        run_id=10,
        name="accuracy",
        value=0.94,
        step=100,
    )

    assert request_mock.call_args.kwargs["json"] == {
        "name": "accuracy",
        "value": 0.94,
        "step": 100,
    }


@pytest.mark.parametrize(
    "value,step",
    [
        (float("nan"), 0),
        (float("inf"), 0),
        (0.9, -1),
        (0.9, 1.5),
    ],
)
def test_reject_invalid_metric(client, value, step):
    tracker, request_mock = client

    with pytest.raises(ValueError):
        tracker.log_metric(1, "f1", value, step)

    request_mock.assert_not_called()


def test_upload_artifact(client, tmp_path):
    tracker, request_mock = client

    path = tmp_path / "model.txt"
    path.write_text("test model", encoding="utf-8")

    request_mock.side_effect = [
        csrf_response(),
        make_response(
            201,
            {
                "id": "test-artifact-id",
                "fileName": "model.txt",
            },
        ),
    ]

    artifact = tracker.log_artifact(10, path)

    assert artifact["fileName"] == "model.txt"

    files = request_mock.call_args.kwargs["files"]

    assert files["file"][0] == "model.txt"


def test_download_artifact(client, tmp_path):
    tracker, request_mock = client

    request_mock.return_value = make_response(
        200,
        content=b"test artifact content",
    )

    destination = tmp_path / "downloaded.txt"

    result = tracker.download_artifact(
        10,
        "test-artifact-id",
        destination,
    )

    assert result == destination
    assert destination.read_bytes() == b"test artifact content"


def test_compare_runs(client):
    tracker, request_mock = client

    request_mock.return_value = make_response(
        200,
        {
            "ranking": {
                "metric": "f1",
                "bestValue": 0.89,
                "bestRunIds": [1],
            }
        },
    )

    result = tracker.compare_runs(
        run_ids=[1, 2],
        metric="f1",
        direction="MAXIMIZE",
    )

    assert result["ranking"]["bestValue"] == 0.89

    assert request_mock.call_args.kwargs["params"] == {
        "runIds": "1,2",
        "metric": "f1",
        "direction": "MAXIMIZE",
    }


def test_http_error(client):
    tracker, request_mock = client

    request_mock.return_value = make_response(
        404,
        {"error": "Resource not found"},
    )

    with pytest.raises(MLTrackerError) as error:
        tracker.get_run(999)

    assert error.value.status_code == 404


def test_connection_error(client):
    tracker, request_mock = client

    request_mock.side_effect = requests.Timeout(
        "Request timed out"
    )

    with pytest.raises(MLTrackerError):
        tracker.me()

    assert request_mock.call_count == 1