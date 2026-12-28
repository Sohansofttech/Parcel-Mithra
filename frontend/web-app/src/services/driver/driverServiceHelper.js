import {
  cloneSample,
  getDriverSampleStore,
  isDriverSampleModeEnabled,
} from './driverMockData';

export function unwrapApiResponse(response) {
  const payload = response?.data;
  if (payload && typeof payload === 'object' && 'data' in payload) {
    return payload.data;
  }
  return payload;
}

export async function runDriverService({
  liveRequest,
  sampleResolver,
  env = import.meta.env,
}) {
  if (isDriverSampleModeEnabled(env)) {
    const store = getDriverSampleStore(env);
    const sampleResult = await sampleResolver(store);
    return {
      data: cloneSample(sampleResult),
      isSampleData: true,
    };
  }

  const response = await liveRequest();
  return {
    data: unwrapApiResponse(response),
    isSampleData: false,
  };
}
