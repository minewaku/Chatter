import type { ReactNode } from "react";
import { create } from "zustand";
import { isPhone } from "@/shared/hooks/useIsPhone";

/** How the action went; it picks the tile colour, the icon and how long the toast stays. */
export type ToastKind = "success" | "info" | "owner" | "error" | "warning" | "pending";

export interface ToastOptions {
  description?: ReactNode;
  /** One button, such as "Try again"; pressing it also closes the toast. */
  action?: { label: string; onClick: () => void };
  /** Milliseconds; `Infinity` keeps it until it is closed. */
  duration?: number;
  /** Showing a toast with the id of one on screen replaces it, so a pending toast can turn into its outcome. */
  id?: string;
}

export interface Toast extends ToastOptions {
  id: string;
  kind: ToastKind;
  title: ReactNode;
  duration: number;
  /** New on every show, so a replaced toast restarts its timer. */
  key: number;
}

/** Success says it briefly; info has more to read; errors, warnings and pending work stay until closed or replaced. */
const durations: Record<ToastKind, number> = {
  success: 4000,
  owner: 4000,
  info: 6000,
  error: Infinity,
  warning: Infinity,
  pending: Infinity,
};

/** More than this and the oldest goes; a phone has room for fewer. */
export const TOAST_LIMIT = 3;
const PHONE_TOAST_LIMIT = 2;

export const useToasts = create<{ toasts: Toast[] }>(() => ({ toasts: [] }));

let seq = 0;

function show(kind: ToastKind, title: ReactNode, options: ToastOptions = {}): string {
  const key = ++seq;
  const id = options.id ?? `toast-${key}`;
  const next: Toast = { ...options, id, kind, title, key, duration: options.duration ?? durations[kind] };
  useToasts.setState(({ toasts }) => {
    const at = toasts.findIndex((t) => t.id === id);
    if (at >= 0) return { toasts: toasts.map((t, i) => (i === at ? next : t)) };
    return { toasts: [...toasts, next].slice(-(isPhone() ? PHONE_TOAST_LIMIT : TOAST_LIMIT)) };
  });
  return id;
}

/** The answer to something the user just did. Field and form errors stay in the form; this tells how it went. */
export const toast = {
  success: (title: ReactNode, options?: ToastOptions) => show("success", title, options),
  info: (title: ReactNode, options?: ToastOptions) => show("info", title, options),
  owner: (title: ReactNode, options?: ToastOptions) => show("owner", title, options),
  error: (title: ReactNode, options?: ToastOptions) => show("error", title, options),
  warning: (title: ReactNode, options?: ToastOptions) => show("warning", title, options),
  pending: (title: ReactNode, options?: ToastOptions) => show("pending", title, options),
  dismiss: (id: string) => useToasts.setState(({ toasts }) => ({ toasts: toasts.filter((t) => t.id !== id) })),
};
