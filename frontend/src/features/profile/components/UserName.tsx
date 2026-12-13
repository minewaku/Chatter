import { useDisplayName } from "../useDisplayName";

/** Any user's display name, as inline text. */
export function UserName({ userId }: { userId: string | undefined }) {
  return <>{useDisplayName(userId)}</>;
}
