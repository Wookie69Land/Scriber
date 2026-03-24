package p2p.chat;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.Properties;

/**
 * Loads and stores the local peer endpoint configuration.
 */
public final class LocalPeerProfileStore {

    private static final String ADDRESS_KEY = "advertisedAddress";
    private static final String PORT_KEY = "port";

    private LocalPeerProfileStore() {
    }

    public static Optional<LocalPeerProfile> load() {
        Path profilePath = AppPaths.getLocalProfilePath();
        if (!Files.exists(profilePath)) {
            return Optional.empty();
        }

        Properties properties = new Properties();
        try (InputStream inputStream = Files.newInputStream(profilePath)) {
            properties.load(inputStream);
        } catch (IOException e) {
            throw new IllegalStateException("Failed to load local peer profile.", e);
        }

        String advertisedAddress = properties.getProperty(ADDRESS_KEY);
        String portValue = properties.getProperty(PORT_KEY);
        if (advertisedAddress == null || advertisedAddress.isBlank() || portValue == null || portValue.isBlank()) {
            return Optional.empty();
        }

        try {
            int port = Integer.parseInt(portValue);
            if (port < 1 || port > 65535) {
                return Optional.empty();
            }
            return Optional.of(new LocalPeerProfile(advertisedAddress.trim(), port));
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
    }

    public static void save(LocalPeerProfile profile) {
        Path profilePath = AppPaths.getLocalProfilePath();
        Properties properties = new Properties();
        properties.setProperty(ADDRESS_KEY, profile.getAdvertisedAddress());
        properties.setProperty(PORT_KEY, Integer.toString(profile.getPort()));

        try (OutputStream outputStream = Files.newOutputStream(profilePath)) {
            properties.store(outputStream, "SafeP2P local peer profile");
        } catch (IOException e) {
            throw new IllegalStateException("Failed to save local peer profile.", e);
        }
    }
}