import type { ComponentProps } from "react";
import { FormField } from "@/shared/ui/form-field";

/** The taller field of the auth pages. */
export function AuthField(props: ComponentProps<typeof FormField>) {
  return <FormField className="h-12 rounded-xl px-4 max-md:px-3.5" {...props} />;
}
