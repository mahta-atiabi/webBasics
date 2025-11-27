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
        System.out.println("ChatServer listening on port " + port + "...");

        try (ServerSocket serverSocket = new ServerSocket(port)) {
            while (true) {
                Socket clientSocket = serverSocket.accept();
                ClientHandler handler = new ClientHandler(clientSocket, this);
                handler.start();
            }
        } catch (IOException e) {
            e.printStackTrace();
        }
    }


    public synchronized boolean registerUser(String username, ClientHandler handler) {
        if (clients.containsKey(username)) return false;
        clients.put(username, handler);
        broadcast("SYSTEM", username + " has joined.");
        return true;
    }


    public synchronized void removeUser(String username) {
        if (username != null) {
            clients.remove(username);
            broadcast("SYSTEM", username + " has left.");
        }
    }


    public void broadcast(String user, String message) {
        String msg = "BROADCAST {\"username\":\"" + user + "\",\"message\":\"" + escape(message) + "\"}";
        for (ClientHandler ch : clients.values()) {
            ch.send(msg);
        }
    }

    private String escape(String s) {
        return s.replace("\"", "\\\"");
    }
}
