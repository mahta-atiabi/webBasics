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
    }

    private final Map<String, Transfer> transfers = new ConcurrentHashMap<>();
    private final SecureRandom rnd = new SecureRandom();

    public Transfer createOffer(String from, String to, String filename, long size, String sha256) {
        String id = "t-" + Long.toHexString(rnd.nextLong()) + "-" + Long.toHexString(System.nanoTime());
        String up = "u-" + Long.toHexString(rnd.nextLong()) + "-" + Long.toHexString(rnd.nextLong());
        String dn = "d-" + Long.toHexString(rnd.nextLong()) + "-" + Long.toHexString(rnd.nextLong());

        Transfer t = new Transfer(id, from, to, filename, size, sha256, up, dn);
        transfers.put(id, t);
        return t;
    }

    public Transfer get(String id) {
        return transfers.get(id);
    }
}
