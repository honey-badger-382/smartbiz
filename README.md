# SmartBiz — Phases 1–3

Full-stack business management application for **SmartBiz**:
- **Frontend**: React + Vite (`frontend/`) — Port `5173`
- **Backend**: Spring Boot + Spring Data JPA + MySQL (`backend/`) — Port `8080`
- **AI / Analytics Service**: Python FastAPI (`ai-service/`) — Port `8000`
- **Database**: MySQL `smartbiz_db` (`database/init.sql`) — Port `3306`

## Phase 3: Business Management Features

- **`businesses` Table** (`database/init.sql`): Stores `id`, `owner_id`, `name`, `business_type` (`BAKERY` or `STATIONERY`), `description`, `address`, `phone`, `created_at`, and `updated_at` with foreign key to `users(id)`.
- **Business APIs** (`backend/`, JWT-protected for authenticated `OWNER` users, strictly scoped to the owning user):
  - `POST /api/businesses` — Register a new `BAKERY` or `STATIONERY` business (`201 Created`)
  - `GET /api/businesses` — List all businesses owned by the logged-in owner (`200 OK`)
  - `GET /api/businesses/{id}` — Fetch details of an owned business (`403 Forbidden` if owned by another user, `404 Not Found` if missing)
  - `POST /api/businesses/{id}/select` — Select an owned business and retrieve its `dashboardRoute`
  - `PUT /api/businesses/{id}` — Update an owned business
  - `DELETE /api/businesses/{id}` — Delete an owned business
- **React Frontend Routes** (`frontend/`):
  - `/businesses` — Business Selection page showing all businesses belonging to the logged-in owner
  - `/businesses/new` — Business Registration page (Bakery or Stationery) supporting multiple businesses per owner
  - `/businesses/:businessId/edit` — Edit business details
  - `/dashboard/bakery/:businessId/*` — Bakery dashboard & 5 Bakery modules (`Product Management`, `Sales Management`, `Inventory Management`, `ML Stock Prediction`, and `Reports` all live)
  - `/dashboard/stationery/:businessId/*` — Stationery dashboard & 5 Stationery modules (`Product Management`, `Sales Management`, `Inventory Management`, `Low Stock Alert`, and `Reports` all live)

## Phase 5: Product Management Features

- **`products` Table** (`database/init.sql`, `database/migrations/V2__create_products_table.sql`): Stores `id`, `business_id`, `name`, `category`, `selling_price`, `cost_price`, `unit`, `description`, `active`, Bakery attributes (`shelf_life_days`, `perishable`, `allergens`, `batch_size`), and Stationery attributes (`sku`, `brand`, `pack_size`, `variant`).
- **Product APIs** (`backend/`, documented in `docs/PHASE5_PRODUCTS_API.md` & testable via `postman/SmartBiz-Phase5-Products.postman_collection.json`):
  - `POST /api/businesses/{businessId}/products` — Add a Bakery or Stationery product
  - `GET /api/businesses/{businessId}/products` — List products for a business (`?active=...&category=...`)
  - `GET /api/businesses/{businessId}/products/{productId}` — Get product details
  - `PUT /api/businesses/{businessId}/products/{productId}` — Update product details
  - `PATCH /api/businesses/{businessId}/products/{productId}/deactivate` (and `DELETE` soft-delete alias) — Deactivate a product
  - `PATCH /api/businesses/{businessId}/products/{productId}/activate` — Reactivate a product
  - `PATCH /api/businesses/{businessId}/products/{productId}/stock` — Set available stock quantity

## Phase 6: Sales Management Features

- **Tables (`database/init.sql`, `database/migrations/V3__create_sales_and_inventory_tables.sql`)**: `inventory`, `sales`, and `sale_items` (storing `unit_price` snapshot at the time of sale).
- **Sales APIs** (`backend/`, documented in `docs/PHASE6_SALES_API.md`):
  - `POST /api/businesses/{businessId}/sales` — Transactional sale creation, item & bill calculation, stock validation (`409 Conflict` if insufficient), and atomic inventory deduction
  - `GET /api/businesses/{businessId}/sales` — List previous sales for the business
  - `GET /api/businesses/{businessId}/sales/{saleId}` — Fetch a single sale receipt

## Phase 7: Inventory Management Features

- **Tables (`database/init.sql`, `database/migrations/V4__phase7_inventory_management.sql`)**: `inventory` (`quantity`, `min_stock_quantity`) and `inventory_adjustments` (manual stock adjustments with reason).
- **Inventory APIs** (`backend/`, documented in `docs/PHASE7_INVENTORY_API.md`):
  - `GET /api/businesses/{businessId}/inventory` — Display current stock for each product
  - `GET /api/businesses/{businessId}/inventory/summary` — Summary metrics for both dashboards
  - `GET /api/businesses/{businessId}/inventory/low-stock` — Display low-stock products (`quantity < min_stock_quantity`, rule-based Stationery Low Stock Alert in Phase 9)
  - `POST /api/businesses/{businessId}/inventory/{productId}/adjust` — Manual stock adjustment with required reason
  - `PATCH /api/businesses/{businessId}/inventory/{productId}/min-stock` — Set minimum stock quantity
  - `GET /api/businesses/{businessId}/inventory/adjustments` — List manual stock adjustment history

## Phase 8: Bakery ML Stock Prediction Features

- **Table (`database/init.sql`, `database/migrations/V5__create_predictions_table.sql`)**: `predictions` (persists target date, current stock, predicted demand, recommended units, model name, `data_source`, `mae`, `rmse`, `baseline_mae`).
- **Python AI Service (`ai-service/`, Pandas + NumPy + Scikit-learn)**:
  - Time-series cleaning, calendar & lag feature engineering (`day_of_week`, `month`, `is_weekend`, `lag_1`, `lag_7`, `rolling_mean_7`), chronological train/test split, Moving Average baseline, `RandomForestRegressor` evaluated with MAE & RMSE, and saved via `joblib`.
  - Endpoints (`docs/PHASE8_BAKERY_ML_API.md`): `POST /api/ml/bakery/train` and `POST /api/ml/bakery/predict`.
- **Spring Boot Prediction APIs (`backend/`)**:
  - `POST /api/businesses/{businessId}/predictions/products/{productId}` — Bakery-only prediction & persistence
  - `GET /api/businesses/{businessId}/predictions` — Saved forecast history

## Phase 10: Reports and Analytics Features

- **Reports APIs** (`backend/`, documented in `docs/PHASE10_REPORTS_API.md`):
  - `GET /api/businesses/{businessId}/reports` — Combined sales summary, daily sales, product-wise sales, current inventory, low-stock items, and Bakery predicted demand report
  - `GET /api/businesses/{businessId}/reports/daily-sales`, `/product-sales`, `/inventory`, `/low-stock`, `/bakery-predictions`
- **React Reports UI** (`frontend/src/components/ReportsPanel.jsx`): Interactive Recharts visualizations (Line & Bar charts), date range filtering, business-isolated tables, and clear empty states.

## Quick Start

1. **Create MySQL Database**:
   ```sql
   CREATE DATABASE IF NOT EXISTS smartbiz_db CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
   ```
   Or run `database/init.sql` in MySQL Workbench / MySQL CLI.

2. **Start Spring Boot Backend** (`backend/`):
   ```powershell
   $env:DB_USERNAME="root"
   $env:DB_PASSWORD="your_mysql_password"
   mvn spring-boot:run
   ```
   Verify: `http://localhost:8080/api/health`

   Run backend tests:
   ```powershell
   mvn test
   ```

3. **Start Python FastAPI Service** (`ai-service/`):
   ```powershell
   python -m venv venv
   .\venv\Scripts\Activate.ps1
   pip install -r requirements.txt
   uvicorn main:app --reload --port 8000
   ```
   Verify: `http://localhost:8000/health`

4. **Start React Frontend** (`frontend/`):
   ```powershell
   npm install
   npm run dev
   ```
   Verify: `http://localhost:5173`
