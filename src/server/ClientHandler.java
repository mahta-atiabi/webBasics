package server;

import com.fasterxml.jackson.core.JsonProcessingException;
import protocol.Json;

import java.io.*;
import java.net.Socket;
import java.util.List;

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
        sendMessage("HI", new Hi("1.7.0"));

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
        } catch (IOException ignored) {
        } finally {
            disconnect();
        }
    }

    private void handleLine(String line) {
        String command;
        String body;

        int spaceIndex = line.indexOf(' ');
        if (spaceIndex == -1) {
            command = line.trim();
            body = null;
        } else {
            command = line.substring(0, spaceIndex).trim();
            body = line.substring(spaceIndex + 1).trim();
        }

        switch (command) {
            case "LOGON" -> handleLogon(body);
            case "BROADCAST_REQ" -> handleBroadcastReq(body);
            case "USERS_REQ" -> handleUsersReq();
            case "PRIVATE_REQ" -> handlePrivateReq(body);
            case "GAME_START_REQ" -> handleGameStart(body);
            case "GAME_GUESS_REQ" -> handleGameGuess(body);

            case "FILE_OFFER_REQ" -> handleFileOfferReq(body);
            case "FILE_ACCEPT_REQ" -> handleFileAcceptReq(body);
            case "FILE_REJECT_REQ" -> handleFileRejectReq(body);

            case "PONG" -> handlePong();
            case "BYE" -> handleBye();

            default -> send("UNKNOWN_COMMAND");
        }
    }

    private void handleLogon(String body) {
        if (loggedIn) {
            sendMessage("LOGON_RESP", LogonResp.error(5002));
            return;
        }

        if (body == null || body.isBlank()) {
            sendMessage("LOGON_RESP", LogonResp.error(5001));
            return;
        }

        final Logon logon;
        try {
            logon = Json.MAPPER.readValue(body, Logon.class);
        } catch (JsonProcessingException e) {
            send("PARSE_ERROR");
            return;
        }

        String uname = logon.username();
        if (uname == null || !uname.matches("[A-Za-z0-9_]{3,14}")) {
            sendMessage("LOGON_RESP", LogonResp.error(5001));
            return;
        }

        boolean registered = server.registerUser(uname, this);
        if (!registered) {
            sendMessage("LOGON_RESP", LogonResp.error(5000));
            return;
        }

        this.username = uname;
        this.loggedIn = true;

        sendMessage("LOGON_RESP", LogonResp.ok());
    }

    private void handleBroadcastReq(String body) {
        if (!loggedIn) {
            sendMessage("BROADCAST_RESP", BroadcastResp.error(6000));
            return;
        }

        if (body == null || body.isBlank()) {
            send("PARSE_ERROR");
            return;
        }

        final BroadcastReq req;
        try {
            req = Json.MAPPER.readValue(body, BroadcastReq.class);
        } catch (JsonProcessingException e) {
            send("PARSE_ERROR");
            return;
        }

        if (req.message() == null) {
            send("PARSE_ERROR");
            return;
        }

        server.broadcastChat(username, req.message(), this);
        sendMessage("BROADCAST_RESP", BroadcastResp.ok());
    }

    private void handleUsersReq() {
        if (!loggedIn) {
            sendMessage("USERS_RESP", UsersResp.error(6000));
            return;
        }

        List<String> users = server.getUsernames();
        sendMessage("USERS_RESP", UsersResp.ok(users));
    }

    private void handlePrivateReq(String body) {
        if (!loggedIn || username == null) {
            sendMessage("PRIVATE_RESP", PrivateResp.error(6000));
            return;
        }

        if (body == null || body.isBlank()) {
            send("PARSE_ERROR");
            return;
        }

        final PrivateReq req;
        try {
            req = Json.MAPPER.readValue(body, PrivateReq.class);
        } catch (JsonProcessingException e) {
            send("PARSE_ERROR");
            return;
        }

        if (req.to() == null || req.to().isBlank() || req.message() == null) {
            sendMessage("PRIVATE_RESP", PrivateResp.error(6101));
            return;
        }

        ClientHandler receiver = server.getClient(req.to());
        if (receiver == null) {
            sendMessage("PRIVATE_RESP", PrivateResp.error(6102));
            return;
        }

        receiver.sendMessage("PRIVATE", new PrivateMsg(username, req.message()));
        sendMessage("PRIVATE_RESP", PrivateResp.ok());
    }

    private void handleGameStart(String body) {
        if (!loggedIn) {
            sendMessage("GAME_START_RESP", GameStartResp.error(6200, "Not logged in"));
            return;
        }

        if (body == null || body.isBlank()) {
            send("PARSE_ERROR");
            return;
        }

        final GameStartReq req;
        try {
            req = Json.MAPPER.readValue(body, GameStartReq.class);
        } catch (JsonProcessingException e) {
            send("PARSE_ERROR");
            return;
        }

        String opponentName = req.opponent();
        if (opponentName == null || opponentName.isBlank()) {
            sendMessage("GAME_START_RESP", GameStartResp.error(6201, "Invalid opponent"));
            return;
        }

        if (opponentName.equals(username)) {
            sendMessage("GAME_START_RESP", GameStartResp.error(6202, "You cannot play against yourself"));
            return;
        }

        ClientHandler opponentHandler = server.getClient(opponentName);
        if (opponentHandler == null) {
            sendMessage("GAME_START_RESP", GameStartResp.error(6201, "User does not exist"));
            return;
        }

        GameManager.StartResult start = server.gameManager().startGame(username, opponentName);
        if (!start.ok) {
            String msg = "Another game already running between " + start.userA + " and " + start.userB;
            sendMessage("GAME_START_RESP", GameStartResp.error(6203, msg));
            return;
        }

        sendMessage("GAME_START_RESP", GameStartResp.ok());
        sendMessage("GAME_STARTED", new GameStarted(opponentName));
        opponentHandler.sendMessage("GAME_STARTED", new GameStarted(username));
    }

    private void handleGameGuess(String body) {
        if (!loggedIn) {
            sendMessage("GAME_GUESS_RESP", GameGuessResp.error(6210, "Not logged in"));
            return;
        }

        if (body == null || body.isBlank()) {
            send("PARSE_ERROR");
            return;
        }

        final GameGuessReq req;
        try {
            req = Json.MAPPER.readValue(body, GameGuessReq.class);
        } catch (JsonProcessingException e) {
            send("PARSE_ERROR");
            return;
        }

        String choice = req.choice();
        if (choice == null) {
            sendMessage("GAME_GUESS_RESP", GameGuessResp.error(6211, "Missing choice"));
            return;
        }

        choice = choice.toUpperCase();

        GameManager.RunningGame running = server.gameManager().currentGame();
        GameManager.GameResult result = server.gameManager().submitGuess(username, choice);

        if ("ERROR".equals(result.type)) {
            sendMessage("GAME_GUESS_RESP", GameGuessResp.error(result.code, result.message));
        } else {
            sendMessage("GAME_GUESS_RESP", GameGuessResp.ok());
        }

        if (running != null) {
            sendMessage("GAME_UPDATE", result);

            String opponentName = username.equals(running.userA) ? running.userB : running.userA;
            ClientHandler opponentHandler = server.getClient(opponentName);
            if (opponentHandler != null) {
                opponentHandler.sendMessage("GAME_UPDATE", result);
            }
        }
    }

    private void handleFileOfferReq(String body) {
        if (!loggedIn || username == null) {
            sendMessage("FILE_OFFER_RESP", FileOfferResp.error(6000));
            return;
        }
        if (body == null || body.isBlank()) { send("PARSE_ERROR"); return; }

        final FileOfferReq req;
        try { req = Json.MAPPER.readValue(body, FileOfferReq.class); }
        catch (JsonProcessingException e) { send("PARSE_ERROR"); return; }

        if (req.to() == null || req.to().isBlank() ||
                req.filename() == null || req.filename().isBlank() ||
                req.size() <= 0 ||
                req.sha256() == null || req.sha256().isBlank()) {
            sendMessage("FILE_OFFER_RESP", FileOfferResp.error(9001));
            return;
        }

        ClientHandler receiver = server.getClient(req.to());
        if (receiver == null) {
            sendMessage("FILE_OFFER_RESP", FileOfferResp.error(9000));
            return;
        }

        var t = server.fileTransfers().createOffer(username, req.to(), req.filename(), req.size(), req.sha256());

        sendMessage("FILE_OFFER_RESP", FileOfferResp.ok(t.id));
        receiver.sendMessage("FILE_OFFERED",
                new FileOffered(username, t.id, t.filename, t.size, t.sha256));
    }

    private void handleFileAcceptReq(String body) {
        if (!loggedIn || username == null) {
            sendMessage("FILE_ACCEPT_RESP", FileAcceptResp.error(6000));
            return;
        }
        if (body == null || body.isBlank()) {
            send("PARSE_ERROR");
            return;
        }

        final FileAcceptReq req;
        try {
            req = Json.MAPPER.readValue(body, FileAcceptReq.class);
        } catch (JsonProcessingException e) {
            send("PARSE_ERROR");
            return;
        }

        var t = server.fileTransfers().get(req.transferId());
        if (t == null) {
            sendMessage("FILE_ACCEPT_RESP", FileAcceptResp.error(9003));
            return;
        }

        // ✅ Use helper method instead of: !username.equals(t.to)
        if (!t.isReceiver(username)) {
            sendMessage("FILE_ACCEPT_RESP", FileAcceptResp.error(9004));
            return;
        }

        // ✅ Use helper method instead of: t.state != OFFERED
        if (!t.isOffered()) {
            sendMessage("FILE_ACCEPT_RESP", FileAcceptResp.error(9005));
            return;
        }

        t.state = FileTransferManager.State.ACCEPTED;

        sendMessage("FILE_ACCEPT_RESP", FileAcceptResp.ok());

        // ✅ Use helper method instead of referencing t.from directly for checks (optional)
        ClientHandler sender = server.getClient(t.from);
        if (sender != null) {
            sender.sendMessage("FILE_ACCEPTED", new FileAccepted(t.id, username));
        }

        int filePort = 14444;
        String host = "127.0.0.1";

        if (sender != null) {
            sender.sendMessage("FILE_TRANSFER_READY",
                    new FileTransferReady(t.id, host, filePort, t.uploadToken, "UPLOAD"));
        }

        sendMessage("FILE_TRANSFER_READY",
                new FileTransferReady(t.id, host, filePort, t.downloadToken, "DOWNLOAD"));
    }


    private void handleFileRejectReq(String body) {
        if (!loggedIn || username == null) {
            sendMessage("FILE_REJECT_RESP", FileRejectResp.error(6000));
            return;
        }
        if (body == null || body.isBlank()) {
            send("PARSE_ERROR");
            return;
        }

        final FileRejectReq req;
        try {
            req = Json.MAPPER.readValue(body, FileRejectReq.class);
        } catch (JsonProcessingException e) {
            send("PARSE_ERROR");
            return;
        }

        var t = server.fileTransfers().get(req.transferId());
        if (t == null) {
            sendMessage("FILE_REJECT_RESP", FileRejectResp.error(9003));
            return;
        }

        // ✅ helper method
        if (!t.isReceiver(username)) {
            sendMessage("FILE_REJECT_RESP", FileRejectResp.error(9004));
            return;
        }

        // ✅ helper method
        if (!t.isOffered()) {
            sendMessage("FILE_REJECT_RESP", FileRejectResp.error(9005));
            return;
        }

        t.state = FileTransferManager.State.REJECTED;

        sendMessage("FILE_REJECT_RESP", FileRejectResp.ok());

        ClientHandler sender = server.getClient(t.from);
        if (sender != null) {
            sender.sendMessage("FILE_REJECTED", new FileRejected(t.id, username, req.reason()));
        }
    }


    private void handlePong() {
        if (!expectingPong) {
            sendMessage("PONG_ERROR", new PongError(8000));
            return;
        }
        expectingPong = false;
    }

    private void handleBye() {
        sendMessage("BYE_RESP", ByeResp.ok());
        disconnect();
    }

    private void pingLoop() {
        try {
            while (running && !loggedIn) {
                Thread.sleep(50);
            }

            while (running) {
                if (!loggedIn) break;

                Thread.sleep(10_000);

                if (!running || !loggedIn) break;

                expectingPong = true;
                send("PING");

                long start = System.currentTimeMillis();
                while (running && loggedIn && expectingPong &&
                        System.currentTimeMillis() - start < 3000) {
                    Thread.sleep(50);
                }

                if (running && loggedIn && expectingPong) {
                    sendMessage("HANGUP", new Hangup(7000));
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

    private void sendMessage(String header, Object body) {
        try {
            send(header + " " + Json.MAPPER.writeValueAsString(body));
        } catch (Exception e) {
            send("PARSE_ERROR");
        }
    }

    private void disconnect() {
        if (!running) return;

        running = false;
        loggedIn = false;
        expectingPong = false;

        try { socket.close(); } catch (IOException ignored) {}

        if (username != null) {
            server.removeUser(username, this);
        }
    }

    private record Hi(String version) {}
    private record Logon(String username) {}

    private record LogonResp(String status, Integer code) {
        static LogonResp ok() { return new LogonResp("OK", null); }
        static LogonResp error(int code) { return new LogonResp("ERROR", code); }
    }

    private record BroadcastReq(String message) {}
    private record BroadcastResp(String status, Integer code) {
        static BroadcastResp ok() { return new BroadcastResp("OK", null); }
        static BroadcastResp error(int code) { return new BroadcastResp("ERROR", code); }
    }

    private record UsersResp(String status, List<String> users, Integer code) {
        static UsersResp ok(List<String> users) { return new UsersResp("OK", users, null); }
        static UsersResp error(int code) { return new UsersResp("ERROR", null, code); }
    }

    private record PrivateReq(String to, String message) {}
    private record PrivateMsg(String from, String message) {}

    private record PrivateResp(String status, Integer code) {
        static PrivateResp ok() { return new PrivateResp("OK", null); }
        static PrivateResp error(int code) { return new PrivateResp("ERROR", code); }
    }

    private record GameStartReq(String opponent) {}
    private record GameStartResp(String status, Integer code, String message) {
        static GameStartResp ok() { return new GameStartResp("OK", null, null); }
        static GameStartResp error(int code, String msg) { return new GameStartResp("ERROR", code, msg); }
    }

    private record GameStarted(String opponent) {}
    private record GameGuessReq(String choice) {}
    private record GameGuessResp(String status, Integer code, String message) {
        static GameGuessResp ok() { return new GameGuessResp("OK", null, null); }
        static GameGuessResp error(Integer code, String msg) { return new GameGuessResp("ERROR", code, msg); }
    }

    private record PongError(int code) {}

    private record ByeResp(String status) {
        static ByeResp ok() { return new ByeResp("OK"); }
    }

    private record Hangup(int reason) {}

    private record FileOfferReq(String to, String filename, long size, String sha256) {}
    private record FileOfferResp(String status, String transferId, Integer code) {
        static FileOfferResp ok(String id) { return new FileOfferResp("OK", id, null); }
        static FileOfferResp error(int code) { return new FileOfferResp("ERROR", null, code); }
    }

    private record FileOffered(String from, String transferId, String filename, long size, String sha256) {}

    private record FileAcceptReq(String transferId) {}
    private record FileAcceptResp(String status, Integer code) {
        static FileAcceptResp ok() { return new FileAcceptResp("OK", null); }
        static FileAcceptResp error(int code) { return new FileAcceptResp("ERROR", code); }
    }
    private record FileAccepted(String transferId, String by) {}

    private record FileRejectReq(String transferId, String reason) {}
    private record FileRejectResp(String status, Integer code) {
        static FileRejectResp ok() { return new FileRejectResp("OK", null); }
        static FileRejectResp error(int code) { return new FileRejectResp("ERROR", code); }
    }
    private record FileRejected(String transferId, String by, String reason) {}

    private record FileTransferReady(String transferId, String host, int port, String token, String role) {}
}
