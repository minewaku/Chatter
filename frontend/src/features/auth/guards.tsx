import { useEffect } from "react";
import { Navigate, Outlet, useLocation } from "react-router";
import { paths } from "@/shared/paths";
import { refreshSession } from "@/shared/api/refresh";
import { useSession } from "@/shared/api/session";

let started = false;

/** On app start, ask for a session once: success = signed in, failure = signed out (docs/api.md, Auth step 6). */
function useSessionBootstrap() {
  const status = useSession((state) => state.status);
  useEffect(() => {
    if (!started) {
      started = true;
      void refreshSession();
    }
  }, []);
  return status;
}

function Splash() {
  return <div className="bg-surface-rail text-muted-foreground grid h-full place-items-center text-sm">Loading…</div>;
}

/** Routes for signed-in users; others go to sign-in and come back afterwards. */
export function RequireAuth() {
  const status = useSessionBootstrap();
  const location = useLocation();
  if (status === "unknown") return <Splash />;
  if (status === "signed-out") {
    return <Navigate to={paths.login} replace state={{ from: location.pathname + location.search }} />;
  }
  return <Outlet />;
}

/** Sign-in and registration; a signed-in user is sent to the app instead. Email verification stays open to all. */
export function GuestOnly() {
  const status = useSessionBootstrap();
  if (status === "unknown") return <Splash />;
  if (status === "signed-in") return <Navigate to={paths.home} replace />;
  return <Outlet />;
}
