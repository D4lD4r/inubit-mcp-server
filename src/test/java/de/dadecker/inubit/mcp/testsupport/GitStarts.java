package de.dadecker.inubit.mcp.testsupport;

import de.dadecker.inubit.mcp.adapter.cli.ProcessLauncher;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.Callable;

/**
 * Counts the git processes that test code starts in this test JVM (research D-1, D-2). Production
 * {@code Wiring} starts are not counted (FR-006). The static methods work on one JVM-wide
 * {@link Counts}; test classes run one after another in a JVM, so the current class attributes
 * every start, also those of other threads.
 */
public final class GitStarts {

    private static final Counts JVM = new Counts();

    private GitStarts() {
    }

    /** Which Maven execution runs this JVM: {@code unit}, {@code serial} or {@code integration}. */
    public static String run() {
        return System.getProperty("gitStarts.run", "unit");
    }

    public static long pid() {
        return ProcessHandle.current().pid();
    }

    /** A launcher that counts each {@code launch} and delegates unchanged. */
    public static ProcessLauncher counting(ProcessLauncher delegate) {
        return JVM.counting(delegate);
    }

    /** Runs {@code action}; the git starts inside it count for {@code template:<name>}. */
    public static <T> T template(String name, Callable<T> action) throws Exception {
        return JVM.template(name, action);
    }

    /** Adds one start to the current class; for starts that do not go through a launcher. */
    public static void countStart() {
        JVM.countStart();
    }

    static Counts state() {
        return JVM;
    }

    public static void enterClass(String className) {
        JVM.enterClass(className);
    }

    public static void leaveClass() {
        JVM.leaveClass();
    }

    /** Snapshot: class name to count, every entered class present (0 included), sorted. */
    public static Map<String, Integer> counts() {
        return JVM.counts();
    }

    /** Snapshot: template name to count, sorted. */
    public static Map<String, Integer> templates() {
        return JVM.templates();
    }

    public static int unattributed() {
        return JVM.unattributed();
    }

    /** The mutable state behind the static methods; its own instance per unit test. */
    static final class Counts {

        private final Map<String, Integer> classes = new TreeMap<>();
        private final Map<String, Integer> templates = new TreeMap<>();
        private String currentClass;
        private String currentTemplate;
        private int unattributed;

        ProcessLauncher counting(ProcessLauncher delegate) {
            return spec -> {
                countStart();
                return delegate.launch(spec);
            };
        }

        <T> T template(String name, Callable<T> action) throws Exception {
            String outer = enterTemplate(name);
            try {
                return action.call();
            } finally {
                leaveTemplate(outer);
            }
        }

        synchronized void enterClass(String className) {
            currentClass = className;
            classes.putIfAbsent(className, 0);
        }

        synchronized void leaveClass() {
            currentClass = null;
        }

        synchronized Map<String, Integer> counts() {
            return new TreeMap<>(classes);
        }

        synchronized Map<String, Integer> templates() {
            return new TreeMap<>(templates);
        }

        synchronized int unattributed() {
            return unattributed;
        }

        synchronized void countStart() {
            if (currentTemplate != null) {
                templates.merge(currentTemplate, 1, Integer::sum);
            } else if (currentClass != null) {
                classes.merge(currentClass, 1, Integer::sum);
            } else {
                unattributed++;
            }
        }

        private synchronized String enterTemplate(String name) {
            String outer = currentTemplate;
            currentTemplate = name;
            templates.putIfAbsent(name, 0);
            return outer;
        }

        private synchronized void leaveTemplate(String outer) {
            currentTemplate = outer;
        }
    }
}
