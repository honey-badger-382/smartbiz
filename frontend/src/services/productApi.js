import { apiRequest } from './apiClient';

export function listProducts(token, businessId, { active, category } = {}) {
  const params = new URLSearchParams();
  if (typeof active === 'boolean') {
    params.set('active', String(active));
  }
  if (category && category.trim()) {
    params.set('category', category.trim());
  }
  const query = params.toString();
  const url = `/api/businesses/${businessId}/products${query ? `?${query}` : ''}`;
  return apiRequest(url, token, { method: 'GET' });
}

export function getProduct(token, businessId, productId) {
  return apiRequest(`/api/businesses/${businessId}/products/${productId}`, token, {
    method: 'GET',
  });
}

export function createProduct(token, businessId, payload) {
  return apiRequest(`/api/businesses/${businessId}/products`, token, {
    method: 'POST',
    body: JSON.stringify(payload),
  });
}

export function updateProduct(token, businessId, productId, payload) {
  return apiRequest(`/api/businesses/${businessId}/products/${productId}`, token, {
    method: 'PUT',
    body: JSON.stringify(payload),
  });
}

export function deactivateProduct(token, businessId, productId) {
  return apiRequest(`/api/businesses/${businessId}/products/${productId}/deactivate`, token, {
    method: 'PATCH',
  });
}

export function activateProduct(token, businessId, productId) {
  return apiRequest(`/api/businesses/${businessId}/products/${productId}/activate`, token, {
    method: 'PATCH',
  });
}

export function updateProductStock(token, businessId, productId, stockQuantity) {
  return apiRequest(`/api/businesses/${businessId}/products/${productId}/stock`, token, {
    method: 'PATCH',
    body: JSON.stringify({ stockQuantity }),
  });
}
