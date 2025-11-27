package server;

import java.io.*;
import java.net.Socket;

public class ClientHandler {

    private final Socket socket;
    private final ChatServer server;
    private final BufferedReader reader;
    private final PrintWriter writer;

    private String username;
    private boolean running = true;

    public ClientHandler(Socket socket, ChatServer server) throws IOException {
        this.socket = socket;
        this.server = server;

        reader = new BufferedReader(new InputStreamReader(socket.getInputStream()));
        writer = new PrintWriter(socket.getOutputStream(), true);
    }

    public void start() {

        send("WELCOME {\"version\":\"JavaServer-1.0\"}");


        new Thread(this::listen).start();

        new Thread(this::pingLoop).start();
    }

    private void listen() {
        try {
            String line;
            while ((line = reader.readLine()) != null && running) {
                handle(line);
            }
        } catch (IOException ignored) {}
        finally {
            disconnect();
        }
    }

    private void handle(String line) {

        if (line.startsWith("PONG")) {
            return;
        }

        if (line.startsWith("LOGON ")) {
            handleLogon(line.substring("LOGON ".length()));
            return;
        }

        if (line.startsWith("BROADCAST_REQ ")) {
            String json = line.substring("BROADCAST_REQ ".length());
            String msg = find(json, "message");
            server.broadcast(username, msg);
            return;
        }

        if (line.equals("LOGOFF")) {
            disconnect();
            return;
        }

        send("ERROR {\"message\":\"Unknown command\"}");
    }

    private void handleLogon(String json) {
        String name = find(json, "username");
        if (name == null || name.isBlank()) {
            send("ERROR {\"message\":\"Invalid username\"}");
            return;
        }

        boolean ok = server.registerUser(name, this);
        if (!ok) {
            send("ERROR {\"message\":\"Username already in use\"}");
            return;
        }

        this.username = name;
        send("LOGON_OK {\"username\":\"" + name + "\"}");
    }

    private void pingLoop() {
        try {
            while (running) {
                send("PING");
                Thread.sleep(8000);
            }
        } catch (InterruptedException ignored) {}
    }

    public void send(String line) {
        writer.println(line);
        writer.flush();
    }

    private void disconnect() {
        running = false;

        try { socket.close(); } catch (IOException ignored) {}

        if (username != null)
            server.removeUser(username);
    }

    private String find(String json, String key) {
        String lookup = "\"" + key + "\":\"";
        int i = json.indexOf(lookup);
        if (i == -1) return null;
        int start = i + lookup.length();
        int end = json.indexOf("\"", start);
        if (end == -1) return null;
        return json.substring(start, end);
    }
}
