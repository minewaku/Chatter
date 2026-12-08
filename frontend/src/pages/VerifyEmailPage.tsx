import { Card, CardDescription, CardHeader, CardTitle } from "@/shared/ui/card";

/** Phase 2: reads ?token= and confirms it with GET /api/v1/auth/verification/confirm. */
export function VerifyEmailPage() {
  return (
    <Card>
      <CardHeader>
        <CardTitle>Verify your email</CardTitle>
        <CardDescription>Open the link we sent to your inbox.</CardDescription>
      </CardHeader>
    </Card>
  );
}
