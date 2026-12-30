package ec.navispace;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

import com.tngtech.archunit.core.domain.JavaClasses;
import ec.navispace.comparison.ModuleBoundaryTest;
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
            .that().resideInAnyPackage("ec.navispace.presentation..", "ec.navispace.modules.*.presentation..")
            .should().dependOnClassesThat().resideInAnyPackage(
                    "ec.navispace", "ec.navispace.domain..", "ec.navispace.infrastructure..",
                    "ec.navispace.bootstrap..",
                    "ec.navispace.modules.*.domain..", "ec.navispace.modules.*.infrastructure..")
            .allowEmptyShould(true);

    @ArchTest
    static final ArchRule applicationUsesDomain = noClasses()
            .that().resideInAnyPackage("ec.navispace.application..", "ec.navispace.modules.*.application..")
            .should().dependOnClassesThat().resideInAnyPackage(
                    "ec.navispace", "ec.navispace.presentation..", "ec.navispace.infrastructure..",
                    "ec.navispace.bootstrap..",
                    "ec.navispace.modules.*.presentation..", "ec.navispace.modules.*.infrastructure..")
            .allowEmptyShould(true);

    @ArchTest
    static final ArchRule domainUsesOnlyJavaAndDomain = classes()
            .that().resideInAnyPackage("ec.navispace.domain..", "ec.navispace.modules.*.domain..")
            .should().onlyDependOnClassesThat().resideInAnyPackage(
                    "java..", "ec.navispace.domain..", "ec.navispace.modules.*.domain..")
            .allowEmptyShould(true);

    @ArchTest
    static final ArchRule domainHasNoHttpOrSqlDependencies = noClasses()
            .that().resideInAnyPackage("ec.navispace.domain..", "ec.navispace.modules.*.domain..")
            .should().dependOnClassesThat().resideInAnyPackage("java.net.http..", "java.sql..")
            .allowEmptyShould(true);

    @ArchTest
    static final ArchRule infrastructureImplementsInnerContracts = noClasses()
            .that().resideInAnyPackage("ec.navispace.infrastructure..", "ec.navispace.modules.*.infrastructure..")
            .should().dependOnClassesThat().resideInAnyPackage(
                    "ec.navispace", "ec.navispace.presentation..", "ec.navispace.bootstrap..",
                    "ec.navispace.modules.*.presentation..")
            .allowEmptyShould(true);

    @ArchTest
    static void productionModuleBoundaries(JavaClasses classes) {
        ModuleBoundaryTest.checkProduction(classes);
    }

    @ArchTest
    static final ArchRule packagesAreAcyclic = slices()
            .matching("ec.navispace.(*)..").should().beFreeOfCycles();
}
