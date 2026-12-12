import numpy as np
import pandas as pd

SEVERITY_MAP = {
    "INFO": 1.0,
    "WARN": 2.0,
    "ERROR": 3.0,
    "CRITICAL": 4.0,
}

DANGER_KEYWORDS = (
    "exception",
    "error",
    "timeout",
    "failed",
    "exhausted",
    "critical",
    "fatal",
    "outofmemory",
    "unreachable",
)


def extract_features(log_level: str, message: str, response_time_ms: int) -> list[float]:
    level_clean = (log_level or "INFO").strip().upper()
    severity_score = SEVERITY_MAP.get(level_clean, 1.0)

    msg_clean = (message or "").strip()
    message_length = float(len(msg_clean))

    msg_lower = msg_clean.lower()
    error_keyword_count = float(sum(1 for kw in DANGER_KEYWORDS if kw in msg_lower))

    resp_time = float(max(0, response_time_ms or 0))
    return [severity_score, resp_time, message_length, error_keyword_count]


def extract_feature_matrix(df: pd.DataFrame) -> np.ndarray:
    rows = [
        extract_features(row["log_level"], row["message"], row["response_time_ms"])
        for _, row in df.iterrows()
    ]
    return np.array(rows, dtype=np.float64)