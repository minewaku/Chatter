import { clearSession, setAccessToken } from "./session";

const REFRESH_URL = "/api/v1/auth/refresh";
const LOCK_NAME = "chatter-auth-refresh";

let inFlight: Promise<boolean> | null = null;

/**
 * Exchanges the refresh cookie for a new access token. Single-flight: callers in this tab share one request, and a Web
 * Lock serializes tabs, because the cookie rotates and replaying an old one ends the whole session.
 * Resolves true when signed in; on failure the session is cleared.
 */
export function refreshSession(): Promise<boolean> {
  inFlight ??= withLock(doRefresh).finally(() => {
    inFlight = null;
  });
  return inFlight;
}

async function doRefresh(): Promise<boolean> {
  try {
    const response = await fetch(REFRESH_URL, { method: "POST", credentials: "include" });
    if (response.ok) {
      const body = (await response.json()) as { accessToken?: string };
      if (body.accessToken) {
        setAccessToken(body.accessToken);
        return true;
      }
    }
  } catch {
    // network error: treat as signed out; the user can sign in again
  }
  clearSession();
  return false;
}

async function withLock(task: () => Promise<boolean>): Promise<boolean> {
  if (typeof navigator === "undefined" || !navigator.locks) return task();
  return await navigator.locks.request(LOCK_NAME, task);
}
