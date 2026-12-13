import { Link } from "react-router";
import { paths } from "@/shared/paths";
import { RegisterForm } from "@/features/auth";
import { Card, CardContent, CardDescription, CardFooter, CardHeader, CardTitle } from "@/shared/ui/card";

export function RegisterPage() {
  return (
    <Card>
      <CardHeader>
        <CardTitle>Create an account</CardTitle>
        <CardDescription>We will send a link to verify your email.</CardDescription>
      </CardHeader>
      <CardContent>
        <RegisterForm />
      </CardContent>
      <CardFooter className="text-muted-foreground text-sm">
        Already registered?&nbsp;
        <Link to={paths.login} className="text-primary hover:underline">
          Sign in
        </Link>
      </CardFooter>
    </Card>
  );
}
