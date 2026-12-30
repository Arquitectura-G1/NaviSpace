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

@AnalyzeClasses(packages = "ec.navispace", importOptions = ImportOption.DoNotIncludeTests.class)
class NavigationModuleTest {
    private static final String NAV = "ec.navispace.modules.navigation.";
    private static final String MODULE = "ec.navispace.modules.navigation..";

    @ArchTest
    static final ArchRule onlyBootstrapCanWireInternals = noClasses()
            .that().resideOutsideOfPackages(MODULE, "ec.navispace.bootstrap..")
            .should().dependOnClassesThat(resideInAPackage(MODULE)
                    .and(resideOutsideOfPackage(NAV + "api..")));

    @ArchTest
    static final ArchRule publicContractIsSelfContained = classes()
            .that().resideInAPackage(NAV + "api..")
            .should().onlyDependOnClassesThat().resideInAnyPackage(NAV + "api..", "java..");

    @ArchTest
    static final ArchRule onlyAdapterReadsSpatialContract = classes()
            .that().resideInAPackage(NAV + "infrastructure..")
            .should().onlyDependOnClassesThat().resideInAnyPackage(MODULE, "java..",
                    "ec.navispace.modules.spatial.api..");

    @ArchTest
    static final ArchRule coreAndPresentationUseOnlyNavigation = noClasses()
            .that().resideInAPackage(MODULE).and().resideOutsideOfPackage(NAV + "infrastructure..")
            .should().dependOnClassesThat(resideInAPackage("ec.navispace..")
                    .and(resideOutsideOfPackage(MODULE)));

    @ArchTest
    static final ArchRule navigationHasNoPersistenceAccess = noClasses()
            .that().resideInAPackage(MODULE)
            .should().dependOnClassesThat().resideInAnyPackage("java.sql..", "javax.sql..",
                    "jakarta.persistence..", "org.hibernate..", "org.springframework.jdbc..",
                    "org.springframework.data..", "org.postgresql..");

    @ArchTest
    static final ArchRule modulesAreAcyclic = slices()
            .matching("ec.navispace.modules.(*)..").should().beFreeOfCycles();

    @ArchTest
    static final ArchRule navigationLayersAreAcyclic = slices()
            .matching(NAV + "(*)..").should().beFreeOfCycles();
}
