import { zodResolver } from "@hookform/resolvers/zod";
import { KeyRound, LogOut, MailCheck, MonitorSmartphone, Trash2 } from "lucide-react";
import { type ReactNode, useState } from "react";
import { type FieldValues, type Path, type UseFormSetError, useForm } from "react-hook-form";
import { ApiRequestError, applyFieldErrors } from "@/shared/api/errors";
import { useSession } from "@/shared/api/session";
import { toast } from "@/shared/lib/toast";
import { Button, phoneButtonClass } from "@/shared/ui/button";
import { ConfirmDialog } from "@/shared/ui/confirm-dialog";
import { FormAlert, FormField } from "@/shared/ui/form-field";
import {
  type AccountSession,
  accountErrorMessage,
  useChangePassword,
  useChangeUsername,
  useCloseAccount,
  useRequestEmailChange,
  useRevokeOtherSessions,
  useRevokeSession,
  useSessions,
} from "../account-api";
import { currentPasswordSchema, emailChangeSchema, passwordChangeSchema, usernameSchema } from "../schemas";

/** Shows the server's field errors on the form; a wrong current password goes on that field. */
function showServerError<T extends FieldValues>(
  error: unknown,
  fields: readonly Path<T>[],
  setError: UseFormSetError<T>,
) {
  if (!(error instanceof ApiRequestError)) return;
  if (error.code === "reauthentication_failed" && fields.includes("currentPassword" as Path<T>)) {
    setError("currentPassword" as Path<T>, { type: "server", message: "That is not your current password." });
    return;
  }
  applyFieldErrors(error, fields, setError);
}

/** Form-level message, unless the error was put on a field. */
function formError(error: unknown): string | undefined {
  if (!error) return undefined;
  if (error instanceof ApiRequestError && (error.code === "reauthentication_failed" || error.fieldErrors.length))
    return undefined;
  return accountErrorMessage(error);
}

function Section({ title, hint, children }: { title: string; hint?: ReactNode; children: ReactNode }) {
  return (
    <section className="bg-background max-md:bg-ink grid gap-3.5 rounded-2xl p-4.5 max-md:px-4">
      <div className="grid gap-1">
        <h3 className="text-[1.0625rem] font-bold">{title}</h3>
        {hint && <p className="text-muted-foreground text-sm">{hint}</p>}
      </div>
      {children}
    </section>
  );
}

function EmailSection() {
  const email = useSession((s) => s.email);
  const request = useRequestEmailChange();
  const [sentTo, setSentTo] = useState<string>();
  const form = useForm({
    resolver: zodResolver(emailChangeSchema),
    defaultValues: { newEmail: "", currentPassword: "" },
  });
  const { errors } = form.formState;
  const submit = form.handleSubmit((values) =>
    request.mutate(values, {
      onSuccess: () => {
        setSentTo(values.newEmail);
        form.reset();
      },
      onError: (error) => showServerError(error, ["newEmail", "currentPassword"], form.setError),
    }),
  );
  return (
    <Section
      title="Email"
      hint={
        <>
          Signed in as <span className="text-foreground font-semibold">{email ?? "unknown"}</span>. A new address takes
          effect once you open the link we mail to it.
        </>
      }
    >
      {sentTo && (
        <p
          role="status"
          className="bg-info/15 text-info flex items-center gap-2 rounded-xl px-3.5 py-3 text-sm font-medium"
        >
          <MailCheck className="size-4.5 shrink-0" aria-hidden /> We sent a confirmation link to {sentTo}.
        </p>
      )}
      <form className="grid gap-3.5" noValidate onSubmit={submit}>
        <FormAlert message={formError(request.error)} />
        <div className="grid grid-cols-2 gap-3 max-md:grid-cols-1 max-md:gap-3.5">
          <FormField
            id="account-new-email"
            label="New email"
            type="email"
            autoComplete="email"
            error={errors.newEmail?.message}
            {...form.register("newEmail")}
          />
          <FormField
            id="account-email-password"
            label="Current password"
            type="password"
            autoComplete="current-password"
            error={errors.currentPassword?.message}
            {...form.register("currentPassword")}
          />
        </div>
        <div className="flex justify-end">
          <Button type="submit" className={phoneButtonClass} disabled={request.isPending}>
            {request.isPending ? "Sending…" : "Send confirmation link"}
          </Button>
        </div>
      </form>
    </Section>
  );
}

function UsernameSection() {
  const change = useChangeUsername();
  const form = useForm({ resolver: zodResolver(usernameSchema), defaultValues: { username: "" } });
  const { errors } = form.formState;
  const submit = form.handleSubmit((values) =>
    change.mutate(values, {
      onSuccess: () => {
        form.reset();
        toast.success("Username changed", { description: `Your username is ${values.username} now.` });
      },
      onError: (error) => showServerError(error, ["username"], form.setError),
    }),
  );
  return (
    <Section
      title="Username"
      hint="Letters, digits, _ and . — up to 32 characters. Your display name is set under Profile."
    >
      <form className="grid gap-3.5" noValidate onSubmit={submit}>
        <FormAlert message={formError(change.error)} />
        <div className="flex items-start gap-3 max-md:flex-col max-md:items-stretch max-md:gap-3.5">
          <div className="flex-1">
            <FormField
              id="account-username"
              label="New username"
              autoComplete="username"
              error={errors.username?.message}
              {...form.register("username")}
            />
          </div>
          <Button type="submit" className={`mt-5.5 h-11.5 max-md:mt-0 ${phoneButtonClass}`} disabled={change.isPending}>
            {change.isPending ? "Saving…" : "Change"}
          </Button>
        </div>
      </form>
    </Section>
  );
}

function PasswordSection() {
  const change = useChangePassword();
  const form = useForm({
    resolver: zodResolver(passwordChangeSchema),
    defaultValues: { currentPassword: "", newPassword: "", repeatPassword: "" },
  });
  const { errors } = form.formState;
  const submit = form.handleSubmit(({ currentPassword, newPassword }) =>
    change.mutate(
      { currentPassword, newPassword },
      {
        onSuccess: () => toast.success("Password changed", { description: "Sign in again with the new password." }),
        onError: (error) => showServerError(error, ["currentPassword", "newPassword"], form.setError),
      },
    ),
  );
  return (
    <Section title="Password" hint="Changing it signs you out everywhere, here too.">
      <form className="grid gap-3.5" noValidate onSubmit={submit}>
        <FormAlert message={formError(change.error)} />
        <FormField
          id="account-current-password"
          label="Current password"
          type="password"
          autoComplete="current-password"
          error={errors.currentPassword?.message}
          {...form.register("currentPassword")}
        />
        <div className="grid grid-cols-2 gap-3 max-md:grid-cols-1 max-md:gap-3.5">
          <FormField
            id="account-new-password"
            label="New password"
            type="password"
            autoComplete="new-password"
            error={errors.newPassword?.message}
            {...form.register("newPassword")}
          />
          <FormField
            id="account-repeat-password"
            label="Repeat new password"
            type="password"
            autoComplete="new-password"
            error={errors.repeatPassword?.message}
            {...form.register("repeatPassword")}
          />
        </div>
        <div className="flex justify-end">
          <Button type="submit" className={phoneButtonClass} disabled={change.isPending}>
            <KeyRound /> {change.isPending ? "Changing…" : "Change password"}
          </Button>
        </div>
      </form>
    </Section>
  );
}

/** A destructive step that the service lets through only with the current password. */
function PasswordConfirm({
  open,
  onOpenChange,
  title,
  description,
  confirmLabel,
  icon,
  pending,
  error,
  onConfirm,
}: {
  open: boolean;
  onOpenChange: (open: boolean) => void;
  title: string;
  description: ReactNode;
  confirmLabel: string;
  icon: ReactNode;
  pending: boolean;
  error: unknown;
  onConfirm: (currentPassword: string) => void;
}) {
  const form = useForm({ resolver: zodResolver(currentPasswordSchema), defaultValues: { currentPassword: "" } });
  const confirm = form.handleSubmit(({ currentPassword }) => onConfirm(currentPassword));
  const wrongPassword = error instanceof ApiRequestError && error.code === "reauthentication_failed";
  return (
    <ConfirmDialog
      open={open}
      onOpenChange={(next) => {
        if (!next) form.reset();
        onOpenChange(next);
      }}
      title={title}
      description={description}
      confirmLabel={confirmLabel}
      icon={icon}
      pending={pending}
      error={error && !wrongPassword ? accountErrorMessage(error) : undefined}
      onConfirm={() => void confirm()}
    >
      <form
        noValidate
        onSubmit={(e) => {
          e.preventDefault();
          void confirm();
        }}
      >
        <FormField
          id="confirm-current-password"
          label="Current password"
          type="password"
          autoComplete="current-password"
          autoFocus
          error={wrongPassword ? "That is not your current password." : form.formState.errors.currentPassword?.message}
          {...form.register("currentPassword")}
        />
      </form>
    </ConfirmDialog>
  );
}

function when(iso?: string) {
  return iso ? new Date(iso).toLocaleString([], { dateStyle: "medium", timeStyle: "short" }) : "unknown";
}

function SessionRow({
  session,
  current,
  onRevoke,
}: {
  session: AccountSession;
  current: boolean;
  onRevoke: () => void;
}) {
  return (
    <li
      className="bg-card max-md:bg-background flex items-center gap-3 rounded-lg px-3 py-2.5 max-md:rounded-xl max-md:py-3"
      data-testid="account-session"
    >
      <MonitorSmartphone className="text-muted-foreground size-5 shrink-0" aria-hidden />
      <div className="min-w-0 flex-1">
        <div className="text-ui flex items-center gap-2 font-semibold max-md:flex-wrap max-md:gap-y-1">
          <span className="truncate" title={session.deviceInfo}>
            {session.deviceInfo || "Unknown device"}
          </span>
          {current && (
            <span className="bg-primary text-primary-foreground shrink-0 rounded-sm px-1.5 py-px text-[0.6875rem] font-bold uppercase">
              This device
            </span>
          )}
        </div>
        <div className="text-muted-foreground text-xs max-md:mt-0.5 max-md:text-[0.8125rem]">
          Last used {when(session.lastUsedAt ?? session.issuedAt)} · signed in {when(session.issuedAt)}
        </div>
      </div>
      {!current && (
        <Button
          variant="secondary"
          size="sm"
          className="max-md:h-11 max-md:rounded-xl max-md:font-bold"
          onClick={onRevoke}
        >
          Sign out
        </Button>
      )}
    </li>
  );
}

function SessionsSection() {
  const currentId = useSession((s) => s.sessionId);
  const sessions = useSessions();
  const revoke = useRevokeSession();
  const revokeOthers = useRevokeOtherSessions();
  const [target, setTarget] = useState<AccountSession | "others" | null>(null);

  const close = () => {
    setTarget(null);
    revoke.reset();
    revokeOthers.reset();
  };
  const others = sessions.data?.filter((session) => session.sessionId !== currentId) ?? [];

  return (
    <Section title="Sessions" hint="Where your account is signed in.">
      {sessions.isPending ? (
        <p className="text-muted-foreground text-sm">Loading…</p>
      ) : sessions.isError ? (
        <FormAlert message="Could not load your sessions." />
      ) : (
        <ul className="grid grid-cols-1 gap-1.5 max-md:gap-2 md:max-h-72 md:overflow-y-auto">
          {[...(sessions.data ?? [])]
            .sort((a, b) => Number(b.sessionId === currentId) - Number(a.sessionId === currentId))
            .map((session) => (
              <SessionRow
                key={session.sessionId}
                session={session}
                current={session.sessionId === currentId}
                onRevoke={() => setTarget(session)}
              />
            ))}
        </ul>
      )}
      {others.length > 0 && (
        <div className="flex justify-end">
          <Button
            variant="destructive-outline"
            className={`${phoneButtonClass} max-md:border-destructive-border max-md:bg-destructive-surface`}
            onClick={() => setTarget("others")}
          >
            <LogOut /> Sign out all other sessions
          </Button>
        </div>
      )}

      <PasswordConfirm
        open={target !== null && target !== "others"}
        onOpenChange={(open) => !open && close()}
        title="Sign out this session?"
        description={
          target && target !== "others"
            ? `${target.deviceInfo || "That device"} will have to sign in again.`
            : "That device will have to sign in again."
        }
        confirmLabel="Sign out session"
        icon={<LogOut />}
        pending={revoke.isPending}
        error={revoke.error}
        onConfirm={(currentPassword) =>
          target &&
          target !== "others" &&
          target.sessionId &&
          revoke.mutate(
            { sessionId: target.sessionId, currentPassword },
            {
              onSuccess: () => {
                toast.success("Session signed out");
                close();
              },
            },
          )
        }
      />
      <PasswordConfirm
        open={target === "others"}
        onOpenChange={(open) => !open && close()}
        title="Sign out everywhere else?"
        description="Every other device will have to sign in again. This one stays signed in."
        confirmLabel="Sign out others"
        icon={<LogOut />}
        pending={revokeOthers.isPending}
        error={revokeOthers.error}
        onConfirm={(currentPassword) =>
          revokeOthers.mutate(
            { currentPassword },
            {
              onSuccess: ({ revokedCount }) => {
                toast.success(`${revokedCount ?? 0} ${revokedCount === 1 ? "session" : "sessions"} signed out`);
                close();
              },
            },
          )
        }
      />
    </Section>
  );
}

function CloseAccountSection() {
  const closeAccount = useCloseAccount();
  const [open, setOpen] = useState(false);
  return (
    <section className="bg-destructive-surface border-destructive-border flex items-center gap-4 rounded-2xl border p-4.5 max-md:flex-col max-md:items-stretch max-md:gap-3.5 max-md:px-4">
      <div className="grid flex-1 gap-1.5">
        <h3 className="text-pink-soft text-[1.0625rem] font-bold">Close account</h3>
        <p className="text-destructive-surface-foreground text-sm">
          Signs you out everywhere and closes your account for good.
        </p>
      </div>
      <Button
        variant="destructive"
        size="lg"
        className={`${phoneButtonClass} max-md:shadow-none`}
        onClick={() => setOpen(true)}
      >
        <Trash2 /> Close account
      </Button>
      <PasswordConfirm
        open={open}
        onOpenChange={(next) => {
          setOpen(next);
          if (!next) closeAccount.reset();
        }}
        title="Close your account?"
        description="You are signed out everywhere and cannot sign in again. This cannot be undone."
        confirmLabel="Close account"
        icon={<Trash2 />}
        pending={closeAccount.isPending}
        error={closeAccount.error}
        onConfirm={(currentPassword) =>
          closeAccount.mutate({ currentPassword }, { onSuccess: () => toast.info("Your account is closed") })
        }
      />
    </section>
  );
}

/** Email, username, password, sessions and closure: everything identity-access lets the caller change. */
export function AccountSettings() {
  return (
    <div className="grid gap-4.5 max-md:shrink-0 max-md:gap-5 max-md:pb-6">
      <EmailSection />
      <UsernameSection />
      <PasswordSection />
      <SessionsSection />
      <CloseAccountSection />
    </div>
  );
}
