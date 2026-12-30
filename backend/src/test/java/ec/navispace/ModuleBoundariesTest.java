package ec.navispace;

import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAPackage;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideOutsideOfPackage;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

/**
 * Module boundaries of V2. The spatial module has its own rules in SpatialModuleTest. Discovery
 * still lives in the layered packages and only its api is under modules, so the layer rules of
 * ArchitectureTest keep covering it. Bootstrap is the only exception because it connects the pieces.
 */
@AnalyzeClasses(packages = "ec.navispace", importOptions = ImportOption.DoNotIncludeTests.class)
class ModuleBoundariesTest {
    private static final String[] DISCOVERY = {
        "ec.navispace.application.discovery..", "ec.navispace.domain.discovery..",
        "ec.navispace.infrastructure.discovery..", "ec.navispace.presentation.discovery..",
        "ec.navispace.modules.discovery.."};

    @ArchTest
    static final ArchRule discoveryOnlyExposesItsApi = noClasses()
        .that().resideOutsideOfPackages("ec.navispace.bootstrap..", "ec.navispace.modules.discovery..")
        .should().dependOnClassesThat(resideInAPackage("ec.navispace.modules.discovery..")
            .and(resideOutsideOfPackage("ec.navispace.modules.discovery.api..")));

    @ArchTest
    static final ArchRule institutionOnlyExposesItsApi = noClasses()
        .that().resideOutsideOfPackages("ec.navispace.bootstrap..", "ec.navispace.modules.institution..")
        .should().dependOnClassesThat(resideInAPackage("ec.navispace.modules.institution..")
            .and(resideOutsideOfPackage("ec.navispace.modules.institution.api..")));

    /** The goal of NAVI-23: Discovery reads spatial data only through the public contract. */
    @ArchTest
    static final ArchRule discoveryDoesNotUseSpatialInfrastructure = noClasses()
        .that().resideInAnyPackage(DISCOVERY)
        .should().dependOnClassesThat().resideInAPackage("ec.navispace.modules.spatial.infrastructure..");

    /** Discovery has no SQL of its own. The controller is excluded because it maps database errors to 503. */
    @ArchTest
    static final ArchRule discoveryHasNoJdbc = noClasses()
        .that().resideInAnyPackage("ec.navispace.application.discovery..", "ec.navispace.domain.discovery..",
            "ec.navispace.infrastructure.discovery..", "ec.navispace.modules.discovery..")
        .should().dependOnClassesThat().resideInAnyPackage("java.sql..", "javax.sql..", "org.springframework.jdbc..");

    @ArchTest
    static final ArchRule apiPackagesAreSelfContained = classes()
        .that().resideInAPackage("ec.navispace.modules..api..")
        .should().onlyDependOnClassesThat().resideInAnyPackage("java..", "ec.navispace.modules..api..");

    @ArchTest
    static final ArchRule modulesAreAcyclic = slices()
        .matching("ec.navispace.modules.(*)..").should().beFreeOfCycles();
}
