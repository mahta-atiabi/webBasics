package server;

import protocol.Json;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class ChatServer {

    private final Map<String, ClientHandler> clients = new ConcurrentHashMap<>();
    private final GameManager gameManager = new GameManager();

    private final FileTransferManager fileTransfers = new FileTransferManager();
    private final FileServer fileServer = new FileServer(this, fileTransfers);

    public static void main(String[] args) {
        new ChatServer().start(1337);
    }

    public void start(int port) {
        fileServer.start(14444);

        System.out.println("Server listening on port " + port + "...");

        try (ServerSocket serverSocket = new ServerSocket(port)) {
            while (true) {
                Socket socket = serverSocket.accept();
                ClientHandler handler = new ClientHandler(socket, this);
                handler.start();
            }
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    public GameManager gameManager() {
        return gameManager;
    }

    public FileTransferManager fileTransfers() {
        return fileTransfers;
    }

    public boolean registerUser(String username, ClientHandler handler) {
        ClientHandler existing = clients.putIfAbsent(username, handler);
        if (existing != null) {
            return false;
        }

        // Teacher protocol Level 2: notify others
        broadcastToOthers(message("JOINED", new Joined(username)), handler);
        return true;
    }

    public void removeUser(String username, ClientHandler handler) {
        if (username == null) return;

        boolean removed = clients.remove(username, handler);
        if (removed) {
            // Teacher protocol Level 2: notify others
            broadcastToOthers(message("LEFT", new Left(username)), handler);
        }
    }

    public void broadcastChat(String fromUser, String message, ClientHandler sender) {
        // Teacher protocol: sender does NOT receive BROADCAST
        broadcastToOthers(message("BROADCAST", new Broadcast(fromUser, message)), sender);
    }

    private void broadcastToOthers(String line, ClientHandler except) {
        for (ClientHandler handler : clients.values()) {
            if (handler != except) {
                handler.send(line);
            }
        }
    }

    // Legacy (your old format)
    public String getUserList() {
        return String.join(",", clients.keySet());
    }

    // New (used by USERS_RESP in ClientHandler)
    public List<String> getUsernames() {
        return clients.keySet().stream().sorted().toList();
    }

    public ClientHandler getClient(String username) {
        return clients.get(username);
    }

    private String message(String header, Object body) {
        try {
            return header + " " + Json.MAPPER.writeValueAsString(body);
        } catch (Exception e) {
            return "PARSE_ERROR";
        }
    }

    private record Joined(String username) { }
    private record Left(String username) { }
    private record Broadcast(String username, String message) { }
}
