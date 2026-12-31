package ec.navispace;

import static com.tngtech.archunit.core.domain.JavaClass.Predicates.belongToAnyOf;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAnyPackage;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideOutsideOfPackage;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import ec.navispace.application.discovery.AssistantFailure;
import ec.navispace.application.discovery.AssistantPort;
import ec.navispace.application.discovery.AssistantProposal;

/**
 * NAVI-22: the AI never conditions route calculation (CU02), and Discovery adapters reach Navigation
 * only through its public contract. Navigation packages are listed for both layouts, the layered one
 * of V1 and the module one of V2, so the rules keep holding while the code moves.
 */
@AnalyzeClasses(packages = "ec.navispace", importOptions = ImportOption.DoNotIncludeTests.class)
class NavigationIndependenceTest {
    private static final String[] NAVIGATION = {
        "ec.navispace.application.navigation..", "ec.navispace.domain.navigation..",
        "ec.navispace.infrastructure.navigation..", "ec.navispace.presentation.navigation..",
        "ec.navispace.modules.navigation.."};
    private static final String[] DISCOVERY = {
        "ec.navispace.application.discovery..", "ec.navispace.domain.discovery..",
        "ec.navispace.infrastructure.discovery..", "ec.navispace.presentation.discovery.."};

    /** CU02 cannot be reached by an AI failure if it cannot even see Discovery's code. */
    @ArchTest
    static final ArchRule navigationDoesNotDependOnDiscovery = noClasses()
        .that().resideInAnyPackage(NAVIGATION)
        .should().dependOnClassesThat().resideInAnyPackage(DISCOVERY);

    /** Discovery may know Navigation's public api, never its internals (acceptance criterion 3). */
    @ArchTest
    static final ArchRule discoveryReachesNavigationOnlyThroughItsApi = noClasses()
        .that().resideInAnyPackage(DISCOVERY)
        .should().dependOnClassesThat(resideInAnyPackage(NAVIGATION)
            .and(resideOutsideOfPackage("ec.navispace.modules.navigation.api..")));

    /** The assistant types belong to Discovery and to the assembly, and to nobody else. */
    @ArchTest
    static final ArchRule assistantTypesAreUsedOnlyByDiscoveryAndBootstrap = noClasses()
        .that().resideOutsideOfPackages("ec.navispace.application.discovery..",
            "ec.navispace.infrastructure.discovery..", "ec.navispace.bootstrap..")
        .should().dependOnClassesThat(belongToAnyOf(AssistantPort.class, AssistantProposal.class,
            AssistantFailure.class));
}
