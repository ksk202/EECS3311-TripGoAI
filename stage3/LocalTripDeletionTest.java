package com.tripgoai;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LocalTripDeletionTest {
    @Test
    void cliRequiresConfirmationAndDeletesOnlyTheRequestedLocalTrip(@TempDir Path directory)
            throws Exception {
        Path storage = directory.resolve("trips.dat");
        try (var fixture = new ObjectOutputStream(Files.newOutputStream(storage))) {
            fixture.writeObject(new HashMap<>(Map.of(1, new Trip(1, "Paris", new Itinerary(1)),
                    2, new Trip(2, "Tokyo", new Itinerary(2)))));
        }
        byte[] original = Files.readAllBytes(storage);

        String declined = runCli(directory, "13\n1\nn\n13\n99\ny\n17\n");
        assertTrue(declined.contains("Deletion cancelled."));
        assertTrue(declined.contains("Trip not found."));
        assertArrayEquals(original, Files.readAllBytes(storage));

        String confirmed = runCli(directory, "13\n1\ny\n17\n");
        assertTrue(confirmed.contains("Trip deleted successfully!"));
        try (var persisted = new ObjectInputStream(Files.newInputStream(storage))) {
            Map<?, ?> remaining = (Map<?, ?>) persisted.readObject();
            assertEquals(Set.of(2), remaining.keySet());
            assertEquals("Tokyo", ((Trip) remaining.get(2)).getDestination());
        }
    }

    private static String runCli(Path directory, String commands) throws Exception {
        Path script = Files.writeString(directory.resolve("commands.txt"), commands);
        Path log = directory.resolve("cli.log");
        String classpath = System.getProperty("surefire.test.class.path",
                System.getProperty("java.class.path"));
        Path java = Path.of(System.getProperty("java.home"), "bin", "java");
        if (!Files.isExecutable(java)) {
            java = java.resolveSibling("java.exe");
        }
        Process cli = new ProcessBuilder(java.toString(), "-Duser.home=" + directory,
                "-cp", classpath, Main.class.getName(), "-input", script.toString())
                .directory(directory.toFile())
                .redirectErrorStream(true)
                .redirectOutput(log.toFile())
                .start();
        try {
            assertTrue(cli.waitFor(20, TimeUnit.SECONDS), "CLI did not exit");
            assertEquals(0, cli.exitValue());
            return Files.readString(log);
        } finally {
            if (cli.isAlive()) {
                cli.destroyForcibly();
            }
        }
    }
}
