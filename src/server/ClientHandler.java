package server;

import java.io.*;
import java.net.Socket;

public class ClientHandler {

    private final Socket socket;
    private final ChatServer server;
    private final BufferedReader reader;
    private final PrintWriter writer;


    private String username;
    private volatile boolean running = true;

     private volatile boolean expectingPong = false;
    private volatile boolean loggedIn = false;

    public ClientHandler(Socket socket, ChatServer server) throws IOException {
        this.socket = socket;
        this.server = server;
        this.reader = new BufferedReader(new InputStreamReader(socket.getInputStream()));
        this.writer = new PrintWriter(socket.getOutputStream(), true);
    }

    public void start() {
        send("HI {\"version\":\"1.7.0\"}");

        Thread listenThread = new Thread(this::listenLoop);
        listenThread.start();



        Thread pingThread = new Thread(this::pingLoop);
        pingThread.start();
    }

    private void listenLoop() {
        try {
            String line;
            while (running && (line = reader.readLine()) != null) {
                handleLine(line);
            }

        } catch (IOException e) {
        } finally {
            disconnect();
        }
    }

    private void handleLine(String line) {
        String command;
        String body = null;

        int spaceIndex = line.indexOf(' ');
        if (spaceIndex == -1) {
            command = line.trim();

        } else {
            command = line.substring(0, spaceIndex).trim();
            body = line.substring(spaceIndex + 1).trim();
        }

        switch (command) {
            case "LOGON":
                handleLogon(body);
                break;
            case "BROADCAST_REQ":
                handleBroadcastReq(body);
                break;
            case "USERS_REQ":
                handleUsersReq();
                break;
            case "PRIVATE_REQ":
                handlePrivateReq(body);
            case "PONG":
                handlePong();
                break;
            case "BYE":
                handleBye();
                break;
            default:

                send("UNKNOWN_COMMAND");
        }
    }

    private void handlePrivateReq(String body) {
        if (!loggedIn || username == null) {
            send("PRIVATE_RESP {\"status\":\"ERROR\",\"code\":6100}");
            return;
        }

        if (body == null || body.trim().isEmpty()) {
            send("PARSE_ERROR");
            return;
        }

        String toUser;
        String message;

        try {
            toUser = extractField(body, "to");
            message = extractField(body, "message");
        } catch (IllegalArgumentException e) {
            send("PARSE_ERROR");
            return;
        }

        if (toUser == null || toUser.isBlank() || message == null) {
            send("PRIVATE_RESP {\"status\":\"ERROR\",\"code\":6101}");
            return;
        }

        ClientHandler receiver = server.getClient(toUser);
        if (receiver == null) {
            // user does not exist
            send("PRIVATE_RESP {\"status\":\"ERROR\",\"code\":6102}");
            return;
        }

        receiver.send(
                "PRIVATE {\"from\":\"" + escape(username) +
                        "\",\"message\":\"" + escape(message) + "\"}"
        );

        send("PRIVATE_RESP {\"status\":\"OK\"}");
    }


    private void handleLogon(String body) {
        if (loggedIn) {
            send("LOGON_RESP {\"status\":\"ERROR\",\"code\":5002}");
            return;
        }

        if (body == null || body.trim().isEmpty()) {
            send("LOGON_RESP {\"status\":\"ERROR\",\"code\":5001}");
            return;
        }

        String uname;
        try {
            uname = extractField(body, "username");
        } catch (IllegalArgumentException e) {
            send("PARSE_ERROR");
            return;
        }

        if (uname == null || !uname.matches("[A-Za-z0-9_]{3,14}")) {
            send("LOGON_RESP {\"status\":\"ERROR\",\"code\":5001}");
            return;
        }

        boolean registered = server.registerUser(uname, this);
        if (!registered) {
            send("LOGON_RESP {\"status\":\"ERROR\",\"code\":5000}");
            return;
        }

        this.username = uname;
        this.loggedIn = true;
        send("LOGON_RESP {\"status\":\"OK\"}");
    }


    private void handleBroadcastReq(String body) {
        if (!loggedIn) {
            send("BROADCAST_RESP {\"status\":\"ERROR\",\"code\":6000}");
            return;
        }

        if (body == null || body.trim().isEmpty()) {
            send("PARSE_ERROR");
            return;
        }

        String msg;
        try {
            msg = extractField(body, "message");
        } catch (IllegalArgumentException e) {
            send("PARSE_ERROR");
            return;
        }

        server.broadcastChat(username, msg, this);
        send("BROADCAST_RESP {\"status\":\"OK\"}");
    }

    private void handleUsersReq() {

        String users = server.getUserList();
        send("USERS {\"users\":\"" + escape(users) + "\"}");
    }
    private String escape(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }



    private void handlePong() {
        if (expectingPong) {
            expectingPong = false;
            return;
        }


        if (!loggedIn) {
            send("PONG_ERROR {\"code\":8000}");
        }
    }


    private void handleBye() {
        send("BYE_RESP {\"status\":\"OK\"}");
        disconnect();
    }

    private void pingLoop() {
        try {
            while (running && !loggedIn) {
                Thread.sleep(50);
            }

            while (running) {
                if (!loggedIn) {
                    break;
                }

                Thread.sleep(10_000);

                if (!running || !loggedIn) {
                    break;
                }

                expectingPong = true;
                send("PING");

                long start = System.currentTimeMillis();
                while (running && loggedIn && expectingPong &&
                        System.currentTimeMillis() - start < 3000) {
                    Thread.sleep(50);
                }

                if (running && loggedIn && expectingPong) {
                    send("HANGUP {\"reason\":7000}");
                    disconnect();
                    break;
                }
            }
        } catch (InterruptedException ignored) {
        }
    }

    public void send(String line) {
        writer.println(line);
        writer.flush();
    }

    private void disconnect() {
        if (!running) {
            return;
        }
        running = false;
        loggedIn = false;
        expectingPong = false;

        try {
            socket.close();
        } catch (IOException ignored) {
        }

        if (username != null) {
            server.removeUser(username, this);
        }
    }



    private String extractField(String json, String key) {
        if (json == null) {
            throw new IllegalArgumentException("No JSON body");
        }

        json = json.trim();
        if (!json.startsWith("{") || !json.endsWith("}")) {
            throw new IllegalArgumentException("invalid JSON");
        }

        String inner = json.substring(1, json.length() - 1).trim();

        if (!inner.contains(":")) {
            throw new IllegalArgumentException("Invalid JSON");
        }

        String lookup = "\"" + key + "\":\"";
        int index = json.indexOf(lookup);
        if (index == -1) {
            return null;
        }

        int start = index + lookup.length();
        int end = json.indexOf("\"", start);
        if (end == -1) {
            throw new IllegalArgumentException("invalid JSON");
        }

        return json.substring(start, end);
    }

}
