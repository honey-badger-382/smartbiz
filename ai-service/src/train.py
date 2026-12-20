"""Chronological training, model selection, baseline evaluation, and Joblib serialization."""

from __future__ import annotations

from datetime import datetime, timezone
import json
from pathlib import Path
from typing import Any, Dict, List, Optional, Tuple

import joblib
import numpy as np
import pandas as pd
from sklearn.base import BaseEstimator, RegressorMixin, clone
from sklearn.ensemble import (
    GradientBoostingRegressor,
    RandomForestClassifier,
    RandomForestRegressor,
)
from sklearn.impute import SimpleImputer
from sklearn.linear_model import HuberRegressor, Ridge
from sklearn.metrics import accuracy_score, mean_absolute_error, root_mean_squared_error
from sklearn.pipeline import Pipeline
from sklearn.preprocessing import StandardScaler

from .data_loader import SmartBizData, load_smartbiz_data
from .features import (
    DEMAND_FEATURE_COLS,
    MARKET_BUY_FEATURES,
    MARKET_SELL_FEATURES,
    build_daily_stock_panel,
    build_demand_feature_frame,
    build_market_price_feature_frame,
    build_monthly_product_panel,
)

MODEL_VERSION = "1.1.0"


class AnchoredResidualRegressor(BaseEstimator, RegressorMixin):
    """
    Wraps a scikit-learn regressor to learn residual adjustments over a domain anchor
    (e.g., rolling_mean_qty for demand or lag1_price for market prices).
    Predictions are clipped at 0.0 and handle scale differences cleanly on small panels.
    """

    def __init__(self, estimator: Any, anchor_col: str, feature_cols: List[str], max_abs_delta_ratio: float = 0.35):
        self.estimator = estimator
        self.anchor_col = anchor_col
        self.feature_cols = feature_cols
        self.max_abs_delta_ratio = max_abs_delta_ratio

    def fit(self, X: pd.DataFrame, y: np.ndarray) -> "AnchoredResidualRegressor":
        anchor = X[self.anchor_col].to_numpy(dtype=float)
        residual = np.asarray(y, dtype=float) - anchor
        self.fitted_estimator_ = clone(self.estimator)
        self.fitted_estimator_.fit(X[self.feature_cols], residual)
        return self

    def predict(self, X: pd.DataFrame) -> np.ndarray:
        anchor = X[self.anchor_col].to_numpy(dtype=float)
        delta = self.fitted_estimator_.predict(X[self.feature_cols])
        max_delta = np.maximum(np.abs(anchor) * self.max_abs_delta_ratio, 1.0)
        delta_clipped = np.clip(delta, -max_delta, max_delta)
        return np.clip(anchor + delta_clipped, 0.0, None)


def _eval_regression(y_true: np.ndarray, y_pred: np.ndarray) -> Tuple[float, float]:
    y_pred_clean = np.clip(np.asarray(y_pred, dtype=float), 0.0, None)
    mae = float(mean_absolute_error(y_true, y_pred_clean))
    rmse = float(root_mean_squared_error(y_true, y_pred_clean))
    return mae, rmse


def _demand_candidates() -> Dict[str, Any]:
    core_features = [
        "lag1_qty",
        "lag1_adj_qty",
        "rolling_mean_qty",
        "qty_momentum",
        "in_stock_rate",
        "effective_daily_rate",
    ]
    return {
        "AnchoredRidge": AnchoredResidualRegressor(
            estimator=Pipeline([
                ("imputer", SimpleImputer(strategy="median")),
                ("scaler", StandardScaler()),
                ("model", Ridge(alpha=120.0)),
            ]),
            anchor_col="rolling_mean_qty",
            feature_cols=core_features,
            max_abs_delta_ratio=0.20,
        ),
        "AnchoredHuber": AnchoredResidualRegressor(
            estimator=Pipeline([
                ("imputer", SimpleImputer(strategy="median")),
                ("scaler", StandardScaler()),
                ("model", HuberRegressor(alpha=40.0, max_iter=1000)),
            ]),
            anchor_col="rolling_mean_qty",
            feature_cols=core_features,
            max_abs_delta_ratio=0.20,
        ),
        "Ridge": Pipeline([
            ("imputer", SimpleImputer(strategy="median")),
            ("scaler", StandardScaler()),
            ("model", Ridge(alpha=10.0)),
        ]),
        "RandomForestRegressor": Pipeline([
            ("imputer", SimpleImputer(strategy="median")),
            ("model", RandomForestRegressor(
                n_estimators=200, max_depth=4, min_samples_leaf=2, random_state=42
            )),
        ]),
        "GradientBoostingRegressor": Pipeline([
            ("imputer", SimpleImputer(strategy="median")),
            ("model", GradientBoostingRegressor(
                n_estimators=100, max_depth=3, learning_rate=0.05, random_state=42
            )),
        ]),
    }


def _market_candidates(anchor_col: str, feature_cols: List[str]) -> Dict[str, Any]:
    return {
        "AnchoredRidge": AnchoredResidualRegressor(
            estimator=Pipeline([
                ("imputer", SimpleImputer(strategy="median")),
                ("scaler", StandardScaler()),
                ("model", Ridge(alpha=20.0)),
            ]),
            anchor_col=anchor_col,
            feature_cols=feature_cols,
            max_abs_delta_ratio=0.15,
        ),
        "AnchoredGradientBoosting": AnchoredResidualRegressor(
            estimator=Pipeline([
                ("imputer", SimpleImputer(strategy="median")),
                ("model", GradientBoostingRegressor(
                    n_estimators=80, max_depth=2, learning_rate=0.04, random_state=42
                )),
            ]),
            anchor_col=anchor_col,
            feature_cols=feature_cols,
            max_abs_delta_ratio=0.15,
        ),
        "Ridge": Pipeline([
            ("imputer", SimpleImputer(strategy="median")),
            ("scaler", StandardScaler()),
            ("model", Ridge(alpha=1.0)),
        ]),
        "GradientBoostingRegressor": Pipeline([
            ("imputer", SimpleImputer(strategy="median")),
            ("model", GradientBoostingRegressor(
                n_estimators=100, max_depth=3, learning_rate=0.06, random_state=42
            )),
        ]),
    }


def _train_regression_suite(
    df_sup: pd.DataFrame,
    feature_cols: List[str],
    target_col: str,
    naive_col: str,
    rolling_col: str,
    candidates: Dict[str, Any],
    task_name: str,
) -> Tuple[Optional[Any], str, List[Dict[str, Any]], float]:
    """Chronologically evaluate baselines + ML candidates, select best ML, and refit."""
    eval_rows: List[Dict[str, Any]] = []
    if df_sup.empty or len(df_sup) < 4:
        eval_rows.append({
            "Task": task_name,
            "Model": "InsufficientHistoryFallback",
            "Role": "Fallback",
            "Train_Rows": len(df_sup),
            "Val_Rows": 0,
            "Val_Month": "N/A",
            "MAE": np.nan,
            "RMSE": np.nan,
            "Selected": True,
        })
        return None, "InsufficientHistoryFallback", eval_rows, 0.25

    val_month = df_sup["Target_Month"].max()
    train_df = df_sup[df_sup["Target_Month"] < val_month]
    val_df = df_sup[df_sup["Target_Month"] == val_month]

    if train_df.empty:
        train_df = df_sup
        val_df = df_sup
        split_note = "In-sample (only 2 months total)"
    else:
        split_note = val_month.strftime("%Y-%m")

    X_train = train_df[feature_cols]
    y_train = train_df[target_col].to_numpy(dtype=float)
    X_val = val_df[feature_cols]
    y_val = val_df[target_col].to_numpy(dtype=float)

    naive_pred = val_df[naive_col].to_numpy(dtype=float)
    n_mae, n_rmse = _eval_regression(y_val, naive_pred)
    eval_rows.append({
        "Task": task_name,
        "Model": f"Baseline_Naive ({naive_col})",
        "Role": "Baseline",
        "Train_Rows": len(train_df),
        "Val_Rows": len(val_df),
        "Val_Month": split_note,
        "MAE": round(n_mae, 4),
        "RMSE": round(n_rmse, 4),
        "Selected": False,
    })

    roll_pred = val_df[rolling_col].to_numpy(dtype=float)
    r_mae, r_rmse = _eval_regression(y_val, roll_pred)
    eval_rows.append({
        "Task": task_name,
        "Model": f"Baseline_RollingMean ({rolling_col})",
        "Role": "Baseline",
        "Train_Rows": len(train_df),
        "Val_Rows": len(val_df),
        "Val_Month": split_note,
        "MAE": round(r_mae, 4),
        "RMSE": round(r_rmse, 4),
        "Selected": False,
    })

    best_name = None
    best_mae = float("inf")
    best_rmse = float("inf")
    best_rel_err = 0.20

    for name, pipe in candidates.items():
        est = clone(pipe)
        est.fit(X_train, y_train)
        preds = np.clip(est.predict(X_val), 0.0, None)
        mae, rmse = _eval_regression(y_val, preds)
        eval_rows.append({
            "Task": task_name,
            "Model": name,
            "Role": "ML Candidate",
            "Train_Rows": len(train_df),
            "Val_Rows": len(val_df),
            "Val_Month": split_note,
            "MAE": round(mae, 4),
            "RMSE": round(rmse, 4),
            "Selected": False,
        })
        if (mae < best_mae) or (np.isclose(mae, best_mae) and rmse < best_rmse):
            best_mae = mae
            best_rmse = rmse
            best_name = name
            denom = np.maximum(y_val, 1.0)
            best_rel_err = float(np.clip(np.median(np.abs(y_val - preds) / denom), 0.08, 0.45))

    assert best_name is not None
    for row in eval_rows:
        if row["Task"] == task_name and row["Model"] == best_name:
            row["Selected"] = True

    final_pipe = clone(candidates[best_name])
    final_pipe.fit(df_sup[feature_cols], df_sup[target_col].to_numpy(dtype=float))
    return final_pipe, best_name, eval_rows, best_rel_err


def assign_performance_tier(monthly_panel: pd.DataFrame) -> pd.DataFrame:
    """Transparent SRS sales-rate & trend tier assignment per product."""
    if monthly_panel.empty:
        return pd.DataFrame()

    rows = []
    for (pid, pname), grp in monthly_panel.groupby(["Product_ID", "Product_Name"]):
        grp = grp.sort_values("Month")
        recent = grp.tail(3)
        adj_vals = recent["Stockout_Adjusted_Demand"].astype(float).tolist()
        raw_vals = recent["Quantity_Sold"].astype(float).tolist()
        avg_adj = float(np.mean(adj_vals)) if adj_vals else 0.0
        avg_raw = float(np.mean(raw_vals)) if raw_vals else 0.0
        trend = float(adj_vals[-1] - adj_vals[0]) if len(adj_vals) >= 2 else 0.0
        total_sold = float(grp["Quantity_Sold"].sum())
        stockout_days = int(grp["Stockout_Days"].sum())
        in_stock_rate = float(grp["In_Stock_Rate"].mean())
        rows.append({
            "Product_ID": pid,
            "Product_Name": pname,
            "Observed_Months": len(grp),
            "Recent_Monthly_Average": round(avg_raw, 2),
            "Stockout_Adjusted_Average": round(avg_adj, 2),
            "Recent_Trend_Change": round(trend, 2),
            "Total_Sold": total_sold,
            "Total_Stockout_Days": stockout_days,
            "Avg_In_Stock_Rate": round(in_stock_rate, 3),
            "lag1_adj_qty": float(recent["Stockout_Adjusted_Demand"].iloc[-1]),
            "rolling_mean_qty": avg_raw,
            "qty_momentum": trend,
            "in_stock_rate": float(recent["In_Stock_Rate"].iloc[-1]),
            "effective_daily_rate": float(recent["Effective_Daily_Rate"].iloc[-1]),
            "margin_pct": float(recent["Margin_Pct"].iloc[-1]),
            "months_active": int(grp["Months_Active_So_Far"].iloc[-1]),
        })

    perf = pd.DataFrame(rows)
    positive_avgs = perf.loc[perf["Stockout_Adjusted_Average"] > 0, "Stockout_Adjusted_Average"]
    median_pos = float(positive_avgs.median()) if not positive_avgs.empty else 0.0

    tiers: List[str] = []
    for _, r in perf.iterrows():
        avg = r["Stockout_Adjusted_Average"]
        if avg <= 0:
            tiers.append("Very low")
        elif median_pos > 0 and avg >= median_pos * 1.5:
            tiers.append("High")
        elif median_pos > 0 and avg < median_pos * 0.5:
            tiers.append("Low")
        else:
            tiers.append("Medium")
    perf["Rule_Tier"] = tiers
    return perf


def train_all_models(
    data_dir: Path | str,
    models_dir: Path | str,
) -> Dict[str, Any]:
    """Train all SmartBiz ML models, evaluate against baselines, and save Joblib artifacts."""
    data: SmartBizData = load_smartbiz_data(data_dir)
    models_path = Path(models_dir)
    models_path.mkdir(parents=True, exist_ok=True)

    daily_panel = build_daily_stock_panel(data)
    monthly_panel = build_monthly_product_panel(data, daily_panel)
    demand_feat_df = build_demand_feature_frame(monthly_panel)

    eval_report: List[Dict[str, Any]] = []

    # 1) Demand forecasting model
    demand_sup = demand_feat_df.dropna(subset=["Target_Next_Month_Qty"]).copy()
    demand_model, demand_model_name, demand_eval, demand_rel_err = _train_regression_suite(
        df_sup=demand_sup,
        feature_cols=DEMAND_FEATURE_COLS,
        target_col="Target_Next_Month_Qty",
        naive_col="lag1_qty",
        rolling_col="rolling_mean_qty",
        candidates=_demand_candidates(),
        task_name="Monthly_Demand_Forecast",
    )
    eval_report.extend(demand_eval)

    # 2) Product performance tier classifier
    perf_df = assign_performance_tier(monthly_panel)
    perf_clf_features = [
        "lag1_adj_qty",
        "rolling_mean_qty",
        "qty_momentum",
        "in_stock_rate",
        "effective_daily_rate",
        "margin_pct",
        "months_active",
    ]
    perf_model = None
    perf_classes: List[str] = []
    if not perf_df.empty and perf_df["Rule_Tier"].nunique() >= 2 and len(perf_df) >= 8:
        perf_model = Pipeline([
            ("imputer", SimpleImputer(strategy="median")),
            ("model", RandomForestClassifier(
                n_estimators=150, max_depth=4, class_weight="balanced", random_state=42
            )),
        ])
        perf_model.fit(perf_df[perf_clf_features], perf_df["Rule_Tier"])
        perf_classes = list(perf_model.classes_)
        perf_acc = float(accuracy_score(perf_df["Rule_Tier"], perf_model.predict(perf_df[perf_clf_features])))
        eval_report.append({
            "Task": "Product_Performance_Tier",
            "Model": "RandomForestClassifier",
            "Role": "Classifier",
            "Train_Rows": len(perf_df),
            "Val_Rows": len(perf_df),
            "Val_Month": "Fit-check",
            "MAE": round(1.0 - perf_acc, 4),
            "RMSE": np.nan,
            "Selected": True,
        })

    # 3) Separate Admin Market Price Models (buying and selling)
    market_buy_model = None
    market_sell_model = None
    market_buy_name = "Unavailable"
    market_sell_name = "Unavailable"
    if data.market is not None and not data.market.empty:
        m_feat_df = build_market_price_feature_frame(data.market)
        m_sup = m_feat_df.dropna(subset=["Target_Next_MBuy", "Target_Next_MSell"]).copy()
        market_buy_model, market_buy_name, m_buy_eval, _ = _train_regression_suite(
            df_sup=m_sup,
            feature_cols=MARKET_BUY_FEATURES,
            target_col="Target_Next_MBuy",
            naive_col="lag1_mbuy",
            rolling_col="rolling_mbuy",
            candidates=_market_candidates("lag1_mbuy", MARKET_BUY_FEATURES),
            task_name="Market_Buying_Price_Forecast",
        )
        market_sell_model, market_sell_name, m_sell_eval, _ = _train_regression_suite(
            df_sup=m_sup,
            feature_cols=MARKET_SELL_FEATURES,
            target_col="Target_Next_MSell",
            naive_col="lag1_msell",
            rolling_col="rolling_msell",
            candidates=_market_candidates("lag1_msell", MARKET_SELL_FEATURES),
            task_name="Market_Selling_Price_Forecast",
        )
        eval_report.extend(m_buy_eval)
        eval_report.extend(m_sell_eval)

    # 4) Expense Trend Model (monthly shop operating expenses)
    expense_model = None
    expense_model_name = "Unavailable"
    if data.expenses is not None and not data.expenses.empty:
        m_exp = (
            data.expenses.groupby("Month", as_index=False)["Amount"]
            .sum()
            .sort_values("Month")
            .reset_index(drop=True)
        )
        if len(m_exp) >= 3:
            m_exp["t_idx"] = np.arange(len(m_exp), dtype=float)
            expense_model = Pipeline([
                ("scaler", StandardScaler()),
                ("model", Ridge(alpha=1.0)),
            ])
            expense_model.fit(m_exp[["t_idx"]], m_exp["Amount"].to_numpy(dtype=float))
            expense_model_name = "Ridge_Expense_Trend"
        else:
            expense_model_name = "RollingMean_Fallback"

    trained_at = datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")
    bundle = {
        "model_version": MODEL_VERSION,
        "trained_at_utc": trained_at,
        "training_data_end_date": data.max_observed_date.strftime("%Y-%m-%d"),
        "demand_model": demand_model,
        "demand_model_name": demand_model_name,
        "demand_features": DEMAND_FEATURE_COLS,
        "demand_rel_uncertainty": demand_rel_err,
        "perf_model": perf_model,
        "perf_features": perf_clf_features,
        "perf_classes": perf_classes,
        "market_buy_model": market_buy_model,
        "market_buy_model_name": market_buy_name,
        "market_buy_features": MARKET_BUY_FEATURES,
        "market_sell_model": market_sell_model,
        "market_sell_model_name": market_sell_name,
        "market_sell_features": MARKET_SELL_FEATURES,
        "expense_model": expense_model,
        "expense_model_name": expense_model_name,
        "evaluation_report": eval_report,
    }

    joblib_path = models_path / "smartbiz_models.joblib"
    joblib.dump(bundle, joblib_path)

    meta = {
        "model_version": MODEL_VERSION,
        "trained_at_utc": trained_at,
        "training_data_end_date": data.max_observed_date.strftime("%Y-%m-%d"),
        "selected_models": {
            "demand": demand_model_name,
            "performance": "RandomForestClassifier" if perf_model is not None else "RuleFallback",
            "market_buying_price": market_buy_name,
            "market_selling_price": market_sell_name,
            "operating_expenses": expense_model_name,
        },
        "evaluation_report": eval_report,
        "data_warnings": data.warnings,
    }
    (models_path / "model_metadata.json").write_text(
        json.dumps(meta, indent=2, default=str), encoding="utf-8"
    )
    return bundle
