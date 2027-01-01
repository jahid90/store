package io.jahiduls.store.app;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.tools.JavaCompiler;
import javax.tools.ToolProvider;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class AppE2ETest {

    private static final String MAIN_CLASS = "io.jahiduls.store.app.App";
    private static final String PROVIDER_DESCRIPTOR = "META-INF/services/io.jahiduls.store.api.StoreProvider";
    private static final List<String> IN_MEMORY_OUTPUT = List.of(
            "INFO: found binding io.jahiduls.store.inmemory.InMemoryStoreProvider",
            "inmemory: persisting entity to store",
            "inmemory: retrieving entity from store",
            "inmemory: deleting entity from store"
    );

    @TempDir
    Path tempDir;

    private record ProcessResult(int exitCode, String stdout, String stderr) {
        List<String> stdoutLines() {
            return stdout.lines().toList();
        }
    }

    private static Path requiredPath(String propertyName) {
        String value = System.getProperty(propertyName);
        assertNotNull(value, "Missing system property: " + propertyName);
        Path path = Path.of(value);
        assertTrue(Files.exists(path), "Expected path to exist for " + propertyName + ": " + path);
        return path;
    }

    private static List<String> javaCmd(Path... classpathEntries) {
        String javaBin = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        String cp = Arrays.stream(classpathEntries).map(Path::toString).collect(Collectors.joining(File.pathSeparator));
        return List.of(javaBin, "-cp", cp, MAIN_CLASS);
    }

    private ProcessResult runProcess(List<String> command) throws IOException, InterruptedException {
        Path stdoutFile = Files.createTempFile(tempDir, "stdout-", ".log");
        Path stderrFile = Files.createTempFile(tempDir, "stderr-", ".log");
        ProcessBuilder pb = new ProcessBuilder(command).directory(tempDir.toFile())
                .redirectOutput(stdoutFile.toFile()).redirectError(stderrFile.toFile());
        pb.environment().put("JAVA_HOME", System.getProperty("java.home"));
        List.of("JAVA_OPTS", "APP_OPTS", "DEFAULT_JVM_OPTS", "_JAVA_OPTIONS", "JDK_JAVA_OPTIONS")
                .forEach(pb.environment()::remove);
        Process process = pb.start();
        if (!process.waitFor(30, TimeUnit.SECONDS)) {
            process.destroyForcibly();
            process.waitFor(5, TimeUnit.SECONDS);
            throw new AssertionError("Process timed out: " + command);
        }
        return new ProcessResult(
                process.exitValue(),
                Files.readString(stdoutFile, StandardCharsets.UTF_8),
                Files.readString(stderrFile, StandardCharsets.UTF_8)
        );
    }

    @Test
    void launchAppWithInMemoryBindingJarRunsFullLifecycle() throws Exception {
        ProcessResult result = runProcess(javaCmd(
                requiredPath("store.e2e.appJar"),
                requiredPath("store.e2e.apiJar"),
                requiredPath("store.e2e.inMemoryJar")
        ));
        assertEquals(0, result.exitCode(), result.stderr());
        assertEquals("", result.stderr());
        assertEquals(IN_MEMORY_OUTPUT, result.stdoutLines());
    }

    @Test
    void launchInstalledDistributionScriptRunsInMemoryLifecycle() throws Exception {
        Path launcher = requiredPath("store.e2e.distLauncher");
        assertTrue(Files.isExecutable(launcher), "Launcher is not executable: " + launcher);
        ProcessResult result = runProcess(List.of(launcher.toString()));
        assertEquals(0, result.exitCode(), result.stderr());
        assertEquals("", result.stderr());
        assertEquals(IN_MEMORY_OUTPUT, result.stdoutLines());
    }

    @Test
    void launchAppWithMongoBindingJarSwapsRuntimeSpiBinding() throws Exception {
        ProcessResult result = runProcess(javaCmd(
                requiredPath("store.e2e.appJar"),
                requiredPath("store.e2e.apiJar"),
                requiredPath("store.e2e.mongoJar")
        ));
        assertEquals(0, result.exitCode(), result.stderr());
        assertEquals("", result.stderr());
        assertEquals(List.of(
                "INFO: found binding io.jahiduls.store.mongo.MongoStoreProvider",
                "mongo: persisting into store",
                "mongo: retrieving from store",
                "mongo: deleting from store"
        ), result.stdoutLines());
    }

    @Test
    void launchAppWithStatefulCustomSpiBindingPersistsRetrievesAndDeletes() throws Exception {
        Path appJar = requiredPath("store.e2e.appJar");
        Path apiJar = requiredPath("store.e2e.apiJar");
        Path srcDir = Files.createDirectories(tempDir.resolve("custom-src/io/jahiduls/store/custom"));
        Path classesDir = Files.createDirectories(tempDir.resolve("custom-classes"));
        Path sourceFile = srcDir.resolve("StatefulStoreProvider.java");
        Files.writeString(sourceFile, """
                package io.jahiduls.store.custom;
                import io.jahiduls.store.api.*;
                import java.util.*;
                public class StatefulStoreProvider implements StoreProvider {
                    public <E> Store<E> get() { return new StatefulStore<>(); }
                    private static final class StatefulStore<E> implements Store<E> {
                        private final Map<String, E> data = new HashMap<>();
                        public Optional<E> get(Entity entity) {
                            String id = entity.getId();
                            E found = data.get(id);
                            System.out.println("custom: " + (found != null ? "found " : "missing ") + id);
                            return Optional.ofNullable(found);
                        }
                        public void put(E item) {
                            String id = ((Entity) item).getId();
                            data.put(id, item);
                            System.out.println("custom: put " + id);
                        }
                        public void delete(E item) {
                            String id = ((Entity) item).getId();
                            data.remove(id);
                            System.out.println("custom: deleted " + id + " remaining=" + data.size());
                        }
                    }
                }
                """, StandardCharsets.UTF_8);

        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        assertNotNull(compiler, "JDK compiler is required for custom SPI test");
        ByteArrayOutputStream compilerErr = new ByteArrayOutputStream();
        int compiled = compiler.run(null, null, compilerErr, "-cp", apiJar.toString(), "-d", classesDir.toString(), sourceFile.toString());
        assertEquals(0, compiled, compilerErr.toString(StandardCharsets.UTF_8));

        Path descriptor = classesDir.resolve(PROVIDER_DESCRIPTOR);
        Files.createDirectories(descriptor.getParent());
        Files.writeString(descriptor, "io.jahiduls.store.custom.StatefulStoreProvider\n", StandardCharsets.UTF_8);

        ProcessResult result = runProcess(javaCmd(appJar, apiJar, classesDir));
        assertEquals(0, result.exitCode(), result.stderr());
        assertEquals("", result.stderr());
        List<String> lines = result.stdoutLines();
        assertEquals(4, lines.size(), result.stdout());
        assertEquals("INFO: found binding io.jahiduls.store.custom.StatefulStoreProvider", lines.get(0));
        assertTrue(lines.get(1).startsWith("custom: put io.jahiduls.store.app.SimpleEntity@"), lines.get(1));
        String id = lines.get(1).substring("custom: put ".length());
        assertEquals("custom: found " + id, lines.get(2));
        assertEquals("custom: deleted " + id + " remaining=0", lines.get(3));
    }

    @Test
    void launchAppWithoutAnyBindingFailsWithNoBindingsError() throws Exception {
        ProcessResult result = runProcess(javaCmd(requiredPath("store.e2e.appJar"), requiredPath("store.e2e.apiJar")));
        assertNotEquals(0, result.exitCode());
        assertEquals("", result.stdout());
        assertTrue(result.stderr().contains("java.lang.RuntimeException: No bindings found on classpath."), result.stderr());
    }

    @Test
    void launchAppWithMultipleBindingsFailsWithTooManyBindingsError() throws Exception {
        ProcessResult result = runProcess(javaCmd(
                requiredPath("store.e2e.appJar"),
                requiredPath("store.e2e.apiJar"),
                requiredPath("store.e2e.inMemoryJar"),
                requiredPath("store.e2e.mongoJar")
        ));
        assertNotEquals(0, result.exitCode());
        assertEquals(Set.of(
                "INFO: found binding io.jahiduls.store.inmemory.InMemoryStoreProvider",
                "INFO: found binding io.jahiduls.store.mongo.MongoStoreProvider"
        ), Set.copyOf(result.stdoutLines()));
        assertEquals(2, result.stdoutLines().size(), result.stdout());
        assertTrue(result.stderr().contains("java.lang.RuntimeException: Too many bindings on classpath. Please use just one."), result.stderr());
    }

    @Test
    void launchAppWithBrokenServiceDescriptorFailsWithServiceConfigurationError() throws Exception {
        Path brokenDir = Files.createDirectories(tempDir.resolve("broken-binding"));
        Path descriptor = brokenDir.resolve(PROVIDER_DESCRIPTOR);
        Files.createDirectories(descriptor.getParent());
        Files.writeString(descriptor, "io.jahiduls.store.missing.NonExistentProvider\n", StandardCharsets.UTF_8);

        ProcessResult result = runProcess(javaCmd(
                requiredPath("store.e2e.appJar"),
                requiredPath("store.e2e.apiJar"),
                brokenDir
        ));
        assertNotEquals(0, result.exitCode());
        assertEquals("", result.stdout());
        assertTrue(result.stderr().contains("java.util.ServiceConfigurationError"), result.stderr());
        assertTrue(result.stderr().contains("io.jahiduls.store.missing.NonExistentProvider"), result.stderr());
    }
}
