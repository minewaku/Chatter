/** An upload ticket as the services hand it out (docs/api.md, "Uploads"). */
export type UploadTicket = {
  uploadUrl?: string;
  method?: string;
  headers?: Record<string, string>;
  fields?: Record<string, string>;
};

/**
 * Step 2 of an upload: sends the file straight to storage with exactly the ticket's headers (never `Authorization`).
 * A ticket with `fields` wants a form upload.
 */
export async function uploadToTicket(ticket: UploadTicket, file: File): Promise<void> {
  if (!ticket.uploadUrl) throw new Error("The upload ticket has no address");
  const fields = Object.entries(ticket.fields ?? {});
  let body: BodyInit = file;
  if (fields.length > 0) {
    const form = new FormData();
    for (const [name, value] of fields) form.append(name, value);
    form.append("file", file);
    body = form;
  }
  const response = await fetch(ticket.uploadUrl, { method: ticket.method ?? "PUT", headers: ticket.headers, body });
  if (!response.ok) throw new Error(`The upload failed (${response.status})`);
}
