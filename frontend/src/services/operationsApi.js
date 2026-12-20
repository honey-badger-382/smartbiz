import { apiRequest } from './apiClient';

// Purchases
export function listPurchases(token, businessId) {
  return apiRequest(`/api/businesses/${businessId}/purchases`, token, { method: 'GET' });
}

export function createPurchase(token, businessId, payload) {
  return apiRequest(`/api/businesses/${businessId}/purchases`, token, {
    method: 'POST',
    body: JSON.stringify(payload),
  });
}

// Expenses
export function listExpenses(token, businessId, includeDeleted = false) {
  return apiRequest(`/api/businesses/${businessId}/expenses?includeDeleted=${includeDeleted}`, token, {
    method: 'GET',
  });
}

export function createExpense(token, businessId, payload) {
  return apiRequest(`/api/businesses/${businessId}/expenses`, token, {
    method: 'POST',
    body: JSON.stringify(payload),
  });
}

export function updateExpense(token, businessId, expenseId, payload) {
  return apiRequest(`/api/businesses/${businessId}/expenses/${expenseId}`, token, {
    method: 'PUT',
    body: JSON.stringify(payload),
  });
}

export function deleteExpense(token, businessId, expenseId) {
  return apiRequest(`/api/businesses/${businessId}/expenses/${expenseId}`, token, {
    method: 'DELETE',
  });
}

export function restoreExpense(token, businessId, expenseId) {
  return apiRequest(`/api/businesses/${businessId}/expenses/${expenseId}/restore`, token, {
    method: 'POST',
  });
}

// Profit & Loss and Dashboard Summary
export function getProfitLoss(token, businessId, month) {
  const q = month ? `?month=${encodeURIComponent(month)}` : '';
  return apiRequest(`/api/businesses/${businessId}/reports/profit-loss${q}`, token, { method: 'GET' });
}

export function getDashboardSummary(token, businessId) {
  return apiRequest(`/api/businesses/${businessId}/reports/dashboard`, token, { method: 'GET' });
}

// Daily Updates
export function listDailyUpdates(token, businessId) {
  return apiRequest(`/api/businesses/${businessId}/daily-updates`, token, { method: 'GET' });
}

export function createDailyUpdate(token, businessId, payload) {
  return apiRequest(`/api/businesses/${businessId}/daily-updates`, token, {
    method: 'POST',
    body: JSON.stringify(payload),
  });
}

// Notifications
export function listNotifications(token, businessId, unreadOnly = false) {
  return apiRequest(`/api/businesses/${businessId}/notifications?unreadOnly=${unreadOnly}`, token, {
    method: 'GET',
  });
}

export function refreshNotifications(token, businessId) {
  return apiRequest(`/api/businesses/${businessId}/notifications/refresh`, token, { method: 'POST' });
}

export function markNotificationRead(token, businessId, notificationId) {
  return apiRequest(`/api/businesses/${businessId}/notifications/${notificationId}/read`, token, {
    method: 'PATCH',
  });
}

export function markAllNotificationsRead(token, businessId) {
  return apiRequest(`/api/businesses/${businessId}/notifications/read-all`, token, { method: 'POST' });
}

// Stationery ML Predictions (#1-#6)
export function predictStationeryStockRequirements(token, businessId, confirmedIncoming = {}) {
  return apiRequest(`/api/businesses/${businessId}/stationery/predictions/stock-requirements`, token, {
    method: 'POST',
    body: JSON.stringify({ confirmed_incoming: confirmedIncoming }),
  });
}

export function predictStationeryPerformance(token, businessId) {
  return apiRequest(`/api/businesses/${businessId}/stationery/predictions/product-performance`, token, {
    method: 'GET',
  });
}

export function predictStationeryFinancialForecast(token, businessId) {
  return apiRequest(`/api/businesses/${businessId}/stationery/predictions/financial-forecast`, token, {
    method: 'GET',
  });
}

export function predictStationeryCompletionDays(token, businessId) {
  return apiRequest(`/api/businesses/${businessId}/stationery/predictions/stock-completion-days`, token, {
    method: 'GET',
  });
}

export function predictStationeryPriceRecommendations(token, businessId) {
  return apiRequest(`/api/businesses/${businessId}/stationery/predictions/selling-price-recommendations`, token, {
    method: 'GET',
  });
}

export function predictStationeryMarketPrices(token, businessId, area = '') {
  const q = area ? `?area=${encodeURIComponent(area)}` : '';
  return apiRequest(`/api/businesses/${businessId}/stationery/predictions/market-prices${q}`, token, {
    method: 'GET',
  });
}

export function addMarketObservation(token, payload) {
  return apiRequest('/api/market-prices', token, {
    method: 'POST',
    body: JSON.stringify(payload),
  });
}

// CSV Export & Import
export async function downloadCsvExport(token, businessId, datasetType) {
  const res = await fetch(`/api/businesses/${businessId}/csv/export/${datasetType}`, {
    headers: { Authorization: `Bearer ${token}` },
  });
  if (!res.ok) throw new Error(`Export failed (${res.status})`);
  const blob = await res.blob();
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = `${datasetType}_export.csv`;
  a.click();
  URL.revokeObjectURL(url);
}

export async function uploadExpensesCsv(token, businessId, file) {
  const form = new FormData();
  form.append('file', file);
  const res = await fetch(`/api/businesses/${businessId}/csv/import/expenses`, {
    method: 'POST',
    headers: { Authorization: `Bearer ${token}` },
    body: form,
  });
  const data = await res.json();
  if (!res.ok) throw new Error(data.message || `CSV import failed (${res.status})`);
  return data;
}
