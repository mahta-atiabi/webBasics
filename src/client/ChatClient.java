package client;

import com.fasterxml.jackson.databind.JsonNode;
import protocol.Json;

import java.io.*;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class ChatClient {

    private static final String SERVER_HOST = "127.0.0.1";
    private static final int SERVER_PORT = 1337;

    private final Socket socket;
    private final BufferedReader reader;
    private final PrintWriter writer;

    private volatile boolean running = true;

    private final Map<String, IncomingOffer> incomingOffers = new ConcurrentHashMap<>();
    private final Map<String, OutgoingOffer> outgoingOffers = new ConcurrentHashMap<>();
    private final Map<String, String> acceptedSavePaths = new ConcurrentHashMap<>();

    // Track the most recent offered file waiting for transferId
    private volatile OutgoingOffer pendingOutgoingOffer = null;

    public ChatClient(String username) throws IOException {
        this.socket = new Socket(SERVER_HOST, SERVER_PORT);

        this.reader = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
        this.writer = new PrintWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8), true);

        // Teacher protocol: server sends HI immediately after connect
        readWelcome();

        // Teacher protocol: client logs on with LOGON
        logOn(username);

        // Start listening for incoming messages (PING, LOGON_RESP, etc.)
        startListener();
    }

    private void readWelcome() throws IOException {
        String line = reader.readLine();
        if (line != null) handleServerLine(line);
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
        sendRaw("PRIVATE_REQ {\"to\":\"" + escape(to) + "\",\"message\":\"" + escape(message) + "\"}");
    }

    public void requestUserList() {
        sendRaw("USERS_REQ");
    }

    public void startGame(String opponent) {
        sendRaw("GAME_START_REQ {\"opponent\":\"" + escape(opponent) + "\"}");
    }

    public void sendGameGuess(String rawChoice) {
        String c = normalizeChoice(rawChoice);
        if (c == null) {
            System.out.println("Usage: guess <HEADS|TAILS|h|t>");
            return;
        }
        sendRaw("GAME_GUESS_REQ {\"choice\":\"" + c + "\"}");
    }

    private String normalizeChoice(String raw) {
        if (raw == null) return null;
        String c = raw.trim().toUpperCase();
        if (c.equals("H")) c = "HEADS";
        if (c.equals("T")) c = "TAILS";
        if (!c.equals("HEADS") && !c.equals("TAILS")) return null;
        return c;
    }

    // ---------------- FILE OFFER / TRANSFER ----------------

    public void offerFile(String to, String pathStr) {
        try {
            Path path = Paths.get(pathStr);
            if (!Files.exists(path) || !Files.isRegularFile(path)) {
                System.out.println("[FILE] Not a file: " + pathStr);
                return;
            }

            long size = Files.size(path);
            String sha256 = sha256Hex(path);
            String filename = path.getFileName().toString();

            OutgoingOffer offer = new OutgoingOffer(to, path, filename, size, sha256);
            pendingOutgoingOffer = offer;

            sendRaw("FILE_OFFER_REQ {\"to\":\"" + escape(to) + "\"," +
                    "\"filename\":\"" + escape(filename) + "\"," +
                    "\"size\":" + size + "," +
                    "\"sha256\":\"" + sha256 + "\"}");

            System.out.println("[FILE] Offer sent to " + to + ": " + filename + " (" + size + " bytes)");
        } catch (Exception e) {
            System.out.println("[FILE] Could not offer file: " + e.getMessage());
        }
    }

    public void acceptFile(String transferId, String savePath) {
        acceptedSavePaths.put(transferId, savePath);
        sendRaw("FILE_ACCEPT_REQ {\"transferId\":\"" + escape(transferId) + "\"}");
    }

    public void rejectFile(String transferId, String reason) {
        if (reason == null) reason = "";
        sendRaw("FILE_REJECT_REQ {\"transferId\":\"" + escape(transferId) + "\",\"reason\":\"" + escape(reason) + "\"}");
    }

    // ---------------- low-level send/listen ----------------

    private void sendRaw(String line) {
        if (!running) return;
        writer.println(line);
        writer.flush();
    }

    private void startListener() {
        Thread listenerThread = new Thread(() -> {
            try {
                String line;
                while (running && (line = reader.readLine()) != null) {
                    handleServerLine(line);
                }
            } catch (IOException e) {
                if (running) System.out.println("Connection closed: " + e.getMessage());
            } finally {
                running = false;
            }
        });

        listenerThread.setDaemon(true);
        listenerThread.start();
    }

    private void handleServerLine(String line) {
        // Teacher protocol heartbeat
        if (line.equals("PING")) {
            sendRaw("PONG");
            return;
        }

        // Teacher protocol invalid body/header responses
        if (line.equals("PARSE_ERROR")) {
            System.out.println("Server: PARSE_ERROR");
            return;
        }
        if (line.equals("UNKNOWN_COMMAND")) {
            System.out.println("Server: UNKNOWN_COMMAND");
            return;
        }

        String header;
        String body = null;
        int idx = line.indexOf(' ');
        if (idx == -1) {
            header = line.trim();
        } else {
            header = line.substring(0, idx).trim();
            body = line.substring(idx + 1).trim();
        }

        switch (header) {
            case "HI" -> handleHi(body);

            case "LOGON_RESP" -> handleLogonResp(body);
            case "BYE_RESP" -> handleByeResp(body);

            case "BROADCAST" -> handleBroadcast(body);
            case "BROADCAST_RESP" -> handleStatusOnlyResp("BROADCAST", body);

            case "JOINED" -> handleJoined(body);
            case "LEFT" -> handleLeft(body);

            case "HANGUP" -> handleHangup(body);
            case "PONG_ERROR" -> handlePongError(body);

            case "PRIVATE" -> handlePrivate(body);
            case "PRIVATE_RESP" -> handlePrivateResp(body);

            // Preferred
            case "USERS_RESP" -> handleUsersResp(body);
            // Legacy fallback
            case "USERS" -> handleUsersLegacy(body);

            case "GAME_START_RESP" -> handleGameStartResp(body);
            case "GAME_STARTED" -> handleGameStarted(body);
            case "GAME_GUESS_RESP" -> handleGameGuessResp(body);
            case "GAME_UPDATE" -> handleGameUpdate(body);

            case "FILE_OFFER_RESP" -> handleFileOfferResp(body);
            case "FILE_OFFERED" -> handleFileOffered(body);
            case "FILE_ACCEPT_RESP" -> handleFileAcceptResp(body);
            case "FILE_REJECT_RESP" -> handleFileRejectResp(body);
            case "FILE_ACCEPTED" -> handleFileAccepted(body);
            case "FILE_REJECTED" -> handleFileRejected(body);
            case "FILE_TRANSFER_READY" -> handleFileTransferReady(body);
            case "FILE_DONE" -> handleFileDone(body);
            case "FILE_FAILED" -> handleFileFailed(body);

            default -> System.out.println("Server: " + line);
        }
    }

    // ---------------- teacher protocol handlers ----------------

    private void handleHi(String body) {
        JsonNode n = readJson(body);
        if (n != null) {
            String version = n.path("version").asText("");
            if (!version.isBlank()) System.out.println("Connected. Server version: " + version);
        }
    }

    private void handleLogonResp(String body) {
        JsonNode n = readJson(body);
        if (n == null) return;

        String status = n.path("status").asText("");
        if ("OK".equals(status)) {
            System.out.println("Logged in.");
        } else {
            int code = n.path("code").asInt(-1);
            System.out.println("Login failed (code " + code + ").");
        }
    }

    private void handleByeResp(String body) {
        JsonNode n = readJson(body);
        String status = n == null ? "" : n.path("status").asText("");
        if ("OK".equals(status) || body == null || body.isBlank()) {
            System.out.println("Server acknowledged BYE.");
        } else {
            System.out.println("Server: BYE_RESP " + body);
        }
    }

    private void handleHangup(String body) {
        JsonNode n = readJson(body);
        int reason = (n == null) ? -1 : n.path("reason").asInt(-1);
        System.out.println("Server hangup. reason=" + reason + " (connection will close)");
        safeClose();
    }

    private void handlePongError(String body) {
        JsonNode n = readJson(body);
        int code = (n == null) ? -1 : n.path("code").asInt(-1);
        System.out.println("Server: PONG_ERROR code=" + code);
    }

    private void handleStatusOnlyResp(String kind, String body) {
        JsonNode n = readJson(body);
        if (n == null) return;

        String status = n.path("status").asText("");
        if ("OK".equals(status)) return;

        int code = n.path("code").asInt(-1);
        System.out.println(kind + " failed (code " + code + ")");
    }

    private void handleBroadcast(String body) {
        JsonNode n = readJson(body);
        if (n == null) {
            System.out.println("Server: BROADCAST " + body);
            return;
        }
        String user = n.path("username").asText("");
        String msg = n.path("message").asText("");
        System.out.println(user + ": " + msg);
    }

    private void handleJoined(String body) {
        JsonNode n = readJson(body);
        if (n == null) return;
        System.out.println("[INFO] " + n.path("username").asText("") + " joined.");
    }

    private void handleLeft(String body) {
        JsonNode n = readJson(body);
        if (n == null) return;
        System.out.println("[INFO] " + n.path("username").asText("") + " left.");
    }

    // ---------------- extensions ----------------

    private void handlePrivate(String body) {
        JsonNode n = readJson(body);
        if (n == null) {
            System.out.println("Server: PRIVATE " + body);
            return;
        }
        String from = n.path("from").asText("");
        String msg = n.path("message").asText("");
        System.out.println("[PrivateMessage] " + from + ": " + msg);
    }

    private void handlePrivateResp(String body) {
        JsonNode n = readJson(body);
        if (n == null) {
            System.out.println("[PM] Invalid response: " + body);
            return;
        }
        String status = n.path("status").asText("");
        if ("OK".equals(status)) {
            System.out.println("[PrivateMessage] delivered.");
        } else {
            int code = n.path("code").asInt(-1);
            System.out.println("[PrivateMessage] failed (code " + code + ").");
        }
    }

    private void handleUsersResp(String body) {
        JsonNode n = readJson(body);
        if (n == null) {
            System.out.println("Server: USERS_RESP " + body);
            return;
        }

        String status = n.path("status").asText("");
        if (!"OK".equals(status)) {
            int code = n.path("code").asInt(-1);
            System.out.println("USERS failed (code " + code + ").");
            return;
        }

        JsonNode arr = n.path("users");
        if (!arr.isArray() || arr.size() == 0) {
            System.out.println("Connected users: (none)");
            return;
        }

        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < arr.size(); i++) {
            if (i > 0) sb.append(", ");
            sb.append(arr.get(i).asText(""));
        }
        System.out.println("Connected users: " + sb);
    }

    // Legacy format: USERS {"users":"ilia,mahta"}
    private void handleUsersLegacy(String body) {
        JsonNode n = readJson(body);
        if (n == null) {
            System.out.println("Server: USERS " + body);
            return;
        }
        String users = n.path("users").asText("");
        if (users.isBlank()) System.out.println("Connected users: (none)");
        else System.out.println("Connected users: " + users);
    }

    // ---------------- game ----------------

    private void handleGameStartResp(String body) {
        JsonNode n = readJson(body);
        if (n == null) {
            System.out.println("[GAME] Invalid start resp: " + body);
            return;
        }
        String status = n.path("status").asText("");
        if ("OK".equals(status)) {
            System.out.println("[GAME] Game start request accepted.");
        } else {
            int code = n.path("code").asInt(-1);
            String msg = n.path("message").asText("");
            System.out.println("[GAME] Could not start game (code " + code + "): " + msg);
        }
    }

    private void handleGameStarted(String body) {
        JsonNode n = readJson(body);
        if (n == null) {
            System.out.println("[GAME] Game started: " + body);
            return;
        }
        String opponent = n.path("opponent").asText("");
        System.out.println("[GAME] Heads or tails game started with: " + opponent);
    }

    private void handleGameGuessResp(String body) {
        JsonNode n = readJson(body);
        if (n == null) {
            System.out.println("[GAME] Invalid guess resp: " + body);
            return;
        }
        String status = n.path("status").asText("");
        if ("OK".equals(status)) {
            System.out.println("[GAME] Guess accepted.");
        } else {
            int code = n.path("code").asInt(-1);
            String msg = n.path("message").asText("");
            System.out.println("[GAME] Guess error (" + code + "): " + msg);
        }
    }

    private void handleGameUpdate(String body) {
        JsonNode node = readJson(body);
        if (node == null) {
            System.out.println("[GAME] Invalid update: " + body);
            return;
        }

        String type = node.path("type").asText("");
        switch (type) {
            case "WAITING" -> System.out.println("[GAME] Waiting for opponent guess...");
            case "RETRY" -> System.out.println("[GAME] Both chose the same side. Please guess again.");
            case "ROUND" -> {
                String coin = node.path("coin").asText("");
                String pointTo = node.hasNonNull("pointTo") ? node.path("pointTo").asText() : null;
                int scoreA = node.path("scoreA").asInt(0);
                int scoreB = node.path("scoreB").asInt(0);

                System.out.println("[GAME] Coin: " + coin +
                        ", point to: " + (pointTo == null ? "none" : pointTo) +
                        ", score: " + scoreA + " - " + scoreB);
            }
            case "OVER" -> {
                String winner = node.path("winner").asText("");
                int scoreA = node.path("scoreA").asInt(0);
                int scoreB = node.path("scoreB").asInt(0);
                System.out.println("[GAME] Game over! Winner: " + winner + " (" + scoreA + " - " + scoreB + ")");
            }
            case "ERROR" -> {
                int code = node.path("code").asInt(-1);
                String msg = node.path("message").asText("");
                System.out.println("[GAME] Error " + code + ": " + msg);
            }
            default -> System.out.println("[GAME] Unknown update: " + body);
        }
    }

    // ---------------- file transfer ----------------

    private void handleFileOfferResp(String body) {
        JsonNode n = readJson(body);
        if (n == null) {
            System.out.println("[FILE] Offer resp: " + body);
            return;
        }

        String status = n.path("status").asText("");
        if (!"OK".equals(status)) {
            System.out.println("[FILE] Offer failed, code=" + n.path("code").asInt(-1));
            return;
        }

        String transferId = n.path("transferId").asText("");
        OutgoingOffer pending = pendingOutgoingOffer;
        pendingOutgoingOffer = null;

        if (pending != null) outgoingOffers.put(transferId, pending);

        System.out.println("[FILE] Offer registered. transferId=" + transferId);
    }

    private void handleFileOffered(String body) {
        JsonNode n = readJson(body);
        if (n == null) {
            System.out.println("[FILE] Incoming: " + body);
            return;
        }

        String from = n.path("from").asText("");
        String id = n.path("transferId").asText("");
        String filename = n.path("filename").asText("");
        long size = n.path("size").asLong(-1);
        String sha = n.path("sha256").asText("");

        incomingOffers.put(id, new IncomingOffer(from, filename, size, sha));

        System.out.println("[FILE] Incoming offer from " + from + ": " + filename + " (" + size + " bytes)");
        System.out.println("[FILE] transferId=" + id);
        System.out.println("[FILE] Use: /acceptfile " + id + " <savePath>  OR  /rejectfile " + id + " [reason]");
    }

    private void handleFileAcceptResp(String body) {
        JsonNode n = readJson(body);
        if (n == null) {
            System.out.println("[FILE] Accept resp: " + body);
            return;
        }
        String status = n.path("status").asText("");
        if ("OK".equals(status)) System.out.println("[FILE] Accepted. Waiting for transfer details...");
        else System.out.println("[FILE] Accept failed, code=" + n.path("code").asInt(-1));
    }

    private void handleFileRejectResp(String body) {
        JsonNode n = readJson(body);
        if (n == null) {
            System.out.println("[FILE] Reject resp: " + body);
            return;
        }
        String status = n.path("status").asText("");
        if ("OK".equals(status)) System.out.println("[FILE] Rejected.");
        else System.out.println("[FILE] Reject failed, code=" + n.path("code").asInt(-1));
    }

    private void handleFileAccepted(String body) {
        JsonNode n = readJson(body);
        if (n == null) {
            System.out.println("[FILE] Accepted: " + body);
            return;
        }
        System.out.println("[FILE] Receiver accepted transfer " + n.path("transferId").asText("") +
                " by " + n.path("by").asText(""));
    }

    private void handleFileRejected(String body) {
        JsonNode n = readJson(body);
        if (n == null) {
            System.out.println("[FILE] Rejected: " + body);
            return;
        }
        System.out.println("[FILE] Receiver rejected transfer " + n.path("transferId").asText("") +
                " by " + n.path("by").asText("") +
                " reason=" + n.path("reason").asText(""));
    }

    private void handleFileTransferReady(String body) {
        JsonNode n = readJson(body);
        if (n == null) {
            System.out.println("[FILE] Transfer ready: " + body);
            return;
        }

        String id = n.path("transferId").asText("");
        String host = n.path("host").asText("127.0.0.1");
        int port = n.path("port").asInt(14444);
        String token = n.path("token").asText("");
        String role = n.path("role").asText("");

        if ("UPLOAD".equalsIgnoreCase(role)) {
            OutgoingOffer offer = outgoingOffers.get(id);
            if (offer == null) {
                System.out.println("[FILE] No outgoing offer found for transferId " + id);
                return;
            }
            startUploadThread(id, host, port, token, offer);

        } else if ("DOWNLOAD".equalsIgnoreCase(role)) {
            IncomingOffer offer = incomingOffers.get(id);
            if (offer == null) {
                System.out.println("[FILE] No incoming offer found for transferId " + id);
                return;
            }
            String savePath = acceptedSavePaths.get(id);
            if (savePath == null || savePath.isBlank()) {
                System.out.println("[FILE] No savePath known. Use: /acceptfile " + id + " <savePath>");
                return;
            }
            startDownloadThread(id, host, port, token, offer, Paths.get(savePath));
        } else {
            System.out.println("[FILE] Unknown role: " + role);
        }
    }

    private void startUploadThread(String transferId, String host, int port, String token, OutgoingOffer offer) {
        Thread t = new Thread(() -> {
            System.out.println("[FILE] Upload starting: " + offer.path);
            try (Socket fs = new Socket(host, port);
                 OutputStream out = fs.getOutputStream();
                 InputStream fileIn = Files.newInputStream(offer.path)) {

                String hello = "FILE_SOCKET_HELLO {\"transferId\":\"" + escape(transferId) + "\",\"token\":\"" + escape(token) + "\"}\n";
                out.write(hello.getBytes(StandardCharsets.UTF_8));
                out.flush();

                byte[] buf = new byte[8192];
                long sent = 0;
                int r;
                while ((r = fileIn.read(buf)) != -1) {
                    out.write(buf, 0, r);
                    sent += r;
                }
                out.flush();
                System.out.println("[FILE] Upload finished (" + sent + " bytes).");

            } catch (Exception e) {
                System.out.println("[FILE] Upload error: " + e.getMessage());
            }
        });
        t.setDaemon(true);
        t.start();
    }

    private void startDownloadThread(String transferId, String host, int port, String token,
                                     IncomingOffer offer, Path savePath) {
        Thread t = new Thread(() -> {
            System.out.println("[FILE] Download starting: " + offer.filename + " -> " + savePath);

            try {
                Path parent = savePath.toAbsolutePath().getParent();
                if (parent != null) Files.createDirectories(parent);
            } catch (Exception ignored) {}

            MessageDigest md;
            try {
                md = MessageDigest.getInstance("SHA-256");
            } catch (Exception e) {
                System.out.println("[FILE] SHA-256 not available: " + e.getMessage());
                return;
            }

            try (Socket fs = new Socket(host, port);
                 InputStream in = fs.getInputStream();
                 OutputStream fileOut = Files.newOutputStream(savePath, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING)) {

                OutputStream out = fs.getOutputStream();
                String hello = "FILE_SOCKET_HELLO {\"transferId\":\"" + escape(transferId) + "\",\"token\":\"" + escape(token) + "\"}\n";
                out.write(hello.getBytes(StandardCharsets.UTF_8));
                out.flush();

                byte[] buf = new byte[8192];
                long remaining = offer.size;
                while (remaining > 0) {
                    int want = (int) Math.min(buf.length, remaining);
                    int r = in.read(buf, 0, want);
                    if (r == -1) break;

                    fileOut.write(buf, 0, r);
                    md.update(buf, 0, r);
                    remaining -= r;
                }
                fileOut.flush();

                if (remaining != 0) {
                    System.out.println("[FILE] Download ended early. Missing " + remaining + " bytes.");
                    Files.deleteIfExists(savePath);
                    return;
                }

                String got = HexFormat.of().formatHex(md.digest());
                if (!got.equalsIgnoreCase(offer.sha256)) {
                    System.out.println("[FILE] CHECKSUM MISMATCH! expected=" + offer.sha256 + " got=" + got);
                    Files.deleteIfExists(savePath);
                } else {
                    System.out.println("[FILE] Download complete and checksum OK.");
                }

            } catch (Exception e) {
                System.out.println("[FILE] Download error: " + e.getMessage());
                try { Files.deleteIfExists(savePath); } catch (Exception ignored) {}
            }
        });
        t.setDaemon(true);
        t.start();
    }

    private void handleFileDone(String body) {
        JsonNode n = readJson(body);
        String id = (n == null) ? "" : n.path("transferId").asText("");
        System.out.println("[FILE] DONE transferId=" + id);
    }

    private void handleFileFailed(String body) {
        JsonNode n = readJson(body);
        String id = (n == null) ? "" : n.path("transferId").asText("");
        String reason = (n == null) ? "" : n.path("reason").asText("");
        System.out.println("[FILE] FAILED transferId=" + id + " reason=" + reason);
    }

    // ---------------- utils ----------------

    private JsonNode readJson(String body) {
        if (body == null || body.isBlank()) return null;
        try {
            return Json.MAPPER.readTree(body);
        } catch (Exception e) {
            return null;
        }
    }

    private String escape(String message) {
        if (message == null) return "";
        return message.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private String sha256Hex(Path path) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        try (InputStream in = Files.newInputStream(path)) {
            byte[] buf = new byte[8192];
            int r;
            while ((r = in.read(buf)) != -1) md.update(buf, 0, r);
        }
        return HexFormat.of().formatHex(md.digest());
    }

    private void safeClose() {
        running = false;
        try { socket.close(); } catch (Exception ignored) {}
    }

    public void close() {
        safeClose();
    }

    private record IncomingOffer(String from, String filename, long size, String sha256) {}
    private record OutgoingOffer(String to, Path path, String filename, long size, String sha256) {}
}
