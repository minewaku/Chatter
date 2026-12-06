package com.minewaku.chatter.message.presentation.structure;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import org.springframework.web.bind.annotation.RestController;

/** Presentation depends only on core's public contracts and is organised by capability, as in profile. */
@AnalyzeClasses(
        packages = "com.minewaku.chatter.message.presentation",
        importOptions = ImportOption.DoNotIncludeTests.class)
class PresentationArchitectureTest {

    @ArchTest
    static final ArchRule presentationDoesNotReachInfrastructureOrCoreInternals = noClasses()
            .that()
            .resideInAPackage("..presentation..")
            .should()
            .dependOnClassesThat()
            .resideInAnyPackage(
                    "com.minewaku.chatter.message.infrastructure..",
                    "com.minewaku.chatter.message..internal..",
                    "org.springframework.data..",
                    "org.springframework.jdbc..",
                    "org.postgresql..",
                    "org.flywaydb..",
                    "com.datastax..")
            .allowEmptyShould(true);

    @ArchTest
    static final ArchRule controllersLiveInCapabilityPackages = classes()
            .that()
            .areAnnotatedWith(RestController.class)
            .should()
            .resideInAPackage("..presentation.*.web..")
            .allowEmptyShould(true);

    @ArchTest
    static final ArchRule dtosDoNotDependOnWebLayer = noClasses()
            .that()
            .resideInAPackage("..presentation.*.dto..")
            .should()
            .dependOnClassesThat()
            .resideInAPackage("..presentation.*.web..")
            .allowEmptyShould(true);
}
