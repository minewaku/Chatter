package com.minewaku.chatter.message.guild.internal.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.minewaku.chatter.message.guild.internal.application.GuildPermissions.Action;
import com.minewaku.chatter.message.guild.internal.model.GuildRole;
import org.junit.jupiter.api.Test;

/** Research R14, row by row. */
class GuildPermissionsTest {

    @Test
    void theOwnerMayDoEverything() {
        for (Action action : Action.values()) {
            assertThat(GuildPermissions.allows(GuildRole.OWNER, action)).as(action.name()).isTrue();
        }
    }

    @Test
    void aMemberMayOnlyView() {
        for (Action action : Action.values()) {
            assertThat(GuildPermissions.allows(GuildRole.MEMBER, action)).as(action.name())
                    .isEqualTo(action == Action.VIEW);
        }
    }

    @Test
    void anyoneElseMayDoNothing() {
        for (Action action : Action.values()) {
            assertThat(GuildPermissions.allows(GuildRole.NONE, action)).as(action.name()).isFalse();
        }
    }
}
