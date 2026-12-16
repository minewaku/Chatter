import { create } from "zustand";

/**
 * The access token, in memory only (never storage). `unknown` until the start-up refresh has answered, so guards can
 * wait instead of bouncing a signed-in user to the sign-in page. `userId`, `email` and `sessionId` are read from the
 * token's `sub`, `email` and `sid` claims.
 */
type SessionState = {
  status: "unknown" | "signed-in" | "signed-out";
  accessToken: string | null;
  userId: string | null;
  email: string | null;
  sessionId: string | null;
};

const signedOut = { accessToken: null, userId: null, email: null, sessionId: null };

export const useSession = create<SessionState>(() => ({ status: "unknown", ...signedOut }));

export function setAccessToken(accessToken: string) {
  const claims = claimsOf(accessToken);
  useSession.setState({
    status: "signed-in",
    accessToken,
    userId: text(claims.sub),
    email: text(claims.email),
    sessionId: text(claims.sid),
  });
}

export function clearSession() {
  useSession.setState({ status: "signed-out", ...signedOut });
}

/** Claims are read as strings: Snowflake ids do not fit a JS number. */
function text(value: unknown): string | null {
  return typeof value === "string" ? value : typeof value === "number" ? String(value) : null;
}

function claimsOf(token: string): Record<string, unknown> {
  try {
    const payload = (token.split(".")[1] ?? "").replace(/-/g, "+").replace(/_/g, "/");
    const claims: unknown = JSON.parse(atob(payload));
    return typeof claims === "object" && claims !== null ? (claims as Record<string, unknown>) : {};
  } catch {
    return {};
  }
}
