import { Link } from "react-router";
import { Button } from "@/shared/ui/button";

export function NotFoundPage() {
  return (
    <div className="flex h-full flex-col items-center justify-center gap-4">
      <p className="text-2xl font-semibold">Page not found</p>
      <Button asChild variant="secondary">
        <Link to="/">Back to Chatter</Link>
      </Button>
    </div>
  );
}
