"""Feature engineering for SmartBiz monthly demand, stock-days, financials, and market prices."""

from __future__ import annotations

from typing import List, Tuple
import numpy as np
import pandas as pd

from .data_loader import SmartBizData


DEMAND_FEATURE_COLS: List[str] = [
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

MARKET_BUY_FEATURES: List[str] = [
    "lag1_mbuy",
    "lag1_msell",
    "lag1_spread",
    "rolling_mbuy",
    "area_buy_diff",
    "next_month_num",
]

MARKET_SELL_FEATURES: List[str] = [
    "lag1_msell",
    "lag1_mbuy",
    "lag1_spread",
    "rolling_msell",
    "area_sell_diff",
    "next_month_num",
]


def build_daily_stock_panel(data: SmartBizData) -> pd.DataFrame:
    """
    Reconstruct a continuous daily timeline per Product_ID from each product's
    first observed date through max_observed_date. Forward-fills Closing_Stock
    across days without movement so stockout days are counted accurately.
    """
    stock = data.stock.sort_values(["Product_ID", "Date"]).copy()
    demand = data.demand_daily.sort_values(["Product_ID", "Date"]).copy()
    max_date = data.max_observed_date

    # Compute running weighted-average unit cost per product by date from purchases
    if data.purchases is not None and not data.purchases.empty:
        purch = data.purchases.sort_values(["Product_ID", "Purchase_Date"]).copy()
        purch_daily = (
            purch.groupby(["Product_ID", "Purchase_Date"], as_index=False)
            .agg(
                Qty_Purchased=("Quantity_Purchased", "sum"),
                Purchase_Amt=("Total_Purchase_Amount", "sum"),
                Latest_Unit_Cost=("Buying_Price_Per_Unit", "last"),
            )
            .rename(columns={"Purchase_Date": "Date"})
        )
    else:
        purch_daily = pd.DataFrame(
            columns=["Product_ID", "Date", "Qty_Purchased", "Purchase_Amt", "Latest_Unit_Cost"]
        )

    daily_frames: List[pd.DataFrame] = []
    for _, p_row in data.product_catalog.iterrows():
        pid = p_row["Product_ID"]
        pname = p_row["Product_Name"]

        p_stock = stock[stock["Product_ID"] == pid].copy()
        p_dem = demand[demand["Product_ID"] == pid].copy()
        p_pur = purch_daily[purch_daily["Product_ID"] == pid].copy()

        start_candidates = []
        if not p_stock.empty:
            start_candidates.append(p_stock["Date"].min())
        if not p_dem.empty:
            start_candidates.append(p_dem["Date"].min())
        if not p_pur.empty:
            start_candidates.append(p_pur["Date"].min())
        if not start_candidates:
            continue

        start_date = min(start_candidates)
        cal = pd.DataFrame({"Date": pd.date_range(start_date, max_date, freq="D")})
        cal["Product_ID"] = pid
        cal["Product_Name"] = pname
        cal["Month"] = cal["Date"].dt.to_period("M").dt.to_timestamp()

        if not p_stock.empty:
            cal = cal.merge(
                p_stock[["Date", "Opening_Stock", "New_Stock", "Damaged_Quantity", "Closing_Stock"]],
                on="Date",
                how="left",
            )
            cal["Closing_Stock"] = cal["Closing_Stock"].ffill().fillna(0.0)
            cal["New_Stock"] = cal["New_Stock"].fillna(0.0)
            cal["Damaged_Quantity"] = cal["Damaged_Quantity"].fillna(0.0)
        else:
            cal["Closing_Stock"] = 0.0
            cal["New_Stock"] = 0.0
            cal["Damaged_Quantity"] = 0.0

        if not p_dem.empty:
            cal = cal.merge(
                p_dem[["Date", "Quantity_Sold", "Selling_Price", "Total_Sales"]],
                on="Date",
                how="left",
            )
            cal["Quantity_Sold"] = cal["Quantity_Sold"].fillna(0.0)
            cal["Total_Sales"] = cal["Total_Sales"].fillna(0.0)
            cal["Selling_Price"] = cal["Selling_Price"].ffill().bfill()
        else:
            cal["Quantity_Sold"] = 0.0
            cal["Total_Sales"] = 0.0
            cal["Selling_Price"] = np.nan

        if not p_pur.empty:
            cal = cal.merge(
                p_pur[["Date", "Qty_Purchased", "Purchase_Amt", "Latest_Unit_Cost"]],
                on="Date",
                how="left",
            )
            cal["Qty_Purchased"] = cal["Qty_Purchased"].fillna(0.0)
            cal["Purchase_Amt"] = cal["Purchase_Amt"].fillna(0.0)
            cum_q = cal["Qty_Purchased"].cumsum()
            cum_a = cal["Purchase_Amt"].cumsum()
            cal["Weighted_Unit_Cost"] = np.where(cum_q > 0, cum_a / cum_q, np.nan)
            cal["Weighted_Unit_Cost"] = cal["Weighted_Unit_Cost"].ffill().bfill()
            cal["Latest_Unit_Cost"] = cal["Latest_Unit_Cost"].ffill().bfill()
        else:
            cal["Qty_Purchased"] = 0.0
            cal["Purchase_Amt"] = 0.0
            cal["Weighted_Unit_Cost"] = np.nan
            cal["Latest_Unit_Cost"] = np.nan

        # A day counts as in-stock if Closing_Stock > 0 OR item sold/received that day
        prev_close = cal["Closing_Stock"].shift(1).fillna(0.0)
        cal["In_Stock_Day"] = (
            (cal["Closing_Stock"] > 0)
            | (cal["Quantity_Sold"] > 0)
            | (cal["New_Stock"] > 0)
            | (prev_close > 0)
        ).astype(int)
        cal["Stockout_Day"] = (cal["In_Stock_Day"] == 0).astype(int)
        cal["Daily_COGS"] = cal["Quantity_Sold"] * cal["Weighted_Unit_Cost"].fillna(0.0)
        daily_frames.append(cal)

    if not daily_frames:
        return pd.DataFrame()
    return pd.concat(daily_frames, ignore_index=True)


def build_monthly_product_panel(data: SmartBizData, daily_panel: pd.DataFrame) -> pd.DataFrame:
    """
    Aggregate continuous daily records into monthly features per Product_ID.
    Preserves zero-sale active months so averages and trends are never biased upward.
    """
    if daily_panel.empty:
        return pd.DataFrame()

    monthly = (
        daily_panel.groupby(["Product_ID", "Product_Name", "Month"], as_index=False)
        .agg(
            Quantity_Sold=("Quantity_Sold", "sum"),
            Total_Sales=("Total_Sales", "sum"),
            Monthly_COGS=("Daily_COGS", "sum"),
            New_Stock=("New_Stock", "sum"),
            Damaged_Quantity=("Damaged_Quantity", "sum"),
            Calendar_Days=("Date", "count"),
            In_Stock_Days=("In_Stock_Day", "sum"),
            Stockout_Days=("Stockout_Day", "sum"),
            Month_End_Stock=("Closing_Stock", "last"),
            Avg_Buying_Cost=("Weighted_Unit_Cost", "last"),
            Latest_Buying_Cost=("Latest_Unit_Cost", "last"),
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
        monthly["Calendar_Days"] > 0,
        monthly["In_Stock_Days"] / monthly["Calendar_Days"],
        0.0,
    )
    monthly["Effective_Daily_Rate"] = np.where(
        monthly["In_Stock_Days"] > 0,
        monthly["Quantity_Sold"] / monthly["In_Stock_Days"],
        0.0,
    )

    # Stockout-adjusted demand: scales observed sales only when >= 7 in-stock days exist,
    # capped at 1.5x to avoid unrealistic extrapolation on near-empty months.
    scale_factor = np.where(
        (monthly["In_Stock_Days"] >= 7) & (monthly["In_Stock_Days"] < monthly["Calendar_Days"]),
        (monthly["Calendar_Days"] / monthly["In_Stock_Days"]).clip(upper=1.5),
        1.0,
    )
    monthly["Stockout_Adjusted_Demand"] = monthly["Quantity_Sold"] * scale_factor

    monthly["Margin_Pct"] = np.where(
        monthly["Avg_Selling_Price"] > 0,
        (monthly["Avg_Selling_Price"] - monthly["Avg_Buying_Cost"].fillna(0.0))
        / monthly["Avg_Selling_Price"]
        * 100.0,
        0.0,
    )
    monthly["Month_Num"] = monthly["Month"].dt.month
    monthly["Months_Active_So_Far"] = monthly.groupby("Product_ID").cumcount() + 1
    return monthly


def build_demand_feature_frame(monthly_panel: pd.DataFrame) -> pd.DataFrame:
    """
    Build leak-free features at month t to predict month t+1.
    Includes rows with Target_Next_Month_Qty (for training/eval) and the latest month
    with NaN target (for forecasting the unseen future month).
    """
    if monthly_panel.empty:
        return pd.DataFrame()

    rows = []
    for pid, grp in monthly_panel.groupby("Product_ID"):
        grp = grp.sort_values("Month").reset_index(drop=True)
        qty_hist: List[float] = []
        for idx, row in grp.iterrows():
            qty_hist.append(float(row["Quantity_Sold"]))
            rolling_mean = float(np.mean(qty_hist))
            momentum = float(qty_hist[-1] - qty_hist[-2]) if len(qty_hist) >= 2 else 0.0
            next_month = (row["Month"].to_period("M") + 1).to_timestamp()
            target = (
                float(grp.loc[idx + 1, "Quantity_Sold"])
                if idx + 1 < len(grp)
                else np.nan
            )
            rows.append(
                {
                    "Product_ID": pid,
                    "Product_Name": row["Product_Name"],
                    "Feature_Month": row["Month"],
                    "Target_Month": next_month,
                    "lag1_qty": float(row["Quantity_Sold"]),
                    "lag1_adj_qty": float(row["Stockout_Adjusted_Demand"]),
                    "rolling_mean_qty": rolling_mean,
                    "qty_momentum": momentum,
                    "in_stock_rate": float(row["In_Stock_Rate"]),
                    "effective_daily_rate": float(row["Effective_Daily_Rate"]),
                    "avg_selling_price": float(row["Avg_Selling_Price"]) if pd.notna(row["Avg_Selling_Price"]) else 0.0,
                    "avg_buying_cost": float(row["Avg_Buying_Cost"]) if pd.notna(row["Avg_Buying_Cost"]) else 0.0,
                    "margin_pct": float(row["Margin_Pct"]) if pd.notna(row["Margin_Pct"]) else 0.0,
                    "month_end_stock": float(row["Month_End_Stock"]),
                    "months_active": int(row["Months_Active_So_Far"]),
                    "next_month_num": int(next_month.month),
                    "Target_Next_Month_Qty": target,
                }
            )
    return pd.DataFrame(rows)


def build_market_price_feature_frame(market: pd.DataFrame) -> pd.DataFrame:
    """
    Build monthly (Product_ID, Market_Name, Area) features for admin market-price forecasting.
    """
    if market is None or market.empty:
        return pd.DataFrame()

    m_month = (
        market.groupby(["Product_ID", "Product_Name", "Market_Name", "Area", "Month"], as_index=False)
        .agg(
            Market_Buying_Price=("Market_Buying_Price", "mean"),
            Market_Selling_Price=("Market_Selling_Price", "mean"),
        )
        .sort_values(["Product_ID", "Market_Name", "Area", "Month"])
        .reset_index(drop=True)
    )

    # Product-month global averages to capture relative market positioning
    prod_month = (
        m_month.groupby(["Product_ID", "Month"], as_index=False)
        .agg(
            Prod_Avg_Buy=("Market_Buying_Price", "mean"),
            Prod_Avg_Sell=("Market_Selling_Price", "mean"),
        )
    )
    m_month = m_month.merge(prod_month, on=["Product_ID", "Month"], how="left")

    rows = []
    keys = ["Product_ID", "Product_Name", "Market_Name", "Area"]
    for key_vals, grp in m_month.groupby(keys):
        grp = grp.sort_values("Month").reset_index(drop=True)
        buy_hist: List[float] = []
        sell_hist: List[float] = []
        for idx, row in grp.iterrows():
            mb = float(row["Market_Buying_Price"])
            ms = float(row["Market_Selling_Price"])
            buy_hist.append(mb)
            sell_hist.append(ms)
            next_month = (row["Month"].to_period("M") + 1).to_timestamp()
            t_buy = float(grp.loc[idx + 1, "Market_Buying_Price"]) if idx + 1 < len(grp) else np.nan
            t_sell = float(grp.loc[idx + 1, "Market_Selling_Price"]) if idx + 1 < len(grp) else np.nan
            rows.append(
                {
                    **dict(zip(keys, key_vals)),
                    "Feature_Month": row["Month"],
                    "Target_Month": next_month,
                    "lag1_mbuy": mb,
                    "lag1_msell": ms,
                    "lag1_spread": ms - mb,
                    "rolling_mbuy": float(np.mean(buy_hist)),
                    "rolling_msell": float(np.mean(sell_hist)),
                    "area_buy_diff": mb - float(row["Prod_Avg_Buy"]),
                    "area_sell_diff": ms - float(row["Prod_Avg_Sell"]),
                    "next_month_num": int(next_month.month),
                    "Observed_Months": len(buy_hist),
                    "Target_Next_MBuy": t_buy,
                    "Target_Next_MSell": t_sell,
                }
            )
    return pd.DataFrame(rows)
