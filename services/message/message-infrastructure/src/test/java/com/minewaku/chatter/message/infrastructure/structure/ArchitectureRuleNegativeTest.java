package com.minewaku.chatter.message.infrastructure.structure;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minewaku.chatter.message.message.internal.fixture.ViolatingCoreModel;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The structure rules must fail on a deliberately introduced violation, not only pass on the real code. */
class ArchitectureRuleNegativeTest {

    private final JavaClasses violating = new ClassFileImporter().importClasses(ViolatingCoreModel.class);

    @Test
    void coreImportingAPersistenceTypeIsRejected() {
        assertThatThrownBy(() -> StructureRules.coreHasNoInfrastructureOrLibraryDependencies().check(violating))
                .isInstanceOf(AssertionError.class)
                .hasMessageContaining("ViolatingCoreModel");
    }

    @Test
    void theMessageContextReachingIntoGuildInternalsIsRejected() {
        assertThatThrownBy(() -> StructureRules.messageUsesOnlyTheGuildApi().check(violating))
                .isInstanceOf(AssertionError.class)
                .hasMessageContaining("GuildName");
    }

    @Test
    void aPortWithoutItsAdapterIsRejected() {
        List<StructureRules.PortRow> map = List.of(new StructureRules.PortRow(
                "com.minewaku.chatter.message.message.internal.port.repository.MessageRepository",
                "ScyllaMessageRepository",
                "x"));

        assertThatThrownBy(() -> StructureRules.assertPortMap(violating, map))
                .isInstanceOf(AssertionError.class)
                .hasMessageContaining("MessageRepository");
    }
}
