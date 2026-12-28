import axios from 'axios';

export function apiErrorMessage(error: unknown, fallback: string): string {
  if (axios.isAxiosError<{ error?: unknown; detail?: unknown }>(error)) {
    const message = error.response?.data?.error ?? error.response?.data?.detail;
    if (typeof message === 'string' && message.trim()) return message;
  }
  return fallback;
}
