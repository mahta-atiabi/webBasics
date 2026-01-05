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

                if (input.equalsIgnoreCase("help") || input.equalsIgnoreCase("/help")) {
                    printHelp();

                } else if (input.equalsIgnoreCase("list") || input.equalsIgnoreCase("/list")) {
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

                } else if (input.startsWith("game ") || input.startsWith("/game ")) {
                    String opponent = input.replaceFirst("^/?game\\s+", "").trim();
                    if (opponent.isEmpty()) {
                        System.out.println("Usage: game <username>");
                        continue;
                    }
                    user.startGame(opponent);

                } else if (input.startsWith("guess ") || input.startsWith("/guess ")) {
                    String choice = input.replaceFirst("^/?guess\\s+", "").trim();
                    if (choice.isEmpty()) {
                        System.out.println("Usage: guess <HEADS|TAILS>");
                        continue;
                    }
                    user.sendGameGuess(choice);

                } else if (input.equalsIgnoreCase("bye") || input.equalsIgnoreCase("/bye")) {
                    user.logout();
                    user.close();
                    break;

                } else if (!input.isBlank()) {
                    user.sendMessage(input);
                }
            }

            System.out.println("disconnected. Bye!");
        } catch (IOException e) {
            System.err.println("Could not start chat client: " + e.getMessage());
        }
    }

    private static void printHelp() {
        System.out.println("Available commands:");
        System.out.println("  /list             : show all connected users");
        System.out.println("  /msg <u> <text>   : send private message");
        System.out.println("  game <user>       : start heads or tails game");
        System.out.println("  guess <h/t>       : make heads or tails guess");
        System.out.println("  /bye              : logout and exit");
    }
}
