package client;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.net.Socket;
import java.util.Scanner;

public class ChatApp {
    public static void main(String[] args) throws IOException {
        Scanner scanner = new Scanner(System.in);
        System.out.println("USERNAME : ");
        String username = scanner.nextLine();
        User test = new User(username);


        new Thread(() -> {
            try {
                String message = scanner.nextLine();
                if (message.equals("bye")) {
                    test.close();
                } else {
                    test.sendMessage(message);
                }

            } catch (IOException e) {
                throw new RuntimeException(e);
            }
        }).start();


    }
}
