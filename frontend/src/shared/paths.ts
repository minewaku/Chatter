/** Route paths in one place, so links never hand-build URLs. */
export const paths = {
  login: "/login",
  register: "/register",
  verifyEmail: "/verify-email",
  // where the mailed links land (identity-access builds them from these paths)
  verifyEmailConfirm: "/verify-email/confirm",
  emailChangeConfirm: "/email-change/confirm",
  home: "/channels/@me",
  guild: (guildId: string) => `/channels/${guildId}`,
  channel: (guildId: string, channelId: string) => `/channels/${guildId}/${channelId}`,
  invite: (code: string) => `/invite/${encodeURIComponent(code)}`,
} as const;
