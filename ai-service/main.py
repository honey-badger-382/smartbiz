from contextlib import asynccontextmanager
from datetime import date, datetime, timedelta, timezone
from typing import Dict, List, Optional

import pandas as pd
from fastapi import FastAPI, HTTPException, Query
from fastapi.middleware.cors import CORSMiddleware
from pydantic import BaseModel, Field

from ml.data_loader import fetch_daily_bakery_sales_from_mysql, generate_demo_bakery_sales
from ml.pipeline import (
    MIN_DAYS_FOR_RF,
    predict_bakery_product_demand,
    prepare_daily_series,
    train_and_save_bakery_model,
)
from ml.stationery_service import (
    load_stationery_registry,
    predict_financial_forecast,
    predict_market_prices,
    predict_product_performance,
    predict_selling_price_recommendations,
    predict_stock_completion_days,
    predict_stock_requirements,
)


@asynccontextmanager
async def lifespan(app: FastAPI):
    app.state.stationery_registry = load_stationery_registry()
    yield


app = FastAPI(title="SmartBiz AI Service", version="1.1.0", lifespan=lifespan)

app.add_middleware(
    CORSMiddleware,
    allow_origins=["http://localhost:5173", "http://localhost:8080"],
    allow_credentials=True,
    allow_methods=["*"],
    allow_headers=["*"],
)


class DailySalePoint(BaseModel):
    saleDate: date
    quantity: int = Field(ge=0)


class BakeryPredictionRequest(BaseModel):
    businessId: int
    productId: int
    productName: str
    currentStock: int = Field(ge=0)
    targetDate: Optional[date] = None
    useDemoFallback: bool = False
    forceRetrain: bool = False
    historicalSales: Optional[List[DailySalePoint]] = None


class BakeryTrainRequest(BaseModel):
    businessId: int
    productId: int
    useDemoFallback: bool = False
    historicalSales: Optional[List[DailySalePoint]] = None


def _resolve_real_sales(
    business_id: int,
    product_id: int,
    historical_sales: Optional[List[DailySalePoint]],
) -> pd.DataFrame:
    if historical_sales is not None:
        return pd.DataFrame(
            [
                {"sale_date": item.saleDate, "quantity": item.quantity}
                for item in historical_sales
            ]
        )
    try:
        return fetch_daily_bakery_sales_from_mysql(business_id, product_id)
    except Exception:
        return pd.DataFrame(columns=["sale_date", "quantity"])


@app.get("/health")
def health_check():
    reg = getattr(app.state, "stationery_registry", None)
    return {
        "service": "smartbiz-ai-service",
        "status": "UP",
        "mlReady": True,
        "stationeryMlLoaded": bool(reg and reg.loaded),
        "stationeryModelVersion": reg.model_version if reg else "unavailable",
        "timestamp": datetime.now(timezone.utc).isoformat(),
    }


@app.post("/api/ml/bakery/train")
def train_bakery_model(req: BakeryTrainRequest):
    real_df = _resolve_real_sales(req.businessId, req.productId, req.historicalSales)
    cleaned_real = prepare_daily_series(real_df)

    if len(cleaned_real) >= MIN_DAYS_FOR_RF:
        _, evaluation = train_and_save_bakery_model(
            req.businessId,
            req.productId,
            cleaned_real,
            data_source="REAL_SALES",
            is_demo_data=False,
        )
        return evaluation.__dict__

    if req.useDemoFallback:
        demo_df = generate_demo_bakery_sales(req.productId)
        cleaned_demo = prepare_daily_series(demo_df)
        _, evaluation = train_and_save_bakery_model(
            req.businessId,
            req.productId,
            cleaned_demo,
            data_source="DEMO_SYNTHETIC",
            is_demo_data=True,
        )
        return evaluation.__dict__

    raise HTTPException(
        status_code=400,
        detail=(
            f"Insufficient real sales history ({len(cleaned_real)} days; need at least {MIN_DAYS_FOR_RF} days) "
            "and useDemoFallback is false."
        ),
    )


@app.post("/api/ml/bakery/predict")
def predict_bakery_demand(req: BakeryPredictionRequest):
    target_date = req.targetDate or (date.today() + timedelta(days=1))
    real_df = _resolve_real_sales(req.businessId, req.productId, req.historicalSales)
    demo_df = generate_demo_bakery_sales(req.productId) if req.useDemoFallback else None

    return predict_bakery_product_demand(
        business_id=req.businessId,
        product_id=req.productId,
        product_name=req.productName,
        current_stock=req.currentStock,
        target_date=target_date,
        real_sales_df=real_df,
        demo_sales_df=demo_df,
        use_demo_if_insufficient=req.useDemoFallback,
        force_retrain=req.forceRetrain,
    )


class StationeryStockReqBody(BaseModel):
    confirmed_incoming: Dict[str, float] = Field(default_factory=dict)


def _get_stationery_reg():
    reg = getattr(app.state, "stationery_registry", None)
    if reg is None:
        reg = load_stationery_registry()
        app.state.stationery_registry = reg
    return reg


@app.post("/api/ml/stationery/stock-requirements/{business_id}")
def stationery_stock_requirements(business_id: int, body: Optional[StationeryStockReqBody] = None):
    return predict_stock_requirements(
        business_id,
        _get_stationery_reg(),
        confirmed_incoming=body.confirmed_incoming if body else None,
    )


@app.get("/api/ml/stationery/product-performance/{business_id}")
def stationery_product_performance(business_id: int):
    return predict_product_performance(business_id, _get_stationery_reg())


@app.get("/api/ml/stationery/financial-forecast/{business_id}")
def stationery_financial_forecast(business_id: int):
    return predict_financial_forecast(business_id, _get_stationery_reg())


@app.get("/api/ml/stationery/stock-completion-days/{business_id}")
def stationery_stock_completion_days(business_id: int):
    return predict_stock_completion_days(business_id)


@app.get("/api/ml/stationery/selling-price-recommendations/{business_id}")
def stationery_selling_prices(business_id: int):
    return predict_selling_price_recommendations(business_id, _get_stationery_reg())


@app.get("/api/ml/stationery/market-prices")
def stationery_market_prices(area: Optional[str] = Query(default=None)):
    return predict_market_prices(_get_stationery_reg(), area=area)
