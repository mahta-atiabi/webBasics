package client;

import com.fasterxml.jackson.databind.JsonNode;
import protocol.Json;

import java.io.*;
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
        sendRaw("LOGON {\"username\":\"" + escape(username) + "\"}");
    }

    public void logout() {
        sendRaw("BYE");
    }

    public void sendMessage(String message) {
        sendRaw("BROADCAST_REQ {\"message\":\"" + escape(message) + "\"}");
    }

    public void sendPrivate(String to, String message) {
        sendRaw("PRIVATE_REQ {\"to\":\"" + escape(to) +
                "\",\"message\":\"" + escape(message) + "\"}");
    }

    // ---- game methods ----

    public void startGame(String opponent) {
        sendRaw("GAME_START_REQ {\"opponent\":\"" + escape(opponent) + "\"}");
    }

    public void sendGameGuess(String choice) {
        sendRaw("GAME_GUESS_REQ {\"choice\":\"" + escape(choice.toUpperCase()) + "\"}");
    }

    // ----------------------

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

        } else if (line.startsWith("GAME_START_RESP ")) {
            String json = line.substring("GAME_START_RESP ".length());
            String status = find(json, "status");
            if ("OK".equals(status)) {
                System.out.println("[GAME] Game start request accepted.");
            } else {
                String code = find(json, "code");
                String msg = find(json, "message");
                System.out.println("[GAME] Could not start game (code " + code + "): " + msg);
            }

        } else if (line.startsWith("GAME_STARTED ")) {
            String json = line.substring("GAME_STARTED ".length());
            String opponent = find(json, "opponent");
            System.out.println("[GAME] Heads or tails game started with: " + opponent);

        } else if (line.startsWith("GAME_GUESS_RESP ")) {
            String json = line.substring("GAME_GUESS_RESP ".length());
            String status = find(json, "status");
            if ("OK".equals(status)) {
                System.out.println("[GAME] Guess accepted.");
            } else {
                String code = find(json, "code");
                String msg = find(json, "message");
                System.out.println("[GAME] Guess error (" + code + "): " + msg);
            }

        } else if (line.startsWith("GAME_UPDATE ")) {
            String json = line.substring("GAME_UPDATE ".length());
            handleGameUpdateJson(json);

        } else if (line.startsWith("ERROR ")) {
            String json = line.substring("ERROR ".length());
            String errorMessage = find(json, "message");
            System.out.println("ERROR from server: " + errorMessage);

        } else {
            System.out.println("Server: " + line);
        }
    }

    // Use Jackson on the client to parse the game result nicely
    private void handleGameUpdateJson(String json) {
        try {
            JsonNode node = Json.MAPPER.readTree(json);
            String type = node.path("type").asText();

            switch (type) {
                case "WAITING" -> System.out.println("[GAME] Waiting for opponent guess...");
                case "RETRY" -> System.out.println("[GAME] Both chose the same side. Please guess again.");
                case "ROUND" -> {
                    String coin = node.path("coin").asText();
                    String pointTo = node.path("pointTo").asText(null);
                    int scoreA = node.path("scoreA").asInt();
                    int scoreB = node.path("scoreB").asInt();
                    System.out.println("[GAME] Coin: " + coin +
                            ", point to: " + (pointTo == null ? "none" : pointTo) +
                            ", score: " + scoreA + " - " + scoreB);
                }
                case "OVER" -> {
                    String winner = node.path("winner").asText();
                    int scoreA = node.path("scoreA").asInt();
                    int scoreB = node.path("scoreB").asInt();
                    System.out.println("[GAME] Game over! Winner: " + winner +
                            " (" + scoreA + " - " + scoreB + ")");
                }
                case "ERROR" -> {
                    int code = node.path("code").asInt();
                    String msg = node.path("message").asText();
                    System.out.println("[GAME] Error " + code + ": " + msg);
                }
                default -> System.out.println("[GAME] Unknown update: " + json);
            }
        } catch (Exception e) {
            System.out.println("[GAME] Invalid update JSON: " + json);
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
