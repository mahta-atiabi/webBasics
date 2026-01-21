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

public class User {

    private static final String SERVER_HOST = "127.0.0.1";
    private static final int SERVER_PORT = 1337;

    private final Socket socket;
    private final BufferedReader reader;
    private final PrintWriter writer;

    private final Map<String, IncomingOffer> incomingOffers = new ConcurrentHashMap<>();
    private final Map<String, OutgoingOffer> outgoingOffers = new ConcurrentHashMap<>();
    private final Map<String, String> acceptedSavePaths = new ConcurrentHashMap<>();

    public User(String username) throws IOException {
        this.socket = new Socket(SERVER_HOST, SERVER_PORT);

        this.reader = new BufferedReader(new InputStreamReader(socket.getInputStream()));
        this.writer = new PrintWriter(socket.getOutputStream(), true);

        readWelcome();
        logOn(username);
        startListener();
    }

    private void readWelcome() throws IOException {
        String line = reader.readLine();
        if (line != null) {
            handleServerLine(line);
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

            sendRaw("FILE_OFFER_REQ {\"to\":\"" + escape(to) + "\"," +
                    "\"filename\":\"" + escape(filename) + "\"," +
                    "\"size\":" + size + "," +
                    "\"sha256\":\"" + sha256 + "\"}");

            System.out.println("[FILE] Offer sent to " + to + ": " + filename + " (" + size + " bytes)");
            outgoingOffers.put("__PENDING__" + pathStr, offer);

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
        if (line.equals("PING")) {
            sendRaw("PONG");
            return;
        }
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
            case "BROADCAST" -> handleBroadcast(body);
            case "PRIVATE" -> handlePrivate(body);
            case "PRIVATE_RESP" -> handlePrivateResp(body);
            case "USERS" -> handleUsers(body);
            case "HI" -> {
            }
            case "LOGON_RESP" -> handleLogonResp(body);
            case "BROADCAST_RESP" -> {
            }
            case "JOINED" -> handleJoined(body);
            case "LEFT" -> handleLeft(body);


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


    private void handlePrivate(String body) {
        JsonNode n = readJson(body);
        if (n == null) {
            System.out.println("Server: PRIVATE " + body);
            return;
        }
        String from = n.path("from").asText("");
        String msg = n.path("message").asText("");
        System.out.println("[PM] " + from + ": " + msg);
    }

    private void handlePrivateResp(String body) {
        JsonNode n = readJson(body);
        if (n == null) {
            System.out.println("[PM] Invalid response: " + body);
            return;
        }
        String status = n.path("status").asText("");
        if ("OK".equals(status)) {
            System.out.println("[PM] delivered.");
        } else {
            int code = n.path("code").asInt(-1);
            System.out.println("[PM] failed, error code: " + code);
        }
    }

    private void handleUsers(String body) {
        JsonNode n = readJson(body);
        if (n == null) {
            System.out.println("Server: USERS " + body);
            return;
        }
        String users = n.path("users").asText("");
        if (users.isBlank()) System.out.println("Connected users: (none)");
        else System.out.println("Connected users: " + users);
    }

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
                String pointTo = node.path("pointTo").isMissingNode() || node.path("pointTo").isNull()
                        ? null : node.path("pointTo").asText();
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

        OutgoingOffer pending = null;
        String pendingKey = null;
        for (var entry : outgoingOffers.entrySet()) {
            if (entry.getKey().startsWith("__PENDING__")) {
                pending = entry.getValue();
                pendingKey = entry.getKey();
                break;
            }
        }
        if (pendingKey != null) outgoingOffers.remove(pendingKey);
        if (pending != null) {
            outgoingOffers.put(transferId, pending);
        }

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
        System.out.println("[FILE] Use: /acceptfile " + id + " <savePath>  OR  /rejectfile " + id);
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
                System.out.println("[FILE] Upload finished (" + sent + " bytes). Waiting for server result...");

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
                Files.createDirectories(savePath.toAbsolutePath().getParent() == null
                        ? Path.of(".") : savePath.toAbsolutePath().getParent());
            } catch (Exception ignored) {
            }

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

                // hello line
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
                    try {
                        Files.deleteIfExists(savePath);
                    } catch (Exception ignored) {
                    }
                    return;
                }

                String got = HexFormat.of().formatHex(md.digest());
                if (!got.equalsIgnoreCase(offer.sha256)) {
                    System.out.println("[FILE] CHECKSUM MISMATCH! expected=" + offer.sha256 + " got=" + got);
                    try {
                        Files.deleteIfExists(savePath);
                    } catch (Exception ignored) {
                    }
                } else {
                    System.out.println("[FILE] Download complete and checksum OK.");
                }

            } catch (Exception e) {
                System.out.println("[FILE] Download error: " + e.getMessage());
                try {
                    Files.deleteIfExists(savePath);
                } catch (Exception ignored) {
                }
            }
        });
        t.setDaemon(true);
        t.start();
    }

    private void handleFileDone(String body) {
        System.out.println("[FILE] DONE " + body);
    }

    private void handleFileFailed(String body) {
        System.out.println("[FILE] FAILED " + body);
    }


    private JsonNode readJson(String body) {
        if (body == null || body.isBlank()) return null;
        try {
            return Json.MAPPER.readTree(body);
        } catch (Exception e) {
            return null;
        }
    }

    private String escape(String message) {
        return message
                .replace("\\", "\\\\")
                .replace("\"", "\\\"");
    }

    private String sha256Hex(Path path) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        try (InputStream in = Files.newInputStream(path)) {
            byte[] buf = new byte[8192];
            int r;
            while ((r = in.read(buf)) != -1) {
                md.update(buf, 0, r);
            }
        }
        return HexFormat.of().formatHex(md.digest());
    }

    public void close() throws IOException {
        socket.close();
    }

    private record IncomingOffer(String from, String filename, long size, String sha256) {
    }

    private record OutgoingOffer(String to, Path path, String filename, long size, String sha256) {
    }
}
