import { z } from "zod";

// Mirrors the RegisterRequest / AuthenticateRequest constraints in the identity OpenAPI document; the server stays the
// authority and its field errors are shown as well.

const PASSWORD_SPECIALS = "#?!@$%^&*-";

export const registerSchema = z.object({
  email: z.email("Enter a valid email address").max(254),
  username: z.string().trim().min(1, "Choose a username").max(64, "At most 64 characters"),
  birthday: z.iso.date("Enter your birthday"),
  password: z
    .string()
    .min(8, "At least 8 characters")
    .max(128, "At most 128 characters")
    .regex(/[A-Z]/, "Add an uppercase letter")
    .regex(/[a-z]/, "Add a lowercase letter")
    .regex(/\d/, "Add a digit")
    .refine((value) => [...PASSWORD_SPECIALS].some((c) => value.includes(c)), `Add one of ${PASSWORD_SPECIALS}`),
});
export type RegisterValues = z.infer<typeof registerSchema>;

export const signInSchema = z.object({
  email: z.string().trim().min(1, "Enter your email").max(254),
  password: z.string().min(1, "Enter your password").max(128),
});
export type SignInValues = z.infer<typeof signInSchema>;

export const resendSchema = z.object({ email: z.email("Enter a valid email address").max(254) });
export type ResendValues = z.infer<typeof resendSchema>;
