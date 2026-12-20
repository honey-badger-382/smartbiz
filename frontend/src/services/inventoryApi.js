import { apiRequest } from './apiClient';

export function listInventory(token, businessId) {
  return apiRequest(`/api/businesses/${businessId}/inventory`, token, {
    method: 'GET',
  });
}

export function getInventorySummary(token, businessId) {
  return apiRequest(`/api/businesses/${businessId}/inventory/summary`, token, {
    method: 'GET',
  });
}

export function listLowStock(token, businessId) {
  return apiRequest(`/api/businesses/${businessId}/inventory/low-stock`, token, {
    method: 'GET',
  });
}

export function listAdjustments(token, businessId) {
  return apiRequest(`/api/businesses/${businessId}/inventory/adjustments`, token, {
    method: 'GET',
  });
}

export function adjustStock(token, businessId, productId, payload) {
  return apiRequest(`/api/businesses/${businessId}/inventory/${productId}/adjust`, token, {
    method: 'POST',
    body: JSON.stringify(payload),
  });
}

export function updateMinStock(token, businessId, productId, minStockQuantity) {
  return apiRequest(`/api/businesses/${businessId}/inventory/${productId}/min-stock`, token, {
    method: 'PATCH',
    body: JSON.stringify({ minStockQuantity }),
  });
}
