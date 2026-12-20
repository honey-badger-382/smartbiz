"""Inference pipeline loading saved Joblib models to produce all SmartBiz SRS outputs."""

from __future__ import annotations

from pathlib import Path
from typing import Any, Dict, List, Optional

import joblib
import numpy as np
import pandas as pd

from .data_loader import SmartBizData, load_smartbiz_data
from .features import (
    build_daily_stock_panel,
    build_demand_feature_frame,
    build_market_price_feature_frame,
    build_monthly_product_panel,
)
from .train import assign_performance_tier, train_all_models


def load_or_train_bundle(data_dir: Path | str, models_dir: Path | str, force_retrain: bool = False) -> Dict[str, Any]:
    bundle_path = Path(models_dir) / "smartbiz_models.joblib"
    if force_retrain or not bundle_path.exists():
        return train_all_models(data_dir, models_dir)
    return joblib.load(bundle_path)


def predict_all(
    data_dir: Path | str,
    models_dir: Path | str,
    results_dir: Optional[Path | str] = None,
    confirmed_incoming: Optional[Dict[str, float]] = None,
    force_retrain: bool = False,
) -> Dict[str, Any]:
    """Run end-to-end SmartBiz predictions using the trained Joblib model bundle."""
    bundle = load_or_train_bundle(data_dir, models_dir, force_retrain=force_retrain)
    data: SmartBizData = load_smartbiz_data(data_dir)
    incoming_map = confirmed_incoming or {}

    daily_panel = build_daily_stock_panel(data)
    monthly_panel = build_monthly_product_panel(data, daily_panel)
    demand_feat_df = build_demand_feature_frame(monthly_panel)

    # Latest feature row per Product_ID (Target_Next_Month_Qty is NaN)
    latest_feat = (
        demand_feat_df.sort_values(["Product_ID", "Feature_Month"])
        .groupby("Product_ID", as_index=False)
        .tail(1)
        .reset_index(drop=True)
    )

    total_sold_by_pid = (
        monthly_panel.groupby("Product_ID")["Quantity_Sold"].sum().to_dict()
        if not monthly_panel.empty
        else {}
    )

    # 1) Demand Forecast
    demand_model = bundle.get("demand_model")
    demand_features = bundle.get("demand_features", [])
    rel_unc = float(bundle.get("demand_rel_uncertainty", 0.20))

    if demand_model is not None and not latest_feat.empty:
        raw_ml_preds = np.clip(demand_model.predict(latest_feat[demand_features]), 0.0, None)
    else:
        raw_ml_preds = latest_feat["rolling_mean_qty"].to_numpy(dtype=float) if not latest_feat.empty else np.array([])

    demand_rows: List[Dict[str, Any]] = []
    for idx, row in latest_feat.iterrows():
        pid = row["Product_ID"]
        pname = row["Product_Name"]
        months_obs = int(row["months_active"])
        total_sold = float(total_sold_by_pid.get(pid, 0.0))
        in_stock_rate = float(row["in_stock_rate"])

        if total_sold <= 0.0:
            expected = 0.0
            low = 0.0
            high = 0.0
            method_used = "Zero-sales guard"
            quality_flag = "Zero sales across observed history"
        elif months_obs < 2 or demand_model is None:
            # Cold-start / insufficient history fallback using stockout-adjusted rate
            expected = float(max(0.0, row["lag1_adj_qty"]))
            spread = max(1.0, expected * 0.35)
            low = max(0.0, expected - spread)
            high = expected + spread
            method_used = "Cold-start fallback (< 2 months)"
            quality_flag = "Insufficient history (< 2 months); high uncertainty"
        else:
            ml_val = float(raw_ml_preds[idx])
            adj_recent = float(row["lag1_adj_qty"])
            # If product suffered notable stockout in last month, ensure ML doesn't underpredict below adjusted signal blend
            if in_stock_rate < 0.90 and adj_recent > ml_val:
                expected = 0.70 * ml_val + 0.30 * adj_recent
                quality_flag = "Stockout-affected recent month; adjusted upward"
            else:
                expected = ml_val
                quality_flag = (
                    "Limited history (< 12 months)"
                    if months_obs < 12
                    else "Sufficient history"
                )
            spread = max(1.0, expected * rel_unc)
            low = max(0.0, expected - spread)
            high = expected + spread
            method_used = f"ML ({bundle.get('demand_model_name')})"

        demand_rows.append({
            "Product_ID": pid,
            "Product_Name": pname,
            "Demand_Low": round(low, 2),
            "Demand_Expected": round(expected, 2),
            "Demand_High": round(high, 2),
            "Forecast_Month": data.forecast_month,
            "Data_Source": data.demand_source,
            "Observed_Months": months_obs,
            "Method": method_used,
            "Data_Quality_Status": quality_flag,
        })

    demand_forecast = pd.DataFrame(demand_rows)

    # 2) Purchase Recommendation (SRS Appendix A formula)
    latest_stock = (
        data.stock.sort_values(["Product_ID", "Date"])
        .groupby("Product_ID", as_index=False)
        .tail(1)[["Product_ID", "Closing_Stock"]]
    )
    latest_cost = (
        monthly_panel.sort_values(["Product_ID", "Month"])
        .groupby("Product_ID", as_index=False)
        .tail(1)[["Product_ID", "Latest_Buying_Cost", "Avg_Buying_Cost", "Avg_Selling_Price"]]
    )

    rec = demand_forecast.merge(latest_stock, on="Product_ID", how="left").merge(
        latest_cost, on="Product_ID", how="left"
    )
    rec["Usable_Stock"] = rec["Closing_Stock"].fillna(0.0).clip(lower=0.0)
    rec["Confirmed_Incoming_Stock"] = rec["Product_ID"].map(lambda p: float(incoming_map.get(p, 0.0))).clip(lower=0.0)
    rec["Safety_Stock"] = np.where(
        rec["Demand_Expected"] > 0,
        np.ceil(rec["Demand_Expected"] * 0.10),
        0.0,
    )
    rec["Recommended_Purchase"] = (
        rec["Demand_Expected"]
        + rec["Safety_Stock"]
        - rec["Usable_Stock"]
        - rec["Confirmed_Incoming_Stock"]
    ).clip(lower=0.0).apply(np.ceil)
    rec["Expected_Buying_Price"] = rec["Latest_Buying_Cost"].fillna(rec["Avg_Buying_Cost"]).fillna(0.0).round(2)
    rec["Estimated_Purchase_Cost"] = (rec["Recommended_Purchase"] * rec["Expected_Buying_Price"]).round(2)

    # 3) Product Performance & Removal Advice
    perf = assign_performance_tier(monthly_panel)
    perf_model = bundle.get("perf_model")
    perf_features = bundle.get("perf_features", [])
    if perf_model is not None and not perf.empty:
        ml_tiers = perf_model.predict(perf[perf_features])
        ml_probs = perf_model.predict_proba(perf[perf_features]).max(axis=1)
        perf["ML_Predicted_Tier"] = ml_tiers
        perf["ML_Confidence"] = np.round(ml_probs, 3)
    else:
        perf["ML_Predicted_Tier"] = perf["Rule_Tier"] if not perf.empty else []
        perf["ML_Confidence"] = np.nan

    recommendations: List[str] = []
    for _, r in perf.iterrows():
        tier = r["Rule_Tier"]
        trend = float(r["Recent_Trend_Change"])
        months_obs = int(r["Observed_Months"])
        total_sold = float(r["Total_Sold"])
        stockouts = int(r["Total_Stockout_Days"])
        if total_sold == 0:
            recommendations.append("Zero sales; consider discontinuing/discounting — owner decides")
        elif months_obs < 2:
            recommendations.append("New item (< 2 months); monitor before changing stock policy")
        elif tier == "High" and trend >= 0:
            recommendations.append("Increase stock; fast-moving product")
        elif trend < 0 and tier in ("Low", "Very low"):
            recommendations.append("Declining low-volume item; reduce order or consider discontinuing")
        elif trend < 0:
            recommendations.append("Review declining trend; monitor before reducing" + (" (stockout-affected)" if stockouts > 0 else ""))
        elif tier == "Low":
            recommendations.append("Reduce order size and monitor demand")
        else:
            recommendations.append("Maintain current stock level")

    perf["Demand_Level"] = perf["Rule_Tier"]
    perf["Recommendation"] = recommendations
    perf["Note"] = "Model-assisted rule; owner makes final removal decision"
    perf_out = perf[[
        "Product_ID",
        "Product_Name",
        "Observed_Months",
        "Recent_Monthly_Average",
        "Stockout_Adjusted_Average",
        "Recent_Trend_Change",
        "Total_Stockout_Days",
        "Avg_In_Stock_Rate",
        "Demand_Level",
        "ML_Predicted_Tier",
        "ML_Confidence",
        "Recommendation",
        "Note",
    ]].copy()

    # 4) Stock Completion Days (daily history, stockout-aware)
    recent_cutoff = data.max_observed_date - pd.Timedelta(days=29)
    recent_daily = daily_panel[daily_panel["Date"] >= recent_cutoff].copy()
    daily_agg = (
        recent_daily.groupby(["Product_ID", "Product_Name"], as_index=False)
        .agg(
            Recent_30d_Sold=("Quantity_Sold", "sum"),
            In_Stock_Days=("In_Stock_Day", "sum"),
            Stockout_Days=("Stockout_Day", "sum"),
        )
    )
    stock_days = (
        data.product_catalog
        .merge(latest_stock, on="Product_ID", how="left")
        .merge(daily_agg, on=["Product_ID", "Product_Name"], how="left")
    )
    stock_days["Closing_Stock"] = stock_days["Closing_Stock"].fillna(0.0)
    stock_days["Recent_30d_Sold"] = stock_days["Recent_30d_Sold"].fillna(0.0)
    stock_days["In_Stock_Days"] = stock_days["In_Stock_Days"].fillna(0).astype(int)
    stock_days["Stockout_Days"] = stock_days["Stockout_Days"].fillna(0).astype(int)

    avg_daily_rates: List[float] = []
    days_left_list: List[float] = []
    runout_dates: List[str] = []
    statuses: List[str] = []

    for _, r in stock_days.iterrows():
        closing = float(r["Closing_Stock"])
        sold_30 = float(r["Recent_30d_Sold"])
        in_days = int(r["In_Stock_Days"])
        out_days = int(r["Stockout_Days"])

        if closing <= 0:
            rate = sold_30 / in_days if in_days > 0 else 0.0
            avg_daily_rates.append(round(rate, 4))
            days_left_list.append(0.0)
            runout_dates.append(data.max_observed_date.strftime("%Y-%m-%d"))
            statuses.append("Out of stock now")
        elif in_days < 7:
            avg_daily_rates.append(0.0)
            days_left_list.append(np.nan)
            runout_dates.append("")
            statuses.append("Cannot estimate: insufficient in-stock history (< 7 days)")
        elif sold_30 <= 0:
            avg_daily_rates.append(0.0)
            days_left_list.append(np.nan)
            runout_dates.append("")
            statuses.append("Cannot estimate: zero recent sales")
        else:
            rate = sold_30 / in_days
            days_left = closing / rate
            runout_dt = (data.max_observed_date + pd.Timedelta(days=int(round(days_left)))).strftime("%Y-%m-%d")
            avg_daily_rates.append(round(rate, 4))
            days_left_list.append(round(days_left, 1))
            runout_dates.append(runout_dt)
            statuses.append(
                "Estimated from in-stock daily rate (stockout days excluded)"
                if out_days > 0
                else "Estimated from recent 30-day rate"
            )

    stock_days["Average_Daily_Sales"] = avg_daily_rates
    stock_days["Days_Until_Stockout"] = days_left_list
    stock_days["Likely_Runout_Date"] = runout_dates
    stock_days["Estimate_Status"] = statuses

    # 5) Monthly Financial Component Forecast (SRS Section 4 #3 & Appendix A)
    latest_month = monthly_panel["Month"].max() if not monthly_panel.empty else pd.NaT
    prev_sales = float(monthly_panel.loc[monthly_panel["Month"] == latest_month, "Total_Sales"].sum()) if pd.notna(latest_month) else np.nan
    prev_cogs = float(monthly_panel.loc[monthly_panel["Month"] == latest_month, "Monthly_COGS"].sum()) if pd.notna(latest_month) else np.nan

    fin_merge = rec.merge(
        latest_cost[["Product_ID", "Avg_Buying_Cost", "Avg_Selling_Price"]],
        on="Product_ID",
        how="left",
        suffixes=("", "_dup"),
    )
    if data.sales is not None and not data.sales.empty:
        exp_sales_rev = float((fin_merge["Demand_Expected"] * fin_merge["Avg_Selling_Price"].fillna(0.0)).sum())
    else:
        exp_sales_rev = np.nan

    if data.purchases is not None and not data.purchases.empty:
        exp_cogs = float((fin_merge["Demand_Expected"] * fin_merge["Avg_Buying_Cost"].fillna(0.0)).sum())
        exp_purchase_budget = float(fin_merge["Estimated_Purchase_Cost"].sum())
    else:
        exp_cogs = np.nan
        exp_purchase_budget = np.nan

    exp_model = bundle.get("expense_model")
    if data.expenses is not None and not data.expenses.empty:
        m_exp = data.expenses.groupby("Month")["Amount"].sum().sort_index()
        prev_exp = float(m_exp.iloc[-1])
        if exp_model is not None:
            next_t = pd.DataFrame({"t_idx": [float(len(m_exp))]})
            exp_opex = float(max(0.0, exp_model.predict(next_t)[0]))
        else:
            exp_opex = float(m_exp.tail(3).mean())
    else:
        prev_exp = np.nan
        exp_opex = np.nan

    exp_gross_profit = exp_sales_rev - exp_cogs if pd.notna(exp_sales_rev) and pd.notna(exp_cogs) else np.nan
    exp_net_profit = exp_gross_profit - exp_opex if pd.notna(exp_gross_profit) and pd.notna(exp_opex) else np.nan
    profit_margin_pct = (exp_net_profit / exp_sales_rev * 100.0) if pd.notna(exp_net_profit) and exp_sales_rev > 0 else np.nan
    expense_pct = (exp_opex / exp_sales_rev * 100.0) if pd.notna(exp_opex) and exp_sales_rev > 0 else np.nan
    mom_sales_pct = ((exp_sales_rev - prev_sales) / prev_sales * 100.0) if pd.notna(exp_sales_rev) and pd.notna(prev_sales) and prev_sales > 0 else np.nan

    financial_df = pd.DataFrame([{
        "Forecast_Month": data.forecast_month,
        "Expected_Sales_Revenue": round(exp_sales_rev, 2) if pd.notna(exp_sales_rev) else np.nan,
        "Expected_COGS": round(exp_cogs, 2) if pd.notna(exp_cogs) else np.nan,
        "Expected_Gross_Profit": round(exp_gross_profit, 2) if pd.notna(exp_gross_profit) else np.nan,
        "Expected_Operating_Expenses": round(exp_opex, 2) if pd.notna(exp_opex) else np.nan,
        "Expected_Net_Profit": round(exp_net_profit, 2) if pd.notna(exp_net_profit) else np.nan,
        "Expected_Purchase_Budget": round(exp_purchase_budget, 2) if pd.notna(exp_purchase_budget) else np.nan,
        "Profit_Margin_Pct": round(profit_margin_pct, 2) if pd.notna(profit_margin_pct) else np.nan,
        "Expense_Pct": round(expense_pct, 2) if pd.notna(expense_pct) else np.nan,
        "Previous_Month_Sales": round(prev_sales, 2) if pd.notna(prev_sales) else np.nan,
        "Previous_Month_Expenses": round(prev_exp, 2) if pd.notna(prev_exp) else np.nan,
        "MoM_Sales_Change_Pct": round(mom_sales_pct, 2) if pd.notna(mom_sales_pct) else np.nan,
        "Note": "COGS is based on expected units sold; Purchase Budget is cash outflow for recommended restocking.",
    }])

    # 6) Owner Selling-Price Review (SRS Section 4 #5)
    market_ctx = pd.DataFrame(columns=["Product_ID", "Market_Median_Sell"])
    if data.market is not None and not data.market.empty:
        latest_m_dt = data.market["Month"].max()
        market_ctx = (
            data.market[data.market["Month"] == latest_m_dt]
            .groupby("Product_ID", as_index=False)["Market_Selling_Price"]
            .median()
            .rename(columns={"Market_Selling_Price": "Market_Median_Sell"})
        )

    if data.sales is not None and not data.sales.empty and data.purchases is not None and not data.purchases.empty:
        latest_sell_df = (
            data.sales.sort_values(["Product_ID", "Date"])
            .groupby("Product_ID", as_index=False)
            .agg(
                Current_Selling_Price=("Selling_Price", "last"),
                Average_Selling_Price=("Selling_Price", "mean"),
            )
        )
        latest_buy_df = (
            data.purchases.sort_values(["Product_ID", "Purchase_Date"])
            .groupby("Product_ID", as_index=False)
            .agg(
                Latest_Buying_Cost=("Buying_Price_Per_Unit", "last"),
                Average_Buying_Cost=("Buying_Price_Per_Unit", "mean"),
            )
        )
        price_df = (
            data.product_catalog
            .merge(latest_sell_df, on="Product_ID", how="left")
            .merge(latest_buy_df, on="Product_ID", how="left")
            .merge(perf_out[["Product_ID", "Demand_Level"]], on="Product_ID", how="left")
            .merge(market_ctx, on="Product_ID", how="left")
        )

        actions, suggested, reasons = [], [], []
        for _, r in price_df.iterrows():
            cur_sell = r["Current_Selling_Price"]
            cur_buy = r["Latest_Buying_Cost"]
            d_lvl = r["Demand_Level"]
            mkt_med = r["Market_Median_Sell"]

            if pd.isna(cur_sell) or pd.isna(cur_buy) or cur_sell <= 0:
                actions.append("Maintain")
                suggested.append(np.nan)
                reasons.append("Insufficient sales/cost history to suggest a price change")
                continue

            cur_margin = (cur_sell - cur_buy) / cur_sell * 100.0
            if cur_margin < 10.0:
                target_p = float(np.ceil(cur_buy / 0.80))
                if pd.notna(mkt_med) and mkt_med > cur_sell:
                    target_p = float(min(target_p, np.ceil(mkt_med)))
                actions.append("Increase")
                suggested.append(round(target_p, 2))
                reasons.append(f"Latest margin compressed to {cur_margin:.1f}% (<10%) after cost increase")
            elif (
                cur_margin >= 35.0
                and d_lvl == "High"
                and pd.notna(mkt_med)
                and cur_sell > mkt_med * 1.10
            ):
                actions.append("Decrease")
                suggested.append(round(float(mkt_med * 1.02), 2))
                reasons.append("High margin (>=35%) and selling >10% above market median on high-demand item")
            elif d_lvl in ("Low", "Very low"):
                actions.append("Maintain")
                suggested.append(np.nan)
                reasons.append("Healthy margin; low sales alone does not trigger price decrease")
            else:
                actions.append("Maintain")
                suggested.append(np.nan)
                reasons.append("Margin and demand are balanced; owner decides")

        price_df["Gross_Margin_Per_Unit"] = (price_df["Current_Selling_Price"] - price_df["Latest_Buying_Cost"]).round(2)
        price_df["Margin_Percent"] = np.where(
            price_df["Current_Selling_Price"] > 0,
            (price_df["Gross_Margin_Per_Unit"] / price_df["Current_Selling_Price"] * 100.0).round(2),
            np.nan,
        )
        price_df["Action"] = actions
        price_df["Suggested_Selling_Price"] = suggested
        price_df["Reason"] = reasons
    else:
        price_df = pd.DataFrame(columns=[
            "Product_ID", "Product_Name", "Current_Selling_Price", "Latest_Buying_Cost",
            "Gross_Margin_Per_Unit", "Margin_Percent", "Action", "Suggested_Selling_Price", "Reason"
        ])

    # 7) Admin Market-Price Forecast (Separate Data Stream)
    if data.market is not None and not data.market.empty:
        m_feat = build_market_price_feature_frame(data.market)
        m_latest = (
            m_feat.sort_values(["Product_ID", "Market_Name", "Area", "Feature_Month"])
            .groupby(["Product_ID", "Market_Name", "Area"], as_index=False)
            .tail(1)
            .reset_index(drop=True)
        )
        mb_model = bundle.get("market_buy_model")
        ms_model = bundle.get("market_sell_model")
        mb_feats = bundle.get("market_buy_features", [])
        ms_feats = bundle.get("market_sell_features", [])

        if mb_model is not None and not m_latest.empty:
            pred_mb = np.clip(mb_model.predict(m_latest[mb_feats]), 0.0, None)
            mb_method = f"ML ({bundle.get('market_buy_model_name')})"
        else:
            pred_mb = m_latest["rolling_mbuy"].to_numpy(dtype=float) if not m_latest.empty else np.array([])
            mb_method = "Fallback rolling mean"

        if ms_model is not None and not m_latest.empty:
            pred_ms = np.clip(ms_model.predict(m_latest[ms_feats]), 0.0, None)
            ms_method = f"ML ({bundle.get('market_sell_model_name')})"
        else:
            pred_ms = m_latest["rolling_msell"].to_numpy(dtype=float) if not m_latest.empty else np.array([])
            ms_method = "Fallback rolling mean"

        # Ensure predicted market selling >= buying
        pred_ms = np.maximum(pred_ms, pred_mb)

        market_out = pd.DataFrame({
            "Product_ID": m_latest["Product_ID"],
            "Product_Name": m_latest["Product_Name"],
            "Market_Name": m_latest["Market_Name"],
            "Area": m_latest["Area"],
            "Forecast_Month": data.forecast_month,
            "Last_Observed_Buying_Price": m_latest["lag1_mbuy"].round(2),
            "Last_Observed_Selling_Price": m_latest["lag1_msell"].round(2),
            "Expected_Market_Buying_Price": np.round(pred_mb, 2),
            "Expected_Market_Selling_Price": np.round(pred_ms, 2),
            "Observed_Months": m_latest["Observed_Months"],
            "Method": f"Buy: {mb_method} | Sell: {ms_method}",
        })

        missing_in_mkt = sorted(set(data.product_catalog["Product_ID"]) - set(data.market["Product_ID"]))
        if missing_in_mkt:
            data.warnings.append(
                f"Products without market price observations (skipped in 07_market_price_forecast): {missing_in_mkt}"
            )
    else:
        market_out = pd.DataFrame(columns=[
            "Product_ID", "Product_Name", "Market_Name", "Area", "Forecast_Month",
            "Last_Observed_Buying_Price", "Last_Observed_Selling_Price",
            "Expected_Market_Buying_Price", "Expected_Market_Selling_Price",
            "Observed_Months", "Method"
        ])

    eval_df = pd.DataFrame(bundle.get("evaluation_report", []))

    outputs = {
        "01_demand_forecast": demand_forecast,
        "02_purchase_recommendation": rec[[
            "Product_ID", "Product_Name", "Demand_Low", "Demand_Expected", "Demand_High",
            "Forecast_Month", "Data_Source", "Observed_Months", "Closing_Stock",
            "Usable_Stock", "Confirmed_Incoming_Stock", "Safety_Stock",
            "Recommended_Purchase", "Expected_Buying_Price", "Estimated_Purchase_Cost",
        ]],
        "03_product_performance": perf_out,
        "04_stock_completion_days": stock_days[[
            "Product_ID", "Product_Name", "Closing_Stock", "Recent_30d_Sold",
            "In_Stock_Days", "Stockout_Days", "Average_Daily_Sales",
            "Days_Until_Stockout", "Likely_Runout_Date", "Estimate_Status",
        ]],
        "05_financial_component_forecast": financial_df,
        "06_owner_price_review": price_df,
        "07_market_price_forecast": market_out,
        "08_model_evaluation_report": eval_df,
    }

    if results_dir is not None:
        out_path = Path(results_dir)
        out_path.mkdir(parents=True, exist_ok=True)
        for name, df in outputs.items():
            df.to_csv(out_path / f"{name}.csv", index=False)

    return {
        "outputs": outputs,
        "warnings": data.warnings,
        "model_version": bundle.get("model_version"),
        "trained_at_utc": bundle.get("trained_at_utc"),
    }
