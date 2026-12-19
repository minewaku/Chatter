import { useQueryClient } from "@tanstack/react-query";
import { useDispatch, useOnReady } from "@/features/realtime";
import { useSession } from "@/shared/api/session";
import { applyReaction, type Message, messageKeys, type ReactionChange, removeMessage, upsertMessage } from "./cache";

/** Keeps loaded histories in step with the socket. Mount once, in the app shell. */
export function useMessageEvents() {
  const queryClient = useQueryClient();

  useDispatch((type, data) => {
    switch (type) {
      case "MESSAGE_CREATE":
      case "MESSAGE_UPDATE": {
        upsertMessage(queryClient, { ...(data as Message), state: undefined });
        break;
      }
      case "MESSAGE_DELETE": {
        const { channelId, messageId } = data as { channelId: string; messageId: string };
        removeMessage(queryClient, channelId, (m) => m.id === messageId);
        queryClient.setQueryData(messageKeys.one(channelId, messageId), null);
        break;
      }
      case "MESSAGE_REACTION_ADD":
      case "MESSAGE_REACTION_REMOVE": {
        const change = data as ReactionChange;
        applyReaction(queryClient, change, type === "MESSAGE_REACTION_ADD", useSession.getState().userId);
        void queryClient.invalidateQueries({
          queryKey: messageKeys.reactionUsers(change.channelId, change.messageId, change.emoji),
        });
        break;
      }
      case "CHANNEL_DELETE": {
        const { channelId } = data as { channelId: string };
        queryClient.removeQueries({ queryKey: messageKeys.channel(channelId) });
        break;
      }
    }
  });

  // events missed while disconnected are gone: reload the histories from their newest page
  useOnReady((resumed) => {
    if (resumed) void queryClient.resetQueries({ queryKey: messageKeys.all });
  });
}
