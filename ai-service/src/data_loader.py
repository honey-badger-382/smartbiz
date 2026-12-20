"""Data loading, validation, cleaning, and edge-case normalization for SmartBiz CSVs."""

from __future__ import annotations

from dataclasses import dataclass
from pathlib import Path
from typing import Dict, Iterable, List, Optional, Tuple
import warnings

import numpy as np
import pandas as pd


REQUIRED_COLUMNS: Dict[str, List[str]] = {
    "stock": [
        "Date",
        "Product_ID",
        "Product_Name",
        "Opening_Stock",
        "New_Stock",
        "Quantity_Sold",
        "Damaged_Quantity",
        "Closing_Stock",
    ],
    "sales": [
        "Date",
        "Product_ID",
        "Product_Name",
        "Quantity_Sold",
        "Selling_Price",
        "Total_Sales",
    ],
    "purchases": [
        "Purchase_Date",
        "Product_ID",
        "Product_Name",
        "Quantity_Purchased",
        "Buying_Price_Per_Unit",
        "Total_Purchase_Amount",
    ],
    "expenses": ["Date", "Expense_Category", "Amount"],
    "products": [
        "Product_ID",
        "Product_Name",
        "Quantity_Purchased",
        "Available_In_Inventory",
        "Quantity_Sold",
    ],
    "market": [
        "Date",
        "Product_ID",
        "Product_Name",
        "Market_Name",
        "Area",
        "Market_Buying_Price",
        "Market_Selling_Price",
    ],
}

ALLOWED_EXPENSE_CATEGORIES = {
    "Electricity",
    "Rent",
    "Travelling Charges",
    "Other",
}


@dataclass
class SmartBizData:
    """Validated and normalized SmartBiz tables plus data-quality diagnostics."""

    stock: pd.DataFrame
    sales: Optional[pd.DataFrame]
    purchases: Optional[pd.DataFrame]
    expenses: Optional[pd.DataFrame]
    products: Optional[pd.DataFrame]
    market: Optional[pd.DataFrame]
    product_catalog: pd.DataFrame
    demand_daily: pd.DataFrame
    demand_source: str
    max_observed_date: pd.Timestamp
    forecast_month: str
    warnings: List[str]


def _read_csv_if_exists(path: Path, required: bool, warns: List[str]) -> Optional[pd.DataFrame]:
    if not path.exists():
        if required:
            raise FileNotFoundError(f"Missing required dataset file: {path}")
        warns.append(f"Optional dataset missing: {path.name}; fallback/skip rules applied.")
        return None
    df = pd.read_csv(path)
    df.columns = [str(c).strip() for c in df.columns]
    return df


def _validate_columns(df: pd.DataFrame, expected: Iterable[str], filename: str) -> None:
    missing = [c for c in expected if c not in df.columns]
    if missing:
        raise ValueError(f"{filename} is missing required columns: {missing}")


def _clean_string_series(series: pd.Series) -> pd.Series:
    return series.astype(str).str.strip().replace({"nan": "", "None": "", "": np.nan})


def _clean_dates(df: pd.DataFrame, date_col: str, filename: str, warns: List[str]) -> pd.DataFrame:
    out = df.copy()
    parsed = pd.to_datetime(out[date_col], errors="coerce")
    bad = int(parsed.isna().sum())
    if bad > 0:
        warns.append(f"{filename}: dropped {bad} row(s) with invalid {date_col}.")
    out[date_col] = parsed
    out = out.dropna(subset=[date_col]).copy()
    out["Month"] = out[date_col].dt.to_period("M").dt.to_timestamp()
    return out


def _coerce_non_negative(
    df: pd.DataFrame, cols: Iterable[str], filename: str, warns: List[str]
) -> pd.DataFrame:
    out = df.copy()
    for col in cols:
        numeric = pd.to_numeric(out[col], errors="coerce")
        invalid_cnt = int(numeric.isna().sum())
        neg_cnt = int((numeric < 0).sum())
        if invalid_cnt > 0:
            warns.append(f"{filename}: coerced {invalid_cnt} non-numeric value(s) in {col} to 0.")
        if neg_cnt > 0:
            warns.append(f"{filename}: clipped {neg_cnt} negative value(s) in {col} to 0.")
        out[col] = numeric.fillna(0.0).clip(lower=0.0)
    return out


def _resolve_canonical_names(tables: List[Tuple[str, Optional[pd.DataFrame]]]) -> pd.DataFrame:
    """Resolve stable Product_ID -> latest non-empty Product_Name across all tables."""
    records: List[pd.DataFrame] = []
    for date_col, df in tables:
        if df is None or df.empty:
            continue
        if "Product_ID" not in df.columns or "Product_Name" not in df.columns:
            continue
        sub = df[["Product_ID", "Product_Name"]].copy()
        sub["Product_ID"] = _clean_string_series(sub["Product_ID"])
        sub["Product_Name"] = _clean_string_series(sub["Product_Name"])
        if date_col and date_col in df.columns:
            sub["_sort_date"] = pd.to_datetime(df[date_col], errors="coerce")
        else:
            sub["_sort_date"] = pd.Timestamp.min
        sub = sub.dropna(subset=["Product_ID", "Product_Name"])
        records.append(sub)

    if not records:
        return pd.DataFrame(columns=["Product_ID", "Product_Name"])

    combined = pd.concat(records, ignore_index=True)
    combined = combined.sort_values(["Product_ID", "_sort_date"], kind="stable")
    catalog = (
        combined.groupby("Product_ID", as_index=False)
        .last()[["Product_ID", "Product_Name"]]
        .sort_values("Product_ID")
        .reset_index(drop=True)
    )
    return catalog


def _aggregate_same_day_sales(sales: pd.DataFrame, warns: List[str]) -> pd.DataFrame:
    """Aggregate multiple sales rows on the same (Date, Product_ID) using weighted selling price."""
    if sales.empty:
        return sales
    out = sales.copy()
    # Reconcile Total_Sales when missing/zero while Quantity_Sold * Selling_Price > 0
    expected_total = out["Quantity_Sold"] * out["Selling_Price"]
    mismatch = (out["Total_Sales"] - expected_total).abs() > 1e-3
    if mismatch.any():
        bad_cnt = int(mismatch.sum())
        warns.append(
            f"stationery_sales.csv: recomputed Total_Sales on {bad_cnt} row(s) where quantity*price differed."
        )
        out.loc[mismatch, "Total_Sales"] = expected_total.loc[mismatch]

    dup_cnt = int(out.duplicated(subset=["Date", "Product_ID"]).sum())
    if dup_cnt > 0:
        warns.append(
            f"stationery_sales.csv: aggregated {dup_cnt} same-day multi-entry row(s) per (Date, Product_ID)."
        )

    agg = (
        out.groupby(["Date", "Month", "Product_ID"], as_index=False)
        .agg(
            Product_Name=("Product_Name", "last"),
            Quantity_Sold=("Quantity_Sold", "sum"),
            Total_Sales=("Total_Sales", "sum"),
        )
    )
    agg["Selling_Price"] = np.where(
        agg["Quantity_Sold"] > 0,
        agg["Total_Sales"] / agg["Quantity_Sold"],
        0.0,
    )
    return agg


def _aggregate_same_day_stock(stock: pd.DataFrame, warns: List[str]) -> pd.DataFrame:
    """Ensure unique (Date, Product_ID) rows in stock ledger and validate Closing_Stock formula."""
    if stock.empty:
        return stock
    out = stock.sort_values(["Product_ID", "Date"], kind="stable").copy()
    if out.duplicated(subset=["Date", "Product_ID"]).any():
        warns.append("stationery_stock.csv: consolidated duplicate (Date, Product_ID) ledger rows.")
        out = (
            out.groupby(["Date", "Month", "Product_ID"], as_index=False)
            .agg(
                Product_Name=("Product_Name", "last"),
                Opening_Stock=("Opening_Stock", "first"),
                New_Stock=("New_Stock", "sum"),
                Quantity_Sold=("Quantity_Sold", "sum"),
                Damaged_Quantity=("Damaged_Quantity", "sum"),
                Closing_Stock=("Closing_Stock", "last"),
            )
        )
    expected_closing = (
        out["Opening_Stock"]
        + out["New_Stock"]
        - out["Quantity_Sold"]
        - out["Damaged_Quantity"]
    ).clip(lower=0.0)
    diff = (out["Closing_Stock"] - expected_closing).abs() > 1e-3
    if diff.any():
        warns.append(
            f"stationery_stock.csv: corrected Closing_Stock math on {int(diff.sum())} row(s)."
        )
        out.loc[diff, "Closing_Stock"] = expected_closing.loc[diff]
    return out


def load_smartbiz_data(data_dir: Path | str) -> SmartBizData:
    """Load, validate, and normalize all available SmartBiz CSV files."""
    data_path = Path(data_dir)
    warns: List[str] = []

    stock = _read_csv_if_exists(data_path / "stationery_stock.csv", required=True, warns=warns)
    assert stock is not None
    _validate_columns(stock, REQUIRED_COLUMNS["stock"], "stationery_stock.csv")
    stock["Product_ID"] = _clean_string_series(stock["Product_ID"])
    stock["Product_Name"] = _clean_string_series(stock["Product_Name"])
    stock = stock.dropna(subset=["Product_ID"]).copy()
    stock = _clean_dates(stock, "Date", "stationery_stock.csv", warns)
    stock = _coerce_non_negative(
        stock,
        ["Opening_Stock", "New_Stock", "Quantity_Sold", "Damaged_Quantity", "Closing_Stock"],
        "stationery_stock.csv",
        warns,
    )
    stock = _aggregate_same_day_stock(stock, warns)
    if stock.empty:
        raise ValueError("stationery_stock.csv has no valid rows after cleaning.")

    sales = _read_csv_if_exists(data_path / "stationery_sales.csv", required=False, warns=warns)
    if sales is not None:
        _validate_columns(sales, REQUIRED_COLUMNS["sales"], "stationery_sales.csv")
        sales["Product_ID"] = _clean_string_series(sales["Product_ID"])
        sales["Product_Name"] = _clean_string_series(sales["Product_Name"])
        sales = sales.dropna(subset=["Product_ID"]).copy()
        sales = _clean_dates(sales, "Date", "stationery_sales.csv", warns)
        sales = _coerce_non_negative(
            sales, ["Quantity_Sold", "Selling_Price", "Total_Sales"], "stationery_sales.csv", warns
        )
        sales = _aggregate_same_day_sales(sales, warns)

    purchases = _read_csv_if_exists(
        data_path / "stationery_purchases.csv", required=False, warns=warns
    )
    if purchases is not None:
        _validate_columns(purchases, REQUIRED_COLUMNS["purchases"], "stationery_purchases.csv")
        purchases["Product_ID"] = _clean_string_series(purchases["Product_ID"])
        purchases["Product_Name"] = _clean_string_series(purchases["Product_Name"])
        purchases = purchases.dropna(subset=["Product_ID"]).copy()
        purchases = _clean_dates(purchases, "Purchase_Date", "stationery_purchases.csv", warns)
        purchases = _coerce_non_negative(
            purchases,
            ["Quantity_Purchased", "Buying_Price_Per_Unit", "Total_Purchase_Amount"],
            "stationery_purchases.csv",
            warns,
        )
        exp_p = purchases["Quantity_Purchased"] * purchases["Buying_Price_Per_Unit"]
        pmm = (purchases["Total_Purchase_Amount"] - exp_p).abs() > 1e-3
        if pmm.any():
            warns.append(
                f"stationery_purchases.csv: recomputed Total_Purchase_Amount on {int(pmm.sum())} row(s)."
            )
            purchases.loc[pmm, "Total_Purchase_Amount"] = exp_p.loc[pmm]

    expenses = _read_csv_if_exists(
        data_path / "stationery_expenses.csv", required=False, warns=warns
    )
    if expenses is not None:
        _validate_columns(expenses, REQUIRED_COLUMNS["expenses"], "stationery_expenses.csv")
        expenses["Expense_Category"] = _clean_string_series(expenses["Expense_Category"]).fillna("Other")
        unknown_cats = set(expenses["Expense_Category"].unique()) - ALLOWED_EXPENSE_CATEGORIES
        if unknown_cats:
            warns.append(
                f"stationery_expenses.csv: mapped unknown expense categories {sorted(unknown_cats)} to 'Other'."
            )
            expenses.loc[~expenses["Expense_Category"].isin(ALLOWED_EXPENSE_CATEGORIES), "Expense_Category"] = "Other"
        expenses = _clean_dates(expenses, "Date", "stationery_expenses.csv", warns)
        expenses = _coerce_non_negative(expenses, ["Amount"], "stationery_expenses.csv", warns)

    products = _read_csv_if_exists(
        data_path / "stationery_products.csv", required=False, warns=warns
    )
    if products is not None:
        _validate_columns(products, REQUIRED_COLUMNS["products"], "stationery_products.csv")
        products["Product_ID"] = _clean_string_series(products["Product_ID"])
        products["Product_Name"] = _clean_string_series(products["Product_Name"])
        products = products.dropna(subset=["Product_ID"]).copy()
        products = _coerce_non_negative(
            products,
            ["Quantity_Purchased", "Available_In_Inventory", "Quantity_Sold"],
            "stationery_products.csv",
            warns,
        )
        products = products.drop_duplicates(subset=["Product_ID"], keep="last").reset_index(drop=True)

    market = _read_csv_if_exists(
        data_path / "stationery_market_prices.csv", required=False, warns=warns
    )
    if market is not None:
        _validate_columns(market, REQUIRED_COLUMNS["market"], "stationery_market_prices.csv")
        market["Product_ID"] = _clean_string_series(market["Product_ID"])
        market["Product_Name"] = _clean_string_series(market["Product_Name"])
        market["Market_Name"] = _clean_string_series(market["Market_Name"])
        market["Area"] = _clean_string_series(market["Area"])
        market = market.dropna(subset=["Product_ID", "Market_Name", "Area"]).copy()
        market = _clean_dates(market, "Date", "stationery_market_prices.csv", warns)
        market = _coerce_non_negative(
            market,
            ["Market_Buying_Price", "Market_Selling_Price"],
            "stationery_market_prices.csv",
            warns,
        )

    # Canonical product catalog keyed strictly by Product_ID
    catalog = _resolve_canonical_names([
        ("Date", stock),
        ("Date", sales),
        ("Purchase_Date", purchases),
        (None, products),
        ("Date", market),
    ])

    # Apply canonical Product_Name across every table so mid-period renames never split a product
    name_map = dict(zip(catalog["Product_ID"], catalog["Product_Name"]))
    stock["Product_Name"] = stock["Product_ID"].map(name_map)
    if sales is not None and not sales.empty:
        sales["Product_Name"] = sales["Product_ID"].map(name_map)
    if purchases is not None and not purchases.empty:
        purchases["Product_Name"] = purchases["Product_ID"].map(name_map)
    if products is not None and not products.empty:
        products["Product_Name"] = products["Product_ID"].map(name_map)
    if market is not None and not market.empty:
        market["Product_Name"] = market["Product_ID"].map(name_map)

    if sales is not None and not sales.empty:
        demand_daily = sales[["Date", "Month", "Product_ID", "Product_Name", "Quantity_Sold", "Selling_Price", "Total_Sales"]].copy()
        demand_source = "sales CSV"
    else:
        demand_daily = stock[["Date", "Month", "Product_ID", "Product_Name", "Quantity_Sold"]].copy()
        demand_daily["Selling_Price"] = np.nan
        demand_daily["Total_Sales"] = np.nan
        demand_source = "stock CSV proxy"
        warns.append("Using stock CSV Quantity_Sold as demand proxy because sales CSV is unavailable/empty.")

    # Max observed date comes from actual shop transactions
    date_candidates = [stock["Date"].max()]
    if sales is not None and not sales.empty:
        date_candidates.append(sales["Date"].max())
    if purchases is not None and not purchases.empty:
        date_candidates.append(purchases["Purchase_Date"].max())
    if expenses is not None and not expenses.empty:
        date_candidates.append(expenses["Date"].max())
    max_observed_date = max(date_candidates)
    forecast_month = (max_observed_date.to_period("M") + 1).strftime("%Y-%m")

    return SmartBizData(
        stock=stock,
        sales=sales,
        purchases=purchases,
        expenses=expenses,
        products=products,
        market=market,
        product_catalog=catalog,
        demand_daily=demand_daily,
        demand_source=demand_source,
        max_observed_date=max_observed_date,
        forecast_month=forecast_month,
        warnings=warns,
    )
