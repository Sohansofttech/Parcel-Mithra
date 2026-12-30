import { useCallback } from 'react';

const SCRIPT_ID = 'google-recaptcha-v3-script';
const LOAD_TIMEOUT_MS = 10000;

let recaptchaReadyPromise = null;
let recaptchaReadySiteKey = null;

function diagnostic(code, details) {
  // Callers may pass only safe metadata such as action, token presence/length, and elapsed time.
  if (details) console.info(`[reCAPTCHA] ${code}`, details);
  else console.warn(`[reCAPTCHA] ${code}`);
}

function recaptchaError(code, message) {
  diagnostic(code);
  const error = new Error(message);
  error.code = code;
  return error;
}

function waitForScript(script, siteKey, timeoutMs) {
  if (window.grecaptcha?.execute) {
    diagnostic('script-already-loaded');
    return Promise.resolve();
  }
  if (!script) {
    return Promise.reject(recaptchaError(
      'script-not-found',
      'Google security verification could not load. Check your connection and try again.'
    ));
  }

  return new Promise((resolve, reject) => {
    let settled = false;
    const timeout = window.setTimeout(() => finish(recaptchaError(
      'script-load-timeout',
      'Google security verification did not load. Check Google access, browser content-security settings, and any script blockers, then try again.'
    )), timeoutMs);
    const cleanup = () => {
      window.clearTimeout(timeout);
      script.removeEventListener('load', onLoad);
      script.removeEventListener('error', onError);
    };
    const finish = (error) => {
      if (settled) return;
      settled = true;
      cleanup();
      if (error) reject(error);
      else resolve();
    };
    const onLoad = () => {
      if (window.grecaptcha?.ready) {
        diagnostic('script-loaded');
        finish();
      }
      else finish(recaptchaError(
        'script-loaded-api-unavailable',
        'Google loaded without its security API. Check that the configured key is a reCAPTCHA v3 site key and try again.'
      ));
    };
    const onError = () => finish(recaptchaError(
      'script-load-failed',
      'Google security verification could not load. Check your connection, browser content-security settings, and script blockers.'
    ));

    script.addEventListener('load', onLoad, { once: true });
    script.addEventListener('error', onError, { once: true });
    if (window.grecaptcha?.execute) finish();
    if (script.dataset.loaded === 'true' && !window.grecaptcha?.execute) onLoad();
    if (script.dataset.siteKey && script.dataset.siteKey !== siteKey) {
      finish(recaptchaError(
        'site-key-changed',
        'The security verification key changed while this page was open. Refresh the page and try again.'
      ));
    }
  });
}

function waitForReady(timeoutMs) {
  return new Promise((resolve, reject) => {
    if (!window.grecaptcha?.ready) {
      reject(recaptchaError(
        'ready-api-unavailable',
        'Google security verification is unavailable. Check Google access and browser content-security settings, then refresh and try again.'
      ));
      return;
    }
    let settled = false;
    const timeout = window.setTimeout(() => finish(recaptchaError(
      'ready-timeout',
      'Google security verification did not finish initializing. Check Google access, the registered website domain, and browser script blockers.'
    )), timeoutMs);
    const finish = (error) => {
      if (settled) return;
      settled = true;
      window.clearTimeout(timeout);
      if (error) reject(error);
      else resolve();
    };
    try {
      window.grecaptcha.ready(() => {
        if (typeof window.grecaptcha?.execute !== 'function') {
          finish(recaptchaError(
            'execute-api-unavailable',
            'Google security verification did not expose the v3 execution API. Check the site key and registered website domain.'
          ));
          return;
        }
        diagnostic('ready-complete');
        finish();
      });
    } catch {
      finish(recaptchaError(
        'ready-failed',
        'Google security verification could not initialize. Check the site key and registered website domain.'
      ));
    }
  });
}

function loadRecaptcha(siteKey) {
  if (!siteKey) return Promise.reject(new Error('Security verification is not configured in this app. Contact support.'));
  if (recaptchaReadyPromise && !window.grecaptcha?.execute && !document.getElementById(SCRIPT_ID)) {
    recaptchaReadyPromise = null;
    recaptchaReadySiteKey = null;
  }
  if (recaptchaReadyPromise) {
    if (recaptchaReadySiteKey !== siteKey) {
      return Promise.reject(new Error('The security verification site key changed. Refresh the page and try again.'));
    }
    return recaptchaReadyPromise;
  }

  recaptchaReadySiteKey = siteKey;
  const promise = (async () => {
    let script = document.getElementById(SCRIPT_ID);
    if (script?.dataset.siteKey && script.dataset.siteKey !== siteKey) {
      throw new Error('The security verification site key changed. Refresh the page and try again.');
    }
    if (!window.grecaptcha?.ready && !script) {
      script = document.createElement('script');
      script.id = SCRIPT_ID;
      script.dataset.siteKey = siteKey;
      script.src = `https://www.google.com/recaptcha/api.js?render=${encodeURIComponent(siteKey)}`;
      script.async = true;
      script.defer = true;
      diagnostic('script-load-started');
      document.head.appendChild(script);
    }
    if (!window.grecaptcha?.ready) {
      await waitForScript(script || document.getElementById(SCRIPT_ID), siteKey, LOAD_TIMEOUT_MS);
    }
    await waitForReady(LOAD_TIMEOUT_MS);
  })();

  recaptchaReadyPromise = promise.catch((error) => {
    recaptchaReadyPromise = null;
    recaptchaReadySiteKey = null;
    const failedScript = document.getElementById(SCRIPT_ID);
    if (failedScript && !window.grecaptcha?.execute) failedScript.remove();
    throw error;
  });
  return recaptchaReadyPromise;
}

/** Loads and executes Google reCAPTCHA v3 without caching tokens. */
export function useRecaptcha(siteKey) {
  const execute = useCallback(async (action = 'otp_send') => {
    const startedAt = performance.now();
    await loadRecaptcha(siteKey);
    await waitForReady(LOAD_TIMEOUT_MS);
    let token;
    try {
      token = await window.grecaptcha.execute(siteKey, { action });
    } catch (cause) {
      const reason = typeof cause?.message === 'string' ? cause.message : '';
      if (/invalid domain|domain.{0,20}(not allowed|invalid)/i.test(reason)) {
        throw recaptchaError(
          'site-domain-rejected',
          `This website domain (${window.location.hostname}) is not authorized for the reCAPTCHA key. Add it to the key’s allowed domains.`
        );
      }
      if (/invalid.{0,20}site.?key|site.?key.{0,20}invalid/i.test(reason)) {
        throw recaptchaError(
          'invalid-site-key',
          'Google rejected the configured reCAPTCHA key. Confirm the public v3 site key matches the backend configuration.'
        );
      }
      throw recaptchaError(
        'token-generation-failed',
        'Google security verification could not create a token. Check the v3 site key, registered website domain, Google access, and browser script blockers.'
      );
    }
    if (typeof token !== 'string' || token.trim().length === 0) {
      diagnostic('token-generated', { action, tokenPresent: false, tokenLength: 0 });
      throw recaptchaError(
        'empty-token',
        'Google security verification returned no token. Check the site key and registered website domain, then try again.'
      );
    }
    diagnostic('token-generated', {
      action,
      tokenPresent: true,
      tokenLength: token.length,
      elapsedMs: Math.round(performance.now() - startedAt),
    });
    return token;
  }, [siteKey]);

  return { execute };
}
