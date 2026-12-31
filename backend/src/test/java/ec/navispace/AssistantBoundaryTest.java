package ec.navispace;

import static com.tngtech.archunit.core.domain.JavaClass.Predicates.belongToAnyOf;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import ec.navispace.application.discovery.AssistantPort;
import ec.navispace.infrastructure.discovery.AssistantClient;
import ec.navispace.infrastructure.discovery.ProviderAnswer;
import ec.navispace.infrastructure.discovery.ProviderException;

/**
 * NAVI-22: the AI provider lives behind the assistant port. The core of Discovery (application and
 * domain) owns the port and knows nothing about providers, HTTP, Spring or logging. Adapters depend
 * on the core, never the other way round, and only bootstrap puts them together.
 */
@AnalyzeClasses(packages = "ec.navispace", importOptions = ImportOption.DoNotIncludeTests.class)
class AssistantBoundaryTest {
    private static final String[] CORE = {
        "ec.navispace.application.discovery..", "ec.navispace.domain.discovery.."};
    private static final String ADAPTERS = "ec.navispace.infrastructure.discovery..";

    @ArchTest
    static final ArchRule coreDoesNotDependOnItsAdapters = noClasses()
        .that().resideInAnyPackage(CORE)
        .should().dependOnClassesThat().resideInAPackage("ec.navispace.infrastructure..");

    @ArchTest
    static final ArchRule coreHasNoHttpSpringJsonOrLoggingTypes = noClasses()
        .that().resideInAnyPackage(CORE)
        .should().dependOnClassesThat().resideInAnyPackage("java.net..", "org.springframework..",
            "tools.jackson..", "com.fasterxml..", "org.slf4j..");

    @ArchTest
    static final ArchRule assistantImplementationsLiveInInfrastructure = classes()
        .that().implement(AssistantPort.class)
        .should().resideInAPackage(ADAPTERS);

    @ArchTest
    static final ArchRule providerTypesNeverLeaveTheAdapters = noClasses()
        .that().resideOutsideOfPackages(ADAPTERS, "ec.navispace.bootstrap..")
        .should().dependOnClassesThat(belongToAnyOf(AssistantClient.class, ProviderAnswer.class,
            ProviderException.class));

    @ArchTest
    static final ArchRule onlyBootstrapAssemblesTheAdapters = noClasses()
        .that().resideOutsideOfPackages(ADAPTERS, "ec.navispace.bootstrap..")
        .should().dependOnClassesThat().resideInAPackage(ADAPTERS);
}
