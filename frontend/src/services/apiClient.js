/* ============================================================
   Ghost CTI — API Client
   Features:
   - Configurable retry with exponential backoff
   - Request timeout
   - AbortController support for cancellation
   - Network error detection with retry
   - Request/response interceptors
   ============================================================ */

const API_BASE_URL = import.meta.env.VITE_API_BASE_URL || '';
// API key is handled server-side by nginx reverse proxy — never exposed in frontend code

// Configuration
const CONFIG = {
  timeout: 15000,           // 15s default timeout
  maxRetries: 2,            // Retry up to 2 times on transient errors
  retryDelay: 1000,         // Base retry delay (ms), doubled each attempt
  retryableStatuses: [408, 429, 502, 503, 504], // HTTP statuses eligible for retry
};

/**
 * Sleep utility for retry backoff.
 */
function sleep(ms) {
  return new Promise((resolve) => setTimeout(resolve, ms));
}

/**
 * Determine if an error is retryable (network error or specific HTTP status).
 */
function isRetryable(error) {
  if (error.isNetworkError) return true;
  if (error.isTimeoutError) return true;
  if (CONFIG.retryableStatuses.includes(error.status)) return true;
  return false;
}

/**
 * Core request function with retry logic, timeout, and abort support.
 *
 * @param {string} path - API path (appended to API_BASE_URL)
 * @param {object} options - Fetch options
 * @param {object} requestOptions - Additional options: { timeout, maxRetries, signal }
 * @returns {Promise<{data: any}>}
 */
async function request(path, options = {}, requestOptions = {}) {
  const url = `${API_BASE_URL}${path}`;
  const timeout = requestOptions.timeout ?? CONFIG.timeout;
  const maxRetries = requestOptions.maxRetries ?? CONFIG.maxRetries;

  const headers = {

    'Accept': 'application/json',
    ...options.headers,
  };

  if (options.body && typeof options.body === 'object' && !(options.body instanceof FormData)) {
    headers['Content-Type'] = 'application/json';
    options.body = JSON.stringify(options.body);
  }

  let lastError = null;

  for (let attempt = 0; attempt <= maxRetries; attempt++) {
    // Create an AbortController that combines user signal and timeout
    const controller = new AbortController();
    const timeoutId = setTimeout(() => controller.abort(), timeout);

    // Link to external signal if provided
    let externalSignalCleanup;
    if (requestOptions.signal) {
      if (requestOptions.signal.aborted) {
        clearTimeout(timeoutId);
        throw new Error('Request aborted');
      }
      const onAbort = () => controller.abort();
      requestOptions.signal.addEventListener('abort', onAbort);
      externalSignalCleanup = () => requestOptions.signal.removeEventListener('abort', onAbort);
    }

    try {
      const response = await fetch(url, {
        ...options,
        headers,
        signal: controller.signal,
        cache: 'no-store',
      });

      clearTimeout(timeoutId);
      externalSignalCleanup?.();

      if (!response.ok) {
        let errorBody;
        try {
          errorBody = await response.json();
        } catch {
          errorBody = { message: response.statusText };
        }

        const error = new Error(errorBody.message || `HTTP ${response.status}`);
        error.status = response.status;
        error.body = errorBody;
        lastError = error;

        // Retry on retryable statuses
        if (attempt < maxRetries && isRetryable(error)) {
          const delay = CONFIG.retryDelay * Math.pow(2, attempt);
          await sleep(delay);
          continue;
        }

        throw error;
      }

      if (response.status === 204) {
        return { data: null };
      }

      const data = await response.json();
      return { data };

    } catch (error) {
      clearTimeout(timeoutId);
      externalSignalCleanup?.();

      // User-initiated abort — don't retry
      if (error.name === 'AbortError') {
        if (requestOptions.signal?.aborted) {
          throw new Error('Request aborted');
        }
        // Timeout abort
        const timeoutError = new Error(`Request timed out after ${timeout}ms`);
        timeoutError.isTimeoutError = true;
        lastError = timeoutError;

        if (attempt < maxRetries) {
          const delay = CONFIG.retryDelay * Math.pow(2, attempt);
          await sleep(delay);
          continue;
        }
        throw timeoutError;
      }

      // Network error
      if (!error.status) {
        const networkError = new Error('Network error: Unable to reach API server');
        networkError.isNetworkError = true;
        lastError = networkError;

        if (attempt < maxRetries) {
          const delay = CONFIG.retryDelay * Math.pow(2, attempt);
          await sleep(delay);
          continue;
        }
        throw networkError;
      }

      lastError = error;
      throw error;
    }
  }

  // All retries exhausted
  throw lastError;
}

/**
 * GET request with query params.
 */
async function get(path, params = {}, requestOptions = {}) {
  const searchParams = new URLSearchParams();
  Object.entries(params).forEach(([key, value]) => {
    if (value !== undefined && value !== null && value !== '') {
      searchParams.append(key, String(value));
    }
  });
  const queryString = searchParams.toString();
  const fullPath = queryString ? `${path}?${queryString}` : path;
  return request(fullPath, { method: 'GET' }, requestOptions);
}

/**
 * POST request.
 */
async function post(path, body = {}, requestOptions = {}) {
  return request(path, { method: 'POST', body }, requestOptions);
}

/**
 * PUT request.
 */
async function put(path, body = {}, requestOptions = {}) {
  return request(path, { method: 'PUT', body }, requestOptions);
}

/**
 * DELETE request.
 */
async function del(path, requestOptions = {}) {
  return request(path, { method: 'DELETE' }, requestOptions);
}

const apiClient = { get, post, put, del, request };

export default apiClient;