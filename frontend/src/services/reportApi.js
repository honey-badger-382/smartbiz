import { apiRequest } from './apiClient';

export function fetchBusinessReports(token, businessId, { from, to } = {}) {
  const params = new URLSearchParams();
  if (from) params.set('from', from);
  if (to) params.set('to', to);
  const query = params.toString();
  return apiRequest(
    `/api/businesses/${businessId}/reports${query ? `?${query}` : ''}`,
    token,
    { method: 'GET' }
  );
}
