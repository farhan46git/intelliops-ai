from pathlib import Path
import joblib
import numpy as np
import pandas as pd

from app.services.feature_extractor import extract_feature_matrix
from app.services.isolation_forest import IsolationForestModel


def evaluate_predictions(y_true: np.ndarray, y_pred: np.ndarray) -> dict:
    tp = int(np.sum((y_true == 1) & (y_pred == 1)))
    fp = int(np.sum((y_true == 0) & (y_pred == 1)))
    tn = int(np.sum((y_true == 0) & (y_pred == 0)))
    fn = int(np.sum((y_true == 1) & (y_pred == 0)))

    precision = tp / (tp + fp) if (tp + fp) > 0 else 0.0
    recall = tp / (tp + fn) if (tp + fn) > 0 else 0.0
    f1 = (2 * precision * recall) / (precision + recall) if (precision + recall) > 0 else 0.0

    return {
        "TP": tp,
        "FP": fp,
        "TN": tn,
        "FN": fn,
        "precision": round(precision, 4),
        "recall": round(recall, 4),
        "f1_score": round(f1, 4),
    }


def main():
    base_dir = Path(__file__).resolve().parent
    csv_path = base_dir / "datasets" / "synthetic_logs.csv"
    model_path = base_dir / "app" / "models" / "isolation_forest.joblib"

    df = pd.read_csv(csv_path)
    X = extract_feature_matrix(df)
    y = df["label"].to_numpy(dtype=int)

    # 80% Train / 20% Unseen Test split
    rng = np.random.default_rng(42)
    indices = rng.permutation(len(df))
    split_idx = int(0.8 * len(df))
    train_idx, test_idx = indices[:split_idx], indices[split_idx:]

    X_train = X[train_idx]
    X_test, y_test = X[test_idx], y[test_idx]

    # Unsupervised training (no labels passed to fit!)
    model = IsolationForestModel(n_estimators=100, max_samples=256, contamination=0.08, seed=42)
    model.fit(X_train)

    y_pred = model.predict(X_test)
    metrics = evaluate_predictions(y_test, y_pred)

    model_path.parent.mkdir(parents=True, exist_ok=True)
    joblib.dump(model, model_path)

    print("Training complete! Model saved to:", model_path)
    print("Evaluation on 200 unseen test logs:")
    print(f"  TP={metrics['TP']}, FP={metrics['FP']}, TN={metrics['TN']}, FN={metrics['FN']}")
    print(f"  Precision : {metrics['precision']}")
    print(f"  Recall    : {metrics['recall']}")
    print(f"  F1-Score  : {metrics['f1_score']}")


if __name__ == "__main__":
    main()