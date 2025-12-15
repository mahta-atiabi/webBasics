package client;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.PrintWriter;
import java.net.Socket;

public class User {

    private final Socket socket;
    private final BufferedReader reader;
    private final PrintWriter writer;

    public User(String username) throws IOException {

        this.socket = new Socket("127.0.0.1", 1337);

        InputStream is = socket.getInputStream();
        OutputStream os = socket.getOutputStream();

        this.reader = new BufferedReader(new InputStreamReader(is));
        this.writer = new PrintWriter(os, true);


        readWelcome();


        logOn(username);


        startListener();
    }

    private void readWelcome() throws IOException {
        String line = reader.readLine();
        if (line != null) {
            System.out.println("Server: " + line);
        }
    }

    private void logOn(String username) {
        sendRaw("LOGON {\"username\":\"" + username + "\"}");
    }

    public void logout() {

        sendRaw("LOGOFF");
    }

    public void sendMessage(String message) {
        sendRaw("BROADCAST_REQ {\"message\":\"" + escape(message) + "\"}");
    }

    public void sendPrivate(String to, String message) {
        sendRaw("PRIVATE_REQ {\"to\":\"" + escape(to) +
                "\",\"message\":\"" + escape(message) + "\"}");
    }


    private void sendRaw(String line) {
        writer.println(line);
        writer.flush();
    }

    private void startListener() {
        Thread listenerThread = new Thread(() -> {
            try {
                String line;
                while ((line = reader.readLine()) != null) {
                    handleServerLine(line);
                }
            } catch (IOException e) {
                System.out.println("Connection closed: " + e.getMessage());
            }
        });

        listenerThread.setDaemon(true);
        listenerThread.start();
    }

    private void handleServerLine(String line) {
        if (line.startsWith("PING")) {

            sendRaw("PONG");

        } else if (line.startsWith("BROADCAST ")) {
            String json = line.substring("BROADCAST ".length());
            String user = find(json, "username");
            String message = find(json, "message");
            System.out.println(user + ": " + message);

        } else if (line.startsWith("PRIVATE ")) {
            String json = line.substring("PRIVATE ".length());
            String from = find(json, "from");
            String message = find(json, "message");
            System.out.println("[PM] " + from + ": " + message);

        } else if (line.startsWith("PRIVATE_RESP ")) {
            String json = line.substring("PRIVATE_RESP ".length());
            String status = find(json, "status");
            if ("OK".equals(status)) {
                System.out.println("[PM] delivered.");
            } else {
                String code = find(json, "code");
                System.out.println("[PM] failed, error code: " + code);
            }

        } else if (line.startsWith("USERS ")) {
            String json = line.substring("USERS ".length());
            String users = find(json, "users");
            if (users == null || users.isBlank()) {
                System.out.println("Connected users: (none)");
            } else {
                System.out.println("Connected users: " + users);
            }

        } else if (line.startsWith("ERROR ")) {
            String json = line.substring("ERROR ".length());
            String errorMessage = find(json, "message");
            System.out.println("ERROR from server: " + errorMessage);

        } else {
            System.out.println("Server: " + line);
        }
    }



    private String find(String text, String keyword) {
        String lookUp = "\"" + keyword + "\":\"";
        int beginning = text.indexOf(lookUp);
        if (beginning == -1) {
            return "";
        }
        beginning += lookUp.length();
        int end = text.indexOf("\"", beginning);
        if (end == -1) {
            return "";
        }
        return text.substring(beginning, end);
    }


    private String escape(String message) {
        return message
                .replace("\\", "\\\\")
                .replace("\"", "\\\"");
    }
    public void requestUserList() {
        sendRaw("USERS_REQ");
    }


    public void close() throws IOException {
        socket.close();
    }
}
