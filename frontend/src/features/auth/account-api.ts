import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { identityApi } from "@/shared/api/client";
import { unwrap } from "@/shared/api/errors";
import type { components } from "@/shared/api/schema/identity";
import { signOut } from "./api";

type Schemas = components["schemas"];
export type AccountSession = Schemas["SessionResponse"];

export const accountKeys = { sessions: ["account", "sessions"] as const };

/** The caller's sessions that can still be used, newest first (the service lists revoked ones too). */
export function useSessions() {
  return useQuery({
    queryKey: accountKeys.sessions,
    queryFn: async () => unwrap(await identityApi.GET("/api/v1/sessions")),
    select: (sessions) => sessions.filter((session) => !session.revokedAt),
  });
}

/** Ends the local session and drops every cached query: used when the service has just ended all of our sessions. */
function useSignOutEverywhere() {
  const queryClient = useQueryClient();
  return async () => {
    await signOut();
    queryClient.clear();
  };
}

export function useChangeUsername() {
  return useMutation({
    mutationFn: async (body: Schemas["ChangeUsernameRequest"]) =>
      unwrap(await identityApi.PUT("/api/v1/users/@me/username", { body })),
  });
}

/** Changing the password ends every session, this one included, so it signs out here too. */
export function useChangePassword() {
  const signOutEverywhere = useSignOutEverywhere();
  return useMutation({
    mutationFn: async (body: Schemas["ChangePasswordRequest"]) =>
      unwrap(await identityApi.PUT("/api/v1/users/@me/password", { body })),
    onSuccess: signOutEverywhere,
  });
}

/** The address changes only once the link mailed to the new one is opened. */
export function useRequestEmailChange() {
  return useMutation({
    mutationFn: async (body: Schemas["ChangeEmailRequest"]) =>
      unwrap(await identityApi.POST("/api/v1/users/@me/email-change", { body })),
  });
}

export function useCloseAccount() {
  const signOutEverywhere = useSignOutEverywhere();
  return useMutation({
    mutationFn: async (body: Schemas["CloseAccountRequest"]) =>
      unwrap(await identityApi.POST("/api/v1/users/@me/close", { body })),
    onSuccess: signOutEverywhere,
  });
}

export function useRevokeSession() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async ({ sessionId, currentPassword }: { sessionId: string; currentPassword: string }) =>
      unwrap(
        await identityApi.POST("/api/v1/sessions/{sessionId}/revoke", {
          params: { path: { sessionId } },
          body: { currentPassword },
        }),
      ),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: accountKeys.sessions }),
  });
}

export function useRevokeOtherSessions() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async (body: Schemas["RevokeOtherSessionsRequest"]) =>
      unwrap(await identityApi.POST("/api/v1/sessions/revoke-others", { body })),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: accountKeys.sessions }),
  });
}

const accountErrorMessages: Record<string, string> = {
  validation_failed: "Check the highlighted fields.",
  reauthentication_failed: "That is not your current password.",
  account_already_exists: "That is already taken by another account.",
  username_unchanged: "That is already your username.",
  email_unchanged: "That is already your email address.",
  password_unchanged: "The new password is the same as the current one.",
  session_not_found: "That session has already ended.",
  session_unusable: "This session is no longer valid. Sign in again.",
  account_inaccessible: "Your account cannot be changed right now.",
  too_many_attempts: "Too many attempts. Wait a few minutes and try again.",
  mail_unavailable: "Email cannot be sent right now. Try again in a minute.",
  service_unavailable: "The service is unavailable right now. Try again later.",
};

export function accountErrorMessage(error: unknown): string {
  const code = (error as { code?: unknown } | null)?.code;
  return (typeof code === "string" && accountErrorMessages[code]) || "Something went wrong. Try again.";
}
