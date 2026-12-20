import { apiRequest } from './apiClient';

export function listSales(token, businessId) {
  return apiRequest(`/api/businesses/${businessId}/sales`, token, {
    method: 'GET',
  });
}

export function getSale(token, businessId, saleId) {
  return apiRequest(`/api/businesses/${businessId}/sales/${saleId}`, token, {
    method: 'GET',
  });
}

export function createSale(token, businessId, payload) {
  return apiRequest(`/api/businesses/${businessId}/sales`, token, {
    method: 'POST',
    body: JSON.stringify(payload),
  });
}
