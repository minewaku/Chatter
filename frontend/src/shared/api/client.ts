import createClient from "openapi-fetch";
import { refreshSession } from "./refresh";
import type { paths as IdentityPaths } from "./schema/identity";
import type { paths as MessagePaths } from "./schema/message";
import type { paths as ProfilePaths } from "./schema/profile";
import { useSession } from "./session";

/**
 * Adds the bearer token; on a 401 refreshes once (shared with every other caller) and retries once. Calls without a
 * token (public auth endpoints) are sent as they are.
 */
async function authFetch(request: Request): Promise<Response> {
  const token = useSession.getState().accessToken;
  if (!token) return fetch(request);

  const retry = request.clone();
  const response = await fetch(withBearer(request, token));
  if (response.status !== 401) return response;

  // Another caller may already have refreshed while this request was in flight.
  const current = useSession.getState().accessToken;
  const fresh = current && current !== token ? current : (await refreshSession()) && useSession.getState().accessToken;
  return fresh ? fetch(withBearer(retry, fresh)) : response;
}

function withBearer(request: Request, token: string): Request {
  const headers = new Headers(request.headers);
  headers.set("Authorization", `Bearer ${token}`);
  return new Request(request, { headers });
}

// Relative paths: the Vite dev server (or the gateway in production) serves /api/v1/...; the refresh cookie needs
// credentials on the /api/v1/auth calls.
const options = { baseUrl: "", credentials: "include" as const, fetch: authFetch };

export const identityApi = createClient<IdentityPaths>(options);
export const profileApi = createClient<ProfilePaths>(options);
export const messageApi = createClient<MessagePaths>(options);
