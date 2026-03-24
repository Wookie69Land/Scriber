package p2p.chat;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * Represents a message exchanged between peers.
 * It can be a simple text message or a notification about a file transfer.
 */
public class Message implements Serializable {

    private static final long serialVersionUID = 5929357322234479998L;

    public enum MessageType {
        PUBLIC_KEY_REQUEST,
        PUBLIC_KEY_RESPONSE,
        INVITATION_REQUEST,
        INVITATION_RESPONSE,
        TEXT,
        FILE_INFO,
        ENCRYPTED_TEXT,
        ENCRYPTED_FILE
    }

    private final MessageType type;
    private final Object content;
    private final LocalDateTime timestamp;

    /**
     * Constructs a new Message.
     * @param type The type of the message (e.g., TEXT, FILE_INFO).
     * @param content The payload of the message. A String for TEXT, or a FileInfo object for FILE_INFO.
     */
    public Message(MessageType type, Object content) {
        this.type = type;
        this.content = content;
        this.timestamp = LocalDateTime.now();
    }

    public MessageType getType() {
        return type;
    }

    public Object getContent() {
        return content;
    }

    public LocalDateTime getTimestamp() {
        return timestamp;
    }

    @Override
    public String toString() {
        return "Message{" +
                "type=" + type +
                ", content=" + content +
                ", timestamp=" + timestamp +
                '}';
    }
}
