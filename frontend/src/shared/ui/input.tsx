import { Eye, EyeOff } from "lucide-react";
import * as React from "react";
import { cn } from "@/shared/lib/utils";

const inputClass = cn(
  "border-input bg-background text-ui selection:bg-primary selection:text-primary-foreground file:text-foreground placeholder:text-faint-foreground h-11.5 w-full min-w-0 rounded-lg border-2 px-3.5 transition-[color,box-shadow] outline-none file:border-0 file:bg-transparent file:text-sm file:font-medium disabled:pointer-events-none disabled:cursor-not-allowed disabled:opacity-50",
  // below 16 px iOS zooms in on focus
  "max-md:h-12.5 max-md:rounded-xl max-md:text-base",
  "focus-visible:border-primary focus-visible:shadow-focus",
  "aria-invalid:border-destructive aria-invalid:shadow-none",
);

function Input({ className, type, ...props }: React.ComponentProps<"input">) {
  if (type === "password") return <PasswordInput className={className} {...props} />;
  return <input type={type} data-slot="input" className={cn(inputClass, className)} {...props} />;
}

/**
 * A password input with its own show/hide button, which stays visible whether or not the field has focus.
 * The browser's own reveal button (Edge) is hidden, since it disappears once the field loses focus.
 */
function PasswordInput({ className, disabled, ...props }: Omit<React.ComponentProps<"input">, "type">) {
  const [visible, setVisible] = React.useState(false);
  const Icon = visible ? EyeOff : Eye;
  return (
    <div className="relative w-full">
      <input
        type={visible ? "text" : "password"}
        data-slot="input"
        disabled={disabled}
        className={cn(inputClass, className, "pr-11 [&::-ms-clear]:hidden [&::-ms-reveal]:hidden")}
        {...props}
      />
      <button
        type="button"
        disabled={disabled}
        aria-label={visible ? "Hide password" : "Show password"}
        aria-pressed={visible}
        // Keeps the caret in the field when the button is clicked.
        onMouseDown={(e) => e.preventDefault()}
        onClick={() => setVisible((v) => !v)}
        className="text-faint-foreground hover:text-foreground focus-visible:text-foreground focus-visible:shadow-focus absolute top-1/2 right-2 flex size-8 -translate-y-1/2 items-center justify-center rounded-md outline-none disabled:pointer-events-none disabled:opacity-50 max-md:right-1 max-md:size-11"
      >
        <Icon className="size-4.5" aria-hidden />
      </button>
    </div>
  );
}

export { Input };
