package p2p.chat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.stream.Stream;

/**
 * Resolves runtime storage locations for the application.
 *
 * <p>By default, data is stored in a user-specific application directory so the
 * app can run correctly when packaged as an installed desktop application.</p>
 */
public final class AppPaths {

    private static final String APP_NAME = "SafeP2P";
    private static final String DATA_DIR_PROPERTY = "safep2p.dataDir";

    private AppPaths() {
    }

    /**
     * Returns the root directory used for mutable runtime data.
     *
     * <p>The location can be overridden with the {@code safep2p.dataDir} system
     * property, which is useful for tests and custom packaging setups.</p>
     *
     * @return the application data root directory
     */
    public static Path getAppDataRoot() {
        String override = System.getProperty(DATA_DIR_PROPERTY);
        if (override != null && !override.isBlank()) {
            return ensureDirectory(Path.of(override));
        }

        String osName = System.getProperty("os.name", "").toLowerCase();
        Path baseDirectory;
        if (osName.contains("win")) {
            String localAppData = System.getenv("LOCALAPPDATA");
            baseDirectory = localAppData != null && !localAppData.isBlank()
                    ? Path.of(localAppData)
                    : Path.of(System.getProperty("user.home"), "AppData", "Local");
        } else if (osName.contains("mac")) {
            baseDirectory = Path.of(System.getProperty("user.home"), "Library", "Application Support");
        } else {
            baseDirectory = Path.of(System.getProperty("user.home"), ".local", "share");
        }

        return ensureDirectory(baseDirectory.resolve(APP_NAME));
    }

    /**
     * Returns the database file location for a specific peer port.
     *
     * @param port local peer port
     * @return the full path to the SQLite database file
     */
    public static Path getDatabasePath(int port) {
        return ensureDirectory(getAppDataRoot().resolve("data")).resolve("safep2p-" + port + ".db");
    }

    /**
     * Returns the directory that stores the local peer key pair.
     *
     * @param port local peer port
     * @return key storage directory for the peer instance
     */
    public static Path getKeysDirectory(int port) {
        return ensureDirectory(getAppDataRoot().resolve("keys").resolve("peer-" + port));
    }

    /**
     * Returns the directory that stores received files.
     *
     * @return directory for received files
     */
    public static Path getReceivedFilesDirectory() {
        return ensureDirectory(getAppDataRoot().resolve("received_files"));
    }

    /**
     * Returns the location of the persisted local peer profile.
     *
     * @return profile file path
     */
    public static Path getLocalProfilePath() {
        return ensureDirectory(getAppDataRoot().resolve("config")).resolve("local-peer.properties");
    }

    /**
     * Moves legacy project-root runtime files to the new application-data layout
     * when the new locations are still empty.
     *
     * @param port local peer port
     */
    public static void migrateLegacyRuntimeFiles(int port) {
        moveIfAbsent(Path.of("safep2p-" + port + ".db"), getDatabasePath(port));
        moveDirectoryIfAbsent(Path.of("keys", "peer-" + port), getKeysDirectory(port));
    }

    private static Path ensureDirectory(Path directory) {
        try {
            Files.createDirectories(directory);
            return directory;
        } catch (IOException e) {
            throw new IllegalStateException("Failed to create application data directory: " + directory, e);
        }
    }

    private static void moveIfAbsent(Path source, Path target) {
        try {
            if (Files.exists(source) && !Files.exists(target)) {
                ensureDirectory(target.getParent());
                Files.move(source, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            throw new IllegalStateException("Failed to migrate legacy runtime file: " + source, e);
        }
    }

    private static void moveDirectoryIfAbsent(Path source, Path target) {
        try {
            if (!Files.exists(source)) {
                return;
            }

            boolean targetIsEmpty;
            try (Stream<Path> stream = Files.exists(target) ? Files.list(target) : Stream.empty()) {
                targetIsEmpty = !Files.exists(target) || stream.findAny().isEmpty();
            }

            if (!targetIsEmpty) {
                return;
            }

            ensureDirectory(target.getParent());
            if (Files.exists(target)) {
                Files.delete(target);
            }
            Files.move(source, target, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new IllegalStateException("Failed to migrate legacy runtime directory: " + source, e);
        }
    }
}