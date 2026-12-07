package com.minewaku.chatter.message.infrastructure.structure;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

/** Core and infrastructure of the message service, checked against {@link StructureRules}. */
@AnalyzeClasses(packages = "com.minewaku.chatter.message", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    @ArchTest
    static final ArchRule coreHasNoInfrastructureOrLibraryDependencies =
            StructureRules.coreHasNoInfrastructureOrLibraryDependencies();

    @ArchTest
    static final ArchRule coreDoesNotReferenceAdapters = StructureRules.coreDoesNotReferenceAdapters();

    @ArchTest
    static final ArchRule guildUsesOnlyTheMessageApi = StructureRules.guildUsesOnlyTheMessageApi();

    @ArchTest
    static final ArchRule messageUsesOnlyTheGuildApi = StructureRules.messageUsesOnlyTheGuildApi();

    @ArchTest
    static final ArchRule sharedKnowsNoContext = StructureRules.sharedKnowsNoContext();

    @ArchTest
    static final ArchRule persistenceShapesArePackagePrivate = StructureRules.persistenceShapesArePackagePrivate();

    @ArchTest
    static final ArchRule noCatchAllFolders = StructureRules.noCatchAllFolders();

    @ArchTest
    static void everyCoreOutboundPortHasExactlyOneAdapterAtTheDocumentedLocation(JavaClasses classes) {
        StructureRules.assertPortMap(classes, StructureRules.PORT_MAP);
    }

    @ArchTest
    static void everyCoreOutboundPortIsListedInTheAdapterMap(JavaClasses classes) {
        StructureRules.assertEveryCorePortIsMapped(classes, StructureRules.PORT_MAP);
    }
}
