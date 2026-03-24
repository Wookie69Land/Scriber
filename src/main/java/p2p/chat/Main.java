package p2p.chat;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.security.KeyPair;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Insets;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

/**
 * JavaFX entry point for the SafeP2P application.
 *
 * <p>This class boots the UI, loads or creates the local peer key pair,
 * starts the local server, and wires the server/controller pair together.</p>
 */
public class Main extends Application {

    private static final int DEFAULT_PORT = 12345;
    private P2PServer server;
    private Thread serverThread;
    private ChatViewController controller;
    private KeyPair localKeyPair;

    /**
     * Starts the JavaFX application and initializes the local peer runtime.
     *
     * @param primaryStage the main application window
     * @throws Exception if the UI or local security/server setup fails
     */
    @Override
    public void start(Stage primaryStage) throws Exception {
        LocalPeerProfile localProfile = resolveLocalPeerProfile();
        if (localProfile == null) {
            Platform.exit();
            return;
        }

        int port = localProfile.getPort();
        AppPaths.migrateLegacyRuntimeFiles(port);
        localKeyPair = SecurityManager.loadOrCreateKeyPair(AppPaths.getKeysDirectory(port).toString());

        // Start the P2P server in a background thread
        server = new P2PServer(port, localKeyPair);
        serverThread = new Thread(server);
        serverThread.setDaemon(true);
        serverThread.start();

        // Load the FXML view
        FXMLLoader loader = new FXMLLoader(getClass().getResource("/p2p/chat/ChatView.fxml"));
        Parent root = loader.load();

        // Pass server instance and port to the controller and store controller instance
        controller = loader.getController();
        controller.setServerInfo(server, localProfile, localKeyPair);
        server.setController(controller);

        // Setup the stage
        primaryStage.setTitle("SafeP2P Messenger - " + localProfile.getEndpoint());
        primaryStage.setScene(new Scene(root, 800, 600));
        primaryStage.show();
    }

    /**
     * Determines which listening port this instance should use.
     *
     * <p>The first unnamed application argument is treated as the desired port.
     * If the argument is missing or invalid, the default port is used.</p>
     *
     * @return the port the local peer should listen on
     */
    private int determinePort() {
        int port = DEFAULT_PORT;
        Parameters params = getParameters();
        List<String> unnamedParams = params.getUnnamed();
        if (!unnamedParams.isEmpty()) {
            try {
                port = Integer.parseInt(unnamedParams.get(0));
            } catch (NumberFormatException e) {
                System.err.println("Invalid port number provided. Using default: " + DEFAULT_PORT);
            }
        }
        return port;
    }

    private LocalPeerProfile resolveLocalPeerProfile() {
        Parameters params = getParameters();
        List<String> unnamedParams = params.getUnnamed();
        if (!unnamedParams.isEmpty()) {
            int port = determinePort();
            String advertisedAddress = unnamedParams.size() > 1 && !unnamedParams.get(1).isBlank()
                    ? unnamedParams.get(1).trim()
                    : LocalPeerProfileStore.load().map(LocalPeerProfile::getAdvertisedAddress).orElseGet(this::detectSuggestedAddress);
            return new LocalPeerProfile(advertisedAddress, port);
        }

        Optional<LocalPeerProfile> existingProfile = LocalPeerProfileStore.load();
        if (existingProfile.isPresent()) {
            return existingProfile.get();
        }

        return promptForInitialProfile();
    }

    private LocalPeerProfile promptForInitialProfile() {
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle("Initial Peer Setup");
        dialog.setHeaderText("Set up your local peer endpoint");

        DialogPane dialogPane = new DialogPane();
        TextField addressField = new TextField(detectSuggestedAddress());
        addressField.setPromptText("IP address or hostname shared with peers");
        TextField portField = new TextField(Integer.toString(generateSuggestedPort()));
        portField.setPromptText("Listening port");

        VBox content = new VBox(10,
                new Label("Your peer IP address or hostname:"),
                addressField,
                new Label("Your listening port:"),
                portField,
                new Label("This setup is stored and reused on future launches.")
        );
        content.setPadding(new Insets(10));

        dialogPane.setContent(content);
        dialogPane.getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        dialog.setDialogPane(dialogPane);

        Button okButton = (Button) dialogPane.lookupButton(ButtonType.OK);
        okButton.addEventFilter(javafx.event.ActionEvent.ACTION, event -> {
            String validationError = validateLocalProfile(addressField.getText(), portField.getText());
            if (validationError != null) {
                Alert alert = new Alert(Alert.AlertType.ERROR);
                alert.setTitle("Invalid Local Endpoint");
                alert.setHeaderText("Please correct the local peer configuration");
                alert.setContentText(validationError);
                alert.showAndWait();
                event.consume();
            }
        });

        Optional<ButtonType> result = dialog.showAndWait();
        if (result.isEmpty() || result.get() != ButtonType.OK) {
            return null;
        }

        LocalPeerProfile profile = new LocalPeerProfile(addressField.getText().trim(), Integer.parseInt(portField.getText().trim()));
        LocalPeerProfileStore.save(profile);
        return profile;
    }

    private String validateLocalProfile(String advertisedAddress, String portValue) {
        if (advertisedAddress == null || advertisedAddress.trim().isEmpty()) {
            return "IP address or hostname cannot be empty.";
        }

        if (portValue == null || portValue.trim().isEmpty()) {
            return "Listening port cannot be empty.";
        }

        try {
            int port = Integer.parseInt(portValue.trim());
            if (port < 1 || port > 65535) {
                return "Listening port must be between 1 and 65535.";
            }
        } catch (NumberFormatException e) {
            return "Listening port must be a valid number.";
        }

        return null;
    }

    private String detectSuggestedAddress() {
        try {
            return InetAddress.getLocalHost().getHostAddress();
        } catch (UnknownHostException e) {
            return "127.0.0.1";
        }
    }

    private int generateSuggestedPort() {
        return ThreadLocalRandom.current().nextInt(49152, 65536);
    }

    /**
     * Stops background services before the application exits.
     *
     * @throws Exception if shutdown fails unexpectedly
     */
    @Override
    public void stop() throws Exception {
        if (controller != null) {
            controller.shutdown();
        }

        if (server != null) {
            server.stop();
        }
        if (serverThread != null) {
            serverThread.join(1000); // Wait for the server thread to die
        }
        super.stop();
    }

    /**
     * Launches the JavaFX runtime.
     *
     * @param args optional startup arguments, where the first unnamed argument
     *             may specify the listening port
     */
    public static void main(String[] args) {
        launch(args);
    }
}
