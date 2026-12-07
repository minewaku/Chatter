package com.minewaku.chatter.message.message.internal.application.query;

import com.minewaku.chatter.message.guild.api.query.ListMembersUseCase;
import com.minewaku.chatter.message.guild.api.view.MemberView;
import com.minewaku.chatter.message.message.api.query.ListOnlineMembersUseCase;
import com.minewaku.chatter.message.message.internal.port.PresenceStore;
import com.minewaku.chatter.message.shared.model.UserId;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;

/**
 * Reads the guild's members page by page through the guild context, which also checks that the caller is one, and asks
 * the presence store which of them are live.
 */
@Service
public class ListOnlineMembersService implements ListOnlineMembersUseCase {

    private final ListMembersUseCase members;
    private final PresenceStore store;
    private final Clock clock;

    public ListOnlineMembersService(ListMembersUseCase members, PresenceStore store, Clock clock) {
        this.members = members;
        this.store = store;
        this.clock = clock;
    }

    @Override
    public Result handle(Query query) {
        List<Long> online = new ArrayList<>();
        Long after = null;
        while (true) {
            List<MemberView> page = members.handle(new ListMembersUseCase.Query(
                            query.userId(), query.guildId(), after, ListMembersUseCase.MAX_LIMIT))
                    .members();
            if (page.isEmpty()) {
                break;
            }
            List<UserId> ids = page.stream().map(member -> UserId.of(member.userId())).toList();
            store.online(ids, clock.instant()).stream()
                    .map(UserId::value)
                    .sorted()
                    .forEach(online::add);
            if (page.size() < ListMembersUseCase.MAX_LIMIT) {
                break;
            }
            after = page.getLast().userId();
        }
        return new Result(List.copyOf(online));
    }
}
