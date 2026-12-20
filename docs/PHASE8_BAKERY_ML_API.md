# SmartBiz Phase 8 — Bakery ML Stock Prediction Documentation

## 1. How the ML Pipeline Works (Simple Explanation)
1. **Data Retrieval (`ai-service/ml/data_loader.py`)**:
   - Queries historical daily sales quantities for the Bakery product from `sales` and `sale_items` in MySQL (or receives the daily sales queried by Spring Boot).
2. **Data Cleaning with Pandas (`prepare_daily_series`)**:
   - Parses dates, sums any multiple sales on the same day, fills missing days between the first and last sale date with `0` units sold, and sorts strictly by date.
3. **Feature Engineering (`build_feature_dataframe`)**:
   - Extracts calendar and lag features from past days without peeking into the future:
     - `day_of_week` (`0` = Monday .. `6` = Sunday)
     - `month` (`1..12`)
     - `is_weekend` (`1` for Saturday/Sunday, `0` otherwise)
     - `lag_1` (yesterday's quantity sold)
     - `lag_7` (quantity sold 7 days ago)
     - `rolling_mean_7` (average daily sales over the previous 7 days)
4. **Chronological Train/Test Split (`time_based_split`)**:
   - Splits rows **by time** (earliest ~80% of dates for training, latest ~20% of dates for testing). Never uses random shuffling so future days never leak into training.
5. **Baseline + Random Forest Training & Evaluation (`train_and_save_bakery_model`)**:
   - **Baseline**: Predicts the previous 7-day average (`rolling_mean_7`) on the test window to measure `baselineMae` and `baselineRmse`.
   - **Random Forest Regressor**: Trains `RandomForestRegressor(n_estimators=120, max_depth=8, random_state=42)` on the training dates and evaluates it on the later test dates using **MAE** (Mean Absolute Error — average unit difference) and **RMSE** (Root Mean Squared Error — penalizes larger forecast misses).
6. **Model Saving (`joblib`)**:
   - After evaluation, the trained model and metrics are saved to `ai-service/models/bakery_rf_b{businessId}_p{productId}.joblib` (or `bakery_rf_demo_p{productId}.joblib` for demonstration data).
7. **Inference & Insufficient-Data Handling (`predict_bakery_product_demand`)**:
   - **>= 14 days of real sales**: Loads or trains the Random Forest model on real sales (`dataSource = "REAL_SALES"`).
   - **1–13 days of real sales** (`useDemoFallback = false`): Uses a simple moving-average baseline without crashing (`dataSource = "BASELINE_REAL_DATA"`).
   - **0 days of real sales** (`useDemoFallback = false`): Returns a clear `INSUFFICIENT_DATA` message without crashing.
   - **Explicit Demo Mode** (`useDemoFallback = true` when `< 14` real days): Trains on clearly tagged synthetic bakery sales (`dataSource = "DEMO_SYNTHETIC"`, `isDemoData = true`).
   - All outputs include a disclaimer that predictions are statistical estimates and **not guaranteed**.

---

## 2. FastAPI Endpoints (`http://localhost:8000`)

### `POST /api/ml/bakery/train`
Trains and evaluates the Random Forest model and saves `.joblib` to disk.
```json
{
  "businessId": 10,
  "productId": 1,
  "useDemoFallback": true
}
```

### `POST /api/ml/bakery/predict`
Generates demand forecast and stock recommendation:
```json
{
  "businessId": 10,
  "productId": 1,
  "productName": "Chocolate Cake",
  "currentStock": 15,
  "targetDate": "2026-12-11",
  "useDemoFallback": true
}
```
Response:
```json
{
  "businessId": 10,
  "productId": 1,
  "productName": "Chocolate Cake",
  "targetDate": "2026-12-11",
  "currentStock": 15,
  "predictedDemand": 20,
  "recommendedAdditionalUnits": 5,
  "recommendationMessage": "Consider preparing 5 additional units.",
  "modelName": "RandomForestRegressor",
  "dataSource": "DEMO_SYNTHETIC",
  "isDemoData": true,
  "mae": 1.45,
  "rmse": 1.92,
  "baselineMae": 2.30,
  "historyDaysUsed": 60,
  "disclaimer": "DEMONSTRATION DATA: Not real store sales. Demand predictions are statistical estimates based on historical patterns and are not guaranteed."
}
```

---

## 3. Spring Boot Endpoints (`http://localhost:8080`, JWT-Protected, Bakery-Only)
- **`POST /api/businesses/{businessId}/predictions/products/{productId}`**
  - Verifies owner & `BAKERY` business type (`400 Bad Request` for Stationery), gathers real daily sales from MySQL + current stock from `inventory`, calls Python FastAPI, saves result to `predictions` table, and returns `PredictionResponse` (`201 Created`).
- **`GET /api/businesses/{businessId}/predictions`** (optional `?productId=...`)
  - Lists saved predictions for the Bakery business.
