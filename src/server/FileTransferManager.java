package server;

import java.security.SecureRandom;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class FileTransferManager {

    public enum State { OFFERED, ACCEPTED, REJECTED, TRANSFERRING, DONE, FAILED }

    public static class Transfer {
        public final String id;
        public final String from;
        public final String to;
        public final String filename;
        public final long size;
        public final String sha256;

        public volatile State state = State.OFFERED;

        public final String uploadToken;
        public final String downloadToken;

        public Transfer(String id, String from, String to, String filename, long size, String sha256,
                        String uploadToken, String downloadToken) {
            this.id = id;
            this.from = from;
            this.to = to;
            this.filename = filename;
            this.size = size;
            this.sha256 = sha256;
            this.uploadToken = uploadToken;
            this.downloadToken = downloadToken;
        }

        public boolean isReceiver(String username) {
            return username != null && username.equals(to);
        }



        public boolean isSender(String username) {
            return username != null && username.equals(from);
        }

        public boolean isOffered() {
            return state == State.OFFERED;
        }

        public boolean isAcceptedOrTransferring() {
            return state == State.ACCEPTED || state == State.TRANSFERRING;
        }
    }

    private final Map<String, Transfer> transfers = new ConcurrentHashMap<>();
    private final SecureRandom rnd = new SecureRandom();

    public Transfer createOffer(String from, String to, String filename, long size, String sha256) {
        String id = "t-" + nextIdPart() + "-" + Long.toHexString(System.nanoTime());
        String up = "u-" + nextIdPart() + "-" + nextIdPart();
        String dn = "d-" + nextIdPart() + "-" + nextIdPart();

        Transfer t = new Transfer(id, from, to, filename, size, sha256, up, dn);
        transfers.put(id, t);
        return t;
    }

    public Transfer get(String id) {
        if (id == null) return null;
        return transfers.get(id);
    }

    // ---- helpers ----

    /**
     * Generate a positive random hex string (no '-' sign).
     */
    private String nextIdPart() {
        long v = rnd.nextLong();
        // Make it non-negative without overflow edge cases:
        v = v & Long.MAX_VALUE;
        return Long.toHexString(v);
    }
}
