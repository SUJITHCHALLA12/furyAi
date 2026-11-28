"""Design-only Python mirror of Fury's Android action contract."""

import json
from typing import Any, Final, Mapping

ALLOWED_ACTIONS: Final = frozenset(
    {
        "launch",
        "tap",
        "type",
        "swipe",
        "back",
        "home",
        "long_press",
        "double_tap",
        "wait",
        "takeover",
        "finish",
    }
)

_COORDINATES: Final = ("x", "y", "x2", "y2")
_FIELDS: Final = frozenset(
    {"action", "x", "y", "x2", "y2", "text", "package", "label", "reason", "seconds", "needs_confirm"}
)


def parse_action_json(raw: str) -> dict[str, Any]:
    """Parse one JSON action object and apply the Android coordinate bounds."""
    value = json.loads(raw)
    if not isinstance(value, Mapping):
        raise ValueError("action must be a JSON object")
    if any(name not in _FIELDS for name in value):
        raise ValueError("unsupported action field")

    action = value.get("action")
    if not isinstance(action, str) or action not in ALLOWED_ACTIONS:
        raise ValueError("unsupported action")

    result = dict(value)
    for name in _COORDINATES:
        coordinate = result.get(name)
        if coordinate is not None:
            if isinstance(coordinate, bool) or not isinstance(coordinate, (int, float)):
                raise ValueError(f"{name} must be numeric")
            result[name] = min(1000.0, max(0.0, float(coordinate)))

    for name in ("text", "package", "label", "reason"):
        if name in result and result[name] is not None and not isinstance(result[name], str):
            raise ValueError(f"{name} must be a string")
    if action == "launch" and not str(result.get("package", "")).strip():
        raise ValueError("launch requires package")
    if action == "tap" and not (
        (result.get("x") is not None and result.get("y") is not None)
        or result.get("label")
    ):
        raise ValueError("tap requires coordinates or label")
    if action == "type" and (
        not isinstance(result.get("text"), str) or result.get("text") == ""
    ):
        raise ValueError("type requires text")
    if action == "swipe" and any(result.get(name) is None for name in _COORDINATES):
        raise ValueError("swipe requires start and end coordinates")
    if action in {"long_press", "double_tap"} and any(
        result.get(name) is None for name in ("x", "y")
    ):
        raise ValueError("gesture requires coordinates")
    seconds = result.get("seconds")
    if seconds is not None:
        if isinstance(seconds, bool) or not isinstance(seconds, (int, float)):
            raise ValueError("seconds must be numeric")
        result["seconds"] = min(30.0, max(0.1, float(seconds)))
    if "needs_confirm" in result and not isinstance(result["needs_confirm"], bool):
        raise ValueError("needs_confirm must be a boolean")
    return result
