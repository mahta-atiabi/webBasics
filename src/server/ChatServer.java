package server;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class ChatServer {

    private final Map<String, ClientHandler> clients = new ConcurrentHashMap<>();

    public static void main(String[] args) {
        new ChatServer().start(1337);
    }

    public void start(int port) {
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

    public  boolean registerUser(String username, ClientHandler handler) {
        if (clients.containsKey(username)) {
            return false;
        }
        clients.put(username, handler);

        String msg = "JOINED {\"username\":\"" + escape(username) + "\"}";
        broadcastToOthers(msg, handler);
        return true;
    }

    public  void removeUser(String username, ClientHandler handler) {
        if (username == null) {
            return;
        }
        boolean removed = clients.remove(username, handler);
        if (removed) {
            String msg = "LEFT {\"username\":\"" + escape(username) + "\"}";
            broadcastToOthers(msg, handler);
        }
    }

    public void broadcastChat(String fromUser, String message, ClientHandler sender) {
        String out = "BROADCAST {\"username\":\"" + escape(fromUser) +
                "\",\"message\":\"" + escape(message) + "\"}";
        broadcastToOthers(out, sender);
    }

    private void broadcastToOthers(String message, ClientHandler except) {
        for (ClientHandler handler : clients.values()) {
            if (handler != except) {
                handler.send(message);
            }
        }
    }
    public String getUserList() {
        return String.join(",", clients.keySet());
    }
    public ClientHandler getClient(String username) {
        return clients.get(username);
    }


    private String escape(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
