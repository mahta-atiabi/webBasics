package server;

import protocol.Json;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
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
        // Start separate file socket server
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

        broadcastToOthers(message("JOINED", new Joined(username)), handler);
        return true;
    }

    public void removeUser(String username, ClientHandler handler) {
        if (username == null) {
            return;
        }

        boolean removed = clients.remove(username, handler);
        if (removed) {
            broadcastToOthers(message("LEFT", new Left(username)), handler);
        }
    }

    public void broadcastChat(String fromUser, String message, ClientHandler sender) {
        broadcastToOthers(message("BROADCAST", new Broadcast(fromUser, message)), sender);
    }

    private void broadcastToOthers(String line, ClientHandler except) {
        for (ClientHandler handler : clients.values()) {
            if (handler != except) {
                handler.send(line);
            }
        }
    }

    public String getUserList() {
        return String.join(",", clients.keySet());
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
