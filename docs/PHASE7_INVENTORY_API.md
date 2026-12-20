# SmartBiz Phase 7 — Inventory Management API Documentation & Examples

Base URL: `http://localhost:8080`

All endpoints under `/api/businesses/{businessId}/inventory` require:
- Header `Authorization: Bearer <JWT_TOKEN>`
- Authenticated user with role `OWNER`
- Ownership of `{businessId}` (`403 Forbidden` if owned by another user; `404 Not Found` if missing)

---

## 1. List Current Inventory for a Business
**`GET /api/businesses/{businessId}/inventory`**

Returns current stock levels, minimum stock thresholds, `shortfall` (`max(0, minStockQuantity - quantity)`), and `lowStock` flags (`active && quantity < minStockQuantity`) for every product belonging strictly to `{businessId}`.

### Sample Response (`200 OK`)
```json
[
  {
    "id": 1,
    "businessId": 10,
    "productId": 1,
    "productName": "Sourdough Loaf",
    "category": "Breads",
    "unit": "loaf",
    "active": true,
    "quantity": 4,
    "minStockQuantity": 5,
    "shortfall": 1,
    "lowStock": true,
    "updatedAt": "2026-12-10T04:10:00Z"
  }
]
```

---

## 2. Inventory Dashboard Summary
**`GET /api/businesses/{businessId}/inventory/summary`**

Returns summary counts for the Bakery or Stationery dashboard overview cards:
```json
{
  "businessId": 10,
  "totalProducts": 4,
  "activeProducts": 4,
  "totalUnitsInStock": 42,
  "lowStockCount": 1,
  "outOfStockCount": 0
}
```

---

## 3. List Low-Stock Products
**`GET /api/businesses/{businessId}/inventory/low-stock`**

Returns active products in `{businessId}` where `quantity < minStockQuantity` (rule-based threshold check; no ML model used).

---

## 4. Set Minimum Stock Quantity
**`PATCH /api/businesses/{businessId}/inventory/{productId}/min-stock`**

### Request Example
```json
{
  "minStockQuantity": 5
}
```
- `minStockQuantity` must be `>= 0`.
- Returns `200 OK` with updated `InventoryItemResponse` (recomputing `lowStock`).

---

## 5. Manual Stock Adjustment with Reason
**`POST /api/businesses/{businessId}/inventory/{productId}/adjust`**

Adjusts stock up (`+`) or down (`-`) and logs an entry in `inventory_adjustments`.

### Request Example
```json
{
  "quantityChange": 10,
  "reason": "Fresh morning batch"
}
```
- `quantityChange`: non-zero integer (`+` to restock, `-` to deduct for spoilage/damage/audit).
- `reason`: required, 2–255 characters.
- Rejects with `400 Bad Request` if `currentQuantity + quantityChange < 0`, `quantityChange == 0`, or `reason` is blank.

---

## 6. View Manual Stock Adjustment Log
**`GET /api/businesses/{businessId}/inventory/adjustments`**

Returns adjustment history newest first (`previousQuantity`, `adjustmentChange`, `newQuantity`, `reason`, `adjustedAt`).
