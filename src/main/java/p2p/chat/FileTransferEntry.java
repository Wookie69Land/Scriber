package p2p.chat;

import java.io.File;

public class FileTransferEntry {
    private final String timestamp;
    private final String direction;
    private final String fileName;
    private final String filePath;

    public FileTransferEntry(String timestamp, String direction, String fileName, String filePath) {
        this.timestamp = timestamp;
        this.direction = direction;
        this.fileName = fileName;
        this.filePath = filePath;
    }

    public String getTimestamp() {
        return timestamp;
    }

    public String getDirection() {
        return direction;
    }

    public String getFileName() {
        return fileName;
    }

    public String getFilePath() {
        return filePath;
    }

    public File getFile() {
        return new File(filePath);
    }

    public File getParentDirectory() {
        File file = getFile();
        return file.getParentFile();
    }
}