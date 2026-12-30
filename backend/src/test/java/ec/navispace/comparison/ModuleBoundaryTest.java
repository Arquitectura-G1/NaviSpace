package ec.navispace.comparison;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAPackage;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideOutsideOfPackage;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;
import static org.junit.jupiter.api.Assertions.*;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.library.dependencies.SliceAssignment;
import com.tngtech.archunit.library.dependencies.SliceIdentifier;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.lang.ArchRule;
import ec.navispace.comparison.left.Left;
import ec.navispace.comparison.right.Right;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

public class ModuleBoundaryTest {
    private static final String MODULES = "ec.navispace.modules";

    // BC03 still has a V1 implementation behind its public interface during the transition.
    private static String owner(JavaClass type) {
        String name = type.getPackageName();
        if (name.startsWith(MODULES + ".")) {
            return name.substring(MODULES.length() + 1).split("[.]")[0];
        }
        String[] parts = name.split("[.]");
        if (parts.length >= 4 && name.startsWith("ec.navispace.")
                && List.of("application", "domain", "infrastructure", "presentation").contains(parts[2])
                && List.of("discovery", "navigation").contains(parts[3])) {
            return parts[3];
        }
        return "";
    }

    public static void checkProduction(JavaClasses build) {
        assertTrue(build.stream().anyMatch(c -> owner(c).equals("spatial")), "BC02 is missing");
        for (JavaClass source : build) {
            String from = owner(source);
            if (source.getPackageName().matches("ec[.]navispace[.]bootstrap([.].*)?")) continue;
            for (var edge : source.getDirectDependenciesFromSelf()) {
                var target = edge.getTargetClass();
                String to = owner(target);
                if (to.isEmpty() || from.equals(to)) continue;
                String api = MODULES + "." + to + ".api";
                String name = target.getPackageName();
                assertTrue(name.equals(api) || name.startsWith(api + "."), edge::getDescription);
            }
        }
        slices().assignedFrom(new SliceAssignment() {
            @Override
            public String getDescription() { return "bounded contexts including transitional packages"; }

            @Override
            public SliceIdentifier getIdentifierOf(JavaClass type) {
                String context = owner(type);
                return context.isEmpty() ? SliceIdentifier.ignore() : SliceIdentifier.of(context);
            }
        }).should().beFreeOfCycles().check(build);
    }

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
        checkProduction(build);
    }
}
