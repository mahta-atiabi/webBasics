package client;

import java.io.IOException;
import java.util.Scanner;

public class ChatApp {

    public static void main(String[] args) {
        try (Scanner scanner = new Scanner(System.in)) {
            System.out.print("USERNAME: ");
            String username = scanner.nextLine().trim();

            User user = new User(username);

            printHelp();


            while (true) {
                String input = scanner.nextLine().trim();

                if (input.equalsIgnoreCase("help")) {
                    System.out.println("Commands:");
                    System.out.println("  list             : list connected users");
                    System.out.println("  /msg <u> <text>  : send private message");
                    System.out.println("  bye              : logout and exit");
                } else if (input.equalsIgnoreCase("list")) {
                    user.requestUserList();
                } else if (input.startsWith("/msg ")) {
                    String[] parts = input.split(" ", 3);
                    if (parts.length < 3) {
                        System.out.println("Usage: /msg <username> <message>");
                        continue;
                    }
                    String to = parts[1];
                    String msg = parts[2];
                    user.sendPrivate(to, msg);
                } else if (input.equalsIgnoreCase("bye")) {
                    user.logout();
                    user.close();
                    break;
                } else if (!input.isBlank()) {
                    user.sendMessage(input); // broadcast
                }
            }


            user.close();
            System.out.println("Disconnected. Bye!");
        } catch (IOException e) {
            System.err.println("Could not start chat client: " + e.getMessage());
        }
    }

    private static void printHelp() {
        System.out.println("Available commands:");
        System.out.println("  /list     : show all connected users");
        System.out.println("  /help     : show this help");
        System.out.println("  /msg <u> <text>  : send private message");
        System.out.println("  /bye      : logout and exit");
    }

}
