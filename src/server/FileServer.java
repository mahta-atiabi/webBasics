package server;

import com.fasterxml.jackson.databind.JsonNode;
import protocol.Json;

import java.io.*;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class FileServer {

    private final ChatServer chatServer;
    private final FileTransferManager transfers;

    private final Map<String, Socket> uploadSockets = new ConcurrentHashMap<>();
    private final Map<String, Socket> downloadSockets = new ConcurrentHashMap<>();

    public FileServer(ChatServer chatServer, FileTransferManager transfers) {
        this.chatServer = chatServer;
        this.transfers = transfers;
    }

    public void start(int port) {
        Thread t = new Thread(() -> runServer(port));
        t.setDaemon(true);
        t.start();
    }

    private void runServer(int port) {
        System.out.println("FileServer listening on port " + port + "...");
        try (ServerSocket ss = new ServerSocket(port)) {
            while (true) {
                Socket s = ss.accept();
                Thread h = new Thread(() -> handleFileSocket(s));
                h.setDaemon(true);
                h.start();
            }
        } catch (IOException e) {
            System.out.println("FileServer error: " + e.getMessage());
        }
    }

    private void handleFileSocket(Socket s) {
        try {
            InputStream in = s.getInputStream();

            // First message must be: FILE_SOCKET_HELLO {...}
            String helloLine = readLine(in);
            if (helloLine == null || !helloLine.startsWith("FILE_SOCKET_HELLO")) {
                safeClose(s);
                return;
            }

            int idx = helloLine.indexOf(' ');
            if (idx == -1) {
                safeClose(s);
                return;
            }
            String json = helloLine.substring(idx + 1).trim();

            JsonNode n;
            try {
                n = Json.MAPPER.readTree(json);
            } catch (Exception e) {
                safeClose(s);
                return;
            }

            String transferId = n.path("transferId").asText("");
            String token = n.path("token").asText("");

            if (transferId.isBlank() || token.isBlank()) {
                safeClose(s);
                return;
            }

            FileTransferManager.Transfer t = transfers.get(transferId);
            if (t == null) {
                safeClose(s);
                return;
            }

            // Defensive: tokens must exist
            if (t.uploadToken == null || t.downloadToken == null ||
                    t.uploadToken.isBlank() || t.downloadToken.isBlank()) {
                safeClose(s);
                return;
            }

            // Only allow if accepted or already transferring
            if (t.state != FileTransferManager.State.ACCEPTED &&
                    t.state != FileTransferManager.State.TRANSFERRING) {
                safeClose(s);
                return;
            }

            boolean isUpload = token.equals(t.uploadToken);
            boolean isDownload = token.equals(t.downloadToken);
            if (!isUpload && !isDownload) {
                safeClose(s);
                return;
            }

            if (isUpload) {
                uploadSockets.put(transferId, s);
            } else {
                downloadSockets.put(transferId, s);
            }

            maybeStartPipe(transferId);

        } catch (Exception e) {
            safeClose(s);
        }
    }

    /**
     * Synchronised to avoid a race where both sockets arrive at nearly the same time and
     * two piping threads could be started.
     */
    private synchronized void maybeStartPipe(String transferId) {
        Socket up = uploadSockets.get(transferId);
        Socket down = downloadSockets.get(transferId);
        if (up == null || down == null) return;

        uploadSockets.remove(transferId);
        downloadSockets.remove(transferId);

        Thread t = new Thread(() -> pipeTransfer(transferId, up, down));
        t.setDaemon(true);
        t.start();
    }

    private void pipeTransfer(String transferId, Socket up, Socket down) {
        FileTransferManager.Transfer meta = transfers.get(transferId);
        if (meta == null) {
            safeClose(up);
            safeClose(down);
            return;
        }

        meta.state = FileTransferManager.State.TRANSFERRING;

        try (InputStream uploaderIn = up.getInputStream();
             OutputStream downloaderOut = down.getOutputStream()) {

            MessageDigest md = MessageDigest.getInstance("SHA-256");

            byte[] buf = new byte[8192];
            long remaining = meta.size;

            while (remaining > 0) {
                int want = (int) Math.min(buf.length, remaining);
                int r = uploaderIn.read(buf, 0, want);
                if (r == -1) break;

                downloaderOut.write(buf, 0, r);
                md.update(buf, 0, r);
                remaining -= r;
            }
            downloaderOut.flush();

            if (remaining != 0) {
                meta.state = FileTransferManager.State.FAILED;
                notifyFailed(meta, "TRANSFER_ABORTED");
                return;
            }

            String got = HexFormat.of().formatHex(md.digest());
            if (!got.equalsIgnoreCase(meta.sha256)) {
                meta.state = FileTransferManager.State.FAILED;
                notifyFailed(meta, "CHECKSUM_MISMATCH");
                return;
            }

            meta.state = FileTransferManager.State.DONE;
            notifyDone(meta);

        } catch (Exception e) {
            meta.state = FileTransferManager.State.FAILED;
            notifyFailed(meta, "TRANSFER_ABORTED");
        } finally {
            safeClose(up);
            safeClose(down);
        }
    }

    private void notifyDone(FileTransferManager.Transfer t) {
        ClientHandler from = chatServer.getClient(t.from);
        ClientHandler to = chatServer.getClient(t.to);
        String body = "{\"transferId\":\"" + escapeJson(t.id) + "\"}";
        if (from != null) from.send("FILE_DONE " + body);
        if (to != null) to.send("FILE_DONE " + body);
    }

    private void notifyFailed(FileTransferManager.Transfer t, String reason) {
        ClientHandler from = chatServer.getClient(t.from);
        ClientHandler to = chatServer.getClient(t.to);
        String body = "{\"transferId\":\"" + escapeJson(t.id) + "\",\"reason\":\"" + escapeJson(reason) + "\"}";
        if (from != null) from.send("FILE_FAILED " + body);
        if (to != null) to.send("FILE_FAILED " + body);
    }

    private static String readLine(InputStream in) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        while (true) {
            int b = in.read();
            if (b == -1) break;
            if (b == '\n') break;
            if (b != '\r') bos.write(b);

            // prevent abusive huge "hello" lines
            if (bos.size() > 10_000) return null;
        }
        if (bos.size() == 0) return null;
        return bos.toString(StandardCharsets.UTF_8);
    }

    private static void safeClose(Socket s) {
        try { s.close(); } catch (Exception ignored) {}
    }

    private static String escapeJson(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
