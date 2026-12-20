import { apiRequest } from './apiClient';

const SELECTED_BUSINESS_KEY = 'smartbiz_selected_business_id';

export function getStoredSelectedBusinessId() {
  const raw = localStorage.getItem(SELECTED_BUSINESS_KEY);
  if (!raw) {
    return null;
  }
  const parsed = Number(raw);
  return Number.isFinite(parsed) && parsed > 0 ? parsed : null;
}

export function setStoredSelectedBusinessId(businessId) {
  if (businessId) {
    localStorage.setItem(SELECTED_BUSINESS_KEY, String(businessId));
  } else {
    localStorage.removeItem(SELECTED_BUSINESS_KEY);
  }
}

export function listBusinesses(token) {
  return apiRequest('/api/businesses', token, { method: 'GET' });
}

export function getBusiness(token, businessId) {
  return apiRequest(`/api/businesses/${businessId}`, token, { method: 'GET' });
}

export function createBusiness(token, payload) {
  return apiRequest('/api/businesses', token, {
    method: 'POST',
    body: JSON.stringify(payload),
  });
}

export function selectBusiness(token, businessId) {
  return apiRequest(`/api/businesses/${businessId}/select`, token, {
    method: 'POST',
  });
}

export function updateBusiness(token, businessId, payload) {
  return apiRequest(`/api/businesses/${businessId}`, token, {
    method: 'PUT',
    body: JSON.stringify(payload),
  });
}

export function deleteBusiness(token, businessId) {
  return apiRequest(`/api/businesses/${businessId}`, token, {
    method: 'DELETE',
  });
}
