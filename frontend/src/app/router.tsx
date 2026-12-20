import { createBrowserRouter, Navigate } from "react-router";
import { GuestOnly, RequireAuth } from "@/features/auth";
import { GuildPage } from "@/pages/GuildPage";
import { HomePage } from "@/pages/HomePage";
import { InvitePage } from "@/pages/InvitePage";
import { LoginPage } from "@/pages/LoginPage";
import { NotFoundPage } from "@/pages/NotFoundPage";
import { ForgotPasswordPage, ResetPasswordPage } from "@/pages/PasswordResetPages";
import { RegisterPage } from "@/pages/RegisterPage";
import { EmailChangeConfirmPage, VerifyEmailConfirmPage } from "@/pages/MailedLinkPages";
import { VerifyEmailPage } from "@/pages/VerifyEmailPage";
import { AppShell } from "./layouts/AppShell";
import { AuthLayout } from "./layouts/AuthLayout";
import { BackdropLayout } from "./layouts/BackdropLayout";
import { paths } from "@/shared/paths";

export const router = createBrowserRouter([
  { path: "/", element: <Navigate to={paths.home} replace /> },
  // public: opened from an email, signed in or not
  { path: paths.verifyEmailConfirm, element: <VerifyEmailConfirmPage /> },
  { path: paths.emailChangeConfirm, element: <EmailChangeConfirmPage /> },
  {
    element: <AuthLayout />,
    children: [
      {
        element: <GuestOnly />,
        children: [
          { path: paths.login, element: <LoginPage /> },
          { path: paths.register, element: <RegisterPage /> },
          { path: paths.forgotPassword, element: <ForgotPasswordPage /> },
        ],
      },
      { path: paths.verifyEmail, element: <VerifyEmailPage /> },
      // opened from an email, signed in or not
      { path: paths.resetPassword, element: <ResetPasswordPage /> },
    ],
  },
  {
    element: <RequireAuth />,
    children: [
      { element: <BackdropLayout />, children: [{ path: "/invite/:code", element: <InvitePage /> }] },
      {
        element: <AppShell />,
        children: [
          { path: paths.home, element: <HomePage /> },
          { path: "/channels/:guildId", element: <GuildPage /> },
          { path: "/channels/:guildId/:channelId", element: <GuildPage /> },
        ],
      },
    ],
  },
  { path: "*", element: <NotFoundPage /> },
]);
