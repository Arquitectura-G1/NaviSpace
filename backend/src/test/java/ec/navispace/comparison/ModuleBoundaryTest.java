package ec.navispace.comparison;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAPackage;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideOutsideOfPackage;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;
import static org.junit.jupiter.api.Assertions.*;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.lang.ArchRule;
import ec.navispace.comparison.left.Left;
import ec.navispace.comparison.right.Right;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

class ModuleBoundaryTest {
    private static ArchRule boundaries(String root, String module, String exposed) {
        String own = root + "." + module;
        return noClasses().that().resideInAPackage(root + "..")
                .and().resideOutsideOfPackage(own + "..")
                .should().dependOnClassesThat(resideInAPackage(own + "..")
                        .and(resideOutsideOfPackage(own + "." + exposed + "..")));
    }

    private static ArchRule cycles(String root) {
        return slices().matching(root + ".(*)..").should().beFreeOfCycles();
    }

    @Test
    void rejectsCrossModuleInternalAccessAndCyclesIndependently() {
        JavaClasses sample = new ClassFileImporter().importClasses(Left.class, Right.class);
        String root = "ec.navispace.comparison";
        assertTrue(boundaries(root, "right", "api").evaluate(sample).hasViolation());
        assertTrue(boundaries(root, "left", "api").evaluate(sample).hasViolation());
        assertTrue(cycles(root).evaluate(sample).hasViolation());
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "NAVI_V2_CLASSES", matches = ".+")
    void verifySuppliedModularBuild() {
        JavaClasses build = new ClassFileImporter().importPath(Path.of(System.getenv("NAVI_V2_CLASSES")));
        String root = System.getenv("NAVI_V2_ROOT");
        assertNotNull(root, "Supply the agreed module root");
        assertTrue(root.matches("[a-zA-Z_]\\w*(\\.[a-zA-Z_]\\w*)*"));
        String mapping = System.getenv("NAVI_V2_MODULES");
        assertNotNull(mapping, "List every module and its exposed package");
        List<String> entries = Arrays.asList(mapping.split(","));
        assertTrue(entries.size() >= 2);
        var modules = new java.util.HashSet<String>();
        for (String entry : entries) {
            assertTrue(entry.matches("[a-zA-Z_]\\w*:[a-zA-Z_]\\w*"));
            String[] parts = entry.split(":");
            assertTrue(modules.add(parts[0]), "Duplicate module " + entry);
            String prefix = root + "." + parts[0] + ".";
            assertTrue(build.stream().anyMatch(c -> c.getName().startsWith(prefix)), "Absent module " + entry);
            assertTrue(build.stream().anyMatch(c -> c.getName().startsWith(prefix + parts[1] + ".")),
                    "Absent public API " + entry);
            boundaries(root, parts[0], parts[1]).check(build);
        }
        for (var type : build) {
            if (type.getPackageName().startsWith(root + ".")) {
                String relative = type.getPackageName().substring(root.length() + 1);
                assertTrue(modules.contains(relative.split("\\.")[0]), "Unknown module " + type.getName());
            }
        }
        cycles(root).check(build);
    }
}
