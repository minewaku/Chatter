import { createBrowserRouter, Navigate } from "react-router";
import { ChannelPage } from "@/pages/ChannelPage";
import { HomePage } from "@/pages/HomePage";
import { LoginPage } from "@/pages/LoginPage";
import { NotFoundPage } from "@/pages/NotFoundPage";
import { RegisterPage } from "@/pages/RegisterPage";
import { VerifyEmailPage } from "@/pages/VerifyEmailPage";
import { AppShell } from "./layouts/AppShell";
import { AuthLayout } from "./layouts/AuthLayout";
import { paths } from "./paths";

export const router = createBrowserRouter([
  { path: "/", element: <Navigate to={paths.home} replace /> },
  {
    element: <AuthLayout />,
    children: [
      { path: paths.login, element: <LoginPage /> },
      { path: paths.register, element: <RegisterPage /> },
      { path: paths.verifyEmail, element: <VerifyEmailPage /> },
    ],
  },
  {
    // Phase 2 puts the signed-in guard here
    element: <AppShell />,
    children: [
      { path: paths.home, element: <HomePage /> },
      { path: "/channels/:guildId", element: <ChannelPage /> },
      { path: "/channels/:guildId/:channelId", element: <ChannelPage /> },
    ],
  },
  { path: "*", element: <NotFoundPage /> },
]);
