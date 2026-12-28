package ec.navispace;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

@AnalyzeClasses(packages = "ec.navispace", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {
    @ArchTest
    static final ArchRule rootContainsOnlyEntrypoint = classes()
            .that().resideInAPackage("ec.navispace")
            .should().haveFullyQualifiedName("ec.navispace.NaviSpaceApplication");

    @ArchTest
    static final ArchRule packagesFollowLayers = classes()
            .should().resideInAnyPackage("ec.navispace", "ec.navispace.bootstrap..",
                    "ec.navispace.presentation..", "ec.navispace.application..",
                    "ec.navispace.domain..", "ec.navispace.infrastructure..",
                    "ec.navispace.modules..");

    @ArchTest
    static final ArchRule presentationUsesApplication = noClasses()
            .that().resideInAPackage("ec.navispace.presentation..")
            .should().dependOnClassesThat().resideInAnyPackage(
                    "ec.navispace", "ec.navispace.domain..", "ec.navispace.infrastructure..",
                    "ec.navispace.bootstrap..")
            .allowEmptyShould(true);

    @ArchTest
    static final ArchRule applicationUsesDomain = noClasses()
            .that().resideInAPackage("ec.navispace.application..")
            .should().dependOnClassesThat().resideInAnyPackage(
                    "ec.navispace", "ec.navispace.presentation..", "ec.navispace.infrastructure..",
                    "ec.navispace.bootstrap..")
            .allowEmptyShould(true);

    @ArchTest
    static final ArchRule domainUsesOnlyJavaAndDomain = classes()
            .that().resideInAPackage("ec.navispace.domain..")
            .should().onlyDependOnClassesThat().resideInAnyPackage("java..", "ec.navispace.domain..")
            .allowEmptyShould(true);

    @ArchTest
    static final ArchRule domainHasNoHttpOrSqlDependencies = noClasses()
            .that().resideInAPackage("ec.navispace.domain..")
            .should().dependOnClassesThat().resideInAnyPackage("java.net.http..", "java.sql..")
            .allowEmptyShould(true);

    @ArchTest
    static final ArchRule infrastructureImplementsInnerContracts = noClasses()
            .that().resideInAPackage("ec.navispace.infrastructure..")
            .should().dependOnClassesThat().resideInAnyPackage(
                    "ec.navispace", "ec.navispace.presentation..", "ec.navispace.bootstrap..")
            .allowEmptyShould(true);

    @ArchTest
    static final ArchRule packagesAreAcyclic = slices()
            .matching("ec.navispace.(*)..").should().beFreeOfCycles();
}
