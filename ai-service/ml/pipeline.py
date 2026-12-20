from __future__ import annotations

from dataclasses import dataclass
from datetime import date, datetime, timedelta, timezone
from pathlib import Path
from typing import Iterable

import joblib
import numpy as np
import pandas as pd
from sklearn.ensemble import RandomForestRegressor
from sklearn.metrics import mean_absolute_error, root_mean_squared_error

FEATURE_COLUMNS = [
    "day_of_week",
    "month",
    "is_weekend",
    "lag_1",
    "lag_7",
    "rolling_mean_7",
]

MIN_DAYS_FOR_RF = 14
MODELS_DIR = Path(__file__).resolve().parent.parent / "models"


@dataclass
class TrainingEvaluationResult:
    model_name: str
    data_source: str
    is_demo_data: bool
    history_days_used: int
    train_rows: int
    test_rows: int
    mae: float | None
    rmse: float | None
    baseline_mae: float | None
    baseline_rmse: float | None
    model_path: str
    trained_at: str


def prepare_daily_series(raw_sales: pd.DataFrame | Iterable[dict]) -> pd.DataFrame:
    """
    Clean raw daily sales records using Pandas:
    - Parse dates and coerce quantities
    - Aggregate duplicate dates
    - Fill missing calendar days between first and last sale with 0 quantity
    - Sort chronologically
    """
    if isinstance(raw_sales, pd.DataFrame):
        df = raw_sales.copy()
    else:
        records = list(raw_sales)
        df = pd.DataFrame(records)

    if df.empty:
        return pd.DataFrame(columns=["sale_date", "quantity"])

    if "sale_date" not in df.columns or "quantity" not in df.columns:
        raise ValueError("Sales data must contain 'sale_date' and 'quantity' columns")

    df["sale_date"] = pd.to_datetime(df["sale_date"], errors="coerce").dt.normalize()
    df["quantity"] = pd.to_numeric(df["quantity"], errors="coerce").fillna(0)
    df = df.dropna(subset=["sale_date"])

    if df.empty:
        return pd.DataFrame(columns=["sale_date", "quantity"])

    df["quantity"] = df["quantity"].clip(lower=0)
    grouped = (
        df.groupby("sale_date", as_index=False)["quantity"]
        .sum()
        .sort_values("sale_date")
    )

    full_range = pd.date_range(
        start=grouped["sale_date"].min(),
        end=grouped["sale_date"].max(),
        freq="D",
    )
    cleaned = (
        grouped.set_index("sale_date")
        .reindex(full_range, fill_value=0)
        .rename_axis("sale_date")
        .reset_index()
    )
    cleaned["quantity"] = cleaned["quantity"].astype(float)
    return cleaned


def build_feature_dataframe(daily_df: pd.DataFrame) -> pd.DataFrame:
    """
    Create time-series features from cleaned daily sales without future leakage:
    - day_of_week (0=Mon .. 6=Sun)
    - month (1..12)
    - is_weekend (1 for Sat/Sun, else 0)
    - lag_1 (previous day's sales)
    - lag_7 (sales 7 days prior)
    - rolling_mean_7 (7-day trailing average shifted by 1 day)
    """
    if daily_df.empty:
        return pd.DataFrame(columns=["sale_date", "quantity", *FEATURE_COLUMNS])

    df = daily_df.sort_values("sale_date").copy()
    df["day_of_week"] = df["sale_date"].dt.day_of_week
    df["month"] = df["sale_date"].dt.month
    df["is_weekend"] = (df["day_of_week"] >= 5).astype(int)
    df["lag_1"] = df["quantity"].shift(1)
    df["lag_7"] = df["quantity"].shift(7)
    df["rolling_mean_7"] = df["quantity"].shift(1).rolling(window=7, min_periods=1).mean()

    featured = df.dropna(subset=["lag_1", "lag_7"]).reset_index(drop=True)
    return featured


def time_based_split(
    feature_df: pd.DataFrame, test_ratio: float = 0.2
) -> tuple[pd.DataFrame, pd.DataFrame]:
    """
    Split rows chronologically: earlier dates for training, later dates for testing.
    Never uses random shuffling for time-series forecasting.
    """
    n = len(feature_df)
    if n < 5:
        raise ValueError("At least 5 featured rows are required for time-based splitting")

    test_size = max(2, int(round(n * test_ratio)))
    if test_size >= n:
        test_size = 1
    split_idx = n - test_size
    return feature_df.iloc[:split_idx].copy(), feature_df.iloc[split_idx:].copy()


def _model_file_path(business_id: int, product_id: int, is_demo: bool) -> Path:
    MODELS_DIR.mkdir(parents=True, exist_ok=True)
    prefix = "bakery_rf_demo" if is_demo else f"bakery_rf_b{business_id}"
    return MODELS_DIR / f"{prefix}_p{product_id}.joblib"


def train_and_save_bakery_model(
    business_id: int,
    product_id: int,
    daily_df: pd.DataFrame,
    data_source: str,
    is_demo_data: bool,
) -> tuple[dict, TrainingEvaluationResult]:
    """
    Train a RandomForestRegressor and simple 7-day moving average baseline
    using a strict chronological split, evaluate with MAE and RMSE, and save via joblib.
    """
    feature_df = build_feature_dataframe(daily_df)
    if len(feature_df) < 5:
        raise ValueError(
            f"Need at least 12-14 daily sales rows to train Random Forest (got {len(daily_df)} days)"
        )

    train_df, test_df = time_based_split(feature_df, test_ratio=0.2)

    X_train = train_df[FEATURE_COLUMNS]
    y_train = train_df["quantity"]
    X_test = test_df[FEATURE_COLUMNS]
    y_test = test_df["quantity"]

    # Simple baseline prediction: previous 7-day rolling mean
    baseline_preds = test_df["rolling_mean_7"].to_numpy(dtype=float)
    baseline_mae = float(mean_absolute_error(y_test, baseline_preds))
    baseline_rmse = float(root_mean_squared_error(y_test, baseline_preds))

    rf_model = RandomForestRegressor(
        n_estimators=120,
        max_depth=8,
        min_samples_leaf=2,
        random_state=42,
    )
    rf_model.fit(X_train, y_train)
    rf_preds = rf_model.predict(X_test)

    mae = float(mean_absolute_error(y_test, rf_preds))
    rmse = float(root_mean_squared_error(y_test, rf_preds))

    # Refit on all featured history for production inference after honest test evaluation
    final_model = RandomForestRegressor(
        n_estimators=120,
        max_depth=8,
        min_samples_leaf=2,
        random_state=42,
    )
    final_model.fit(feature_df[FEATURE_COLUMNS], feature_df["quantity"])

    trained_at = datetime.now(timezone.utc).isoformat()
    model_path = _model_file_path(business_id, product_id, is_demo_data)
    bundle = {
        "model": final_model,
        "feature_columns": FEATURE_COLUMNS,
        "model_name": "RandomForestRegressor",
        "data_source": data_source,
        "is_demo_data": is_demo_data,
        "history_days_used": int(len(daily_df)),
        "train_rows": int(len(train_df)),
        "test_rows": int(len(test_df)),
        "mae": round(mae, 4),
        "rmse": round(rmse, 4),
        "baseline_mae": round(baseline_mae, 4),
        "baseline_rmse": round(baseline_rmse, 4),
        "trained_at": trained_at,
    }
    joblib.dump(bundle, model_path)

    evaluation = TrainingEvaluationResult(
        model_name="RandomForestRegressor",
        data_source=data_source,
        is_demo_data=is_demo_data,
        history_days_used=int(len(daily_df)),
        train_rows=int(len(train_df)),
        test_rows=int(len(test_df)),
        mae=round(mae, 4),
        rmse=round(rmse, 4),
        baseline_mae=round(baseline_mae, 4),
        baseline_rmse=round(baseline_rmse, 4),
        model_path=str(model_path),
        trained_at=trained_at,
    )
    return bundle, evaluation


def _forecast_future_date_with_model(
    model: RandomForestRegressor,
    daily_df: pd.DataFrame,
    target_date: date,
) -> float:
    """
    Roll day-by-day from the last known sale date up to target_date
    so lag_1, lag_7, and rolling_mean_7 reflect consecutive forecast steps.
    """
    history_qty = list(daily_df.sort_values("sale_date")["quantity"].astype(float))
    last_date = daily_df["sale_date"].max().date()

    if target_date <= last_date:
        # Target date falls on/before last recorded date; predict using trailing window
        cursor = target_date
        lag_1 = history_qty[-1] if history_qty else 0.0
        lag_7 = history_qty[-7] if len(history_qty) >= 7 else float(np.mean(history_qty))
        rolling_7 = float(np.mean(history_qty[-7:])) if history_qty else 0.0
        row = pd.DataFrame(
            [
                {
                    "day_of_week": cursor.weekday(),
                    "month": cursor.month,
                    "is_weekend": 1 if cursor.weekday() >= 5 else 0,
                    "lag_1": lag_1,
                    "lag_7": lag_7,
                    "rolling_mean_7": rolling_7,
                }
            ]
        )
        return max(0.0, float(model.predict(row[FEATURE_COLUMNS])[0]))

    days_ahead = min((target_date - last_date).days, 30)
    prediction = 0.0
    for step in range(1, days_ahead + 1):
        cursor = last_date + timedelta(days=step)
        lag_1 = history_qty[-1] if history_qty else 0.0
        lag_7 = history_qty[-7] if len(history_qty) >= 7 else float(np.mean(history_qty))
        rolling_7 = float(np.mean(history_qty[-7:])) if history_qty else 0.0

        row = pd.DataFrame(
            [
                {
                    "day_of_week": cursor.weekday(),
                    "month": cursor.month,
                    "is_weekend": 1 if cursor.weekday() >= 5 else 0,
                    "lag_1": lag_1,
                    "lag_7": lag_7,
                    "rolling_mean_7": rolling_7,
                }
            ]
        )
        prediction = max(0.0, float(model.predict(row[FEATURE_COLUMNS])[0]))
        history_qty.append(prediction)

    return prediction


def build_recommendation(
    product_name: str,
    current_stock: int,
    predicted_demand: int,
    insufficient_no_demo: bool = False,
) -> tuple[int, str]:
    if insufficient_no_demo:
        return (
            0,
            f"No historical sales found for {product_name}. Record real sales or enable demonstration data to generate an estimate.",
        )

    additional = max(0, predicted_demand - current_stock)
    if additional > 0:
        return (
            additional,
            f"Consider preparing {additional} additional unit{'s' if additional != 1 else ''}.",
        )
    return (
        0,
        f"Current stock ({current_stock}) covers estimated demand ({predicted_demand}). No additional units needed.",
    )


def predict_bakery_product_demand(
    business_id: int,
    product_id: int,
    product_name: str,
    current_stock: int,
    target_date: date,
    real_sales_df: pd.DataFrame,
    demo_sales_df: pd.DataFrame | None = None,
    use_demo_if_insufficient: bool = False,
    force_retrain: bool = False,
) -> dict:
    """
    Main prediction entry point:
    1. If >= 14 days of cleaned real sales exist: train/load Random Forest on real sales.
    2. If 1..13 days of real sales exist and use_demo_if_insufficient is False:
       return an honest simple moving-average baseline without crashing.
    3. If 0 days of real sales exist and use_demo_if_insufficient is False:
       return a safe insufficient-data response without crashing.
    4. If < 14 days of real sales and use_demo_if_insufficient is True:
       train/load Random Forest on clearly labeled demonstration data.
    """
    cleaned_real = prepare_daily_series(real_sales_df)
    real_days = len(cleaned_real)
    disclaimer = (
        "Demand predictions are statistical estimates based on historical patterns and are not guaranteed."
    )

    if real_days >= MIN_DAYS_FOR_RF:
        model_path = _model_file_path(business_id, product_id, is_demo=False)
        if not force_retrain and model_path.exists():
            bundle = joblib.load(model_path)
            if bundle.get("history_days_used", 0) != real_days:
                bundle, _ = train_and_save_bakery_model(
                    business_id, product_id, cleaned_real, "REAL_SALES", False
                )
        else:
            bundle, _ = train_and_save_bakery_model(
                business_id, product_id, cleaned_real, "REAL_SALES", False
            )

        raw_pred = _forecast_future_date_with_model(bundle["model"], cleaned_real, target_date)
        predicted_demand = max(0, int(round(raw_pred)))
        additional, message = build_recommendation(product_name, current_stock, predicted_demand)

        return {
            "businessId": business_id,
            "productId": product_id,
            "productName": product_name,
            "targetDate": target_date.isoformat(),
            "currentStock": current_stock,
            "predictedDemand": predicted_demand,
            "recommendedAdditionalUnits": additional,
            "recommendationMessage": message,
            "modelName": bundle["model_name"],
            "dataSource": "REAL_SALES",
            "isDemoData": False,
            "mae": bundle["mae"],
            "rmse": bundle["rmse"],
            "baselineMae": bundle["baseline_mae"],
            "historyDaysUsed": real_days,
            "disclaimer": disclaimer,
        }

    if 1 <= real_days < MIN_DAYS_FOR_RF and not use_demo_if_insufficient:
        recent = cleaned_real.tail(7)["quantity"]
        baseline_pred = max(0, int(round(float(recent.mean()))))
        additional, message = build_recommendation(product_name, current_stock, baseline_pred)
        return {
            "businessId": business_id,
            "productId": product_id,
            "productName": product_name,
            "targetDate": target_date.isoformat(),
            "currentStock": current_stock,
            "predictedDemand": baseline_pred,
            "recommendedAdditionalUnits": additional,
            "recommendationMessage": (
                f"{message} (Using simple moving average baseline from {real_days} day(s) of real sales; "
                f"at least {MIN_DAYS_FOR_RF} days are needed to train Random Forest.)"
            ),
            "modelName": "MovingAverageBaseline",
            "dataSource": "BASELINE_REAL_DATA",
            "isDemoData": False,
            "mae": None,
            "rmse": None,
            "baselineMae": None,
            "historyDaysUsed": real_days,
            "disclaimer": disclaimer,
        }

    if use_demo_if_insufficient and demo_sales_df is not None:
        cleaned_demo = prepare_daily_series(demo_sales_df)
        model_path = _model_file_path(business_id, product_id, is_demo=True)
        if not force_retrain and model_path.exists():
            bundle = joblib.load(model_path)
        else:
            bundle, _ = train_and_save_bakery_model(
                business_id, product_id, cleaned_demo, "DEMO_SYNTHETIC", True
            )

        raw_pred = _forecast_future_date_with_model(bundle["model"], cleaned_demo, target_date)
        predicted_demand = max(0, int(round(raw_pred)))
        additional, message = build_recommendation(product_name, current_stock, predicted_demand)

        return {
            "businessId": business_id,
            "productId": product_id,
            "productName": product_name,
            "targetDate": target_date.isoformat(),
            "currentStock": current_stock,
            "predictedDemand": predicted_demand,
            "recommendedAdditionalUnits": additional,
            "recommendationMessage": (
                f"{message} (Generated from demonstration sales data because store has "
                f"{real_days} day(s) of real sales.)"
            ),
            "modelName": bundle["model_name"],
            "dataSource": "DEMO_SYNTHETIC",
            "isDemoData": True,
            "mae": bundle["mae"],
            "rmse": bundle["rmse"],
            "baselineMae": bundle["baseline_mae"],
            "historyDaysUsed": int(len(cleaned_demo)),
            "disclaimer": f"DEMONSTRATION DATA: Not real store sales. {disclaimer}",
        }

    additional, message = build_recommendation(
        product_name, current_stock, 0, insufficient_no_demo=True
    )
    return {
        "businessId": business_id,
        "productId": product_id,
        "productName": product_name,
        "targetDate": target_date.isoformat(),
        "currentStock": current_stock,
        "predictedDemand": 0,
        "recommendedAdditionalUnits": additional,
        "recommendationMessage": message,
        "modelName": "InsufficientData",
        "dataSource": "INSUFFICIENT_DATA",
        "isDemoData": False,
        "mae": None,
        "rmse": None,
        "baselineMae": None,
        "historyDaysUsed": 0,
        "disclaimer": disclaimer,
    }
