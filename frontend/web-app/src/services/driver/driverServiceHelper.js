export function unwrapApiResponse(response) {
  const payload = response?.data;
  if (payload && typeof payload === 'object' && 'success' in payload) {
    return payload.data ?? null;
  }
  if (payload && typeof payload === 'object' && 'data' in payload) {
    return payload.data;
  }
  return payload ?? null;
}

export async function runDriverService({ liveRequest }) {
  if (typeof liveRequest !== 'function') {
    throw new Error('Live backend request handler is required.');
  }
  const response = await liveRequest();
  return {
    data: unwrapApiResponse(response),
    isSampleData: false,
  };
}
