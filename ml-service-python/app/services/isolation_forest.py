import math
import numpy as np


def _c_factor(n: int) -> float:
    """Average path length of unsuccessful search in a Binary Search Tree."""
    if n <= 1:
        return 0.0
    if n == 2:
        return 1.0
    euler_gamma = 0.5772156649
    return 2.0 * (math.log(n - 1) + euler_gamma) - (2.0 * (n - 1) / n)


class _IsolationTreeNode:
    def __init__(self, split_feature=None, split_value=None, left=None, right=None, size=0):
        self.split_feature = split_feature
        self.split_value = split_value
        self.left = left
        self.right = right
        self.size = size

    def is_leaf(self) -> bool:
        return self.left is None and self.right is None


class IsolationForestModel:
    def __init__(self, n_estimators: int = 100, max_samples: int = 256, contamination: float = 0.08, seed: int = 42):
        self.n_estimators = n_estimators
        self.max_samples = max_samples
        self.contamination = contamination
        self.seed = seed
        self.trees: list[_IsolationTreeNode] = []
        self.sample_size_: int = 0
        self.threshold_: float = 0.5
        self.model_version: str = "isolation-forest-v1"

    def fit(self, X: np.ndarray):
        rng = np.random.default_rng(self.seed)
        n_rows = X.shape[0]
        self.sample_size_ = min(self.max_samples, n_rows)
        height_limit = math.ceil(math.log2(max(2, self.sample_size_)))

        self.trees = []
        for _ in range(self.n_estimators):
            sample_idx = rng.choice(n_rows, size=self.sample_size_, replace=False)
            X_sub = X[sample_idx]
            tree = self._build_tree(X_sub, depth=0, height_limit=height_limit, rng=rng)
            self.trees.append(tree)

        # Compute raw anomaly scores on training data to set contamination threshold
        raw_scores = self.raw_anomaly_scores(X)
        self.threshold_ = float(np.quantile(raw_scores, 1.0 - self.contamination))
        return self

    def _build_tree(self, X: np.ndarray, depth: int, height_limit: int, rng) -> _IsolationTreeNode:
        n_rows, n_cols = X.shape
        if depth >= height_limit or n_rows <= 1:
            return _IsolationTreeNode(size=n_rows)

        # Pick a feature that has non-constant values
        valid_features = [col for col in range(n_cols) if X[:, col].min() < X[:, col].max()]
        if not valid_features:
            return _IsolationTreeNode(size=n_rows)

        feature = int(rng.choice(valid_features))
        col_min = float(X[:, feature].min())
        col_max = float(X[:, feature].max())
        split_val = float(rng.uniform(col_min, col_max))

        left_mask = X[:, feature] < split_val
        right_mask = ~left_mask

        left_node = self._build_tree(X[left_mask], depth + 1, height_limit, rng)
        right_node = self._build_tree(X[right_mask], depth + 1, height_limit, rng)
        return _IsolationTreeNode(
            split_feature=feature,
            split_value=split_val,
            left=left_node,
            right=right_node,
            size=n_rows,
        )

    def _path_length(self, x: np.ndarray, node: _IsolationTreeNode, depth: int) -> float:
        if node.is_leaf():
            return depth + _c_factor(node.size)
        if x[node.split_feature] < node.split_value:
            return self._path_length(x, node.left, depth + 1)
        return self._path_length(x, node.right, depth + 1)

    def raw_anomaly_scores(self, X: np.ndarray) -> np.ndarray:
        c_n = _c_factor(self.sample_size_)
        scores = []
        for row in X:
            avg_depth = sum(self._path_length(row, tree, 0) for tree in self.trees) / len(self.trees)
            raw_score = 2.0 ** (-avg_depth / c_n) if c_n > 0 else 0.5
            scores.append(raw_score)
        return np.array(scores, dtype=np.float64)

    def decision_function(self, X: np.ndarray) -> np.ndarray:
        # Negative = anomaly, Positive/Zero = normal (matching standard convention)
        raw_scores = self.raw_anomaly_scores(X)
        return np.round(self.threshold_ - raw_scores, 4)

    def predict(self, X: np.ndarray) -> np.ndarray:
        # 1 = anomaly, 0 = normal
        scores = self.decision_function(X)
        return (scores < 0).astype(int)