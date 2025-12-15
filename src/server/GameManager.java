package server;

import java.util.Random;

public class GameManager {

    private final Random random = new Random();

    private GameState session;


    public synchronized StartResult startGame(String a, String b) {
        if (session != null) {
            return StartResult.otherGameRunning(
                    session.playerA(),
                    session.playerB()
            );
        }
        session = new GameState(a, b);
        return StartResult.success();
    }

    public synchronized boolean isPlayerInGame(String user) {
        return session != null && session.isPlayer(user);
    }

    public synchronized String otherPlayer(String user) {
        return (session == null) ? "" : session.other(user);
    }


    public synchronized GameResult submitGuess(String user, String choice) {

        if (session == null) {
            return GameResult.info("No game running");
        }

        if (!session.isPlayer(user)) {
            return GameResult.errorNotInGame();
        }

        if (!("HEADS".equals(choice) || "TAILS".equals(choice))) {
            return GameResult.info("Invalid choice. Use HEADS or TAILS");
        }

        session.setGuess(user, choice);

        if (!session.bothGuessed()) {
            return GameResult.info("Guess received. Waiting for opponent...");
        }

        String aChoice = session.choiceA();
        String bChoice = session.choiceB();

        session.clearGuesses();

        if (aChoice.equals(bChoice)) {
            return GameResult.sameChoice();
        }

        String coin = random.nextBoolean() ? "HEADS" : "TAILS";

        String pointTo = "";
        if (coin.equals(aChoice)) {
            session.addPointToA();
            pointTo = session.playerA();
        } else if (coin.equals(bChoice)) {
            session.addPointToB();
            pointTo = session.playerB();
        }

        if (session.scoreA() >= 3 || session.scoreB() >= 3) {
            String winner = (session.scoreA() >= 3)
                    ? session.playerA()
                    : session.playerB();

            GameResult result = GameResult.over(
                    winner,
                    session.scoreA(),
                    session.scoreB()
            );

            session = null; // game finished
            return result;
        }

        return GameResult.round(
                coin,
                pointTo,
                session.scoreA(),
                session.scoreB()
        );
    }


    public record StartResult(
            boolean ok,
            boolean otherRunning,
            String userA,
            String userB
    ) {
        public static StartResult success() {
            return new StartResult(true, false, "", "");
        }

        public static StartResult otherGameRunning(String a, String b) {
            return new StartResult(false, true, a, b);
        }
    }
}
