import os
from datetime import date, timedelta
from pathlib import Path
from urllib.parse import quote_plus

import numpy as np
import pandas as pd
from dotenv import load_dotenv
from sqlalchemy import create_engine, text

_AI_SERVICE_DIR = Path(__file__).resolve().parent.parent
load_dotenv(_AI_SERVICE_DIR.parent / ".env")
load_dotenv(_AI_SERVICE_DIR / ".env", override=True)


def get_postgres_connection_url() -> str:
    host = os.getenv("DB_HOST", "localhost")
    port = os.getenv("DB_PORT", "5432")
    db_name = os.getenv("DB_NAME", "smartbiz_db")
    username = os.getenv("DB_USERNAME", "postgres")
    password = os.getenv("DB_PASSWORD", "")
    encoded_user = quote_plus(username)
    encoded_pass = quote_plus(password)
    return f"postgresql+psycopg://{encoded_user}:{encoded_pass}@{host}:{port}/{db_name}"


def get_db_schema() -> str:
    return os.getenv("DB_SCHEMA", "smartbiz_app").strip() or "smartbiz_app"


def fetch_daily_bakery_sales_from_db(business_id: int, product_id: int) -> pd.DataFrame:
    """
    Retrieve historical daily product sales quantities for a Bakery product from PostgreSQL.
    Returns a DataFrame with columns ['sale_date', 'quantity'].
    """
    schema = get_db_schema()
    query = text(
        f"""
        SELECT
            DATE(s.sold_at) AS sale_date,
            SUM(si.quantity) AS quantity
        FROM {schema}.sale_items si
        INNER JOIN {schema}.sales s ON s.id = si.sale_id
        INNER JOIN {schema}.businesses b ON b.id = s.business_id
        WHERE b.business_type = 'BAKERY'
          AND s.business_id = :business_id
          AND si.product_id = :product_id
        GROUP BY DATE(s.sold_at)
        ORDER BY sale_date ASC
        """
    )

    engine = create_engine(get_postgres_connection_url(), pool_pre_ping=True)
    try:
        with engine.connect() as conn:
            df = pd.read_sql(
                query,
                conn,
                params={"business_id": business_id, "product_id": product_id},
            )
    finally:
        engine.dispose()

    if df.empty:
        return pd.DataFrame(columns=["sale_date", "quantity"])
    return df[["sale_date", "quantity"]]


# Backward-compatible alias
fetch_daily_bakery_sales_from_mysql = fetch_daily_bakery_sales_from_db


def generate_demo_bakery_sales(
    product_id: int,
    days: int = 60,
    end_date: date | None = None,
) -> pd.DataFrame:
    """
    Generate clearly labeled synthetic daily Bakery sales data for demonstration
    when a newly created store does not yet have enough real sales history.
    """
    if end_date is None:
        end_date = date.today() - timedelta(days=1)

    start_date = end_date - timedelta(days=days - 1)
    dates = pd.date_range(start=start_date, end=end_date, freq="D")

    rng = np.random.default_rng(seed=42 + int(product_id))
    base_demand = 14 + (int(product_id) % 5) * 2
    quantities = []

    for idx, dt in enumerate(dates):
        dow = dt.day_of_week
        weekend_boost = 6 if dow >= 5 else (3 if dow == 4 else 0)
        seasonal_wave = 2.0 * np.sin(2.0 * np.pi * idx / 14.0)
        noise = rng.normal(0, 1.8)
        qty = max(2, int(round(base_demand + weekend_boost + seasonal_wave + noise)))
        quantities.append(qty)

    return pd.DataFrame({"sale_date": dates.date, "quantity": quantities})
