"""Stationery ML inference service powered by smartbiz_models.joblib (v1.1.0) & PostgreSQL."""

from __future__ import annotations

from dataclasses import dataclass
from datetime import datetime, timezone
import json
import math
from pathlib import Path
import sys
from typing import Any, Dict, List, Optional

import joblib
import numpy as np
import pandas as pd
from sqlalchemy import create_engine, text

from ml.data_loader import get_db_schema, get_postgres_connection_url

AI_SERVICE_DIR = Path(__file__).resolve().parent.parent
MODELS_DIR = AI_SERVICE_DIR / "models" / "stationery"

DEMAND_FEATURE_COLS = [
    "lag1_qty",
    "lag1_adj_qty",
    "rolling_mean_qty",
    "qty_momentum",
    "in_stock_rate",
    "effective_daily_rate",
    "avg_selling_price",
    "avg_buying_cost",
    "margin_pct",
    "month_end_stock",
    "months_active",
    "next_month_num",
]

PERF_FEATURE_COLS = [
    "lag1_adj_qty",
    "rolling_mean_qty",
    "qty_momentum",
    "in_stock_rate",
    "effective_daily_rate",
    "margin_pct",
    "months_active",
]

MARKET_BUY_FEATURES = [
    "lag1_mbuy",
    "lag1_msell",
    "lag1_spread",
    "rolling_mbuy",
    "area_buy_diff",
    "next_month_num",
]

MARKET_SELL_FEATURES = [
    "lag1_msell",
    "lag1_mbuy",
    "lag1_spread",
    "rolling_msell",
    "area_sell_diff",
    "next_month_num",
]


@dataclass(frozen=True)
class StationeryRegistry:
    loaded: bool
    model_version: str
    demand_model: Any
    demand_model_name: str
    demand_features: List[str]
    demand_rel_uncertainty: float
    perf_model: Any
    perf_features: List[str]
    market_buy_model: Any
    market_buy_model_name: str
    market_buy_features: List[str]
    market_sell_model: Any
    market_sell_model_name: str
    market_sell_features: List[str]
    expense_model: Any
    expense_model_name: str
    load_error: Optional[str] = None


def load_stationery_registry() -> StationeryRegistry:
    joblib_path = MODELS_DIR / "smartbiz_models.joblib"
    meta_path = MODELS_DIR / "model_metadata.json"
    if not joblib_path.exists():
        return StationeryRegistry(
            loaded=False,
            model_version="unavailable",
            demand_model=None,
            demand_model_name="Unavailable",
            demand_features=DEMAND_FEATURE_COLS,
            demand_rel_uncertainty=0.25,
            perf_model=None,
            perf_features=PERF_FEATURE_COLS,
            market_buy_model=None,
            market_buy_model_name="Unavailable",
            market_buy_features=MARKET_BUY_FEATURES,
            market_sell_model=None,
            market_sell_model_name="Unavailable",
            market_sell_features=MARKET_SELL_FEATURES,
            expense_model=None,
            expense_model_name="Unavailable",
            load_error=f"Missing model file: {joblib_path}",
        )

    ai_dir_str = str(AI_SERVICE_DIR)
    if ai_dir_str not in sys.path:
        sys.path.insert(0, ai_dir_str)

    bundle = joblib.load(joblib_path)
    meta = json.loads(meta_path.read_text(encoding="utf-8")) if meta_path.exists() else {}
    return StationeryRegistry(
        loaded=True,
        model_version=str(bundle.get("model_version", meta.get("model_version", "1.1.0"))),
        demand_model=bundle.get("demand_model"),
        demand_model_name=str(bundle.get("demand_model_name", "AnchoredHuber")),
        demand_features=list(bundle.get("demand_features", DEMAND_FEATURE_COLS)),
        demand_rel_uncertainty=float(bundle.get("demand_rel_uncertainty", 0.25)),
        perf_model=bundle.get("perf_model"),
        perf_features=list(bundle.get("perf_features", PERF_FEATURE_COLS)),
        market_buy_model=bundle.get("market_buy_model"),
        market_buy_model_name=str(bundle.get("market_buy_model_name", "AnchoredGradientBoosting")),
        market_buy_features=list(bundle.get("market_buy_features", MARKET_BUY_FEATURES)),
        market_sell_model=bundle.get("market_sell_model"),
        market_sell_model_name=str(bundle.get("market_sell_model_name", "AnchoredGradientBoosting")),
        market_sell_features=list(bundle.get("market_sell_features", MARKET_SELL_FEATURES)),
        expense_model=bundle.get("expense_model"),
        expense_model_name=str(bundle.get("expense_model_name", "Ridge_Expense_Trend")),
        load_error=None,
    )


def _fetch_business_frames(business_id: int) -> dict:
    schema = get_db_schema()
    engine = create_engine(get_postgres_connection_url(), pool_pre_ping=True)
    try:
        with engine.connect() as conn:
            biz = conn.execute(
                text(
                    f"SELECT id, business_type, COALESCE(safety_stock_pct, 0.10) AS safety_pct, "
                    f"COALESCE(currency, 'INR') AS currency FROM {schema}.businesses WHERE id = :bid"
                ),
                {"bid": business_id},
            ).mappings().first()

            products = pd.read_sql(
                text(
                    f"""
                    SELECT p.id, COALESCE(p.sku, CONCAT('SKU-', p.id)) AS product_code,
                           p.name, p.cost_price, p.selling_price,
                           COALESCE(i.quantity, 0) AS current_stock
                    FROM {schema}.products p
                    LEFT JOIN {schema}.inventory i ON i.product_id = p.id
                    WHERE p.business_id = :bid AND p.active = true
                    ORDER BY p.id ASC
                    """
                ),
                conn,
                params={"bid": business_id},
            )

            sales = pd.read_sql(
                text(
                    f"""
                    SELECT si.product_id,
                           COALESCE(s.sale_date, DATE(s.sold_at)) AS sale_date,
                           si.quantity,
                           si.unit_price AS selling_price,
                           si.line_total AS total_sales
                    FROM {schema}.sale_items si
                    INNER JOIN {schema}.sales s ON s.id = si.sale_id
                    WHERE s.business_id = :bid
                    ORDER BY sale_date ASC, si.id ASC
                    """
                ),
                conn,
                params={"bid": business_id},
            )

            purchases = pd.read_sql(
                text(
                    f"""
                    SELECT product_id, purchase_date, quantity, unit_buying_price, total_cost
                    FROM {schema}.purchases
                    WHERE business_id = :bid
                    ORDER BY purchase_date ASC, id ASC
                    """
                ),
                conn,
                params={"bid": business_id},
            )

            expenses = pd.read_sql(
                text(
                    f"""
                    SELECT expense_date, category, amount
                    FROM {schema}.expenses
                    WHERE business_id = :bid AND COALESCE(is_deleted, false) = false
                    ORDER BY expense_date ASC, id ASC
                    """
                ),
                conn,
                params={"bid": business_id},
            )

            market_latest = pd.read_sql(
                text(
                    f"""
                    SELECT product_code, market_selling_price
                    FROM {schema}.market_price_observations
                    WHERE observed_date >= (
                        SELECT DATE_TRUNC('month', MAX(observed_date))::date
                        FROM {schema}.market_price_observations
                    )
                    """
                ),
                conn,
            )
    finally:
        engine.dispose()

    return {
        "business": dict(biz) if biz else {"id": business_id, "safety_pct": 0.10, "currency": "INR"},
        "products": products,
        "sales": sales,
        "purchases": purchases,
        "expenses": expenses,
        "market_latest": market_latest,
    }


def _build_panels(raw: dict) -> dict:
    products: pd.DataFrame = raw["products"]
    sales: pd.DataFrame = raw["sales"]
    purchases: pd.DataFrame = raw["purchases"]
    expenses: pd.DataFrame = raw["expenses"]
    warnings: List[str] = []

    if products.empty:
        return {
            "products": products,
            "daily": pd.DataFrame(),
            "monthly": pd.DataFrame(),
            "demand_latest": pd.DataFrame(),
            "perf_df": pd.DataFrame(),
            "expenses_monthly": pd.DataFrame(),
            "max_date": None,
            "forecast_month": None,
            "warnings": ["No active products registered for this Stationery business."],
        }

    date_candidates = []
    if not sales.empty:
        sales["Date"] = pd.to_datetime(sales["sale_date"])
        date_candidates.append(sales["Date"].max())
    if not purchases.empty:
        purchases["Date"] = pd.to_datetime(purchases["purchase_date"])
        date_candidates.append(purchases["Date"].max())
    if not expenses.empty:
        expenses["Date"] = pd.to_datetime(expenses["expense_date"])
        date_candidates.append(expenses["Date"].max())

    if not date_candidates:
        return {
            "products": products,
            "daily": pd.DataFrame(),
            "monthly": pd.DataFrame(),
            "demand_latest": pd.DataFrame(),
            "perf_df": pd.DataFrame(),
            "expenses_monthly": pd.DataFrame(),
            "max_date": None,
            "forecast_month": None,
            "warnings": ["Insufficient transaction history: record sales, purchases, or expenses first."],
        }

    max_date = max(date_candidates)
    forecast_month = (max_date.to_period("M") + 1).strftime("%Y-%m")

    daily_frames = []
    for _, prod in products.iterrows():
        pid = int(prod["id"])
        p_sal = sales[sales["product_id"] == pid].copy() if not sales.empty else pd.DataFrame()
        p_pur = purchases[purchases["product_id"] == pid].copy() if not purchases.empty else pd.DataFrame()
        starts = []
        if not p_sal.empty:
            starts.append(p_sal["Date"].min())
        if not p_pur.empty:
            starts.append(p_pur["Date"].min())
        if not starts:
            continue

        cal = pd.DataFrame({"Date": pd.date_range(min(starts), max_date, freq="D")})
        cal["product_id"] = pid
        cal["Product_ID"] = prod["product_code"]
        cal["Product_Name"] = prod["name"]
        cal["Month"] = cal["Date"].dt.to_period("M").dt.to_timestamp()

        if not p_sal.empty:
            sd = p_sal.groupby("Date", as_index=False).agg(
                Quantity_Sold=("quantity", "sum"),
                Total_Sales=("total_sales", "sum"),
            )
            cal = cal.merge(sd, on="Date", how="left")
            cal["Quantity_Sold"] = cal["Quantity_Sold"].fillna(0.0).astype(float)
            cal["Total_Sales"] = cal["Total_Sales"].fillna(0.0).astype(float)
        else:
            cal["Quantity_Sold"] = 0.0
            cal["Total_Sales"] = 0.0

        if not p_pur.empty:
            pd_grp = p_pur.groupby("Date", as_index=False).agg(
                Qty_Purchased=("quantity", "sum"),
                Purchase_Amt=("total_cost", "sum"),
            )
            cal = cal.merge(pd_grp, on="Date", how="left")
            cal["Qty_Purchased"] = cal["Qty_Purchased"].fillna(0.0).astype(float)
            cal["Purchase_Amt"] = cal["Purchase_Amt"].fillna(0.0).astype(float)
        else:
            cal["Qty_Purchased"] = 0.0
            cal["Purchase_Amt"] = 0.0

        cur_stock = float(prod["current_stock"])
        cal["Closing_Stock"] = max(0.0, cur_stock)
        cal["In_Stock_Day"] = ((cal["Closing_Stock"] > 0) | (cal["Quantity_Sold"] > 0) | (cal["Qty_Purchased"] > 0)).astype(int)
        cal["Stockout_Day"] = (cal["In_Stock_Day"] == 0).astype(int)
        cal["Weighted_Unit_Cost"] = float(prod["cost_price"])
        cal["Selling_Price"] = float(prod["selling_price"])
        daily_frames.append(cal)

    daily = pd.concat(daily_frames, ignore_index=True) if daily_frames else pd.DataFrame()
    if daily.empty:
        return {
            "products": products,
            "daily": pd.DataFrame(),
            "monthly": pd.DataFrame(),
            "demand_latest": pd.DataFrame(),
            "perf_df": pd.DataFrame(),
            "expenses_monthly": pd.DataFrame(),
            "max_date": max_date,
            "forecast_month": forecast_month,
            "warnings": ["No product-level sales or purchase history available yet."],
        }

    monthly = (
        daily.groupby(["product_id", "Product_ID", "Product_Name", "Month"], as_index=False)
        .agg(
            Quantity_Sold=("Quantity_Sold", "sum"),
            Total_Sales=("Total_Sales", "sum"),
            Calendar_Days=("Date", "count"),
            In_Stock_Days=("In_Stock_Day", "sum"),
            Stockout_Days=("Stockout_Day", "sum"),
            Month_End_Stock=("Closing_Stock", "last"),
            Avg_Buying_Cost=("Weighted_Unit_Cost", "last"),
            Last_Sell_Price=("Selling_Price", "last"),
        )
        .sort_values(["Product_ID", "Month"])
        .reset_index(drop=True)
    )
    monthly["Avg_Selling_Price"] = np.where(
        monthly["Quantity_Sold"] > 0,
        monthly["Total_Sales"] / monthly["Quantity_Sold"],
        monthly["Last_Sell_Price"],
    )
    monthly["In_Stock_Rate"] = np.where(
        monthly["Calendar_Days"] > 0, monthly["In_Stock_Days"] / monthly["Calendar_Days"], 0.0
    )
    monthly["Effective_Daily_Rate"] = np.where(
        monthly["In_Stock_Days"] > 0, monthly["Quantity_Sold"] / monthly["In_Stock_Days"], 0.0
    )
    scale = np.where(
        (monthly["In_Stock_Days"] >= 7) & (monthly["In_Stock_Days"] < monthly["Calendar_Days"]),
        (monthly["Calendar_Days"] / monthly["In_Stock_Days"]).clip(upper=1.5),
        1.0,
    )
    monthly["Stockout_Adjusted_Demand"] = monthly["Quantity_Sold"] * scale
    monthly["Margin_Pct"] = np.where(
        monthly["Avg_Selling_Price"] > 0,
        (monthly["Avg_Selling_Price"] - monthly["Avg_Buying_Cost"]) / monthly["Avg_Selling_Price"] * 100.0,
        0.0,
    )
    monthly["Months_Active_So_Far"] = monthly.groupby("Product_ID").cumcount() + 1

    demand_rows = []
    for (pid, pcode, pname), grp in monthly.groupby(["product_id", "Product_ID", "Product_Name"]):
        grp = grp.sort_values("Month").reset_index(drop=True)
        q_hist = grp["Quantity_Sold"].astype(float).tolist()
        last = grp.iloc[-1]
        next_m = (last["Month"].to_period("M") + 1).to_timestamp()
        demand_rows.append(
            {
                "product_id": int(pid),
                "Product_ID": pcode,
                "Product_Name": pname,
                "lag1_qty": float(last["Quantity_Sold"]),
                "lag1_adj_qty": float(last["Stockout_Adjusted_Demand"]),
                "rolling_mean_qty": float(np.mean(q_hist)),
                "qty_momentum": float(q_hist[-1] - q_hist[-2]) if len(q_hist) >= 2 else 0.0,
                "in_stock_rate": float(last["In_Stock_Rate"]),
                "effective_daily_rate": float(last["Effective_Daily_Rate"]),
                "avg_selling_price": float(last["Avg_Selling_Price"]),
                "avg_buying_cost": float(last["Avg_Buying_Cost"]),
                "margin_pct": float(last["Margin_Pct"]),
                "month_end_stock": float(last["Month_End_Stock"]),
                "months_active": int(last["Months_Active_So_Far"]),
                "next_month_num": int(next_m.month),
                "total_sold_all": float(sum(q_hist)),
            }
        )
    demand_latest = pd.DataFrame(demand_rows)

    perf_rows = []
    for (pid, pcode, pname), grp in monthly.groupby(["product_id", "Product_ID", "Product_Name"]):
        grp = grp.sort_values("Month")
        rec = grp.tail(3)
        adj_v = rec["Stockout_Adjusted_Demand"].astype(float).tolist()
        raw_v = rec["Quantity_Sold"].astype(float).tolist()
        trend = float(adj_v[-1] - adj_v[0]) if len(adj_v) >= 2 else 0.0
        perf_rows.append(
            {
                "product_id": int(pid),
                "Product_ID": pcode,
                "Product_Name": pname,
                "Observed_Months": len(grp),
                "Recent_Monthly_Average": round(float(np.mean(raw_v)), 2),
                "Stockout_Adjusted_Average": round(float(np.mean(adj_v)), 2),
                "Recent_Trend_Change": round(trend, 2),
                "Total_Sold": float(grp["Quantity_Sold"].sum()),
                "Total_Stockout_Days": int(grp["Stockout_Days"].sum()),
                "Avg_In_Stock_Rate": round(float(grp["In_Stock_Rate"].mean()), 3),
                "lag1_adj_qty": float(rec["Stockout_Adjusted_Demand"].iloc[-1]),
                "rolling_mean_qty": float(np.mean(raw_v)),
                "qty_momentum": trend,
                "in_stock_rate": float(rec["In_Stock_Rate"].iloc[-1]),
                "effective_daily_rate": float(rec["Effective_Daily_Rate"].iloc[-1]),
                "margin_pct": float(rec["Margin_Pct"].iloc[-1]),
                "months_active": int(grp["Months_Active_So_Far"].iloc[-1]),
            }
        )
    perf_df = pd.DataFrame(perf_rows)
    if not perf_df.empty:
        pos = perf_df.loc[perf_df["Stockout_Adjusted_Average"] > 0, "Stockout_Adjusted_Average"]
        med = float(pos.median()) if not pos.empty else 0.0
        tiers = []
        for _, r in perf_df.iterrows():
            a = r["Stockout_Adjusted_Average"]
            if a <= 0:
                tiers.append("Very low")
            elif med > 0 and a >= med * 1.5:
                tiers.append("High")
            elif med > 0 and a < med * 0.5:
                tiers.append("Low")
            else:
                tiers.append("Medium")
        perf_df["Rule_Tier"] = tiers

    if not expenses.empty:
        expenses["Month"] = expenses["Date"].dt.to_period("M").dt.to_timestamp()
        expenses_monthly = expenses.groupby("Month", as_index=False)["amount"].sum().sort_values("Month")
    else:
        expenses_monthly = pd.DataFrame(columns=["Month", "amount"])

    return {
        "products": products,
        "daily": daily,
        "monthly": monthly,
        "demand_latest": demand_latest,
        "perf_df": perf_df,
        "expenses_monthly": expenses_monthly,
        "max_date": max_date,
        "forecast_month": forecast_month,
        "warnings": warnings,
    }


def predict_stock_requirements(
    business_id: int, registry: StationeryRegistry, confirmed_incoming: Optional[Dict[str, float]] = None
) -> dict:
    now = datetime.now(timezone.utc).isoformat()
    raw = _fetch_business_frames(business_id)
    panels = _build_panels(raw)
    warnings = list(panels["warnings"])
    df = panels["demand_latest"]
    if df.empty or panels["forecast_month"] is None:
        return {
            "forecast_month": panels["forecast_month"] or datetime.now(timezone.utc).strftime("%Y-%m"),
            "generated_at": now,
            "model_version": registry.model_version,
            "status": "insufficient_data",
            "warnings": warnings,
            "items": [],
        }

    ml_used = False
    if registry.demand_model is not None:
        try:
            raw_ml = np.clip(registry.demand_model.predict(df[registry.demand_features]), 0.0, None)
            ml_used = True
        except Exception:
            raw_ml = df["rolling_mean_qty"].to_numpy(dtype=float)
            warnings.append("Demand ML inference failed; rolling-mean fallback active.")
    else:
        raw_ml = df["rolling_mean_qty"].to_numpy(dtype=float)

    safety_pct = float(raw["business"].get("safety_pct", 0.10))
    incoming = confirmed_incoming or {}
    rel_unc = registry.demand_rel_uncertainty or 0.25
    demand_by_pid = {}
    for idx, row in df.iterrows():
        m_obs = int(row["months_active"])
        tot = float(row["total_sold_all"])
        if tot <= 0:
            exp, low, high, method, qual = 0.0, 0.0, 0.0, "Zero-sales guard", "Zero sales across observed history"
        elif m_obs < 2 or not ml_used:
            exp = float(max(0.0, row["lag1_adj_qty"]))
            sp = max(1.0, exp * 0.35)
            low, high = max(0.0, exp - sp), exp + sp
            method, qual = "Cold-start fallback (< 2 months)", "Insufficient history (< 2 months)"
        else:
            ml_v = float(raw_ml[idx])
            adj = float(row["lag1_adj_qty"])
            exp = (0.70 * ml_v + 0.30 * adj) if (row["in_stock_rate"] < 0.90 and adj > ml_v) else ml_v
            sp = max(1.0, exp * rel_unc)
            low, high = max(0.0, exp - sp), exp + sp
            method = f"ML ({registry.demand_model_name})"
            qual = "Limited history (< 12 months)" if m_obs < 12 else "Sufficient history"
        demand_by_pid[int(row["product_id"])] = {
            "low": round(low, 2),
            "expected": round(exp, 2),
            "high": round(high, 2),
            "observed_months": m_obs,
            "method": method,
            "quality": qual,
        }

    items = []
    for _, p in raw["products"].iterrows():
        pid = int(p["id"])
        pcode = str(p["product_code"])
        closing = max(0.0, float(p["current_stock"]))
        buy_p = float(p["cost_price"])
        inc = max(0.0, float(incoming.get(pcode, 0.0)))
        d = demand_by_pid.get(pid)
        if d is None:
            items.append(
                {
                    "product_id": pid,
                    "product_code": pcode,
                    "product_name": p["name"],
                    "demand_low": 0.0,
                    "demand_expected": 0.0,
                    "demand_high": 0.0,
                    "closing_stock": round(closing, 2),
                    "confirmed_incoming_stock": round(inc, 2),
                    "safety_stock": 0.0,
                    "recommended_purchase": 0.0,
                    "expected_buying_price": round(buy_p, 2),
                    "estimated_purchase_cost": 0.0,
                    "observed_months": 0,
                    "method": "Insufficient history",
                    "data_quality_status": "No sales or purchase history",
                }
            )
            continue
        safety = float(math.ceil(d["expected"] * safety_pct)) if d["expected"] > 0 else 0.0
        rec = float(math.ceil(max(0.0, d["expected"] + safety - closing - inc)))
        items.append(
            {
                "product_id": pid,
                "product_code": pcode,
                "product_name": p["name"],
                "demand_low": d["low"],
                "demand_expected": d["expected"],
                "demand_high": d["high"],
                "closing_stock": round(closing, 2),
                "confirmed_incoming_stock": round(inc, 2),
                "safety_stock": safety,
                "recommended_purchase": rec,
                "expected_buying_price": round(buy_p, 2),
                "estimated_purchase_cost": round(rec * buy_p, 2),
                "observed_months": d["observed_months"],
                "method": d["method"],
                "data_quality_status": d["quality"],
            }
        )

    return {
        "forecast_month": panels["forecast_month"],
        "generated_at": now,
        "model_version": registry.model_version,
        "status": "ok",
        "warnings": warnings,
        "items": items,
    }


def predict_product_performance(business_id: int, registry: StationeryRegistry) -> dict:
    now = datetime.now(timezone.utc).isoformat()
    raw = _fetch_business_frames(business_id)
    panels = _build_panels(raw)
    perf = panels["perf_df"]
    warnings = list(panels["warnings"])
    if perf.empty:
        return {
            "forecast_month": panels["forecast_month"],
            "generated_at": now,
            "model_version": registry.model_version,
            "status": "insufficient_data",
            "warnings": warnings,
            "items": [],
        }

    if registry.perf_model is not None:
        try:
            perf["ML_Predicted_Tier"] = registry.perf_model.predict(perf[registry.perf_features])
            perf["ML_Confidence"] = np.round(registry.perf_model.predict_proba(perf[registry.perf_features]).max(axis=1), 3)
        except Exception:
            perf["ML_Predicted_Tier"] = perf["Rule_Tier"]
            perf["ML_Confidence"] = None
            warnings.append("Performance ML classifier fallback active.")
    else:
        perf["ML_Predicted_Tier"] = perf["Rule_Tier"]
        perf["ML_Confidence"] = None

    items = []
    for _, r in perf.iterrows():
        tier = r["Rule_Tier"]
        trend = float(r["Recent_Trend_Change"])
        m_obs = int(r["Observed_Months"])
        tot = float(r["Total_Sold"])
        if tot == 0:
            rec = "Zero sales; consider discontinuing/discounting — owner decides"
        elif m_obs < 2:
            rec = "New item (< 2 months); monitor before changing stock policy"
        elif tier == "High" and trend >= 0:
            rec = "Increase stock; fast-moving product"
        elif trend < 0 and tier in ("Low", "Very low"):
            rec = "Declining low-volume item; reduce order or consider discontinuing"
        elif trend < 0:
            rec = "Review declining trend; monitor before reducing"
        elif tier == "Low":
            rec = "Reduce order size and monitor demand"
        else:
            rec = "Maintain current stock level"

        conf = r["ML_Confidence"]
        items.append(
            {
                "product_id": int(r["product_id"]),
                "product_code": r["Product_ID"],
                "product_name": r["Product_Name"],
                "observed_months": m_obs,
                "recent_monthly_average": float(r["Recent_Monthly_Average"]),
                "stockout_adjusted_average": float(r["Stockout_Adjusted_Average"]),
                "recent_trend_change": trend,
                "demand_level": tier,
                "ml_predicted_tier": str(r["ML_Predicted_Tier"]),
                "ml_confidence": float(conf) if pd.notna(conf) else None,
                "recommendation": rec,
            }
        )

    return {
        "forecast_month": panels["forecast_month"],
        "generated_at": now,
        "model_version": registry.model_version,
        "status": "ok",
        "warnings": warnings,
        "items": items,
    }


def predict_financial_forecast(business_id: int, registry: StationeryRegistry) -> dict:
    now = datetime.now(timezone.utc).isoformat()
    raw = _fetch_business_frames(business_id)
    panels = _build_panels(raw)
    currency = raw["business"].get("currency", "INR")
    if panels["monthly"].empty or panels["forecast_month"] is None:
        return {
            "forecast_month": panels["forecast_month"],
            "generated_at": now,
            "model_version": registry.model_version,
            "status": "insufficient_data",
            "currency": currency,
            "warnings": panels["warnings"],
        }

    stock_req = predict_stock_requirements(business_id, registry)
    prod_map = {int(p["id"]): p for _, p in raw["products"].iterrows()}
    exp_rev, exp_cogs, exp_budget = 0.0, 0.0, 0.0
    for it in stock_req["items"]:
        p = prod_map.get(it["product_id"])
        if p is not None:
            exp_rev += it["demand_expected"] * float(p["selling_price"])
            exp_cogs += it["demand_expected"] * float(p["cost_price"])
        exp_budget += it["estimated_purchase_cost"]

    exp_m = panels["expenses_monthly"]
    warnings = list(stock_req["warnings"])
    if not exp_m.empty:
        prev_exp = float(exp_m["amount"].iloc[-1])
        if registry.expense_model is not None and len(exp_m) >= 3:
            try:
                exp_opex = float(max(0.0, registry.expense_model.predict(pd.DataFrame({"t_idx": [float(len(exp_m))]}))[0]))
                exp_method = f"ML ({registry.expense_model_name})"
            except Exception:
                exp_opex = float(exp_m["amount"].tail(3).mean())
                exp_method = "Rolling mean fallback"
        else:
            exp_opex = float(exp_m["amount"].tail(3).mean())
            exp_method = "Rolling mean fallback (< 3 months)"
    else:
        prev_exp, exp_opex, exp_method = 0.0, 0.0, "No expenses recorded (0.00)"

    gp = exp_rev - exp_cogs
    net = gp - exp_opex
    latest_m = panels["monthly"]["Month"].max()
    prev_sales = float(panels["monthly"].loc[panels["monthly"]["Month"] == latest_m, "Total_Sales"].sum())

    return {
        "forecast_month": panels["forecast_month"],
        "generated_at": now,
        "model_version": registry.model_version,
        "status": "ok",
        "currency": currency,
        "expected_sales_revenue": round(exp_rev, 2),
        "expected_cogs": round(exp_cogs, 2),
        "expected_gross_profit": round(gp, 2),
        "expected_operating_expenses": round(exp_opex, 2),
        "expected_net_profit": round(net, 2),
        "expected_purchase_budget": round(exp_budget, 2),
        "profit_margin_pct": round((net / exp_rev * 100.0), 2) if exp_rev > 0 else None,
        "previous_month_sales": round(prev_sales, 2),
        "previous_month_expenses": round(prev_exp, 2),
        "expense_method": exp_method,
        "warnings": warnings,
    }


def predict_stock_completion_days(business_id: int) -> dict:
    now = datetime.now(timezone.utc).isoformat()
    raw = _fetch_business_frames(business_id)
    panels = _build_panels(raw)
    if panels["daily"].empty or panels["max_date"] is None:
        return {"as_of_date": None, "generated_at": now, "status": "insufficient_data", "warnings": panels["warnings"], "items": []}

    cutoff = panels["max_date"] - pd.Timedelta(days=29)
    recent = panels["daily"][panels["daily"]["Date"] >= cutoff]
    agg = recent.groupby("product_id", as_index=False).agg(
        Recent_30d_Sold=("Quantity_Sold", "sum"),
        In_Stock_Days=("In_Stock_Day", "sum"),
        Stockout_Days=("Stockout_Day", "sum"),
    )
    agg_map = {int(r["product_id"]): r for _, r in agg.iterrows()}

    items = []
    for _, p in raw["products"].iterrows():
        pid = int(p["id"])
        closing = max(0.0, float(p["current_stock"]))
        row = agg_map.get(pid)
        sold30 = float(row["Recent_30d_Sold"]) if row is not None else 0.0
        in_days = int(row["In_Stock_Days"]) if row is not None else 0
        if closing <= 0:
            rate, days_left, runout, est = (sold30 / in_days if in_days > 0 else 0.0), 0.0, panels["max_date"].strftime("%Y-%m-%d"), "Out of stock now"
        elif in_days < 7:
            rate, days_left, runout, est = 0.0, None, None, "Insufficient in-stock history (< 7 days)"
        elif sold30 <= 0:
            rate, days_left, runout, est = 0.0, None, None, "Zero recent sales"
        else:
            rate = sold30 / in_days
            days_left = round(closing / rate, 1)
            runout = (panels["max_date"] + pd.Timedelta(days=int(round(days_left)))).strftime("%Y-%m-%d")
            est = "Estimated from recent 30-day daily rate"

        items.append(
            {
                "product_id": pid,
                "product_code": p["product_code"],
                "product_name": p["name"],
                "closing_stock": round(closing, 2),
                "recent_30d_sold": round(sold30, 2),
                "average_daily_sales": round(rate, 4),
                "days_until_stockout": days_left,
                "likely_runout_date": runout,
                "estimate_status": est,
            }
        )

    return {
        "as_of_date": panels["max_date"].strftime("%Y-%m-%d"),
        "generated_at": now,
        "status": "ok",
        "warnings": panels["warnings"],
        "items": items,
    }


def predict_selling_price_recommendations(business_id: int, registry: StationeryRegistry) -> dict:
    now = datetime.now(timezone.utc).isoformat()
    raw = _fetch_business_frames(business_id)
    if raw["products"].empty:
        return {"generated_at": now, "status": "insufficient_data", "currency": "INR", "warnings": ["No products available."], "items": []}

    perf = predict_product_performance(business_id, registry)
    d_map = {it["product_id"]: it["demand_level"] for it in perf["items"]}
    mkt = raw["market_latest"]
    mkt_med = mkt.groupby("product_code")["market_selling_price"].median().to_dict() if not mkt.empty else {}

    items = []
    for _, p in raw["products"].iterrows():
        pid = int(p["id"])
        sell_f = float(p["selling_price"])
        buy_f = float(p["cost_price"])
        d_lvl = d_map.get(pid, "Unknown")
        m_med = mkt_med.get(p["product_code"])
        if sell_f <= 0:
            items.append(
                {
                    "product_id": pid,
                    "product_code": p["product_code"],
                    "product_name": p["name"],
                    "current_selling_price": sell_f,
                    "latest_buying_cost": buy_f,
                    "demand_level": d_lvl,
                    "market_median_sell": float(m_med) if m_med is not None else None,
                    "margin_percent": None,
                    "action": "Maintain",
                    "suggested_selling_price": None,
                    "reason": "Insufficient pricing history",
                }
            )
            continue

        margin = (sell_f - buy_f) / sell_f * 100.0
        if margin < 10.0:
            target = float(math.ceil(buy_f / 0.80))
            if m_med is not None and float(m_med) > sell_f:
                target = float(min(target, math.ceil(float(m_med))))
            action, sug, reason = "Increase", round(target, 2), f"Margin compressed ({margin:.1f}% < 10%)"
        elif margin >= 35.0 and d_lvl == "High" and m_med is not None and sell_f > float(m_med) * 1.10:
            action, sug, reason = "Decrease", round(float(m_med) * 1.02, 2), "High margin (>=35%) & >10% above market median"
        else:
            action, sug, reason = "Maintain", None, "Margin and demand are balanced"

        items.append(
            {
                "product_id": pid,
                "product_code": p["product_code"],
                "product_name": p["name"],
                "current_selling_price": round(sell_f, 2),
                "latest_buying_cost": round(buy_f, 2),
                "demand_level": d_lvl,
                "market_median_sell": round(float(m_med), 2) if m_med is not None else None,
                "margin_percent": round(margin, 2),
                "action": action,
                "suggested_selling_price": sug,
                "reason": reason,
            }
        )

    return {
        "generated_at": now,
        "status": "ok",
        "currency": raw["business"].get("currency", "INR"),
        "warnings": [],
        "items": items,
    }


def predict_market_prices(registry: StationeryRegistry, area: Optional[str] = None) -> dict:
    now = datetime.now(timezone.utc).isoformat()
    schema = get_db_schema()
    engine = create_engine(get_postgres_connection_url(), pool_pre_ping=True)
    try:
        with engine.connect() as conn:
            df = pd.read_sql(
                text(
                    f"""
                    SELECT observed_date, product_code, product_name, market_name, area,
                           market_buying_price, market_selling_price
                    FROM {schema}.market_price_observations
                    ORDER BY observed_date ASC
                    """
                ),
                conn,
            )
    finally:
        engine.dispose()

    if df.empty:
        return {"forecast_month": None, "generated_at": now, "model_version": registry.model_version, "status": "insufficient_data", "warnings": ["No market observations recorded yet."], "items": []}

    df["Date"] = pd.to_datetime(df["observed_date"])
    df["Month"] = df["Date"].dt.to_period("M").dt.to_timestamp()
    forecast_month = (df["Date"].max().to_period("M") + 1).strftime("%Y-%m")
    m_month = df.groupby(["product_code", "product_name", "market_name", "area", "Month"], as_index=False).agg(
        Market_Buying_Price=("market_buying_price", "mean"),
        Market_Selling_Price=("market_selling_price", "mean"),
    )
    prod_month = m_month.groupby(["product_code", "Month"], as_index=False).agg(
        Prod_Avg_Buy=("Market_Buying_Price", "mean"),
        Prod_Avg_Sell=("Market_Selling_Price", "mean"),
    )
    m_month = m_month.merge(prod_month, on=["product_code", "Month"], how="left")
    if area:
        m_month = m_month[m_month["area"].str.lower().str.contains(area.strip().lower(), regex=False)]
    if m_month.empty:
        return {"forecast_month": forecast_month, "generated_at": now, "model_version": registry.model_version, "status": "insufficient_data", "warnings": ["No matching market observations."], "items": []}

    latest_rows = []
    for (pcode, pname, mname, ar), grp in m_month.groupby(["product_code", "product_name", "market_name", "area"]):
        grp = grp.sort_values("Month").reset_index(drop=True)
        last = grp.iloc[-1]
        mb, ms = float(last["Market_Buying_Price"]), float(last["Market_Selling_Price"])
        nm = (last["Month"].to_period("M") + 1).to_timestamp()
        latest_rows.append(
            {
                "product_code": pcode,
                "product_name": pname,
                "market_name": mname,
                "area": ar,
                "lag1_mbuy": mb,
                "lag1_msell": ms,
                "lag1_spread": ms - mb,
                "rolling_mbuy": float(grp["Market_Buying_Price"].mean()),
                "rolling_msell": float(grp["Market_Selling_Price"].mean()),
                "area_buy_diff": mb - float(last["Prod_Avg_Buy"]),
                "area_sell_diff": ms - float(last["Prod_Avg_Sell"]),
                "next_month_num": int(nm.month),
            }
        )
    mdf = pd.DataFrame(latest_rows)
    pred_mb = np.clip(registry.market_buy_model.predict(mdf[registry.market_buy_features]), 0.0, None) if registry.market_buy_model is not None else mdf["rolling_mbuy"].to_numpy()
    pred_ms = np.clip(registry.market_sell_model.predict(mdf[registry.market_sell_features]), 0.0, None) if registry.market_sell_model is not None else mdf["rolling_msell"].to_numpy()
    pred_ms = np.maximum(pred_ms, pred_mb)

    items = [
        {
            "product_code": r["product_code"],
            "product_name": r["product_name"],
            "market_name": r["market_name"],
            "area": r["area"],
            "forecast_month": forecast_month,
            "last_observed_buying_price": round(float(r["lag1_mbuy"]), 2),
            "last_observed_selling_price": round(float(r["lag1_msell"]), 2),
            "expected_market_buying_price": round(float(pred_mb[i]), 2),
            "expected_market_selling_price": round(float(pred_ms[i]), 2),
        }
        for i, r in mdf.iterrows()
    ]
    return {"forecast_month": forecast_month, "generated_at": now, "model_version": registry.model_version, "status": "ok", "warnings": [], "items": items}
