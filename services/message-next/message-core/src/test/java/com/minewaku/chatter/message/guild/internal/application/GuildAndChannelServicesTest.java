package com.minewaku.chatter.message.guild.internal.application;

import static com.minewaku.chatter.message.guild.internal.application.GuildFixture.CHANNEL;
import static com.minewaku.chatter.message.guild.internal.application.GuildFixture.CLOCK;
import static com.minewaku.chatter.message.guild.internal.application.GuildFixture.CREATED;
import static com.minewaku.chatter.message.guild.internal.application.GuildFixture.GUILD;
import static com.minewaku.chatter.message.guild.internal.application.GuildFixture.MEMBER;
import static com.minewaku.chatter.message.guild.internal.application.GuildFixture.NOW;
import static com.minewaku.chatter.message.guild.internal.application.GuildFixture.OWNER;
import static com.minewaku.chatter.message.guild.internal.application.GuildFixture.STRANGER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minewaku.chatter.message.guild.api.command.CreateChannelUseCase;
import com.minewaku.chatter.message.guild.api.command.CreateGuildUseCase;
import com.minewaku.chatter.message.guild.api.command.DeleteChannelUseCase;
import com.minewaku.chatter.message.guild.api.command.DeleteGuildUseCase;
import com.minewaku.chatter.message.guild.api.command.UpdateChannelUseCase;
import com.minewaku.chatter.message.guild.api.command.UpdateGuildUseCase;
import com.minewaku.chatter.message.guild.api.exception.GuildAccessDeniedException;
import com.minewaku.chatter.message.guild.api.exception.GuildAccessDeniedException.Reason;
import com.minewaku.chatter.message.guild.api.query.GetGuildUseCase;
import com.minewaku.chatter.message.guild.api.query.ListMyGuildsUseCase;
import com.minewaku.chatter.message.guild.api.view.GuildView;
import com.minewaku.chatter.message.guild.internal.application.command.CreateChannelService;
import com.minewaku.chatter.message.guild.internal.application.command.CreateGuildService;
import com.minewaku.chatter.message.guild.internal.application.command.GuildCommandServices;
import com.minewaku.chatter.message.guild.internal.application.query.GetGuildService;
import com.minewaku.chatter.message.guild.internal.application.query.ListMyGuildsService;
import com.minewaku.chatter.message.guild.internal.model.GuildEvent.ChannelCreated;
import com.minewaku.chatter.message.guild.internal.model.GuildEvent.ChannelDeleted;
import com.minewaku.chatter.message.guild.internal.model.GuildEvent.ChannelUpdated;
import com.minewaku.chatter.message.guild.internal.model.GuildEvent.GuildCreated;
import com.minewaku.chatter.message.guild.internal.model.GuildEvent.GuildDeleted;
import com.minewaku.chatter.message.guild.internal.model.GuildEvent.GuildUpdated;
import com.minewaku.chatter.message.message.api.command.RequestChannelPurgeUseCase;
import com.minewaku.chatter.message.shared.exception.InvalidValueException;
import com.minewaku.chatter.message.shared.model.ChannelId;
import com.minewaku.chatter.message.shared.model.GuildId;
import com.minewaku.chatter.message.shared.model.UserId;
import java.util.ArrayList;
import java.util.List;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;

class GuildAndChannelServicesTest {

    private final FakeGuildStore store = GuildFixture.store();
    private final FakeGuildIcons icons = new FakeGuildIcons();
    private final List<RequestChannelPurgeUseCase.Command> purges = new ArrayList<>();
    private final RequestChannelPurgeUseCase purge = command -> {
        purges.add(command);
        return new RequestChannelPurgeUseCase.Result();
    };
    private final GuildAccess access = new GuildAccess(store, store);
    private final GuildCommandServices services =
            new GuildCommandServices(access, store, icons, purge, store::nextId, CLOCK);

    @Test
    void creatingAGuildMakesTheCallerItsOwnerAndOnlyMemberWithAGeneralChannel() {
        var service = new CreateGuildService(store, store, store, store, store::nextId, CLOCK);

        GuildView guild = service.handle(new CreateGuildUseCase.Command(STRANGER.value(), "  New  ", null)).guild();

        GuildId id = GuildId.of(guild.id());
        assertThat(guild.ownerId()).isEqualTo(STRANGER.value());
        assertThat(guild.name()).isEqualTo("New");
        assertThat(guild.description()).isEmpty();
        assertThat(guild.createdAt()).isEqualTo(NOW);
        assertThat(guild.channels()).singleElement().satisfies(channel -> {
            assertThat(channel.name()).isEqualTo("general");
            assertThat(channel.id()).isNotEqualTo(guild.id());
        });
        assertThat(store.find(id, STRANGER)).isPresent();
        assertThat(store.page(id, null, 10)).hasSize(1);
        assertThat(store.events).singleElement().isInstanceOfSatisfying(GuildCreated.class, event -> {
            assertThat(event.guildId()).isEqualTo(id);
            assertThat(event.channels()).hasSize(1);
        });
    }

    @Test
    void aGuildWithoutANameIsRefused() {
        var service = new CreateGuildService(store, store, store, store, store::nextId, CLOCK);

        assertThatThrownBy(() -> service.handle(new CreateGuildUseCase.Command(STRANGER.value(), " ", null)))
                .isInstanceOf(InvalidValueException.class);
        assertThat(store.events).isEmpty();
    }

    @Test
    void onlyTheOwnerUpdatesTheGuild() {
        assertDenied(() -> services.updateGuild().handle(update(MEMBER, "x", null)), Reason.NOT_THE_OWNER);
        assertDenied(() -> services.updateGuild().handle(update(STRANGER, "x", null)), Reason.NOT_A_MEMBER);
        assertDenied(
                () -> services.updateGuild().handle(new UpdateGuildUseCase.Command(OWNER.value(), 999, "x", null)),
                Reason.NOT_A_MEMBER);
        assertThat(store.events).isEmpty();
    }

    @Test
    void anUpdateChangesOnlyTheFieldsGiven() {
        GuildView guild = services.updateGuild().handle(update(OWNER, "Renamed", null)).guild();

        assertThat(guild.name()).isEqualTo("Renamed");
        assertThat(guild.description()).isEqualTo("about");
        assertThat(guild.channels()).hasSize(1);
        assertThat(store.locked).containsExactly(GUILD);
        assertThat(store.events).singleElement().isInstanceOf(GuildUpdated.class);

        guild = services.updateGuild().handle(update(OWNER, null, "")).guild();
        assertThat(guild.name()).isEqualTo("Renamed");
        assertThat(guild.description()).isEmpty();
    }

    @Test
    void anUpdateThatChangesNothingIsNotAnnounced() {
        services.updateGuild().handle(update(OWNER, "Guild", "about"));

        assertThat(store.events).isEmpty();
    }

    @Test
    void deletingAGuildQueuesEveryChannelForPurgeInTheSameCall() {
        var second = services.createChannel()
                .handle(new CreateChannelUseCase.Command(OWNER.value(), GUILD.value(), "random", null))
                .channel();
        store.events.clear();

        services.deleteGuild().handle(new DeleteGuildUseCase.Command(OWNER.value(), GUILD.value()));

        assertThat(purges).extracting(RequestChannelPurgeUseCase.Command::channelId)
                .containsExactlyInAnyOrder(CHANNEL.value(), second.id());
        assertThat(purges.get(0).channelCreatedAt()).isEqualTo(CREATED);
        assertThat(store.guilds).isEmpty();
        assertThat(store.channels).isEmpty();
        assertThat(store.members).isEmpty();
        assertThat(store.events).singleElement().isInstanceOf(GuildDeleted.class);
    }

    @Test
    void aMemberCannotDeleteTheGuild() {
        assertDenied(
                () -> services.deleteGuild().handle(new DeleteGuildUseCase.Command(MEMBER.value(), GUILD.value())),
                Reason.NOT_THE_OWNER);
        assertThat(purges).isEmpty();
        assertThat(store.guilds).hasSize(1);
    }

    @Test
    void theOwnerCreatesAChannel() {
        var channel = services.createChannel()
                .handle(new CreateChannelUseCase.Command(OWNER.value(), GUILD.value(), "random", "talk"))
                .channel();

        assertThat(channel.guildId()).isEqualTo(GUILD.value());
        assertThat(channel.topic()).isEqualTo("talk");
        assertThat(store.channels).containsKey(ChannelId.of(channel.id()));
        assertThat(store.events).singleElement().isInstanceOf(ChannelCreated.class);
    }

    @Test
    void aMemberCannotCreateUpdateOrDeleteAChannel() {
        assertDenied(
                () -> services.createChannel()
                        .handle(new CreateChannelUseCase.Command(MEMBER.value(), GUILD.value(), "x", null)),
                Reason.NOT_THE_OWNER);
        assertDenied(
                () -> services.updateChannel()
                        .handle(new UpdateChannelUseCase.Command(MEMBER.value(), CHANNEL.value(), "x", null)),
                Reason.NOT_THE_OWNER);
        assertDenied(
                () -> services.deleteChannel()
                        .handle(new DeleteChannelUseCase.Command(MEMBER.value(), CHANNEL.value())),
                Reason.NOT_THE_OWNER);
        assertDenied(
                () -> services.deleteChannel().handle(new DeleteChannelUseCase.Command(OWNER.value(), 999)),
                Reason.NOT_A_MEMBER);
        assertThat(store.events).isEmpty();
        assertThat(purges).isEmpty();
    }

    @Test
    void theOwnerRenamesAChannelAndKeepsItsTopic() {
        var channel = services.updateChannel()
                .handle(new UpdateChannelUseCase.Command(OWNER.value(), CHANNEL.value(), "renamed", null))
                .channel();

        assertThat(channel.name()).isEqualTo("renamed");
        assertThat(store.locked).containsExactly(GUILD);
        assertThat(store.events).singleElement().isInstanceOf(ChannelUpdated.class);
    }

    @Test
    void deletingAChannelQueuesItForPurge() {
        services.deleteChannel().handle(new DeleteChannelUseCase.Command(OWNER.value(), CHANNEL.value()));

        assertThat(purges).singleElement().isEqualTo(new RequestChannelPurgeUseCase.Command(CHANNEL.value(), CREATED));
        assertThat(store.channels).isEmpty();
        assertThat(store.events).singleElement().isInstanceOfSatisfying(ChannelDeleted.class, event -> {
            assertThat(event.guildId()).isEqualTo(GUILD);
            assertThat(event.channelId()).isEqualTo(CHANNEL);
        });
    }

    @Test
    void membersSeeTheGuildAndStrangersDoNot() {
        var get = new GetGuildService(access, store);

        assertThat(get.handle(new GetGuildUseCase.Query(MEMBER.value(), GUILD.value())).guild().channels()).hasSize(1);
        assertThat(get.handle(new GetGuildUseCase.Query(OWNER.value(), GUILD.value())).guild().id())
                .isEqualTo(GUILD.value());
        assertDenied(() -> get.handle(new GetGuildUseCase.Query(STRANGER.value(), GUILD.value())), Reason.NOT_A_MEMBER);
    }

    @Test
    void myGuildsComeWithTheirChannels() {
        var create = new CreateGuildService(store, store, store, store, store::nextId, CLOCK);
        create.handle(new CreateGuildUseCase.Command(MEMBER.value(), "Mine", null));
        var list = new ListMyGuildsService(store, store);

        List<GuildView> guilds = list.handle(new ListMyGuildsUseCase.Query(MEMBER.value())).guilds();

        assertThat(guilds).extracting(GuildView::name).containsExactly("Guild", "Mine");
        assertThat(guilds).allSatisfy(guild -> assertThat(guild.channels()).hasSize(1));
        assertThat(list.handle(new ListMyGuildsUseCase.Query(STRANGER.value())).guilds()).isEmpty();
    }

    private static UpdateGuildUseCase.Command update(UserId caller, String name, String description) {
        return new UpdateGuildUseCase.Command(caller.value(), GUILD.value(), name, description);
    }

    private static void assertDenied(ThrowingCallable call, Reason reason) {
        assertThatThrownBy(call)
                .isInstanceOfSatisfying(GuildAccessDeniedException.class, e -> assertThat(e.reason()).isEqualTo(reason));
    }
}
