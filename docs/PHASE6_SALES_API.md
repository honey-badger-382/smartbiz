# SmartBiz Phase 6 — Sales Management API Documentation & Examples

Base URL: `http://localhost:8080`

All endpoints under `/api/businesses/{businessId}/sales` require:
- Header `Authorization: Bearer <JWT_TOKEN>`
- Authenticated user with role `OWNER`
- Ownership of `{businessId}` (`403 Forbidden` if owned by another user; `404 Not Found` if missing)

The same `/api/businesses/{businessId}/sales` API works identically for both **BAKERY** and **STATIONERY** businesses.

---

## 1. Create Sale (Transactional Bill + Inventory Deduction)
**`POST /api/businesses/{businessId}/sales`**

- Validates that every item belongs to `{businessId}` and is `active = true`.
- Locks each product's `inventory` row (`PESSIMISTIC_WRITE`), verifies `available >= requestedQuantity`, and throws `409 Conflict` (`InsufficientStockException`) if stock is insufficient—rolling back the entire transaction so no partial sale or stock deduction occurs.
- Captures `unitPrice` from the product's current `sellingPrice` at the time of sale, computes `lineTotal = unitPrice * quantity`, sums `totalAmount`, deducts inventory, and persists `sales` + `sale_items` atomically.

### Request Example
```json
{
  "customerName": "Walk-in Customer",
  "paymentMethod": "CARD",
  "notes": "Morning order",
  "items": [
    { "productId": 1, "quantity": 3 },
    { "productId": 2, "quantity": 1 }
  ]
}
```
Supported `paymentMethod` values: `CASH` (default), `CARD`, `UPI`, `BANK_TRANSFER`.

### Response Example (`201 Created`)
```json
{
  "id": 1,
  "businessId": 10,
  "businessName": "Golden Crust Bakery",
  "businessType": "BAKERY",
  "customerName": "Walk-in Customer",
  "paymentMethod": "CARD",
  "notes": "Morning order",
  "totalAmount": 17.50,
  "soldAt": "2026-12-10T04:00:00Z",
  "createdAt": "2026-12-10T04:00:00Z",
  "items": [
    {
      "id": 1,
      "productId": 1,
      "productName": "Sourdough Loaf",
      "unit": "loaf",
      "unitPrice": 5.00,
      "quantity": 3,
      "lineTotal": 15.00
    },
    {
      "id": 2,
      "productId": 2,
      "productName": "Butter Croissant",
      "unit": "piece",
      "unitPrice": 2.50,
      "quantity": 1,
      "lineTotal": 2.50
    }
  ]
}
```

### Insufficient Stock Response (`409 Conflict`)
```json
{
  "timestamp": "2026-12-10T04:01:00Z",
  "status": 409,
  "error": "Conflict",
  "message": "Insufficient stock for 'Butter Croissant': requested 5, available 1",
  "path": "/api/businesses/10/sales"
}
```

---

## 2. List Previous Sales
**`GET /api/businesses/{businessId}/sales`**

Returns all previous sales for `{businessId}` ordered newest first (`soldAt DESC, id DESC`), including line items with historical `unitPrice`.

---

## 3. Get Single Sale Receipt
**`GET /api/businesses/{businessId}/sales/{saleId}`**

Returns `200 OK` with full `SaleResponse`, or `404 Not Found` if `saleId` does not belong to `{businessId}`.

---

## 4. Update Available Stock (Pre-condition Helper)
**`PATCH /api/businesses/{businessId}/products/{productId}/stock`**

```json
{ "stockQuantity": 20 }
```
Updates the `inventory` row for that product (`200 OK`, returns `ProductResponse` with updated `stockQuantity`).
