import type { Page, Route, WebSocketRoute } from "@playwright/test";

// A small world answered from memory, for checks of the layout alone: no stack and no mail needed.

const GUILD = "9001";
export const channelUrl = `/channels/${GUILD}/7001`;

const PEOPLE = {
  rhea: { id: "101", name: "Rhea", bio: "Runs the studio." },
  mira: { id: "102", name: "Mira Kové", bio: "Night shift designer. Mostly pixels, sometimes plants." },
  tobi: {
    id: "103",
    name: "Tobi Rhodes",
    bio: "Motion designer. I make buttons feel like they mean it. Nocturnal, mostly friendly.",
  },
  ash: { id: "104", name: "Ash", bio: "" },
  devin: { id: "105", name: "Devin Park", bio: "" },
  yuki: { id: "106", name: "Yuki Tan", bio: "" },
  lena: { id: "107", name: "Lena Ortiz", bio: "" },
  juno: { id: "108", name: "Juno", bio: "" },
} as const;
type Person = keyof typeof PEOPLE;
const id = (person: Person) => PEOPLE[person].id;

const today = (hour: number, minute: number) => {
  const at = new Date();
  at.setHours(hour, minute, 0, 0);
  // never in the future, so that the day line says "Today" and the order holds
  return new Date(Math.min(at.getTime(), Date.now())).toISOString();
};

const messages = () =>
  [
    ["lena", "Meeting notes from this morning are in the usual folder."],
    ["yuki", "Cat picture quota for today: met twice before lunch.", { reactions: [["😹", 5]] }],
    ["devin", "Last push from me is in. The handover list is in #releases, shout if something is missing."],
    [
      "rhea",
      "Night build is up. Please try the new onboarding before tomorrow’s review.",
      {
        reactions: [
          ["🎉", 4],
          ["👀", 2, true],
          ["🦉", 3],
        ],
      },
    ],
    ["tobi", "On it. The second step feels much calmer now."],
    ["ash", "Fixed the spacing on the plan cards, pushing in a minute.", { replyTo: "5004" }],
  ].map(([author, content, extra], i) => {
    const { reactions = [], replyTo } = (extra ?? {}) as { reactions?: [string, number, boolean?][]; replyTo?: string };
    return {
      id: String(5001 + i),
      channelId: "7001",
      authorId: id(author as Person),
      content: content as string,
      attachments: [] as unknown[],
      replyTo,
      createdAt: today(0, i * 6),
      reactions: reactions.map(([emoji, count, me = false]) => ({ emoji, count, me })),
    };
  });

export type MockOptions = {
  /** Who is signed in; Rhea owns the guild. `null`: nobody. */
  as?: Person | null;
  guilds?: boolean;
  /** Opens on older history, as after a jump. */
  longHistory?: boolean;
  /** Answers instead of the defaults, by "METHOD /path"; a number is an error status. */
  answers?: Record<string, unknown>;
};

export type Mock = {
  /** Every request that changes something, as "METHOD /path body". */
  writes: string[];
  /** Pushes a realtime event to the page. */
  dispatch: (type: string, data: unknown) => void;
};

export async function mockApi(page: Page, options: MockOptions = {}): Promise<Mock> {
  const { as = "rhea", guilds: hasGuilds = true, longHistory = false, answers = {} } = options;
  const writes: string[] = [];
  const sockets: WebSocketRoute[] = [];

  const guild = (guildId: string, name: string, ownerId: string) => ({
    id: guildId,
    name,
    ownerId,
    description: "Late-night builders sharing work in progress.",
    channels: ["general", "design-crit", "releases", "late-night-builds"].map((channel, i) => ({
      id: guildId === GUILD ? String(7001 + i) : `${guildId}${i}`,
      guildId,
      name: channel,
      topic: i === 0 ? "Studio chatter, daily wins, and the occasional cat picture" : undefined,
    })),
  });
  const guilds = hasGuilds
    ? [
        guild(GUILD, "Night Owls Studio", id("rhea")),
        guild("9002", "Pixel Kitchen", id("ash")),
        guild("9003", "Synth Club", id("ash")),
      ]
    : [];
  const profile = (person: Person) => ({
    userId: id(person),
    displayName: PEOPLE[person].name,
    bio: PEOPLE[person].bio,
  });
  const history = longHistory
    ? Array.from({ length: 200 }, (_, i) => ({
        ...messages()[i % 5]!,
        id: String(4000 + i),
        content: i === 199 ? "The newest one." : `${messages()[i % 5]!.content} (${i})`,
        replyTo: i === 199 ? "4060" : undefined,
        createdAt: new Date(Date.now() - (200 - i) * 3_600_000).toISOString(),
      }))
    : messages();
  const everyone = Object.keys(PEOPLE) as Person[];

  const read = (path: string, query: URLSearchParams): unknown => {
    if (path === "/profiles/@me") return as && profile(as);
    if (path === "/profiles") return everyone.filter((p) => query.getAll("ids").includes(id(p))).map(profile);
    if (path === "/guilds") return guilds;
    if (path === "/sessions")
      return [
        { sessionId: "s1", deviceInfo: "Safari on iPhone", lastUsedAt: today(0, 1), issuedAt: today(0, 1) },
        { sessionId: "s2", deviceInfo: "Firefox on Linux", lastUsedAt: today(0, 0), issuedAt: today(0, 0) },
      ];
    if (path.endsWith("/messages")) {
      const limit = Number(query.get("limit") ?? 50);
      const newestFirst = [...history].reverse();
      const at = (key: string) => newestFirst.findIndex((m) => m.id === query.get(key));
      if (query.has("around")) {
        const from = Math.max(0, at("around") - ((limit - 1) >> 1));
        return newestFirst.slice(from, from + limit);
      }
      if (query.has("before")) return newestFirst.slice(at("before") + 1, at("before") + 1 + limit);
      if (query.has("after")) return newestFirst.slice(Math.max(0, at("after") - limit), at("after"));
      return newestFirst.slice(0, limit);
    }
    if (path.includes("/reactions/")) return (["tobi", "ash", "juno", "yuki"] as const).map((p) => ({ userId: id(p) }));
    if (path.endsWith("/members"))
      return everyone.map((p) => ({ userId: id(p), owner: p === "rhea", joinedAt: "2026-03-12T10:00:00Z" }));
    if (path.endsWith("/presences"))
      return (["ash", "devin", "mira", "tobi", "yuki"] as const).map((p) => ({ userId: id(p), status: "online" }));
    if (path.endsWith("/bans"))
      return [{ userId: id("juno"), reason: "Spamming invite links" }, { userId: id("lena") }];
    if (path.endsWith("/invites"))
      return [
        { code: "owls-7Qx2", uses: 3, expiresAt: new Date(Date.now() + 6e8).toISOString() },
        { code: "hTKzmak", uses: 2, maxUses: 10 },
        { code: "nightshift", uses: 5, maxUses: 5 },
      ];
    return guilds.find((g) => path === `/guilds/${g.id}`);
  };

  const write = (method: string, path: string, body: Record<string, unknown>): unknown => {
    if (path === "/auth/verification/confirm") return { status: "verified" };
    if (method === "POST" && path.endsWith("/messages")) return { messageId: "5999" };
    if (method === "PATCH" && path.includes("/messages/")) return { changed: true };
    if (method === "POST" && path.endsWith("/channels")) return { id: "7001", guildId: GUILD, ...body };
    if (method === "POST" && path.endsWith("/invites")) return { code: "k3Fq9", uses: 0 };
    if (method === "PATCH" && path.startsWith("/channels/")) return { id: path.slice(10), guildId: GUILD, ...body };
    if (method === "PATCH" && path.startsWith("/guilds/")) return { ...guilds[0], ...body };
    return undefined;
  };

  const claims = as && { sub: id(as), email: `${as}@example.com`, sid: "s1" };
  const token = `h.${Buffer.from(JSON.stringify(claims)).toString("base64url")}.s`;

  await page.route("**/api/v1/**", async (route: Route) => {
    const request = route.request();
    const url = new URL(request.url());
    const path = decodeURIComponent(url.pathname.replace("/api/v1", ""));
    const method = request.method();
    const answer = answers[`${method} ${path}`];
    if (typeof answer === "number") return route.fulfill({ status: answer, json: { code: "not_found" } });
    if (answer !== undefined) return route.fulfill({ json: answer });
    if (path === "/auth/refresh")
      return claims ? route.fulfill({ json: { accessToken: token } }) : route.fulfill({ status: 401, json: {} });
    if (method !== "GET") writes.push(`${method} ${path} ${request.postData() ?? ""}`.trim());
    const json =
      (method === "GET" && read(path, url.searchParams)) ||
      write(method, path, (request.postDataJSON() as Record<string, unknown> | null) ?? {});
    return json ? route.fulfill({ json }) : route.fulfill({ status: method === "GET" ? 404 : 204 });
  });

  await page.routeWebSocket("**/api/v1/ws", (ws) => {
    sockets.push(ws);
    ws.onMessage((raw) => {
      if ((JSON.parse(String(raw)) as { op: string }).op === "IDENTIFY")
        ws.send(JSON.stringify({ op: "READY", d: { userId: claims && claims.sub, guildIds: [GUILD] } }));
    });
    ws.send(JSON.stringify({ op: "HELLO", d: { heartbeatInterval: 30_000 } }));
  });

  return {
    writes,
    dispatch: (t, d) => sockets.at(-1)?.send(JSON.stringify({ op: "DISPATCH", t, d })),
  };
}
