import { create } from "zustand";

/**
 * The access token, in memory only (never storage). `unknown` until the start-up refresh has answered, so guards can
 * wait instead of bouncing a signed-in user to the sign-in page.
 */
type SessionState = {
  status: "unknown" | "signed-in" | "signed-out";
  accessToken: string | null;
  userId: string | null;
};

export const useSession = create<SessionState>(() => ({ status: "unknown", accessToken: null, userId: null }));

export function setAccessToken(accessToken: string) {
  useSession.setState({ status: "signed-in", accessToken, userId: subjectOf(accessToken) });
}

export function clearSession() {
  useSession.setState({ status: "signed-out", accessToken: null, userId: null });
}

/** The user id is the JWT `sub` claim; read it as a string (Snowflake ids do not fit a JS number). */
function subjectOf(token: string): string | null {
  try {
    const payload = (token.split(".")[1] ?? "").replace(/-/g, "+").replace(/_/g, "/");
    const sub: unknown = JSON.parse(atob(payload)).sub;
    return typeof sub === "string" ? sub : null;
  } catch {
    return null;
  }
}
