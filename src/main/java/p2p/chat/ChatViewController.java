package p2p.chat;

import java.awt.Desktop;
import java.io.File;
import java.io.IOException;
import java.security.KeyPair;
import java.security.PublicKey;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import javafx.application.Platform;
import javafx.beans.InvalidationListener;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputDialog;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.stage.FileChooser;

/**
 * Main JavaFX controller for the SafeP2P window.
 *
 * <p>This controller manages contact selection, chat rendering, transferred-file
 * history, invitation workflows, trust prompts, and the bridge between network
 * events and the visible UI state.</p>
 */
@SuppressWarnings("unused")
public class ChatViewController {

    @FXML private ListView<Contact> contactListView;
    @FXML private ListView<ChatMessageEntry> chatListView;
    @FXML private ListView<FileTransferEntry> transferredFilesListView;
    @FXML private ListView<String> systemMessagesListView;
    @FXML private TextField messageField;
    @FXML private Button sendButton;
    @FXML private Button sendFileButton;
    private int currentPort;
    private ObservableList<Contact> contacts;
    private Contact currentChatPartner;
    private DatabaseManager dbManager;
    private ScheduledExecutorService statusCheckerService;
    private KeyPair localKeyPair;
    private ObservableList<String> systemMessages;
    private final Map<String, String> pendingInvitationNames = new HashMap<>();
    private static final DateTimeFormatter dtf = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final int MAX_SYSTEM_MESSAGES = 50;


    /**
     * Initializes UI widgets that are available before the local server context is known.
     */
    @FXML
    private void initialize() {
        // Most initialization is deferred to setServerInfo, 
        // because we need the port number for the database.
        messageField.setOnAction(event -> handleSendAction());

        messageField.setDisable(true);
        sendButton.setDisable(true);
        sendFileButton.setDisable(true);
        setupChatListView();
        setupTransferredFilesListView();
        setupSystemMessagesListView();
    }

    /**
     * Configures the main chat list so messages are shown as left/right bubbles.
     */
    private void setupChatListView() {
        chatListView.setItems(FXCollections.observableArrayList());
        chatListView.setFocusTraversable(false);
        chatListView.setCellFactory(param -> new ListCell<>() {
            @Override
            protected void updateItem(ChatMessageEntry item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setGraphic(null);
                    return;
                }

                Label senderLabel = new Label(item.isSystemMessage() ? "System" : item.getSender());
                senderLabel.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: #5f6b76;");

                Label messageLabel = new Label(item.getMessage());
                messageLabel.setWrapText(true);
                messageLabel.setMaxWidth(340);
                messageLabel.setPadding(new Insets(10, 12, 10, 12));

                Label timestampLabel = new Label(item.getTimestamp());
                timestampLabel.setStyle("-fx-font-size: 10px; -fx-text-fill: #7d8790;");

                VBox bubble = new VBox(4, senderLabel, messageLabel, timestampLabel);
                bubble.setMaxWidth(380);

                HBox container = new HBox();
                Region spacer = new Region();
                HBox.setHgrow(spacer, Priority.ALWAYS);

                if (item.isSystemMessage()) {
                    container.setAlignment(Pos.CENTER);
                    messageLabel.setStyle("-fx-background-color: #edf1f5; -fx-background-radius: 14; -fx-text-fill: #3c4650;");
                    senderLabel.setVisible(false);
                    senderLabel.setManaged(false);
                } else if (item.isFromMe()) {
                    container.setAlignment(Pos.CENTER_RIGHT);
                    messageLabel.setStyle("-fx-background-color: #d7f2dd; -fx-background-radius: 16 16 4 16; -fx-text-fill: #193126;");
                    container.getChildren().addAll(spacer, bubble);
                } else {
                    container.setAlignment(Pos.CENTER_LEFT);
                    messageLabel.setStyle("-fx-background-color: #e8eefc; -fx-background-radius: 16 16 16 4; -fx-text-fill: #1f2b46;");
                    container.getChildren().addAll(bubble, spacer);
                }

                if (item.isSystemMessage()) {
                    container.getChildren().add(bubble);
                }

                container.setPadding(new Insets(4, 8, 4, 8));
                setText(null);
                setGraphic(container);
            }
        });
    }

    /**
     * Configures the transferred-files list and double-click open behavior.
     */
    private void setupTransferredFilesListView() {
        transferredFilesListView.setFixedCellSize(36);
        transferredFilesListView.setPrefHeight(110);
        transferredFilesListView.setMinHeight(110);
        transferredFilesListView.setMaxHeight(110);
        transferredFilesListView.setPlaceholder(new Label("No transferred files yet"));
        transferredFilesListView.setCellFactory(param -> new ListCell<>() {
            private final Label directionLabel = new Label();
            private final Label detailsLabel = new Label();
            private final VBox content = new VBox(2);
            private final Tooltip tooltip = new Tooltip();

            {
                directionLabel.setStyle("-fx-font-size: 10px; -fx-font-weight: bold; -fx-text-fill: #5f6b76;");
                detailsLabel.setStyle("-fx-font-size: 11px;");
                detailsLabel.setWrapText(true);
                content.getChildren().addAll(directionLabel, detailsLabel);
                content.setPadding(new Insets(4, 8, 4, 8));
            }

            @Override
            protected void updateItem(FileTransferEntry item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setGraphic(null);
                    setTooltip(null);
                } else {
                    directionLabel.setText(item.getDirection() + " • " + item.getTimestamp());
                    detailsLabel.setText(item.getFileName());
                    tooltip.setText(item.getFilePath() + "\nDouble-click to open file or folder.");
                    setTooltip(tooltip);
                    setText(null);
                    setGraphic(content);
                }
            }
        });

        transferredFilesListView.setOnMouseClicked(event -> {
            if (event.getClickCount() == 2) {
                FileTransferEntry selectedEntry = transferredFilesListView.getSelectionModel().getSelectedItem();
                if (selectedEntry != null) {
                    openTransferredFile(selectedEntry);
                }
            }
        });
    }

    /**
     * Configures the footer list that shows app-wide system notices.
     */
    private void setupSystemMessagesListView() {
        systemMessages = FXCollections.observableArrayList();
        systemMessagesListView.setItems(systemMessages);
        systemMessagesListView.setPlaceholder(new Label("No system messages yet"));
        systemMessagesListView.setCellFactory(param -> new ListCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setGraphic(null);
                    return;
                }

                Label messageLabel = new Label(item);
                messageLabel.setWrapText(true);
                messageLabel.setStyle("-fx-font-size: 11px; -fx-text-fill: #3c4650;");
                messageLabel.setPadding(new Insets(4, 8, 4, 8));
                setText(null);
                setGraphic(messageLabel);
            }
        });
        systemMessagesListView.setFocusTraversable(false);
    }

    /**
     * Injects runtime services after application startup.
     *
     * @param server local server instance for this peer
     * @param localProfile persisted local peer endpoint configuration
     * @param localKeyPair persisted RSA identity of this instance
     */
    public void setServerInfo(P2PServer server, LocalPeerProfile localProfile, KeyPair localKeyPair) {
        this.currentPort = localProfile.getPort();
        this.localKeyPair = localKeyPair;

        // Initialize DB manager here, now that we have the port
        dbManager = new DatabaseManager(currentPort);
        dbManager.initializeDatabase();

        // Load contacts and set up the UI that depends on them
        contacts = dbManager.loadContacts();
        contactListView.setItems(contacts);

        setupContactListView();
        startStatusChecker();
        appendSystemMessage("Local peer endpoint: " + localProfile.getEndpoint());
    }

    /**
     * Starts the background reachability checker that refreshes contact status.
     */
    private void startStatusChecker() {
        statusCheckerService = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r);
            t.setDaemon(true);
            return t;
        });
        statusCheckerService.scheduleAtFixedRate(new StatusChecker(contacts), 0, 10, TimeUnit.SECONDS);
    }

    /**
     * Stops controller-owned background services during application shutdown.
     */
    public void shutdown() {
        if (statusCheckerService != null) {
            statusCheckerService.shutdownNow();
        }
    }

    /**
     * Configures contact list rendering and selection handling.
     */
    private void setupContactListView() {
        contactListView.setCellFactory(param -> new ListCell<Contact>() {
            private final HBox hbox = new HBox(10);
            private final Circle statusCircle = new Circle(5);
            private final Label nameLabel = new Label();
            private final Label addressLabel = new Label();
            private final VBox labelBox = new VBox(2);

            {
                addressLabel.setStyle("-fx-font-size: 11px; -fx-text-fill: #666666;");
                labelBox.getChildren().addAll(nameLabel, addressLabel);
                hbox.getChildren().addAll(statusCircle, labelBox);
            }

            @Override
            protected void updateItem(Contact contact, boolean empty) {
                super.updateItem(contact, empty);
                if (empty || contact == null) {
                    setGraphic(null);
                } else {
                    nameLabel.setText(contact.getName());
                    addressLabel.setText(contact.getIpAddress() + ":" + contact.getPort());
                    updateStatus(contact.getStatus());
                    contact.statusProperty().addListener((obs, oldStatus, newStatus) -> updateStatus(newStatus));
                    setGraphic(hbox);
                }
            }

            private void updateStatus(Contact.Status status) {
                Platform.runLater(() -> {
                    switch (status) {
                        case ONLINE -> statusCircle.setFill(Color.LIMEGREEN);
                        case OFFLINE -> statusCircle.setFill(Color.CRIMSON);
                        case AWAY -> statusCircle.setFill(Color.ORANGE);
                    }
                });
            }
        });

        contactListView.getSelectionModel().selectedItemProperty().addListener((obs, oldSelection, newSelection) -> {
            selectContact(newSelection);
        });
    }

    private InvalidationListener currentPartnerStatusListener;

    /**
     * Switches the active conversation to the selected contact.
     *
     * @param contact newly selected contact, or {@code null} when nothing is selected
     */
    private void selectContact(Contact contact) {
        // Remove listener from the previously selected contact to avoid memory leaks
        if (currentChatPartner != null && currentPartnerStatusListener != null) {
            currentChatPartner.statusProperty().removeListener(currentPartnerStatusListener);
        }

        currentChatPartner = contact;
        clearVisibleChat();

        if (contact != null) {
            updateChatViewForContact(contact); // Initial UI setup
            maybePromptToTrustContact(contact);

            // Create a listener that updates the UI whenever the contact's status changes
            currentPartnerStatusListener = obs -> Platform.runLater(() -> updateChatViewForContact(currentChatPartner));
            contact.statusProperty().addListener(currentPartnerStatusListener);

            // Load chat history
            List<ChatMessageEntry> history = dbManager.loadChatHistory(contact.getName());
            chatListView.setItems(FXCollections.observableArrayList(history));
            scrollChatToBottom();
            refreshTransferredFilesView(contact);
        } else {
            updateChatViewForContact(null); // No contact selected, disable UI
            clearVisibleChat();
            if (transferredFilesListView != null) {
                transferredFilesListView.setItems(FXCollections.observableArrayList());
            }
        }
    }

    /**
     * Updates the chat view controls (message field, send buttons) based on the contact's status.
     * @param contact The contact to check the status of.
     */
    private void updateChatViewForContact(Contact contact) {
        boolean isOnline = (contact != null && contact.getStatus() == Contact.Status.ONLINE);
        messageField.setDisable(!isOnline);
        sendButton.setDisable(!isOnline);
        sendFileButton.setDisable(!isOnline);
        
        if (contact == null) {
            messageField.setDisable(true);
            sendButton.setDisable(true);
            sendFileButton.setDisable(true);
        }
    }

    @FXML
    private void handleAddContactAction() { showContactDialog(null); }

    /**
     * Opens the invitation dialog and sends an invitation to the requested peer.
     */
    @FXML
    private void handleInviteContactAction() {
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle("Send Invitation");
        dialog.setHeaderText("Send contact invitation to a peer");

        DialogPane dialogPane = new DialogPane();
        TextField ipField = new TextField();
        ipField.setPromptText("IP address or hostname");
        TextField portField = new TextField();
        portField.setPromptText("Port");
        TextField contactNameField = new TextField();
        contactNameField.setPromptText("How this contact should appear in your list");

        VBox content = new VBox(10,
            new Label("Contact name for your list:"),
            contactNameField,
                new Label("Target IP or host:"),
                ipField,
                new Label("Target port:"),
                portField
        );
        content.setPadding(new Insets(10));
        dialogPane.setContent(content);
        dialogPane.getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        dialog.setDialogPane(dialogPane);

        Button okButton = (Button) dialogPane.lookupButton(ButtonType.OK);
        okButton.addEventFilter(ActionEvent.ACTION, event -> {
            String validationError = validateOutgoingInvitation(contactNameField.getText(), ipField.getText(), portField.getText());
            if (validationError != null) {
                showValidationAlert(validationError);
                event.consume();
            }
        });

        Optional<ButtonType> result = dialog.showAndWait();
        if (result.isEmpty() || result.get() != ButtonType.OK) {
            return;
        }

        String chosenContactName = contactNameField.getText().trim();
        String host = ipField.getText().trim();
        int port = Integer.parseInt(portField.getText().trim());
        String invitationKey = buildPeerKey(host, port);
        pendingInvitationNames.put(invitationKey, chosenContactName);

        new Thread(() -> {
            boolean success = P2PClient.sendInvitation(host, port, currentPort);
            Platform.runLater(() -> {
                if (!success) {
                    pendingInvitationNames.remove(invitationKey);
                }
                appendSystemMessage(
                        success
                                ? "Invitation sent to " + host + ":" + port + " for contact '" + chosenContactName + "'."
                                : "Failed to send invitation to " + host + ":" + port + "."
                );
            });
        }).start();
    }

    /**
     * Removes the currently selected contact from memory and persistent storage.
     */
    @FXML
    private void handleRemoveContactAction() {
        Contact selectedContact = contactListView.getSelectionModel().getSelectedItem();
        if (selectedContact != null) {
            contacts.remove(selectedContact);
            dbManager.deleteContact(selectedContact);
        }
    }

    /**
     * Opens the add/edit contact dialog and persists the resulting contact.
     *
     * @param contact existing contact to edit, or {@code null} to create a new one
     */
    private void showContactDialog(Contact contact) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/p2p/chat/ContactDialog.fxml"));
            DialogPane dialogPane = loader.load();
            ContactDialogController dialogController = loader.getController();

            Dialog<ButtonType> dialog = new Dialog<>();
            dialog.setDialogPane(dialogPane);
            dialog.setTitle(contact == null ? "Add New Contact" : "Edit Contact");

            if (contact != null) {
                dialogController.editContact(contact);
            }

            // Add an event filter to the OK button for validation
            final Button okButton = (Button) dialog.getDialogPane().lookupButton(ButtonType.OK);
            okButton.addEventFilter(ActionEvent.ACTION, event -> {
                String error = dialogController.validateInput();
                if (error != null) {
                    showValidationAlert(error);
                    event.consume();
                }
            });

            Optional<ButtonType> result = dialog.showAndWait();
            if (result.isPresent() && result.get() == ButtonType.OK) {
                Contact newContact = dialogController.processResult();
                // If we are here, validation has passed.
                if(contact != null) {
                    dbManager.deleteContact(contact);
                    contacts.remove(contact);
                }
                dbManager.saveContact(newContact);
                contacts.add(newContact);
            }
        } catch (IOException e) {
            showValidationAlert("Failed to open the contact dialog: " + e.getMessage());
        }
    }

    /**
     * Processes an incoming invitation on the JavaFX thread.
     *
     * @param remoteIp sender IP address
     * @param senderPort sender listening port advertised in the invitation payload
     */
    public void processIncomingInvitation(String remoteIp, int senderPort) {
        Platform.runLater(() -> {
            String cleanIp = remoteIp.startsWith("/") ? remoteIp.substring(1) : remoteIp;
            Contact existingContact = findContactByAddress(cleanIp, senderPort);
            if (existingContact != null) {
                appendSystemMessage("Invitation received from " + cleanIp + ":" + senderPort + ". Contact already exists as " + existingContact.getName() + ".");
                P2PClient.sendInvitationResponse(cleanIp, senderPort, true, existingContact.getName(), currentPort);
                return;
            }

            Optional<String> chosenName = promptForInvitationContactName(cleanIp, senderPort);
            if (chosenName.isEmpty()) {
                P2PClient.sendInvitationResponse(cleanIp, senderPort, false, null, currentPort);
                appendSystemMessage("Invitation from " + cleanIp + ":" + senderPort + " was rejected.");
                return;
            }

            Contact contact = new Contact(chosenName.get(), cleanIp, senderPort, null);
            if (saveContactIfAbsent(contact)) {
                P2PClient.sendInvitationResponse(cleanIp, senderPort, true, contact.getName(), currentPort);
                appendSystemMessage("Invitation accepted. Added contact " + contact.getName() + ".");
            } else {
                P2PClient.sendInvitationResponse(cleanIp, senderPort, false, null, currentPort);
                appendSystemMessage("Invitation could not be accepted because the contact could not be saved.");
            }
        });
    }

    /**
     * Processes an incoming invitation response on the JavaFX thread.
     *
     * @param remoteIp responder IP address
     * @param payload invitation response payload
     */
    public void processIncomingInvitationResponse(String remoteIp, InvitationResponsePayload payload) {
        Platform.runLater(() -> {
            String cleanIp = remoteIp.startsWith("/") ? remoteIp.substring(1) : remoteIp;
            String invitationKey = buildPeerKey(cleanIp, payload.getResponderPort());
            String chosenLocalName = pendingInvitationNames.remove(invitationKey);
            if (!payload.isAccepted()) {
                appendSystemMessage("Invitation to " + cleanIp + ":" + payload.getResponderPort() + " was rejected.");
                return;
            }

            String responderName = payload.getResponderName() == null || payload.getResponderName().isBlank()
                    ? "Peer " + payload.getResponderPort()
                    : payload.getResponderName();
            String localContactName = chosenLocalName == null || chosenLocalName.isBlank()
                    ? responderName
                    : chosenLocalName;

            if (findContactByAddress(cleanIp, payload.getResponderPort()) == null) {
                String uniqueName = buildUniqueContactName(localContactName);
                Contact contact = new Contact(uniqueName, cleanIp, payload.getResponderPort(), null);
                saveContactIfAbsent(contact);
            }

            appendSystemMessage("Invitation accepted by " + responderName + " (" + cleanIp + ":" + payload.getResponderPort() + "). Saved as '" + buildUniqueContactNameForDisplay(localContactName, cleanIp, payload.getResponderPort()) + "'.");
        });
    }

    /**
     * Sends the current text field contents to the active contact.
     */
    @FXML
    private void handleSendAction() {
        String message = messageField.getText();
        if (currentChatPartner == null) {
            appendSystemMessage("Please select a contact to chat with.");
            return;
        }
        if (currentChatPartner.getStatus() != Contact.Status.ONLINE) {
            appendSystemMessage("Cannot send message. " + describeContactAvailability(currentChatPartner));
            return;
        }
        if (message != null && !message.isEmpty()) {
            String contactName = currentChatPartner.getName();

            new Thread(() -> {
                boolean success = P2PClient.sendText(currentChatPartner, message, localKeyPair, currentPort);
                if (success) {
                    persistContactSecurityIfAvailable(currentChatPartner);
                    dbManager.saveChatMessage(contactName, "Me", message);
                    Platform.runLater(() -> {
                        appendChatEntry("Me", message);
                        maybePromptToTrustContact(currentChatPartner);
                        messageField.clear();
                    });
                } else {
                    Platform.runLater(() -> appendSystemMessage(
                            "Failed to send message to "
                                    + currentChatPartner.getIpAddress()
                                    + ":"
                                    + currentChatPartner.getPort()
                                    + "."
                    ));
                }
            }).start();
        }
    }

    /**
     * Convenience overload for plain system or non-encrypted inbound messages.
     *
     * @param fromIpOrSystem sender IP or the literal {@code System}
     * @param messageContent message text to display
     */
    public void processIncomingMessage(String fromIpOrSystem, String messageContent) {
        processIncomingMessage(fromIpOrSystem, messageContent, null, -1);
    }

    /**
     * Convenience overload for inbound messages with a sender public key but no port.
     *
     * @param fromIpOrSystem sender IP or the literal {@code System}
     * @param messageContent message text to display
     * @param senderPublicKey sender public key, if available
     */
    public void processIncomingMessage(String fromIpOrSystem, String messageContent, PublicKey senderPublicKey) {
        processIncomingMessage(fromIpOrSystem, messageContent, senderPublicKey, -1);
    }

    /**
     * Opens a file chooser and sends the selected file to the active contact.
     */
    @FXML
    private void handleSendFileAction() {
        if (currentChatPartner == null) {
            appendSystemMessage("Please select a contact to send a file to.");
            return;
        }
        if (currentChatPartner.getStatus() != Contact.Status.ONLINE) {
            appendSystemMessage("Cannot send file. " + describeContactAvailability(currentChatPartner));
            return;
        }

        FileChooser fileChooser = new FileChooser();
        fileChooser.setTitle("Select File to Send");
        File selectedFile = fileChooser.showOpenDialog(sendFileButton.getScene().getWindow());

        if (selectedFile != null) {
            String filePath = selectedFile.getAbsolutePath();

            Platform.runLater(() -> appendSystemMessage("Sending file " + selectedFile.getName() + " to " + currentChatPartner.getName() + "..."));

            new Thread(() -> {
                boolean success = P2PClient.sendFile(currentChatPartner, filePath, localKeyPair, currentPort);
                Platform.runLater(() -> {
                    if (success) {
                        persistContactSecurityIfAvailable(currentChatPartner);
                        dbManager.saveChatMessage(currentChatPartner.getName(), "Me", "[File] " + selectedFile.getName());
                        dbManager.saveFileTransfer(currentChatPartner.getName(), "Sent", selectedFile.getName(), selectedFile.getAbsolutePath());
                        refreshTransferredFilesView(currentChatPartner);
                        appendChatEntry("Me", "[File] " + selectedFile.getName());
                        maybePromptToTrustContact(currentChatPartner);
                    }
                    appendSystemMessage("File " + (success ? "sent successfully." : "send failed."));
                });
            }).start();
        }
    }

    /**
     * Convenience overload for inbound files when the sender port is unknown.
     *
     * @param fromIp sender IP address
     * @param fileName transferred file name
     * @param savedPath local destination path
     * @param senderPublicKey sender public key, if available
     */
    public void processIncomingFile(String fromIp, String fileName, String savedPath, PublicKey senderPublicKey) {
        processIncomingFile(fromIp, fileName, savedPath, senderPublicKey, -1);
    }

    /**
     * Records an inbound file transfer and updates the visible UI state.
     *
     * @param fromIp sender IP address
     * @param fileName transferred file name
     * @param savedPath local destination path
     * @param senderPublicKey sender public key, if available
     * @param senderPort sender listening port, or {@code -1} if unknown
     */
    public void processIncomingFile(String fromIp, String fileName, String savedPath, PublicKey senderPublicKey, int senderPort) {
        String cleanIp = fromIp.startsWith("/") ? fromIp.substring(1) : fromIp;
        Optional<Contact> senderContact = findContactForIncomingPeer(cleanIp, senderPort, senderPublicKey);

        if (senderContact.isPresent()) {
            Contact sender = senderContact.get();
            if (!applyIncomingPublicKey(sender, senderPublicKey)) {
                return;
            }

            dbManager.saveChatMessage(sender.getName(), sender.getName(), "[File] " + fileName);
            dbManager.saveFileTransfer(sender.getName(), "Received", fileName, savedPath);
            refreshTransferredFilesView(sender);
            if (currentChatPartner != null && currentChatPartner.getName().equals(sender.getName())) {
                Platform.runLater(() -> appendChatEntry(sender.getName(), "[File] " + fileName));
            }
        } else {
            String entry = String.format("[%s] Unknown (%s) sent file: %s", LocalDateTime.now().format(dtf), cleanIp, fileName);
            Platform.runLater(() -> appendSystemMessage(entry));
        }

        Platform.runLater(() -> appendSystemMessage("File saved to " + savedPath));
    }

    /**
     * Records an inbound message and routes it to the active conversation if applicable.
     *
     * @param fromIpOrSystem sender IP or the literal {@code System}
     * @param messageContent message text to display
     * @param senderPublicKey sender public key, if available
     * @param senderPort sender listening port, or {@code -1} if unknown
     */
    public void processIncomingMessage(String fromIpOrSystem, String messageContent, PublicKey senderPublicKey, int senderPort) {
        // Handle system messages (like file transfer status) that are not from a peer
        if ("System".equals(fromIpOrSystem)) {
            Platform.runLater(() -> appendSystemMessage(messageContent));
            return;
        }

        String cleanIp = fromIpOrSystem.startsWith("/") ? fromIpOrSystem.substring(1) : fromIpOrSystem;

        Optional<Contact> senderContact = findContactForIncomingPeer(cleanIp, senderPort, senderPublicKey);

        if (senderContact.isPresent()) {
            Contact sender = senderContact.get();
            if (!applyIncomingPublicKey(sender, senderPublicKey)) {
                return;
            }
            dbManager.saveChatMessage(sender.getName(), sender.getName(), messageContent);

            if (currentChatPartner != null && currentChatPartner.getName().equals(sender.getName())) {
                Platform.runLater(() -> appendChatEntry(sender.getName(), messageContent));
            }
        } else {
            System.err.println("Received message from unknown peer: " + cleanIp + ":" + senderPort);
            Platform.runLater(() -> appendSystemMessage(
                String.format("Unknown (%s:%s): %s", cleanIp, senderPort, messageContent)
            ));
        }
    }

    /**
     * Applies new public-key information to a contact and enforces mismatch rules.
     *
     * @param contact contact to update
     * @param senderPublicKey key received from the remote peer
     * @return {@code true} when the message may proceed, otherwise {@code false}
     */
    private boolean applyIncomingPublicKey(Contact contact, PublicKey senderPublicKey) {
        if (senderPublicKey == null) {
            return true;
        }

        if (contact.getPublicKey() == null) {
            contact.setPublicKey(senderPublicKey);
            contact.setKeyMismatch(false);
            persistContactSecurityIfAvailable(contact);
            Platform.runLater(() -> maybePromptToTrustContact(contact));
            return true;
        }

        if (contact.isPublicKeyVerified() && !SecurityManager.publicKeysEqual(contact.getPublicKey(), senderPublicKey)) {
            contact.setKeyMismatch(true);
            contact.setStatus(Contact.Status.AWAY);
            Platform.runLater(() -> showKeyMismatchWarning(contact));
            return false;
        }

        if (!contact.isPublicKeyVerified() && !SecurityManager.publicKeysEqual(contact.getPublicKey(), senderPublicKey)) {
            contact.setPublicKey(senderPublicKey);
        }

        contact.setKeyMismatch(false);
        persistContactSecurityIfAvailable(contact);
        Platform.runLater(() -> maybePromptToTrustContact(contact));
        return true;
    }

    /**
     * Attempts to resolve an incoming peer to a known contact.
     *
     * <p>Matching prefers exact key matches, then IP+port matches, and finally a
     * unique IP-only match for local development scenarios.</p>
     *
     * @param remoteIp remote peer IP address
     * @param senderPort remote peer listening port
     * @param senderPublicKey remote peer public key, if known
     * @return matching contact when one can be resolved unambiguously
     */
    private Optional<Contact> findContactForIncomingPeer(String remoteIp, int senderPort, PublicKey senderPublicKey) {
        if (contacts == null || contacts.isEmpty()) {
            return Optional.empty();
        }

        if (senderPublicKey != null) {
            Optional<Contact> keyMatch = contacts.stream()
                    .filter(contact -> contact.getPublicKey() != null && SecurityManager.publicKeysEqual(contact.getPublicKey(), senderPublicKey))
                    .findFirst();
            if (keyMatch.isPresent()) {
                return keyMatch;
            }
        }

        List<Contact> ipAndPortMatches = new ArrayList<>();
        for (Contact contact : contacts) {
            if (isSameIp(contact.getIpAddress(), remoteIp) && contact.getPort() == senderPort) {
                ipAndPortMatches.add(contact);
            }
        }
        if (ipAndPortMatches.size() == 1) {
            return Optional.of(ipAndPortMatches.get(0));
        }

        List<Contact> ipMatches = new ArrayList<>();
        for (Contact contact : contacts) {
            if (isSameIp(contact.getIpAddress(), remoteIp)) {
                ipMatches.add(contact);
            }
        }
        if (ipMatches.size() == 1) {
            return Optional.of(ipMatches.get(0));
        }

        return Optional.empty();
    }

    /**
     * Reloads the transferred-file list for the selected contact.
     *
     * @param contact contact whose transfer history should be displayed
     */
    private void refreshTransferredFilesView(Contact contact) {
        Platform.runLater(() -> {
            if (transferredFilesListView == null) {
                return;
            }

            if (contact == null) {
                transferredFilesListView.setItems(FXCollections.observableArrayList());
                return;
            }

            transferredFilesListView.setItems(FXCollections.observableArrayList(dbManager.loadFileTransfers(contact.getName())));
        });
    }

    /**
     * Attempts to open the transferred file, falling back to its containing folder.
     *
     * @param entry selected transfer-history entry
     */
    private void openTransferredFile(FileTransferEntry entry) {
        if (!Desktop.isDesktopSupported()) {
            appendSystemMessage("Opening files is not supported on this system.");
            return;
        }

        Desktop desktop = Desktop.getDesktop();
        File file = entry.getFile();
        File folder = entry.getParentDirectory();

        new Thread(() -> {
            try {
                if (file.exists()) {
                    desktop.open(file);
                    return;
                }

                if (folder != null && folder.exists()) {
                    desktop.open(folder);
                    Platform.runLater(() -> appendSystemMessage("File no longer exists. Opened containing folder instead."));
                    return;
                }

                Platform.runLater(() -> appendSystemMessage("Could not find the file or its containing folder."));
            } catch (IOException e) {
                Platform.runLater(() -> appendSystemMessage("Failed to open file entry: " + e.getMessage()));
            }
        }).start();
    }

    /**
     * Prompts the user to verify and trust an unverified contact key.
     *
     * @param contact contact whose fingerprint should be shown
     */
    private void maybePromptToTrustContact(Contact contact) {
        if (contact == null || contact.getPublicKey() == null || contact.isPublicKeyVerified() || contact.isKeyMismatch()) {
            return;
        }

        try {
            ButtonType trustKeyButton = new ButtonType("Trust this key");
            ButtonType notNowButton = new ButtonType("Not now", ButtonBar.ButtonData.CANCEL_CLOSE);
            Alert alert = new Alert(Alert.AlertType.CONFIRMATION, "", trustKeyButton, notNowButton);
            alert.setTitle("Trust Contact Key");
            alert.setHeaderText("Decide whether to trust " + contact.getName());
                alert.setContentText("""
                    Accepting this key means: from now on, this public key will be treated as the trusted identity of this contact.

                    Only accept it after you verify the fingerprint with the other person using a trusted side channel, for example:
                    - in person
                    - over a phone call
                    - through another trusted communicator

                    Do not verify it through this same unverified chat connection.

                    Fingerprint:
                    """ + SecurityManager.getPublicKeyFingerprint(contact.getPublicKey()) + """

                    If the fingerprint shown on both sides is exactly the same, you can trust this key.
                    """);

            Optional<ButtonType> result = alert.showAndWait();
            if (result.isPresent() && result.get() == trustKeyButton) {
                contact.setPublicKeyVerified(true);
                contact.setKeyMismatch(false);
                if (contact.getStatus() != Contact.Status.OFFLINE) {
                    contact.setStatus(Contact.Status.ONLINE);
                }
                persistContactSecurityIfAvailable(contact);
                updateChatViewForContact(currentChatPartner);
            }
        } catch (Exception e) {
            showSystemMessage("System: Failed to show key fingerprint for " + contact.getName() + ".");
        }
    }

    /**
     * Shows a warning dialog for a trusted contact whose key has changed.
     *
     * @param contact affected contact
     */
    private void showKeyMismatchWarning(Contact contact) {
        Alert alert = new Alert(Alert.AlertType.WARNING);
        alert.setTitle("Security Warning");
        alert.setHeaderText("Key mismatch detected for " + contact.getName());
        alert.setContentText("""
            This contact was trusted before, but their public key has changed.

            This can mean:
            - the other person reinstalled the app or changed device
            - you are connecting to the wrong peer
            - someone is trying to intercept the connection

            Messaging is blocked until you verify the new fingerprint through a trusted side channel.
            """);
        alert.showAndWait();
        showSystemMessage("System: Key mismatch detected for " + contact.getName() + ". Messaging is blocked.");
        updateChatViewForContact(currentChatPartner);
    }

    /**
     * Prompts the user to choose a local display name for an invited contact.
     *
     * @param remoteIp inviter IP address
     * @param senderPort inviter listening port
     * @return accepted contact name, or empty when the invitation is rejected/cancelled
     */
    private Optional<String> promptForInvitationContactName(String remoteIp, int senderPort) {
        TextInputDialog dialog = new TextInputDialog("Peer " + senderPort);
        dialog.setTitle("Incoming Invitation");
        dialog.setHeaderText("Invitation received from " + remoteIp + ":" + senderPort);
        dialog.setContentText("Save this contact as:");

        Button okButton = (Button) dialog.getDialogPane().lookupButton(ButtonType.OK);
        okButton.addEventFilter(ActionEvent.ACTION, event -> {
            String proposedName = dialog.getEditor().getText() == null ? "" : dialog.getEditor().getText().trim();
            if (proposedName.isEmpty()) {
                showValidationAlert("Contact name cannot be empty.");
                event.consume();
                return;
            }
            if (isContactNameTaken(proposedName)) {
                showValidationAlert("A contact with this name already exists.");
                event.consume();
            }
        });

        Optional<String> result = dialog.showAndWait();
        return result.map(String::trim).filter(name -> !name.isEmpty());
    }

    private void showValidationAlert(String error) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle("Validation Error");
        alert.setHeaderText("Please correct invalid fields");
        alert.setContentText(error);
        alert.showAndWait();
    }

    private String validateInvitationTarget(String host, String portStr) {
        if (host == null || host.trim().isEmpty()) {
            return "IP address or hostname cannot be empty.";
        }
        if (portStr == null || portStr.trim().isEmpty()) {
            return "Port cannot be empty.";
        }
        try {
            int port = Integer.parseInt(portStr.trim());
            if (port < 1 || port > 65535) {
                return "Port must be a number between 1 and 65535.";
            }
        } catch (NumberFormatException e) {
            return "Port must be a valid number.";
        }
        return null;
    }

    private String validateOutgoingInvitation(String contactName, String host, String portStr) {
        if (contactName == null || contactName.trim().isEmpty()) {
            return "Contact name cannot be empty.";
        }

        String addressValidation = validateInvitationTarget(host, portStr);
        if (addressValidation != null) {
            return addressValidation;
        }

        try {
            int port = Integer.parseInt(portStr.trim());
            if (findContactByAddress(host.trim(), port) != null) {
                return "A contact for this IP and port already exists.";
            }
        } catch (NumberFormatException e) {
            return "Port must be a valid number.";
        }

        if (isContactNameTaken(contactName.trim())) {
            return "A contact with this name already exists.";
        }

        return null;
    }

    private Contact findContactByAddress(String ip, int port) {
        if (contacts == null) {
            return null;
        }

        return contacts.stream()
                .filter(contact -> isSameIp(contact.getIpAddress(), ip) && contact.getPort() == port)
                .findFirst()
                .orElse(null);
    }

    private boolean isContactNameTaken(String name) {
        if (contacts == null) {
            return false;
        }

        return contacts.stream().anyMatch(contact -> contact.getName().equalsIgnoreCase(name));
    }

    private String buildUniqueContactName(String baseName) {
        String trimmedBase = (baseName == null || baseName.isBlank()) ? "Peer" : baseName.trim();
        if (!isContactNameTaken(trimmedBase)) {
            return trimmedBase;
        }

        int suffix = 2;
        while (isContactNameTaken(trimmedBase + " (" + suffix + ")")) {
            suffix++;
        }
        return trimmedBase + " (" + suffix + ")";
    }

    private String buildUniqueContactNameForDisplay(String baseName, String ip, int port) {
        Contact existingContact = findContactByAddress(ip, port);
        if (existingContact != null) {
            return existingContact.getName();
        }
        return buildUniqueContactName(baseName);
    }

    private String buildPeerKey(String ip, int port) {
        return (ip == null ? "" : ip.trim().toLowerCase()) + ":" + port;
    }

    private boolean saveContactIfAbsent(Contact contact) {
        if (contact == null) {
            return false;
        }

        Contact existingContact = findContactByAddress(contact.getIpAddress(), contact.getPort());
        if (existingContact != null) {
            return true;
        }

        if (isContactNameTaken(contact.getName())) {
            contact.setName(buildUniqueContactName(contact.getName()));
        }

        dbManager.saveContact(contact);
        contacts.add(contact);
        return true;
    }

    private void persistContactSecurityIfAvailable(Contact contact) {
        if (contact != null && contact.getPublicKey() != null) {
            dbManager.updateContactSecurity(contact);
        }
    }

    private void showSystemMessage(String message) {
        Platform.runLater(() -> appendSystemMessage(message.startsWith("System: ") ? message.substring(8) : message));
    }

    private void appendSystemMessage(String message) {
        if (systemMessagesListView == null) {
            return;
        }

        ObservableList<String> items = systemMessagesListView.getItems();
        if (items == null) {
            items = FXCollections.observableArrayList();
            systemMessagesListView.setItems(items);
        }

        items.add("[" + LocalDateTime.now().format(dtf) + "] " + message);
        if (items.size() > MAX_SYSTEM_MESSAGES) {
            items.remove(0, items.size() - MAX_SYSTEM_MESSAGES);
        }
        systemMessagesListView.scrollTo(items.size() - 1);
    }

    private void appendChatEntry(String sender, String message) {
        if (chatListView == null) {
            return;
        }

        ObservableList<ChatMessageEntry> items = chatListView.getItems();
        if (items == null) {
            items = FXCollections.observableArrayList();
            chatListView.setItems(items);
        }

        items.add(new ChatMessageEntry(LocalDateTime.now().format(dtf), sender, message));
        scrollChatToBottom();
    }

    private void clearVisibleChat() {
        if (chatListView != null) {
            chatListView.setItems(FXCollections.observableArrayList());
        }
    }

    private void scrollChatToBottom() {
        Platform.runLater(() -> {
            ObservableList<ChatMessageEntry> items = chatListView.getItems();
            if (items != null && !items.isEmpty()) {
                chatListView.scrollTo(items.size() - 1);
            }
        });
    }

    private String describeContactAvailability(Contact contact) {
        if (contact == null) {
            return "No contact selected.";
        }

        if (contact.getStatus() == Contact.Status.OFFLINE) {
            return contact.getName() + " is offline.";
        }

        if (contact.isKeyMismatch()) {
            return contact.getName() + " is reachable, but the trusted key no longer matches. Verify the new fingerprint before trusting again.";
        }

        return contact.getName() + " is reachable, but not yet trusted. Compare the fingerprint with the other person through a trusted side channel before accepting the key.";
    }

    private boolean isSameIp(String ip1, String ip2) {
        if (ip1 == null || ip2 == null) return false;
        if (ip1.equals(ip2)) return true;
        return isLocalhost(ip1) && isLocalhost(ip2);
    }

    private boolean isLocalhost(String ip) {
        return "127.0.0.1".equals(ip) || "localhost".equals(ip) || "0:0:0:0:0:0:0:1".equals(ip);
    }
}
