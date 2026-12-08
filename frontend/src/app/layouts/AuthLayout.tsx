import { MessagesSquare } from "lucide-react";
import { Outlet } from "react-router";

/** Centered card on a quiet background, for sign-in, registration and email verification. */
export function AuthLayout() {
  return (
    <div className="bg-surface-rail flex min-h-full items-center justify-center p-8">
      <div className="w-full max-w-md">
        <div className="mb-6 flex items-center justify-center gap-2 text-lg font-semibold">
          <MessagesSquare className="text-primary size-6" aria-hidden />
          Chatter
        </div>
        <Outlet />
      </div>
    </div>
  );
}
