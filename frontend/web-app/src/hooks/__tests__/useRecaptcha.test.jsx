import { act, renderHook } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { useRecaptcha } from '@/hooks/useRecaptcha';

describe('useRecaptcha', () => {
  beforeEach(() => {
    document.getElementById('google-recaptcha-v3-script')?.remove();
    delete window.grecaptcha;
  });

  afterEach(() => {
    vi.useRealTimers();
    vi.restoreAllMocks();
    document.getElementById('google-recaptcha-v3-script')?.remove();
    delete window.grecaptcha;
  });

  it('waits for Google readiness and generates a fresh token for every execution', async () => {
    const info = vi.spyOn(console, 'info').mockImplementation(() => {});
    const execute = vi.fn()
      .mockResolvedValueOnce('fresh-token-one')
      .mockResolvedValueOnce('fresh-token-two');
    window.grecaptcha = { ready: (callback) => callback(), execute };

    const { result } = renderHook(() => useRecaptcha('public-site-key'));

    await expect(result.current.execute('otp_send')).resolves.toBe('fresh-token-one');
    await expect(result.current.execute('otp_send')).resolves.toBe('fresh-token-two');
    expect(execute).toHaveBeenNthCalledWith(1, 'public-site-key', { action: 'otp_send' });
    expect(execute).toHaveBeenNthCalledWith(2, 'public-site-key', { action: 'otp_send' });
    expect(info).toHaveBeenCalledWith('[reCAPTCHA] token-generated', expect.objectContaining({
      action: 'otp_send',
      tokenPresent: true,
      tokenLength: 'fresh-token-one'.length,
    }));
    expect(info.mock.calls.flat().join(' ')).not.toContain('fresh-token-one');
    expect(info.mock.calls.flat().join(' ')).not.toContain('public-site-key');
  });

  it('waits for grecaptcha.ready before requiring the execute API', async () => {
    const execute = vi.fn().mockResolvedValue('ready-token');
    window.grecaptcha = {
      ready: (callback) => window.setTimeout(() => {
        window.grecaptcha.execute = execute;
        callback();
      }, 0),
    };

    const { result } = renderHook(() => useRecaptcha('public-site-key'));
    await expect(result.current.execute('otp_send')).resolves.toBe('ready-token');
    expect(execute).toHaveBeenCalledWith('public-site-key', { action: 'otp_send' });
  });

  it('shows an actionable error for an invalid Google site key without logging its value', async () => {
    const warn = vi.spyOn(console, 'warn').mockImplementation(() => {});
    window.grecaptcha = {
      ready: (callback) => callback(),
      execute: vi.fn().mockRejectedValue(new Error('Invalid site key')),
    };

    const { result } = renderHook(() => useRecaptcha('public-site-key'));
    await expect(result.current.execute('otp_send')).rejects.toThrow(/Confirm the public v3 site key/i);
    expect(warn).toHaveBeenCalledWith('[reCAPTCHA] invalid-site-key');
    expect(warn.mock.calls.flat().join(' ')).not.toContain('public-site-key');
    warn.mockRestore();
  });

  it('explains a Google-side registered-domain rejection', async () => {
    window.grecaptcha = {
      ready: (callback) => callback(),
      execute: vi.fn().mockRejectedValue(new Error('Invalid domain for site key')),
    };

    const { result } = renderHook(() => useRecaptcha('public-site-key'));
    await expect(result.current.execute('otp_send')).rejects.toThrow(/not authorized for the reCAPTCHA key/i);
  });

  it('loads one script when multiple hook instances request reCAPTCHA', async () => {
    const first = renderHook(() => useRecaptcha('public-site-key'));
    const second = renderHook(() => useRecaptcha('public-site-key'));
    const firstExecution = first.result.current.execute('otp_send');
    const secondExecution = second.result.current.execute('otp_send');
    const firstResult = expect(firstExecution).resolves.toBe('token');
    const secondResult = expect(secondExecution).resolves.toBe('token');
    const scripts = document.querySelectorAll('#google-recaptcha-v3-script');
    expect(scripts).toHaveLength(1);

    window.grecaptcha = { ready: (callback) => callback(), execute: vi.fn().mockResolvedValue('token') };
    await act(async () => scripts[0].dispatchEvent(new Event('load')));
    await firstResult;
    await secondResult;
  });

  it('rejects execution when the Google script fails to load', async () => {
    const { result } = renderHook(() => useRecaptcha('public-site-key'));
    const execution = result.current.execute('otp_send');
    const rejected = expect(execution).rejects.toThrow(/could not load/i);
    const script = document.getElementById('google-recaptcha-v3-script');

    await act(async () => script.dispatchEvent(new Event('error')));
    await rejected;
  });

  it('rejects execution when script loading times out', async () => {
    vi.useFakeTimers();
    const { result } = renderHook(() => useRecaptcha('public-site-key'));
    const execution = result.current.execute('otp_send');
    const rejected = expect(execution).rejects.toThrow(/did not load/i);

    await act(async () => vi.advanceTimersByTimeAsync(10001));
    await rejected;
  });

  it('rejects execution when no public site key is configured', async () => {
    const { result } = renderHook(() => useRecaptcha(''));
    await expect(result.current.execute('otp_send')).rejects.toThrow(/not configured/i);
  });
});
