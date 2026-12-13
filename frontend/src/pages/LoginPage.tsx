import { Link } from "react-router";
import { paths } from "@/shared/paths";
import { SignInForm } from "@/features/auth";
import { Card, CardContent, CardDescription, CardFooter, CardHeader, CardTitle } from "@/shared/ui/card";

export function LoginPage() {
  return (
    <Card>
      <CardHeader>
        <CardTitle>Welcome back</CardTitle>
        <CardDescription>Sign in to continue to Chatter.</CardDescription>
      </CardHeader>
      <CardContent>
        <SignInForm />
      </CardContent>
      <CardFooter className="text-muted-foreground text-sm">
        No account?&nbsp;
        <Link to={paths.register} className="text-primary hover:underline">
          Register
        </Link>
      </CardFooter>
    </Card>
  );
}
