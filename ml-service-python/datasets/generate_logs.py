import numpy as np
import pandas as pd
from pathlib import Path


def generate_synthetic_logs(n_samples: int = 1000, seed: int = 42) -> pd.DataFrame:
    rng = np.random.default_rng(seed)

    services = ["auth-service", "payment-service", "order-service", "notification-service"]
    normal_messages = [
        "Request processed successfully",
        "User session verified",
        "Cache hit for user profile",
        "Health check passed",
        "Order status fetched from database",
        "Token refreshed cleanly",
    ]
    warn_messages = [
        "Slow response from downstream API, retry attempted",
        "Cache miss, falling back to database query",
        "Response delayed slightly above 500ms threshold",
    ]
    anomaly_messages = [
        "NullPointerException in PaymentProcessor.chargeCard(): gatewayToken is null",
        "Database connection pool exhausted: HikariPool-1 timeout after 30000ms",
        "OutOfMemoryError: Java heap space exhausted during batch job",
        "CRITICAL: Payment gateway unreachable, transaction failed with timeout",
        "FATAL: Unhandled exception in OrderController, circuit breaker opened",
    ]

    rows = []
    for _ in range(n_samples):
        is_anomaly = rng.random() < 0.08  # ~8% anomalies
        service = rng.choice(services)

        if not is_anomaly:
            level = "WARN" if rng.random() < 0.15 else "INFO"
            if level == "INFO":
                msg = str(rng.choice(normal_messages))
                resp_time = int(rng.integers(15, 350))
            else:
                msg = str(rng.choice(warn_messages))
                resp_time = int(rng.integers(350, 950))
            label = 0
        else:
            level = "CRITICAL" if rng.random() < 0.45 else "ERROR"
            msg = str(rng.choice(anomaly_messages))
            resp_time = int(rng.integers(2500, 30000))
            label = 1

        rows.append({
            "service_name": service,
            "log_level": level,
            "message": msg,
            "response_time_ms": resp_time,
            "label": label,
        })

    return pd.DataFrame(rows)


if __name__ == "__main__":
    output_path = Path(__file__).resolve().parent / "synthetic_logs.csv"
    df = generate_synthetic_logs(n_samples=1000, seed=42)
    df.to_csv(output_path, index=False)

    print(f"Generated {len(df)} logs -> {output_path}")
    print("Label counts (0 = Normal, 1 = Anomaly):")
    print(df["label"].value_counts().to_dict())