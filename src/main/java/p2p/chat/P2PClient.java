package p2p.chat;

import java.io.File;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.KeyPair;
import java.security.PublicKey;

import javax.crypto.SecretKey;

/**
 * Handles the client-side of P2P communication.
 * Connects to a peer's server to send messages or files.
 */
public class P2PClient {

    /**
     * Connects to a peer and sends a single text message.
     * The connection is closed immediately after the message is sent.
     *
      * @param contact      The peer that should receive the message.
      * @param text         The text content to send.
      * @param localKeyPair The sender key pair used to identify and encrypt for the session.
      * @param localPort    The sender's listening port advertised to the receiver.
     * @return true if the message was sent successfully, false otherwise.
     */
    public static boolean sendText(Contact contact, String text, KeyPair localKeyPair, int localPort) {
        try {
            PublicKey remotePublicKey = ensureRemotePublicKey(contact);
            SecretKey aesKey = SecurityManager.generateAesKey();
            byte[] encryptedAesKey = SecurityManager.encryptWithRsa(aesKey.getEncoded(), remotePublicKey);
            byte[] encryptedText = SecurityManager.encryptWithAes(text.getBytes(StandardCharsets.UTF_8), aesKey);
            EncryptedPayload payload = new EncryptedPayload(
                    SecurityManager.encodePublicKey(localKeyPair.getPublic()),
                    encryptedAesKey,
                    encryptedText,
                        null,
                        localPort
            );

            return sendMessage(contact.getIpAddress(), contact.getPort(), new Message(Message.MessageType.ENCRYPTED_TEXT, payload));
        } catch (Exception e) {
            System.err.println("Failed to send encrypted text message to " + contact.getIpAddress() + ":" + contact.getPort() + ". Error: " + e.getMessage());
            return false;
        }
    }

    /**
     * Connects to a peer and sends a file.
     * It first sends a message with file info, then sends the raw file data.
     *
      * @param contact      The peer that should receive the file.
      * @param filePath     The path to the file to send.
      * @param localKeyPair The sender key pair used to identify and encrypt for the session.
      * @param localPort    The sender's listening port advertised to the receiver.
     * @return true if the file was sent successfully, false otherwise.
     */
    public static boolean sendFile(Contact contact, String filePath, KeyPair localKeyPair, int localPort) {
        File file = new File(filePath);
        if (!file.exists() || file.isDirectory()) {
            System.err.println("File does not exist or is a directory: " + filePath);
            return false;
        }

        try {
            PublicKey remotePublicKey = ensureRemotePublicKey(contact);
            SecretKey aesKey = SecurityManager.generateAesKey();
            byte[] encryptedAesKey = SecurityManager.encryptWithRsa(aesKey.getEncoded(), remotePublicKey);
            byte[] encryptedFile = SecurityManager.encryptWithAes(Files.readAllBytes(file.toPath()), aesKey);
            EncryptedPayload payload = new EncryptedPayload(
                    SecurityManager.encodePublicKey(localKeyPair.getPublic()),
                    encryptedAesKey,
                    encryptedFile,
                        file.getName(),
                        localPort
            );

            return sendMessage(contact.getIpAddress(), contact.getPort(), new Message(Message.MessageType.ENCRYPTED_FILE, payload));
        } catch (Exception e) {
            System.err.println("Failed to send encrypted file to " + contact.getIpAddress() + ":" + contact.getPort() + ". Error: " + e.getMessage());
            return false;
        }
    }

    /**
     * Requests the remote peer's public key over the control channel.
     *
     * @param host the remote host
     * @param port the remote port
     * @return the decoded public key returned by the peer
     * @throws Exception if the request fails or the peer returns invalid data
     */
    public static PublicKey fetchPublicKey(String host, int port) throws Exception {
        try (Socket socket = new Socket(host, port);
             ObjectOutputStream out = new ObjectOutputStream(socket.getOutputStream())) {
            out.writeObject(new Message(Message.MessageType.PUBLIC_KEY_REQUEST, null));
            out.flush();

            try (ObjectInputStream in = new ObjectInputStream(socket.getInputStream())) {
                Object responseObject = in.readObject();
                if (!(responseObject instanceof Message)) {
                    throw new IllegalStateException("Peer returned an invalid public key response.");
                }

                Message response = (Message) responseObject;
                if (response.getType() != Message.MessageType.PUBLIC_KEY_RESPONSE || !(response.getContent() instanceof byte[])) {
                    throw new IllegalStateException("Peer did not provide a public key.");
                }

                return SecurityManager.decodePublicKey((byte[]) response.getContent());
            }
        }
    }

    /**
     * Sends a contact invitation to another peer instance.
     *
     * @param host the remote host
     * @param port the remote port
     * @param localPort the sender's listening port so the receiver can add it as a contact
     * @return true if the invitation was sent successfully, otherwise false
     */
    public static boolean sendInvitation(String host, int port, int localPort) {
        try {
            return sendMessage(host, port, new Message(Message.MessageType.INVITATION_REQUEST, new InvitationPayload(localPort)));
        } catch (Exception e) {
            System.err.println("Failed to send invitation to " + host + ":" + port + ". Error: " + e.getMessage());
            return false;
        }
    }

    /**
     * Sends an acceptance or rejection response to an invitation sender.
     *
     * @param host the original sender host
     * @param port the original sender port
     * @param accepted whether the invitation was accepted
     * @param responderName the chosen display name for the accepting peer
     * @param responderPort the responder's listening port
     * @return true if the response was sent successfully, otherwise false
     */
    public static boolean sendInvitationResponse(String host, int port, boolean accepted, String responderName, int responderPort) {
        try {
            InvitationResponsePayload payload = new InvitationResponsePayload(accepted, responderName, responderPort);
            return sendMessage(host, port, new Message(Message.MessageType.INVITATION_RESPONSE, payload));
        } catch (Exception e) {
            System.err.println("Failed to send invitation response to " + host + ":" + port + ". Error: " + e.getMessage());
            return false;
        }
    }

    /**
     * Sends a single serialized protocol message to the target peer.
     *
     * @param host the remote host
     * @param port the remote port
     * @param message the message to send
     * @return true when the message was written successfully
     * @throws Exception if the socket or write fails
     */
    private static boolean sendMessage(String host, int port, Message message) throws Exception {
        try (Socket socket = new Socket(host, port);
             ObjectOutputStream out = new ObjectOutputStream(socket.getOutputStream())) {
            out.writeObject(message);
            out.flush();
            return true;
        }
    }

    /**
     * Retrieves and validates the public key currently presented by a contact.
     *
     * <p>If the contact has never been seen before, the discovered key is stored.
     * If the contact was previously verified and the key changes, a security
     * exception is raised to block messaging.</p>
     *
     * @param contact the contact being contacted
     * @return the public key currently presented by that contact
     * @throws Exception if the key cannot be fetched or trusted
     */
    private static PublicKey ensureRemotePublicKey(Contact contact) throws Exception {
        PublicKey publicKey = fetchPublicKey(contact.getIpAddress(), contact.getPort());

        if (contact.getPublicKey() == null) {
            contact.setPublicKey(publicKey);
            contact.setKeyMismatch(false);
            return publicKey;
        }

        if (contact.isPublicKeyVerified() && !SecurityManager.publicKeysEqual(contact.getPublicKey(), publicKey)) {
            contact.setKeyMismatch(true);
            throw new SecurityException("Remote key does not match the verified fingerprint for this contact.");
        }

        if (!contact.isPublicKeyVerified() && !SecurityManager.publicKeysEqual(contact.getPublicKey(), publicKey)) {
            contact.setPublicKey(publicKey);
        }

        contact.setPublicKey(publicKey);
        contact.setKeyMismatch(false);
        return publicKey;
    }
}
