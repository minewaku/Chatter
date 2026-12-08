import { paths } from "@/app/paths";
import { Link } from "react-router";
import { Button } from "@/shared/ui/button";
import { Card, CardContent, CardDescription, CardFooter, CardHeader, CardTitle } from "@/shared/ui/card";
import { Input } from "@/shared/ui/input";
import { Label } from "@/shared/ui/label";

const fields = [
  { id: "email", label: "Email", type: "email", autoComplete: "email" },
  { id: "username", label: "Username", type: "text", autoComplete: "username" },
  { id: "birthday", label: "Birthday", type: "date", autoComplete: "bday" },
  { id: "password", label: "Password", type: "password", autoComplete: "new-password" },
] as const;

/** Layout only; Phase 2 wires the form to POST /api/v1/auth/register. */
export function RegisterPage() {
  return (
    <Card>
      <CardHeader>
        <CardTitle>Create an account</CardTitle>
        <CardDescription>We will send a link to verify your email.</CardDescription>
      </CardHeader>
      <CardContent>
        <form className="grid gap-4" onSubmit={(event) => event.preventDefault()}>
          {fields.map((field) => (
            <div key={field.id} className="grid gap-2">
              <Label htmlFor={`register-${field.id}`}>{field.label}</Label>
              <Input id={`register-${field.id}`} type={field.type} autoComplete={field.autoComplete} />
            </div>
          ))}
          <Button type="submit" className="w-full">
            Register
          </Button>
        </form>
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
