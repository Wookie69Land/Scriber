package p2p.chat;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.security.KeyPair;

/**
 * A P2P server that listens for incoming connections from other peers.
 * It runs in a background thread to avoid blocking the main application.
 */
public class P2PServer implements Runnable {

    private final int port;
    private volatile boolean running = true;
    private ServerSocket serverSocket;
    private ChatViewController controller;
    private final KeyPair keyPair;

    /**
     * Constructs a server that will listen on the specified port.
        *
        * @param port The port number to listen on.
        * @param keyPair the local peer key pair used by connection handlers
     */
    public P2PServer(int port, KeyPair keyPair) {
        this.port = port;
        this.keyPair = keyPair;
    }

    /**
     * Sets the controller to be used for UI updates from the server.
     * @param controller The ChatViewController instance.
     */
    public void setController(ChatViewController controller) {
        this.controller = controller;
    }

    /**
     * Starts accepting inbound peer connections until the server is stopped.
     */
    @Override
    public void run() {
        try {
            serverSocket = new ServerSocket(port);

            while (running) {
                try {
                    Socket clientSocket = serverSocket.accept();

                    // Handle each client in a new thread, passing the controller
                    new Thread(new ClientHandler(clientSocket, controller, keyPair)).start();
                } catch (IOException e) {
                    if (running) {
                        System.err.println("Error accepting client connection: " + e.getMessage());
                    }
                }
            }
        } catch (IOException e) {
            // This exception (e.g., "Socket closed") is expected when stop() is called.
            if(running) {
                System.err.println("Could not start server on port " + port + ": " + e.getMessage());
            }
        }
    }

    /**
     * Stops the server from accepting new connections.
     */
    public void stop() {
        running = false;
        try {
            if (serverSocket != null && !serverSocket.isClosed()) {
                serverSocket.close();
            }
        } catch (IOException e) {
            System.err.println("Error while closing server socket: " + e.getMessage());
        }
    }
}
