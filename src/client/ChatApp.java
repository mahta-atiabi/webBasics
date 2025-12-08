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

                if (input.equalsIgnoreCase("/help")) {
                    printHelp();

                } else if (input.equalsIgnoreCase("/list")) {
                    user.requestUserList();

                } else if (input.equalsIgnoreCase("/bye")
                        || input.equalsIgnoreCase("/logout")
                        || input.equalsIgnoreCase("/quit")) {
                    user.logout();
                    break;

                } else if (!input.isBlank()) {
                    user.sendMessage(input);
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
        System.out.println("  /bye      : logout and exit");
    }

}
