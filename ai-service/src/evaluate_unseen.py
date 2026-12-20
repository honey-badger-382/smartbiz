"""Evaluate the already-trained Joblib model bundle on an unseen 3-month dataset (no retraining)."""

from __future__ import annotations

from pathlib import Path
from typing import Any, Dict, List

import joblib
import numpy as np
import pandas as pd
from sklearn.metrics import mean_absolute_error, root_mean_squared_error

from .data_loader import load_smartbiz_data
from .features import (
    build_daily_stock_panel,
    build_demand_feature_frame,
    build_market_price_feature_frame,
    build_monthly_product_panel,
)
from .predict import predict_all


def _metrics(y_true: np.ndarray, y_pred: np.ndarray) -> tuple[float, float]:
    y_p = np.clip(np.asarray(y_pred, dtype=float), 0.0, None)
    return float(mean_absolute_error(y_true, y_p)), float(root_mean_squared_error(y_true, y_p))


def evaluate_on_unseen_dataset(
    test_data_dir: Path | str,
    models_dir: Path | str,
    test_results_dir: Path | str,
) -> Dict[str, Any]:
    bundle_path = Path(models_dir) / "smartbiz_models.joblib"
    if not bundle_path.exists():
        raise FileNotFoundError(f"Trained bundle not found at {bundle_path}")

    bundle = joblib.load(bundle_path)
    data = load_smartbiz_data(test_data_dir)
    daily_panel = build_daily_stock_panel(data)
    monthly_panel = build_monthly_product_panel(data, daily_panel)
    demand_feat = build_demand_feature_frame(monthly_panel)
    demand_eval_rows = demand_feat.dropna(subset=["Target_Next_Month_Qty"]).copy()

    rows: List[Dict[str, Any]] = []

    # 1) Out-of-sample Demand evaluation on unseen Apr-Jun transitions
    d_model = bundle.get("demand_model")
    d_feats = bundle.get("demand_features", [])
    if d_model is not None and not demand_eval_rows.empty:
        y_true = demand_eval_rows["Target_Next_Month_Qty"].to_numpy(dtype=float)
        # Apply the same zero-sales guard for items with 0 history up to feature month
        raw_ml = np.clip(d_model.predict(demand_eval_rows[d_feats]), 0.0, None)
        zero_guard = (demand_eval_rows["rolling_mean_qty"].to_numpy(dtype=float) <= 0.0)
        y_ml = np.where(zero_guard, 0.0, raw_ml)

        for label, pred in [
            (f"Trained ML ({bundle.get('demand_model_name')})", y_ml),
            ("Baseline_Naive (lag1_qty)", demand_eval_rows["lag1_qty"].to_numpy(dtype=float)),
            ("Baseline_RollingMean (rolling_mean_qty)", demand_eval_rows["rolling_mean_qty"].to_numpy(dtype=float)),
        ]:
            mae, rmse = _metrics(y_true, pred)
            rows.append({
                "Task": "Unseen_Monthly_Demand",
                "Model": label,
                "Rows_Evaluated": len(demand_eval_rows),
                "Period": f"{demand_eval_rows['Target_Month'].min().strftime('%Y-%m')} to {demand_eval_rows['Target_Month'].max().strftime('%Y-%m')}",
                "MAE": round(mae, 4),
                "RMSE": round(rmse, 4),
            })

    # 2) Out-of-sample Market Price evaluation
    if data.market is not None and not data.market.empty:
        m_feat = build_market_price_feature_frame(data.market)
        m_eval = m_feat.dropna(subset=["Target_Next_MBuy", "Target_Next_MSell"]).copy()
        if not m_eval.empty:
            mb_model = bundle.get("market_buy_model")
            ms_model = bundle.get("market_sell_model")
            mb_feats = bundle.get("market_buy_features", [])
            ms_feats = bundle.get("market_sell_features", [])

            if mb_model is not None:
                y_b = m_eval["Target_Next_MBuy"].to_numpy(dtype=float)
                for label, pred in [
                    (f"Trained ML ({bundle.get('market_buy_model_name')})", mb_model.predict(m_eval[mb_feats])),
                    ("Baseline_Naive (lag1_mbuy)", m_eval["lag1_mbuy"].to_numpy(dtype=float)),
                    ("Baseline_RollingMean (rolling_mbuy)", m_eval["rolling_mbuy"].to_numpy(dtype=float)),
                ]:
                    mae, rmse = _metrics(y_b, pred)
                    rows.append({
                        "Task": "Unseen_Market_Buying_Price",
                        "Model": label,
                        "Rows_Evaluated": len(m_eval),
                        "Period": f"{m_eval['Target_Month'].min().strftime('%Y-%m')} to {m_eval['Target_Month'].max().strftime('%Y-%m')}",
                        "MAE": round(mae, 4),
                        "RMSE": round(rmse, 4),
                    })

            if ms_model is not None:
                y_s = m_eval["Target_Next_MSell"].to_numpy(dtype=float)
                for label, pred in [
                    (f"Trained ML ({bundle.get('market_sell_model_name')})", ms_model.predict(m_eval[ms_feats])),
                    ("Baseline_Naive (lag1_msell)", m_eval["lag1_msell"].to_numpy(dtype=float)),
                    ("Baseline_RollingMean (rolling_msell)", m_eval["rolling_msell"].to_numpy(dtype=float)),
                ]:
                    mae, rmse = _metrics(y_s, pred)
                    rows.append({
                        "Task": "Unseen_Market_Selling_Price",
                        "Model": label,
                        "Rows_Evaluated": len(m_eval),
                        "Period": f"{m_eval['Target_Month'].min().strftime('%Y-%m')} to {m_eval['Target_Month'].max().strftime('%Y-%m')}",
                        "MAE": round(mae, 4),
                        "RMSE": round(rmse, 4),
                    })

    # 3) Run full inference without retraining
    inf_res = predict_all(
        data_dir=test_data_dir,
        models_dir=models_dir,
        results_dir=test_results_dir,
        force_retrain=False,
    )

    eval_df = pd.DataFrame(rows)
    out_dir = Path(test_results_dir)
    out_dir.mkdir(parents=True, exist_ok=True)
    eval_df.to_csv(out_dir / "unseen_evaluation_summary.csv", index=False)

    return {
        "evaluation": eval_df,
        "inference": inf_res,
        "data_warnings": data.warnings,
    }


if __name__ == "__main__":
    base = Path(__file__).resolve().parents[1]
    res = evaluate_on_unseen_dataset(
        test_data_dir=base / "test_datasets",
        models_dir=base / "models",
        test_results_dir=base / "test_results",
    )
    print("=== Out-of-Sample Evaluation on Unseen Apr-Jun 2026 Datasets (No Retraining) ===")
    print(res["evaluation"].to_string(index=False))
    print("\nForecast Month:", res["inference"]["outputs"]["01_demand_forecast"]["Forecast_Month"].iloc[0])
    print("Warnings:", res["inference"]["warnings"])
