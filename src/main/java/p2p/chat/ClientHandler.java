package p2p.chat;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.PublicKey;

import javax.crypto.SecretKey;

/**
 * Handles communication with a single connected peer.
 * This runs in its own thread.
 *
 * <p>The handler reads exactly one top-level {@link Message} from the socket,
 * dispatches it by type, decrypts encrypted payloads with the local private key,
 * and forwards the resulting events to the JavaFX controller.</p>
 */
public class ClientHandler implements Runnable {

    private final Socket clientSocket;
    private final ChatViewController controller;
    private final KeyPair localKeyPair;

    /**
     * Creates a handler for one accepted peer socket.
     *
     * @param socket connected peer socket
     * @param controller UI controller that receives decrypted events
     * @param localKeyPair local peer RSA key pair used to decrypt hybrid payloads
     */
    public ClientHandler(Socket socket, ChatViewController controller, KeyPair localKeyPair) {
        this.clientSocket = socket;
        this.controller = controller;
        this.localKeyPair = localKeyPair;
    }

    /**
     * Processes the incoming message and closes the socket when finished.
     */
    @Override
    public void run() {
        // The ObjectInputStream should be the only stream used for reading.
        // It's created once and used for all object and data reading.
        try (ObjectInputStream ois = new ObjectInputStream(clientSocket.getInputStream())) {
            String remoteIp = clientSocket.getInetAddress().getHostAddress();
            
            Object receivedObject = ois.readObject();
            if (receivedObject instanceof Message message) {
                switch (message.getType()) {
                    case TEXT -> {
                        String textContent = message.getContent().toString();
                        if (controller != null) {
                            controller.processIncomingMessage(remoteIp, textContent, null);
                        }
                    }
                    case FILE_INFO -> {
                        if (message.getContent() instanceof FileInfo fileInfo) {
                            // The logic from receiveFile is now integrated here.
                            // It uses the same ObjectInputStream 'ois' to read file data,
                            // which is the correct way to handle this mixed-data stream.
                            String fileName = fileInfo.getFileName();
                            String status = "System: Receiving file '" + fileName + "'...";
                            if (controller != null) {
                                controller.processIncomingMessage("System", status);
                            }

                            File dir = AppPaths.getReceivedFilesDirectory().toFile();
                            if (!dir.exists()) dir.mkdirs();

                            Path filePath = AppPaths.getReceivedFilesDirectory().resolve(fileName);
                            try (FileOutputStream fos = new FileOutputStream(filePath.toFile())) {
                                byte[] buffer = new byte[8192];
                                long bytesRemaining = fileInfo.getFileSize();
                                int bytesRead;

                                while (bytesRemaining > 0 && (bytesRead = ois.read(buffer, 0, (int) Math.min(buffer.length, bytesRemaining))) != -1) {
                                    fos.write(buffer, 0, bytesRead);
                                    bytesRemaining -= bytesRead;
                                }
                                fos.flush();
                                
                                status = "System: File '" + fileName + "' received successfully.";
                                if (controller != null) {
                                    controller.processIncomingMessage("System", status);
                                }
                            } catch (IOException e) {
                                status = "System: Failed to receive file '" + fileName + "'.";
                                System.err.println(status + " Error: " + e.getMessage());
                                if (controller != null) {
                                    controller.processIncomingMessage("System", status);
                                }
                            }
                        } else {
                            System.err.println("Error: FILE_INFO message has invalid content.");
                        }
                    }
                    case PUBLIC_KEY_REQUEST -> {
                        try (ObjectOutputStream oos = new ObjectOutputStream(clientSocket.getOutputStream())) {
                            Message response = new Message(
                                    Message.MessageType.PUBLIC_KEY_RESPONSE,
                                    SecurityManager.encodePublicKey(localKeyPair.getPublic())
                            );
                            oos.writeObject(response);
                            oos.flush();
                        }
                    }
                    case INVITATION_REQUEST ->
                        handleInvitationRequest(remoteIp, message);
                    case INVITATION_RESPONSE ->
                        handleInvitationResponse(remoteIp, message);
                    case ENCRYPTED_TEXT ->
                        handleEncryptedText(remoteIp, message);
                    case ENCRYPTED_FILE ->
                        handleEncryptedFile(remoteIp, message);
                    case PUBLIC_KEY_RESPONSE -> {
                    }
                }
            } else {
                System.err.println("Received unknown object type.");
            }

        } catch (IOException | ClassNotFoundException e) {
            // This is a common exception when the client closes the connection abruptly.
        } finally {
            try {
                if (clientSocket != null && !clientSocket.isClosed()) {
                    clientSocket.close();
                }
            } catch (IOException e) {
                // Ignore, as we are already in a final cleanup phase.
            }
        }
    }

    /**
     * Forwards an invitation request to the controller.
     *
     * @param remoteIp remote peer IP address
     * @param message message expected to contain an {@link InvitationPayload}
     */
    private void handleInvitationRequest(String remoteIp, Message message) {
        if (!(message.getContent() instanceof InvitationPayload payload)) {
            System.err.println("Error: INVITATION_REQUEST message has invalid content.");
            return;
        }

        if (controller != null) {
            controller.processIncomingInvitation(remoteIp, payload.getSenderPort());
        }
    }

    /**
     * Forwards an invitation response to the controller.
     *
     * @param remoteIp remote peer IP address
     * @param message message expected to contain an {@link InvitationResponsePayload}
     */
    private void handleInvitationResponse(String remoteIp, Message message) {
        if (!(message.getContent() instanceof InvitationResponsePayload payload)) {
            System.err.println("Error: INVITATION_RESPONSE message has invalid content.");
            return;
        }

        if (controller != null) {
            controller.processIncomingInvitationResponse(remoteIp, payload);
        }
    }

    /**
     * Decrypts an incoming encrypted text payload and forwards it to the controller.
     *
     * @param remoteIp remote peer IP address
     * @param message message expected to contain an {@link EncryptedPayload}
     */
    private void handleEncryptedText(String remoteIp, Message message) {
        if (!(message.getContent() instanceof EncryptedPayload payload)) {
            System.err.println("Error: ENCRYPTED_TEXT message has invalid content.");
            return;
        }

        try {
            SecretKey aesKey = SecurityManager.decodeAesKey(
                    SecurityManager.decryptWithRsa(payload.getEncryptedAesKey(), localKeyPair.getPrivate())
            );
            String textContent = new String(SecurityManager.decryptWithAes(payload.getEncryptedData(), aesKey), StandardCharsets.UTF_8);
            PublicKey senderPublicKey = SecurityManager.decodePublicKey(payload.getSenderPublicKey());
            if (controller != null) {
                controller.processIncomingMessage(remoteIp, textContent, senderPublicKey, payload.getSenderPort());
            }
        } catch (Exception e) {
            System.err.println("Failed to decrypt text message from " + remoteIp + ": " + e.getMessage());
        }
    }

    /**
     * Decrypts an incoming encrypted file, stores it locally, and reports the
     * transfer back to the controller.
     *
     * @param remoteIp remote peer IP address
     * @param message message expected to contain an {@link EncryptedPayload}
     */
    private void handleEncryptedFile(String remoteIp, Message message) {
        if (!(message.getContent() instanceof EncryptedPayload payload)) {
            System.err.println("Error: ENCRYPTED_FILE message has invalid content.");
            return;
        }

        try {
            SecretKey aesKey = SecurityManager.decodeAesKey(
                    SecurityManager.decryptWithRsa(payload.getEncryptedAesKey(), localKeyPair.getPrivate())
            );
            byte[] decryptedFile = SecurityManager.decryptWithAes(payload.getEncryptedData(), aesKey);
            PublicKey senderPublicKey = SecurityManager.decodePublicKey(payload.getSenderPublicKey());
            File dir = AppPaths.getReceivedFilesDirectory().toFile();
            if (!dir.exists()) {
                dir.mkdirs();
            }

            String fileName = payload.getFileName();
            File outputFile = new File(dir, fileName);
            try (FileOutputStream fos = new FileOutputStream(outputFile)) {
                fos.write(decryptedFile);
                fos.flush();
            }

            if (controller != null) {
                controller.processIncomingFile(remoteIp, fileName, outputFile.getAbsolutePath(), senderPublicKey, payload.getSenderPort());
            }
        } catch (Exception e) {
            System.err.println("Failed to decrypt file from " + remoteIp + ": " + e.getMessage());
            if (controller != null) {
                controller.processIncomingMessage("System", "System: Failed to decrypt an incoming file.");
            }
        }
    }


}
