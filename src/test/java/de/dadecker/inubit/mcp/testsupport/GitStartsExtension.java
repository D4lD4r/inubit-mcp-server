package de.dadecker.inubit.mcp.testsupport;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import org.junit.jupiter.api.extension.BeforeAllCallback;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.api.extension.ExtensionContext.Namespace;

/**
 * Attributes git starts to the running test class and writes the report of this JVM (research
 * D-2). With reuseForks the root context may close after every class; each close rewrites the
 * whole report from the JVM-wide state, so the last one is complete.
 */
public final class GitStartsExtension implements BeforeAllCallback {

    private static final Namespace NAMESPACE = Namespace.create(GitStartsExtension.class);

    @Override
    public void beforeAll(ExtensionContext context) {
        GitStarts.enterClass(context.getRequiredTestClass().getName());
        context.getRoot().getStore(NAMESPACE)
            .computeIfAbsent(ReportWriter.class, key -> new ReportWriter());
    }

    private static final class ReportWriter implements AutoCloseable {

        @Override
        public void close() {
            Path file = GitStartsReport.file(Path.of("target"), GitStarts.run(), GitStarts.pid());
            try {
                GitStartsReport.write(file, GitStarts.state());
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
    }
}
