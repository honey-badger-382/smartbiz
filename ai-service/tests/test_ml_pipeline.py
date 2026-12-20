from datetime import date, timedelta
from pathlib import Path

import pandas as pd
from fastapi.testclient import TestClient

from main import app
from ml.data_loader import generate_demo_bakery_sales
from ml.pipeline import (
    FEATURE_COLUMNS,
    build_feature_dataframe,
    predict_bakery_product_demand,
    prepare_daily_series,
    time_based_split,
    train_and_save_bakery_model,
)

client = TestClient(app)


def test_prepare_daily_series_cleans_and_fills_missing_dates():
    raw = pd.DataFrame(
        [
            {"sale_date": "2026-11-03", "quantity": 10},
            {"sale_date": "2026-11-01", "quantity": 5},
            {"sale_date": "2026-11-01", "quantity": 3},
        ]
    )
    cleaned = prepare_daily_series(raw)
    assert len(cleaned) == 3
    assert cleaned["quantity"].tolist() == [8.0, 0.0, 10.0]


def test_feature_engineering_and_chronological_split():
    demo = generate_demo_bakery_sales(product_id=1, days=45)
    cleaned = prepare_daily_series(demo)
    featured = build_feature_dataframe(cleaned)

    for col in FEATURE_COLUMNS:
        assert col in featured.columns

    train_df, test_df = time_based_split(featured, test_ratio=0.2)
    assert train_df["sale_date"].max() < test_df["sale_date"].min()
    assert len(train_df) > len(test_df)


def test_train_evaluate_save_and_predict_real_sales(tmp_path, monkeypatch):
    monkeypatch.setattr("ml.pipeline.MODELS_DIR", tmp_path)

    demo_as_real = generate_demo_bakery_sales(product_id=7, days=40)
    cleaned = prepare_daily_series(demo_as_real)
    bundle, eval_res = train_and_save_bakery_model(
        business_id=10,
        product_id=7,
        daily_df=cleaned,
        data_source="REAL_SALES",
        is_demo_data=False,
    )

    assert Path(eval_res.model_path).exists()
    assert eval_res.mae >= 0
    assert eval_res.rmse >= 0
    assert eval_res.baseline_mae >= 0
    assert bundle["model_name"] == "RandomForestRegressor"

    result = predict_bakery_product_demand(
        business_id=10,
        product_id=7,
        product_name="Chocolate Cake",
        current_stock=5,
        target_date=date.today() + timedelta(days=1),
        real_sales_df=demo_as_real,
        use_demo_if_insufficient=False,
    )
    assert result["dataSource"] == "REAL_SALES"
    assert result["isDemoData"] is False
    assert result["predictedDemand"] >= 0


def test_insufficient_data_handled_gracefully_and_demo_distinguished(tmp_path, monkeypatch):
    monkeypatch.setattr("ml.pipeline.MODELS_DIR", tmp_path)

    # Case 1: 0 real sales and no demo -> no crash
    empty_res = predict_bakery_product_demand(
        business_id=10,
        product_id=9,
        product_name="Croissant",
        current_stock=5,
        target_date=date.today() + timedelta(days=1),
        real_sales_df=pd.DataFrame(columns=["sale_date", "quantity"]),
        use_demo_if_insufficient=False,
    )
    assert empty_res["dataSource"] == "INSUFFICIENT_DATA"
    assert empty_res["isDemoData"] is False
    assert empty_res["predictedDemand"] == 0

    # Case 2: 3 days of real sales -> baseline without crashing
    few_sales = pd.DataFrame(
        [
            {"sale_date": date.today() - timedelta(days=3), "quantity": 8},
            {"sale_date": date.today() - timedelta(days=2), "quantity": 10},
            {"sale_date": date.today() - timedelta(days=1), "quantity": 12},
        ]
    )
    baseline_res = predict_bakery_product_demand(
        business_id=10,
        product_id=9,
        product_name="Croissant",
        current_stock=6,
        target_date=date.today() + timedelta(days=1),
        real_sales_df=few_sales,
        use_demo_if_insufficient=False,
    )
    assert baseline_res["dataSource"] == "BASELINE_REAL_DATA"
    assert baseline_res["modelName"] == "MovingAverageBaseline"
    assert baseline_res["predictedDemand"] == 10
    assert baseline_res["recommendedAdditionalUnits"] == 4

    # Case 3: explicit demo fallback clearly tagged DEMO_SYNTHETIC
    demo_df = generate_demo_bakery_sales(product_id=9, days=45)
    demo_res = predict_bakery_product_demand(
        business_id=10,
        product_id=9,
        product_name="Croissant",
        current_stock=6,
        target_date=date.today() + timedelta(days=1),
        real_sales_df=pd.DataFrame(columns=["sale_date", "quantity"]),
        demo_sales_df=demo_df,
        use_demo_if_insufficient=True,
    )
    assert demo_res["dataSource"] == "DEMO_SYNTHETIC"
    assert demo_res["isDemoData"] is True
    assert "DEMONSTRATION DATA" in demo_res["disclaimer"]


def test_fastapi_endpoints(tmp_path, monkeypatch):
    monkeypatch.setattr("ml.pipeline.MODELS_DIR", tmp_path)

    resp = client.get("/health")
    assert resp.status_code == 200
    assert resp.json()["mlReady"] is True

    demo_points = [
        {"saleDate": (date.today() - timedelta(days=30 - i)).isoformat(), "quantity": 12 + (i % 5)}
        for i in range(30)
    ]

    pred_resp = client.post(
        "/api/ml/bakery/predict",
        json={
            "businessId": 1,
            "productId": 2,
            "productName": "Chocolate Cake",
            "currentStock": 5,
            "useDemoFallback": False,
            "historicalSales": demo_points,
        },
    )
    assert pred_resp.status_code == 200
    body = pred_resp.json()
    assert body["dataSource"] == "REAL_SALES"
    assert body["mae"] is not None
    assert body["rmse"] is not None
    assert body["baselineMae"] is not None
