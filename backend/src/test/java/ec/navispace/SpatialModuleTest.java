package ec.navispace;

import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAPackage;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideOutsideOfPackage;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

@AnalyzeClasses(packages = "ec.navispace", importOptions = ImportOption.DoNotIncludeTests.class)
class SpatialModuleTest {
    private static final Pattern SPATIAL_WRITE = Pattern.compile(
        "\\b(insert\\s+into|update|delete\\s+from|merge\\s+into|truncate)\\s+(navispace\\.)?"
            + "(physical_space|building|floor|place|place_category"
            + "|navigation_point|navigation_segment|segment_mobility)\\b",
        Pattern.CASE_INSENSITIVE);

    /** Bootstrap is the only exception because it connects the pieces. */
    @ArchTest
    static final ArchRule otherModulesUseOnlyTheContract = noClasses()
        .that().resideOutsideOfPackages("ec.navispace.modules.spatial..", "ec.navispace.bootstrap..")
        .should().dependOnClassesThat(resideInAPackage("ec.navispace.modules.spatial..")
            .and(resideOutsideOfPackage("ec.navispace.modules.spatial.api..")));

    @ArchTest
    static final ArchRule contractHasNoTechnicalDependencies = classes()
        .that().resideInAPackage("ec.navispace.modules.spatial.api..")
        .should().onlyDependOnClassesThat().resideInAnyPackage("ec.navispace.modules.spatial.api..", "java..");

    /** Scans the source text, so a comment or text block with one of these statements also counts. */
    @Test
    void onlyThisModuleWritesSpatialTables() throws IOException {
        List<String> writers;
        try (var files = Files.walk(Path.of("src/main/java"))) {
            writers = files.filter(file -> file.toString().endsWith(".java"))
                .filter(SpatialModuleTest::writesSpatialTables)
                .map(file -> file.getFileName().toString()).toList();
        }
        assertThat(writers).containsExactly("PostgisPilotWriter.java");
    }

    private static boolean writesSpatialTables(Path file) {
        try {
            return SPATIAL_WRITE.matcher(Files.readString(file)).find();
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }
}
