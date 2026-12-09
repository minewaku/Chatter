import type { FieldValues, Path, UseFormSetError } from "react-hook-form";
import type { components } from "./schema/identity";

/** Every non-2xx body from the services (docs/api.md, "Errors"). Branch on `code`, never on `message`. */
export type ApiError = components["schemas"]["ApiError"];

export function isApiError(value: unknown): value is ApiError {
  return typeof value === "object" && value !== null && typeof (value as ApiError).code === "string";
}

/** Thrown by feature API functions so TanStack Query mutations carry the parsed error. */
export class ApiRequestError extends Error {
  readonly status: number;
  readonly code: string;
  readonly fieldErrors: NonNullable<ApiError["errors"]>;

  constructor(status: number, body: unknown) {
    const error = isApiError(body) ? body : undefined;
    super(error?.message ?? `Request failed (${status})`);
    this.status = status;
    this.code = error?.code ?? (status === 429 ? "too_many_attempts" : "unknown");
    this.fieldErrors = error?.errors ?? [];
  }
}

/** Unwraps an openapi-fetch result: returns the data or throws ApiRequestError. */
export function unwrap<T>(result: { data?: T; error?: unknown; response: Response }): T {
  if (result.response.ok) return result.data as T;
  throw new ApiRequestError(result.response.status, result.error);
}

/** Puts the server's field validation messages on the matching form fields; returns false when none matched. */
export function applyFieldErrors<T extends FieldValues>(
  error: ApiRequestError,
  fields: readonly Path<T>[],
  setError: UseFormSetError<T>,
): boolean {
  let applied = false;
  for (const { field, message } of error.fieldErrors) {
    const match = fields.find((name) => name === field);
    if (match && message) {
      setError(match, { type: "server", message });
      applied = true;
    }
  }
  return applied;
}
