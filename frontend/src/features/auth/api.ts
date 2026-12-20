import { identityApi } from "@/shared/api/client";
import { unwrap } from "@/shared/api/errors";
import type { components } from "@/shared/api/schema/identity";
import { clearSession, setAccessToken } from "@/shared/api/session";

type Schemas = components["schemas"];

export async function register(body: Schemas["RegisterRequest"]) {
  return unwrap(await identityApi.POST("/api/v1/auth/register", { body }));
}

export async function authenticate(body: Schemas["AuthenticateRequest"]) {
  const { accessToken } = unwrap(await identityApi.POST("/api/v1/auth/authenticate", { body }));
  if (!accessToken) throw new Error("The sign-in answer had no access token");
  setAccessToken(accessToken);
}

/** Always ends the local session, even when the server call fails (it answers 204 in every normal case). */
export async function signOut() {
  try {
    await identityApi.POST("/api/v1/auth/logout");
  } finally {
    clearSession();
  }
}

export async function confirmVerification(token: string) {
  return unwrap(await identityApi.GET("/api/v1/auth/verification/confirm", { params: { query: { token } } }));
}

export async function resendVerification(email: string) {
  unwrap(await identityApi.POST("/api/v1/auth/verification/resend", { body: { email } }));
}

export async function confirmEmailChange(token: string) {
  return unwrap(await identityApi.GET("/api/v1/users/email-change/confirm", { params: { query: { token } } }));
}

export async function requestPasswordReset(email: string) {
  unwrap(await identityApi.POST("/api/v1/auth/password-reset/request", { body: { email } }));
}

export async function resetPassword(body: Schemas["ResetPasswordRequest"]) {
  unwrap(await identityApi.POST("/api/v1/auth/password-reset/confirm", { body }));
}
