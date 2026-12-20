# SmartBiz Phase 5 — Product Management API Documentation

Base URL: `http://localhost:8080`

All endpoints under `/api/businesses/{businessId}/products` require:
- Header `Authorization: Bearer <JWT_TOKEN>`
- Authenticated user with role `OWNER`
- Ownership of `{businessId}` (requests targeting another owner's business return `403 Forbidden`; missing business or product returns `404 Not Found`)

---

## 1. Create Product
**`POST /api/businesses/{businessId}/products`**

Creates a new active product scoped to `{businessId}` and validates business-type-specific attributes.

### Common Request Fields
| Field | Type | Required | Constraints |
|---|---|---|---|
| `name` | string | Yes | 2–150 characters (trimmed) |
| `category` | string | Yes | 2–80 characters (trimmed) |
| `sellingPrice` | decimal | Yes | `>= 0.01`, up to 8 integer & 2 decimal digits |
| `costPrice` | decimal | Yes | `>= 0.00`, up to 8 integer & 2 decimal digits |
| `unit` | string | Yes | 1–30 characters (e.g., `loaf`, `piece`, `pack`) |
| `description` | string | No | Max 500 characters |

### Bakery-Specific Request Fields (`businessType = BAKERY`)
| Field | Type | Constraints |
|---|---|---|
| `shelfLifeDays` | integer | `>= 1` |
| `perishable` | boolean | Defaults to `true` for Bakery if omitted |
| `allergens` | string | Max 255 characters |
| `batchSize` | integer | `>= 1` |

> Sending Stationery fields (`sku`, `brand`, `packSize`, `variant`) to a `BAKERY` business returns `400 Bad Request`.

### Stationery-Specific Request Fields (`businessType = STATIONERY`)
| Field | Type | Constraints |
|---|---|---|
| `sku` | string | Max 60 characters, normalized uppercase, unique within the business |
| `brand` | string | Max 100 characters |
| `packSize` | integer | `>= 1` |
| `variant` | string | Max 100 characters |

> Sending Bakery fields (`shelfLifeDays`, `perishable`, `allergens`, `batchSize`) to a `STATIONERY` business returns `400 Bad Request`.

### Sample Request (Bakery)
```json
{
  "name": "Artisan Sourdough Loaf",
  "category": "Breads",
  "sellingPrice": 7.50,
  "costPrice": 2.40,
  "unit": "loaf",
  "description": "24-hour fermented sourdough",
  "shelfLifeDays": 3,
  "perishable": true,
  "allergens": "Wheat, Gluten",
  "batchSize": 16
}
```

### Sample Response (`201 Created`)
```json
{
  "id": 1,
  "businessId": 10,
  "businessType": "BAKERY",
  "name": "Artisan Sourdough Loaf",
  "category": "Breads",
  "sellingPrice": 7.50,
  "costPrice": 2.40,
  "profitMargin": 5.10,
  "unit": "loaf",
  "description": "24-hour fermented sourdough",
  "active": true,
  "shelfLifeDays": 3,
  "perishable": true,
  "allergens": "Wheat, Gluten",
  "batchSize": 16,
  "sku": null,
  "brand": null,
  "packSize": null,
  "variant": null,
  "createdAt": "2026-12-10T03:45:00Z",
  "updatedAt": "2026-12-10T03:45:00Z"
}
```

---

## 2. List Products for a Business
**`GET /api/businesses/{businessId}/products`**

Returns all products belonging exclusively to `{businessId}` (ordered newest first).

### Optional Query Parameters
- `active` (`true` | `false`): Filter by active or deactivated products.
- `category` (`string`): Case-insensitive category filter.

**Response:** `200 OK` — JSON array of `ProductResponse`.

---

## 3. Get Product Details
**`GET /api/businesses/{businessId}/products/{productId}`**

Fetches a single product belonging to `{businessId}`.
- `200 OK` — `ProductResponse`
- `403 Forbidden` — `{businessId}` belongs to another owner
- `404 Not Found` — business or product in that business does not exist

---

## 4. Update Product Details
**`PUT /api/businesses/{businessId}/products/{productId}`**

Updates common and business-type-specific fields using the same validation rules as `POST`.
- `200 OK` — updated `ProductResponse`
- `400 Bad Request` — validation failure, duplicate SKU, or cross-type attributes
- `403 Forbidden` — `{businessId}` belongs to another owner
- `404 Not Found` — missing business or product

---

## 5. Deactivate Product
**`PATCH /api/businesses/{businessId}/products/{productId}/deactivate`**  
*(Also aliased as `DELETE /api/businesses/{businessId}/products/{productId}` for soft-delete)*

Sets `active = false` without deleting the database record.
- `200 OK` — `ProductResponse` with `"active": false`

---

## 6. Reactivate Product
**`PATCH /api/businesses/{businessId}/products/{productId}/activate`**

Restores `active = true`.
- `200 OK` — `ProductResponse` with `"active": true`
