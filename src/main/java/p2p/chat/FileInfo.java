package p2p.chat;

import java.io.Serializable;

/**
 * A simple data object to hold information about a file being transferred.
 * This object is sent inside a Message before the actual file stream starts.
 */
public class FileInfo implements Serializable {
    
    private static final long serialVersionUID = 8111910242337983084L;
    
    private final String fileName;
    private final long fileSize;

    /**
     * Constructs a FileInfo object.
     * @param fileName The name of the file.
     * @param fileSize The size of the file in bytes.
     */
    public FileInfo(String fileName, long fileSize) {
        this.fileName = fileName;
        this.fileSize = fileSize;
    }

    public String getFileName() {
        return fileName;
    }

    public long getFileSize() {
        return fileSize;
    }

    @Override
    public String toString() {
        // A user-friendly representation, e.g., "File: document.pdf (1.23 MB)"
        return String.format("File: %s (%.2f MB)", fileName, fileSize / (1024.0 * 1024.0));
    }
}
