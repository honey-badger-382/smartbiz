# SmartBiz Phase 10 — Reports and Analytics Documentation

Base URL: `http://localhost:8080`

All endpoints under `/api/businesses/{businessId}/reports` require:
- Header `Authorization: Bearer <JWT_TOKEN>`
- Authenticated user with role `OWNER`
- Ownership of `{businessId}` (`403 Forbidden` if owned by another user; `404 Not Found` if missing)

---

## 1. Combined Business Reports
**`GET /api/businesses/{businessId}/reports`**

Optional query parameters:
- `from` (`YYYY-MM-DD`)
- `to` (`YYYY-MM-DD`)

Returns all reports strictly isolated to `{businessId}`:
- `salesSummary`: `totalOrders`, `totalUnitsSold`, `totalRevenue`, `averageOrderValue`
- `dailySales`: list of `{ date, orderCount, unitsSold, totalRevenue }`
- `productSales`: list of `{ productId, productName, category, unit, unitsSold, totalRevenue }`
- `inventory`: list of `InventoryItemResponse`
- `lowStockItems`: active items where `quantity < minStockQuantity`
- `bakeryPredictionReportAvailable`: `true` for `BAKERY`, `false` for `STATIONERY`
- `bakeryPredictions`: saved ML demand forecasts for `BAKERY` (empty `[]` for `STATIONERY`)

---

## 2. Individual Report Endpoints
- `GET /api/businesses/{businessId}/reports/daily-sales?from=YYYY-MM-DD&to=YYYY-MM-DD`
- `GET /api/businesses/{businessId}/reports/product-sales?from=YYYY-MM-DD&to=YYYY-MM-DD`
- `GET /api/businesses/{businessId}/reports/inventory`
- `GET /api/businesses/{businessId}/reports/low-stock`
- `GET /api/businesses/{businessId}/reports/bakery-predictions` (`BAKERY` only; returns `400 Bad Request` on `STATIONERY`)
