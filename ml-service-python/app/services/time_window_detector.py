from collections import defaultdict, deque
from dataclasses import dataclass
import math
import threading
import time
from typing import Deque, Dict, List, Tuple


@dataclass
class WindowEvaluation:
    latency_spike: bool
    error_rate_spike: bool
    baseline_status: str
    baseline_mean_ms: float
    window_event_count: int
    window_error_rate: float
    signals: List[str]


class SlidingWindowTracker:
    """Thread-safe per-service sliding window for latency baseline and error-rate spikes."""

    def __init__(self, window_seconds: int = 300, min_baseline_samples: int = 5):
        self.window_seconds = window_seconds
        self.min_baseline_samples = min_baseline_samples
        self._lock = threading.Lock()
        # Each entry: (timestamp, is_error, response_time_ms)
        self._events: Dict[str, Deque[Tuple[float, bool, int]]] = defaultdict(deque)

    def reset(self) -> None:
        with self._lock:
            self._events.clear()

    def evaluate_and_record(
        self,
        service_name: str,
        log_level: str,
        response_time_ms: int,
        now: float | None = None,
    ) -> WindowEvaluation:
        ts = now if now is not None else time.time()
        svc = (service_name or "unknown").strip().lower()
        level = (log_level or "INFO").strip().upper()
        is_error = level in ("ERROR", "CRITICAL")
        latency = max(0, int(response_time_ms or 0))

        with self._lock:
            dq = self._events[svc]
            cutoff = ts - self.window_seconds
            while dq and dq[0][0] < cutoff:
                dq.popleft()

            # Evaluate against historical window BEFORE recording current event
            hist_count = len(dq)
            signals: List[str] = []
            latency_spike = False
            error_rate_spike = False
            baseline_mean = 0.0

            if hist_count >= self.min_baseline_samples:
                baseline_status = "READY"
                latencies = [item[2] for item in dq]
                baseline_mean = sum(latencies) / len(latencies)
                variance = sum((x - baseline_mean) ** 2 for x in latencies) / len(latencies)
                std_dev = math.sqrt(variance)

                threshold = max(baseline_mean + 3.0 * std_dev, baseline_mean * 2.5, 1000.0)
                if latency > threshold:
                    latency_spike = True
                    signals.append(
                        f"Latency spike: {latency}ms vs baseline {round(baseline_mean, 1)}ms"
                    )
            else:
                baseline_status = f"WARMING_UP ({hist_count}/{self.min_baseline_samples})"

            # Record current event
            dq.append((ts, is_error, latency))
            total_count = len(dq)
            error_count = sum(1 for item in dq if item[1])
            error_rate = round(error_count / total_count, 4) if total_count > 0 else 0.0

            if total_count >= self.min_baseline_samples and is_error and error_rate >= 0.5:
                error_rate_spike = True
                signals.append(
                    f"Error-rate burst: {error_count}/{total_count} errors ({round(error_rate * 100, 1)}%) in {self.window_seconds}s window"
                )

            return WindowEvaluation(
                latency_spike=latency_spike,
                error_rate_spike=error_rate_spike,
                baseline_status=baseline_status,
                baseline_mean_ms=round(baseline_mean, 2),
                window_event_count=total_count,
                window_error_rate=error_rate,
                signals=signals,
            )


window_tracker = SlidingWindowTracker()