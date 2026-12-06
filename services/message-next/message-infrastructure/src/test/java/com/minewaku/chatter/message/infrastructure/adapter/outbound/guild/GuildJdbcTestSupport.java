package com.minewaku.chatter.message.infrastructure.adapter.outbound.guild;

import com.minewaku.chatter.message.infrastructure.adapter.outbound.channel.membership.jdbc.JdbcChannelMembership;
import com.minewaku.chatter.message.infrastructure.adapter.outbound.guild.event.jdbc.JdbcGuildEventPublisher;
import com.minewaku.chatter.message.infrastructure.adapter.outbound.guild.icon.jdbc.JdbcGuildIconUploadRepository;
import com.minewaku.chatter.message.infrastructure.adapter.outbound.guild.write.jdbc.JdbcBanRepository;
import com.minewaku.chatter.message.infrastructure.adapter.outbound.guild.write.jdbc.JdbcChannelRepository;
import com.minewaku.chatter.message.infrastructure.adapter.outbound.guild.write.jdbc.JdbcGuildRepository;
import com.minewaku.chatter.message.infrastructure.adapter.outbound.guild.write.jdbc.JdbcInviteRepository;
import com.minewaku.chatter.message.infrastructure.adapter.outbound.guild.write.jdbc.JdbcMemberRepository;
import com.minewaku.chatter.message.infrastructure.adapter.outbound.shared.id.UuidV7IdGenerator;
import java.util.List;
import java.util.UUID;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.postgresql.ds.PGSimpleDataSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * One Postgres 17 container for the guild adapter tests, migrated with the service's Flyway scripts into schema
 * {@code message}, with {@code wal_level=logical} so a test can read the change log the way the relay does.
 */
public abstract class GuildJdbcTestSupport {

    protected static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17")
            .withCommand("postgres", "-c", "wal_level=logical");

    static {
        POSTGRES.start();
        Flyway.configure()
                .dataSource(dataSource())
                .schemas("message")
                .defaultSchema("message")
                .createSchemas(true)
                .load()
                .migrate();
    }

    static DataSource dataSource() {
        PGSimpleDataSource dataSource = new PGSimpleDataSource();
        dataSource.setUrl(POSTGRES.getJdbcUrl() + "&currentSchema=message");
        dataSource.setUser(POSTGRES.getUsername());
        dataSource.setPassword(POSTGRES.getPassword());
        return dataSource;
    }

    @Configuration
    @EnableTransactionManagement
    @Import({
        JdbcGuildRepository.class,
        JdbcChannelRepository.class,
        JdbcMemberRepository.class,
        JdbcInviteRepository.class,
        JdbcBanRepository.class,
        JdbcChannelMembership.class,
        JdbcGuildEventPublisher.class,
        JdbcGuildIconUploadRepository.class,
        UuidV7IdGenerator.class
    })
    public static class Config {

        @Bean
        DataSource dataSource() {
            return GuildJdbcTestSupport.dataSource();
        }

        @Bean
        JdbcClient jdbcClient(DataSource dataSource) {
            return JdbcClient.create(dataSource);
        }

        @Bean
        PlatformTransactionManager transactionManager(DataSource dataSource) {
            return new JdbcTransactionManager(dataSource);
        }

        @Bean
        TransactionTemplate transactionTemplate(PlatformTransactionManager transactionManager) {
            return new TransactionTemplate(transactionManager);
        }

        @Bean
        ObjectMapper objectMapper() {
            return JsonMapper.builder().build();
        }
    }

    /** A throwaway logical slot with the built-in {@code test_decoding} plugin: the change log as the relay sees it. */
    public static final class ChangeLogProbe implements AutoCloseable {

        private final JdbcClient jdbc;
        private final String slot = "probe_" + UUID.randomUUID().toString().replace('-', '_');

        public ChangeLogProbe(JdbcClient jdbc) {
            this.jdbc = jdbc;
            jdbc.sql("SELECT pg_create_logical_replication_slot(:slot, 'test_decoding')")
                    .param("slot", slot)
                    .query()
                    .listOfRows();
        }

        /** The changes of {@code message.outbox} since the last call. */
        public List<String> drainOutbox() {
            return jdbc.sql("SELECT data FROM pg_logical_slot_get_changes(:slot, NULL, NULL)")
                    .param("slot", slot)
                    .query(String.class)
                    .list()
                    .stream()
                    .filter(line -> line.contains("message.outbox"))
                    .toList();
        }

        @Override
        public void close() {
            jdbc.sql("SELECT pg_drop_replication_slot(:slot)").param("slot", slot).query().listOfRows();
        }
    }
}
