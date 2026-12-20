import { apiRequest } from './apiClient';

export function listPredictions(token, businessId, productId) {
  const query = productId ? `?productId=${productId}` : '';
  return apiRequest(`/api/businesses/${businessId}/predictions${query}`, token, {
    method: 'GET',
  });
}

export function generatePrediction(token, businessId, productId, payload) {
  return apiRequest(`/api/businesses/${businessId}/predictions/products/${productId}`, token, {
    method: 'POST',
    body: JSON.stringify(payload),
  });
}
