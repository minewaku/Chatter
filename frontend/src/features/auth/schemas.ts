import { z } from "zod";

// Mirrors the RegisterRequest / AuthenticateRequest constraints in the identity OpenAPI document; the server stays the
// authority and its field errors are shown as well.

const PASSWORD_SPECIALS = "#?!@$%^&*-";

export const passwordSchema = z
  .string()
  .min(8, "At least 8 characters")
  .max(128, "At most 128 characters")
  .regex(/[A-Z]/, "Add an uppercase letter")
  .regex(/[a-z]/, "Add a lowercase letter")
  .regex(/\d/, "Add a digit")
  .refine((value) => [...PASSWORD_SPECIALS].some((c) => value.includes(c)), `Add one of ${PASSWORD_SPECIALS}`);

export const registerSchema = z.object({
  email: z.email("Enter a valid email address").max(254),
  username: z.string().trim().min(1, "Choose a username").max(64, "At most 64 characters"),
  birthday: z.iso.date("Enter your birthday"),
  password: passwordSchema,
});
export type RegisterValues = z.infer<typeof registerSchema>;

export const signInSchema = z.object({
  email: z.string().trim().min(1, "Enter your email").max(254),
  password: z.string().min(1, "Enter your password").max(128),
});
export type SignInValues = z.infer<typeof signInSchema>;

export const emailOnlySchema = z.object({ email: z.email("Enter a valid email address").max(254) });
export type EmailOnlyValues = z.infer<typeof emailOnlySchema>;

const currentPassword = z.string().min(1, "Enter your current password").max(128);

// identity-access README, "Input rules"
export const usernameSchema = z.object({
  username: z
    .string()
    .trim()
    .min(1, "Enter a username")
    .max(32, "At most 32 characters")
    .regex(/^[A-Za-z0-9_.]+$/, "Only letters, digits, _ and .")
    .regex(/^[A-Za-z0-9_](.*[A-Za-z0-9_])?$/, "Start and end with a letter, digit or _")
    .refine((value) => !value.includes(".."), "No two dots in a row"),
});

export const emailChangeSchema = z.object({
  newEmail: z.email("Enter a valid email address").max(254),
  currentPassword,
});

export const passwordChangeSchema = z
  .object({ currentPassword, newPassword: passwordSchema, repeatPassword: z.string() })
  .refine((values) => values.newPassword === values.repeatPassword, {
    path: ["repeatPassword"],
    message: "The passwords do not match",
  });

export const newPasswordSchema = z
  .object({ newPassword: passwordSchema, repeatPassword: z.string() })
  .refine((values) => values.newPassword === values.repeatPassword, {
    path: ["repeatPassword"],
    message: "The passwords do not match",
  });
export type NewPasswordValues = z.infer<typeof newPasswordSchema>;

export const currentPasswordSchema = z.object({ currentPassword });
