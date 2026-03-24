package p2p.chat;

public class ChatMessageEntry {
    private final String timestamp;
    private final String sender;
    private final String message;

    public ChatMessageEntry(String timestamp, String sender, String message) {
        this.timestamp = timestamp;
        this.sender = sender;
        this.message = message;
    }

    public String getTimestamp() {
        return timestamp;
    }

    public String getSender() {
        return sender;
    }

    public String getMessage() {
        return message;
    }

    public boolean isFromMe() {
        return "Me".equals(sender);
    }

    public boolean isSystemMessage() {
        return "System".equals(sender);
    }
}