package com.minewaku.chatter.message.infrastructure.structure;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.lang.ArchRule;
import java.util.List;

/**
 * The structure rules of profile, applied to the message service (research R1), plus the seam between its two
 * contexts. They are plain functions so the negative test can run the very same rules against deliberately wrong
 * fixtures.
 */
public final class StructureRules {

    static final String ROOT = "com.minewaku.chatter.message";
    static final String INFRA = ROOT + ".infrastructure";
    static final String GUILD = ROOT + ".guild";
    static final String MESSAGE = ROOT + ".message";

    static final String[] CORE_PACKAGES = {GUILD + "..", MESSAGE + "..", ROOT + ".shared.."};

    /** One row of the port to adapter table. */
    public record PortRow(String port, String adapterSimpleName, String adapterPackage) {}

    private static final String OUT = INFRA + ".adapter.outbound";

    /** Each row names an outbound port, its single adapter and the adapter package. */
    public static final List<PortRow> PORT_MAP = List.of(
            // guild context
            row(GUILD + ".internal.port.GuildRepository", "JdbcGuildRepository", OUT + ".guild.write.jdbc"),
            row(GUILD + ".internal.port.ChannelRepository", "JdbcChannelRepository", OUT + ".guild.write.jdbc"),
            row(GUILD + ".internal.port.MemberRepository", "JdbcMemberRepository", OUT + ".guild.write.jdbc"),
            row(GUILD + ".internal.port.InviteRepository", "JdbcInviteRepository", OUT + ".guild.write.jdbc"),
            row(GUILD + ".internal.port.BanRepository", "JdbcBanRepository", OUT + ".guild.write.jdbc"),
            row(GUILD + ".internal.port.GuildEventPublisher", "JdbcGuildEventPublisher", OUT + ".guild.event.jdbc"),
            row(GUILD + ".internal.port.InviteCodeGenerator", "SecureRandomInviteCodes", OUT + ".guild.invite.random"),
            row(GUILD + ".internal.port.GuildIconStorage", "R2GuildIconStorage", OUT + ".guild.icon.r2"),
            row(GUILD + ".internal.port.GuildIconUploadRepository",
                    "JdbcGuildIconUploadRepository", OUT + ".guild.icon.jdbc"),
            // message context
            row(MESSAGE + ".internal.port.repository.MessageRepository",
                    "ScyllaMessageRepository", OUT + ".message.write.scylla"),
            row(MESSAGE + ".internal.port.repository.ReactionRepository",
                    "ScyllaReactionRepository", OUT + ".message.write.scylla"),
            row(MESSAGE + ".internal.port.MessageIdGenerator",
                    "SnowflakeMessageIdGenerator", OUT + ".message.id.snowflake"),
            row(MESSAGE + ".internal.port.MessageEventPublisher",
                    "KafkaMessageEventPublisher", OUT + ".message.event.kafka"),
            row(MESSAGE + ".internal.port.SendDeduplication", "RedisSendDeduplication", OUT + ".message.dedup.redis"),
            row(MESSAGE + ".internal.port.PresenceStore", "RedisPresenceStore", OUT + ".message.presence.redis"),
            row(MESSAGE + ".internal.port.TypingThrottle", "RedisTypingThrottle", OUT + ".message.typing.redis"),
            row(MESSAGE + ".internal.port.RealtimeSignalPublisher",
                    "KafkaRealtimeSignalPublisher", OUT + ".message.signal.kafka"),
            row(MESSAGE + ".internal.port.ChannelMembership",
                    "JdbcChannelMembership", OUT + ".channel.membership.jdbc"),
            row(MESSAGE + ".internal.port.ChannelAccessCache",
                    "JdbcChannelMembership", OUT + ".channel.membership.jdbc"),
            row(MESSAGE + ".internal.port.AttachmentStorage", "R2AttachmentStorage", OUT + ".attachment.storage.r2"),
            row(MESSAGE + ".internal.port.repository.AttachmentUploadRepository",
                    "JdbcAttachmentUploadRepository", OUT + ".attachment.ledger.jdbc"),
            row(MESSAGE + ".internal.port.repository.ChannelPurgeRepository",
                    "JdbcChannelPurgeRepository", OUT + ".channel.purge.jdbc"),
            // shared
            row(ROOT + ".shared.port.LongIdGenerator", "SnowflakeMessageIdGenerator", OUT + ".message.id.snowflake"),
            row(ROOT + ".shared.port.UniqueStringIdGenerator", "UuidV7IdGenerator", OUT + ".shared.id"));

    private StructureRules() {}

    private static PortRow row(String port, String adapter, String adapterPackage) {
        return new PortRow(port, adapter, adapterPackage);
    }

    /** Rule 1: core imports no infrastructure, persistence, web or messaging framework types. */
    public static ArchRule coreHasNoInfrastructureOrLibraryDependencies() {
        return noClasses()
                .that()
                .resideInAnyPackage(CORE_PACKAGES)
                .should()
                .dependOnClassesThat()
                .resideInAnyPackage(
                        INFRA + "..",
                        ROOT + ".presentation..",
                        "org.springframework.data..",
                        "org.springframework.jdbc..",
                        "org.springframework.kafka..",
                        "org.apache.kafka..",
                        "org.springframework.security..",
                        "jakarta.servlet..",
                        "org.springframework.web..",
                        "com.datastax..",
                        "software.amazon..")
                .as("core must not depend on infrastructure, persistence, web, messaging or storage frameworks")
                .allowEmptyShould(true);
    }

    /** Rule 1b: adapters are never referenced from core. */
    public static ArchRule coreDoesNotReferenceAdapters() {
        return noClasses()
                .that()
                .resideInAnyPackage(CORE_PACKAGES)
                .should()
                .dependOnClassesThat()
                .resideInAPackage(INFRA + ".adapter..")
                .as("adapters must not be referenced from core")
                .allowEmptyShould(true);
    }

    /** Rule 1c: the guild context does not reach into the message context's internals (research R1). */
    public static ArchRule guildUsesOnlyTheMessageApi() {
        return noClasses()
                .that()
                .resideInAPackage(GUILD + "..")
                .should()
                .dependOnClassesThat()
                .resideInAPackage(MESSAGE + ".internal..")
                .as("the guild context uses the message context only through its api")
                .allowEmptyShould(true);
    }

    /** Rule 1d: the message context does not reach into the guild context's internals (research R1). */
    public static ArchRule messageUsesOnlyTheGuildApi() {
        return noClasses()
                .that()
                .resideInAPackage(MESSAGE + "..")
                .should()
                .dependOnClassesThat()
                .resideInAPackage(GUILD + ".internal..")
                .as("the message context uses the guild context only through its api")
                .allowEmptyShould(true);
    }

    /** Rule 1e: shared knows neither context. */
    public static ArchRule sharedKnowsNoContext() {
        return noClasses()
                .that()
                .resideInAPackage(ROOT + ".shared..")
                .should()
                .dependOnClassesThat()
                .resideInAnyPackage(GUILD + "..", MESSAGE + "..")
                .as("shared must not depend on either context")
                .allowEmptyShould(true);
    }

    /** Rule 3: persistence shapes and their mappers stay package-private to their adapter. */
    public static ArchRule persistenceShapesArePackagePrivate() {
        return noClasses()
                .that()
                .haveSimpleNameEndingWith("Row")
                .or()
                .haveSimpleNameEndingWith("Rows")
                .or()
                .haveSimpleNameEndingWith("Record")
                .or()
                .haveSimpleNameEndingWith("RowMapper")
                .or()
                .haveSimpleNameEndingWith("RecordMapper")
                .and()
                .resideInAPackage(INFRA + "..")
                .should()
                .bePublic()
                .as("persistence rows, records and their mappers must not be public")
                .allowEmptyShould(true);
    }

    /** Rule 4: no catch-all folders under infrastructure. */
    public static ArchRule noCatchAllFolders() {
        return noClasses()
                .should()
                .resideInAnyPackage(
                        INFRA + "..service..", INFRA + "..helper..", INFRA + "..config..", INFRA + "..persistence..")
                .as("infrastructure has no service, helper, config or persistence folders")
                .allowEmptyShould(true);
    }

    /** Rule 2: each port has exactly one implementation, with the stated name, at the stated package. */
    public static void assertPortMap(JavaClasses classes, List<PortRow> rows) {
        StringBuilder problems = new StringBuilder();
        for (PortRow row : rows) {
            List<JavaClass> implementations = classes.stream()
                    .filter(c -> !c.isInterface())
                    .filter(c -> c.getPackageName().startsWith(INFRA))
                    .filter(c -> c.isAssignableTo(row.port()))
                    .toList();
            if (implementations.size() != 1) {
                problems.append(row.port())
                        .append(": expected exactly one implementation under infrastructure but found ")
                        .append(implementations.stream().map(JavaClass::getName).toList())
                        .append('\n');
                continue;
            }
            JavaClass implementation = implementations.get(0);
            if (!implementation.getSimpleName().equals(row.adapterSimpleName())
                    || !implementation.getPackageName().equals(row.adapterPackage())) {
                problems.append(row.port())
                        .append(": implementation is ")
                        .append(implementation.getName())
                        .append(" but must be ")
                        .append(row.adapterPackage())
                        .append('.')
                        .append(row.adapterSimpleName())
                        .append('\n');
            }
        }
        if (!problems.isEmpty()) {
            throw new AssertionError("Port to adapter map violated:\n" + problems);
        }
    }

    /** Every outbound port declared in core must be in the map, so a new port forces the table to be updated. */
    public static void assertEveryCorePortIsMapped(JavaClasses classes, List<PortRow> rows) {
        List<String> mapped = rows.stream().map(PortRow::port).toList();
        List<String> unmapped = classes.stream()
                .filter(JavaClass::isInterface)
                .filter(c -> c.getName().startsWith(ROOT + "."))
                .filter(c -> !c.getName().startsWith(INFRA))
                .filter(c -> c.getPackageName().matches(".*\\.internal\\.port(\\..*)?|.*\\.shared\\.port"))
                .map(JavaClass::getName)
                .filter(name -> !mapped.contains(name))
                .toList();
        if (!unmapped.isEmpty()) {
            throw new AssertionError("Core ports missing from the adapter map: " + unmapped);
        }
    }
}
