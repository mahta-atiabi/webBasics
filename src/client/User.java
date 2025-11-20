package client;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintWriter;
import java.net.Socket;

public class User {
    private Socket socket = new Socket("chat.saxion.online", 1337);
    private InputStream is = socket.getInputStream();
    private BufferedReader reader = new BufferedReader(new java.io.InputStreamReader(is));
    private PrintWriter writer = new PrintWriter(socket.getOutputStream(), true);



    public User(String username) throws IOException {
        beginningHi();
        logOn(username);
        listen();

    }

    public void sendMessage(String message) throws IOException {
        writer.println("BROADCAST_REQ {\"message\":\"" + message + "\"}");
        writer.flush();
    }

    public void listen() throws IOException {
        Thread t = new Thread(() -> {
            String line;
            while (true) {
                try {
                    if ((line = reader.readLine()) == null) break;
                } catch (IOException e) {
                    throw new RuntimeException(e);
                }
                if (line.startsWith("PING")) {
                    writer.println("PONG");
                    writer.flush();
                } else if (line.startsWith("BROADCAST ")) {
                    String json = line.substring("BROADCAST ".length());
                    String user = find(json, "username");
                    String message = find(json, "message");
                    System.out.println(user + ": " + message);
                }
            }

        });
        t.start();
    }
    private String find(String text, String keyword){
        String lookUp = "\"" + keyword + "\":\"";
        int beginning = text.indexOf(lookUp);
        if(beginning == -1) return "";
        beginning += lookUp.length();
        int end = text.indexOf("\"", beginning);
        if(end == -1) return"";
        return text.substring(beginning,end);

    }



    public void close() throws IOException {
        socket.close();
    }

    public void beginningHi() throws IOException {
        String line = reader.readLine();
        System.out.println("Server says: " + line + "");
        System.out.println("You are connected to the server.");

    }
    public void logOn(String username){
        writer.println("LOGON {\"username\":\"" + username + "\"}");
        writer.flush();
    }

}
