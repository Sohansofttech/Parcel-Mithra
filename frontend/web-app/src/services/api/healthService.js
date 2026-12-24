import apiClient from './apiClient';

/**
 * Queries GET /api/v1/health on the Spring Boot backend.
 */
export async function fetchHealthStatus() {
  const response = await apiClient.get('/health');
  return response.data;
}
