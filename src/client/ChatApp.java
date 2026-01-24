package client;

import java.io.IOException;
import java.util.Scanner;

public class ChatApp {

    public static void main(String[] args) {
        try (Scanner scanner = new Scanner(System.in)) {
            System.out.print("Hello and welcome to my chatbot, please provide an username: ");
            String username = scanner.nextLine().trim();

            ChatClient chatClient = new ChatClient(username);

            printHelp();

            while (true) {
                String input = scanner.nextLine().trim();
                if (input.isBlank()) continue;

                if (input.equalsIgnoreCase("help") || input.equalsIgnoreCase("/help")) {
                    printHelp();

                } else if (input.equalsIgnoreCase("list") || input.equalsIgnoreCase("/list")) {
                    chatClient.requestUserList();

                } else if (input.startsWith("/msg ")) {
                    String[] parts = input.split(" ", 3);
                    if (parts.length < 3) {
                        System.out.println("Usage: /msg <username> <message>");
                        continue;
                    }
                    chatClient.sendPrivate(parts[1], parts[2]);

                } else if (input.startsWith("/sendfile ")) {
                    String[] parts = input.split(" ", 3);
                    if (parts.length < 3) {
                        System.out.println("Usage: /sendfile <username> <path>");
                        continue;
                    }
                    chatClient.offerFile(parts[1], parts[2]);

                } else if (input.startsWith("/acceptfile ")) {
                    String[] parts = input.split(" ", 3);
                    if (parts.length < 3) {
                        System.out.println("Usage: /acceptfile <transferId> <savePath>");
                        continue;
                    }
                    chatClient.acceptFile(parts[1], parts[2]);

                } else if (input.startsWith("/rejectfile ")) {
                    String[] parts = input.split(" ", 3);
                    if (parts.length < 2) {
                        System.out.println("Usage: /rejectfile <transferId> [reason]");
                        continue;
                    }
                    String reason = parts.length == 3 ? parts[2] : "";
                    chatClient.rejectFile(parts[1], reason);

                } else if (input.startsWith("game ") || input.startsWith("/game ")) {
                    String opponent = input.replaceFirst("^/?game\\s+", "").trim();
                    if (opponent.isEmpty()) {
                        System.out.println("Usage: game <username>");
                        continue;
                    }
                    chatClient.startGame(opponent);

                } else if (input.startsWith("guess ") || input.startsWith("/guess ")) {
                    String choice = input.replaceFirst("^/?guess\\s+", "").trim();
                    if (choice.isEmpty()) {
                        System.out.println("Usage: guess <HEADS|TAILS|h|t>");
                        continue;
                    }
                    chatClient.sendGameGuess(choice);

                } else if (input.equalsIgnoreCase("bye") || input.equalsIgnoreCase("/bye")) {
                    chatClient.logout();
                    chatClient.close();
                    break;

                } else {
                    chatClient.sendMessage(input);
                }
            }

            System.out.println("disconnected. Bye!");
        } catch (IOException e) {
            System.err.println("Could not start chat client: " + e.getMessage());
        }
    }

    private static void printHelp() {
        System.out.println("**************************************************************************");
        System.out.println("Available commands:");
        System.out.println("  /list                         : show all connected users");
        System.out.println("  /help                         : show all commands");
        System.out.println("  /msg <username> <text>        : send private message");
        System.out.println("  /sendfile <username> <path>   : offer a file to user");
        System.out.println("  /acceptfile <id> <savePath>   : accept incoming file");
        System.out.println("  /rejectfile <id> [reason]     : reject incoming file");
        System.out.println("  /game <user>                  : start heads or tails game");
        System.out.println("  /guess <HEADS|TAILS|h|t>      : make heads or tails guess");
        System.out.println("  /bye                          : logout and exit");
        System.out.println("**************************************************************************");
    }
}
