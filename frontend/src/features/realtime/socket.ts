import { refreshSession } from "@/shared/api/refresh";
import { useSession } from "@/shared/api/session";
import { useRealtime } from "./store";

/** One frame of the socket protocol (docs/api.md, "Realtime WebSocket"). */
type Frame = { op: string; t?: string; d?: unknown };

export type DispatchHandler = (type: string, data: unknown) => void;
/** Called after every `READY`; `resumed` is false for the first one of a session. */
export type ReadyHandler = (resumed: boolean) => void;

const MAX_BACKOFF = 30_000;

/**
 * The single realtime connection: HELLO → IDENTIFY → READY, heartbeats, and reconnects with exponential backoff and
 * jitter. A `4002` (bad token) refreshes the session before reconnecting. Events go to the registered handlers.
 */
class Gateway {
  private socket: WebSocket | undefined;
  private heartbeat: ReturnType<typeof setInterval> | undefined;
  private reconnectTimer: ReturnType<typeof setTimeout> | undefined;
  private attempts = 0;
  private running = false;
  private everReady = false;
  private readonly dispatchHandlers = new Set<DispatchHandler>();
  private readonly readyHandlers = new Set<ReadyHandler>();

  start() {
    if (this.running) return;
    this.running = true;
    this.everReady = false;
    this.open();
  }

  stop() {
    this.running = false;
    clearTimeout(this.reconnectTimer);
    this.stopHeartbeat();
    const socket = this.socket;
    this.socket = undefined;
    socket?.close(1000);
    useRealtime.getState().reset();
  }

  onDispatch(handler: DispatchHandler) {
    this.dispatchHandlers.add(handler);
    return () => void this.dispatchHandlers.delete(handler);
  }

  onReady(handler: ReadyHandler) {
    this.readyHandlers.add(handler);
    return () => void this.readyHandlers.delete(handler);
  }

  private open() {
    if (!this.running) return;
    useRealtime.getState().setStatus("connecting");
    const scheme = location.protocol === "https:" ? "wss" : "ws";
    const socket = new WebSocket(`${scheme}://${location.host}/api/v1/ws`);
    this.socket = socket;
    socket.onmessage = (event) => {
      if (this.socket !== socket) return;
      try {
        this.onFrame(JSON.parse(String(event.data)) as Frame);
      } catch {
        // a frame we cannot read: ignore it, the server closes the socket if it matters
      }
    };
    socket.onclose = (event) => {
      if (this.socket !== socket) return; // replaced or stopped on purpose
      this.socket = undefined;
      this.stopHeartbeat();
      if (!this.running) return;
      useRealtime.getState().setStatus("connecting");
      if (event.code === 4002) {
        void refreshSession().then((ok) => (ok ? this.scheduleReconnect(0) : this.stop()));
      } else {
        this.scheduleReconnect();
      }
    };
  }

  private onFrame(frame: Frame) {
    switch (frame.op) {
      case "HELLO": {
        const interval = (frame.d as { heartbeatInterval?: number } | undefined)?.heartbeatInterval ?? 30_000;
        this.startHeartbeat(interval);
        this.send({ op: "IDENTIFY", d: { token: useSession.getState().accessToken ?? "" } });
        break;
      }
      case "READY": {
        this.attempts = 0;
        const resumed = this.everReady;
        this.everReady = true;
        useRealtime.getState().setStatus("ready");
        for (const handler of this.readyHandlers) handler(resumed);
        break;
      }
      case "DISPATCH":
        if (frame.t) {
          useRealtime.getState().apply(frame.t, frame.d);
          for (const handler of this.dispatchHandlers) handler(frame.t, frame.d);
        }
        break;
    }
  }

  private send(frame: Frame) {
    if (this.socket?.readyState === WebSocket.OPEN) this.socket.send(JSON.stringify(frame));
  }

  private startHeartbeat(interval: number) {
    this.stopHeartbeat();
    this.heartbeat = setInterval(() => this.send({ op: "HEARTBEAT", d: {} }), interval);
  }

  private stopHeartbeat() {
    clearInterval(this.heartbeat);
    this.heartbeat = undefined;
  }

  /** 1 s, 2 s, 4 s … capped at 30 s, each with up to half of it as random jitter. */
  private scheduleReconnect(delay?: number) {
    clearTimeout(this.reconnectTimer);
    const base = Math.min(MAX_BACKOFF, 1000 * 2 ** this.attempts);
    this.attempts += 1;
    const wait = delay ?? base / 2 + Math.random() * (base / 2);
    this.reconnectTimer = setTimeout(() => this.open(), wait);
  }
}

export const gateway = new Gateway();
