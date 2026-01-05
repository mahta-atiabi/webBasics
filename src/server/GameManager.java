package server;

import java.util.Random;

public class GameManager {

    private final Random random = new Random();
    private GameState game;

    public synchronized StartResult startGame(String a, String b) {
        if (game != null) {
            return StartResult.otherGameRunning(game.playerA(), game.playerB());
        }
        game = new GameState(a, b);
        return StartResult.ok();
    }

    public synchronized boolean isPlayerInGame(String user) {
        return game != null && game.isPlayer(user);
    }

    public synchronized RunningGame currentGame() {
        if (game == null) {
            return null;
        }
        return new RunningGame(game.playerA(), game.playerB());
    }

    public synchronized GameResult submitGuess(String user, String choice) {
        if (game == null) {
            return GameResult.error(6210, "No game running");
        }

        if (!game.isPlayer(user)) {
            return GameResult.error(6210, "Not in game");
        }

        if (!"HEADS".equals(choice) && !"TAILS".equals(choice)) {
            return GameResult.error(6211, "Invalid choice (use HEADS or TAILS)");
        }

        game.setGuess(user, choice);

        if (!game.bothGuessed()) {
            return GameResult.waiting();
        }

        String aChoice = game.choiceA();
        String bChoice = game.choiceB();

        game.clearGuesses();

        if (aChoice.equals(bChoice)) {
            return GameResult.retry();
        }

        String coin = random.nextBoolean() ? "HEADS" : "TAILS";

        String pointTo = null;
        if (coin.equals(aChoice)) {
            game.addPointToA();
            pointTo = game.playerA();
        } else if (coin.equals(bChoice)) {
            game.addPointToB();
            pointTo = game.playerB();
        }

        int scoreA = game.scoreA();
        int scoreB = game.scoreB();

        if (scoreA >= 3 || scoreB >= 3) {
            String winner = (scoreA >= 3) ? game.playerA() : game.playerB();
            game = null;
            return GameResult.over(winner, scoreA, scoreB);
        }

        return GameResult.round(coin, pointTo, scoreA, scoreB);
    }

    public static class RunningGame {
        public final String userA;
        public final String userB;

        public RunningGame(String userA, String userB) {
            this.userA = userA;
            this.userB = userB;
        }
    }

    public static class StartResult {
        public final boolean ok;
        public final boolean otherRunning;
        public final String userA;
        public final String userB;

        private StartResult(boolean ok, boolean otherRunning, String userA, String userB) {
            this.ok = ok;
            this.otherRunning = otherRunning;
            this.userA = userA;
            this.userB = userB;
        }

        public static StartResult ok() {
            return new StartResult(true, false, null, null);
        }

        public static StartResult otherGameRunning(String a, String b) {
            return new StartResult(false, true, a, b);
        }
    }

    public static class GameResult {
        public final String type;      // WAITING, RETRY, ROUND, OVER, ERROR
        public final Integer code;     // for ERROR
        public final String message;   // for ERROR / RETRY / messages
        public final String coin;      // HEADS/TAILS for ROUND
        public final String pointTo;   // username who got point (ROUND)
        public final String winner;    // username (OVER)
        public final Integer scoreA;   // score playerA
        public final Integer scoreB;   // score playerB

        private GameResult(String type, Integer code, String message,
                           String coin, String pointTo, String winner,
                           Integer scoreA, Integer scoreB) {
            this.type = type;
            this.code = code;
            this.message = message;
            this.coin = coin;
            this.pointTo = pointTo;
            this.winner = winner;
            this.scoreA = scoreA;
            this.scoreB = scoreB;
        }

        public static GameResult waiting() {
            return new GameResult("WAITING", null, "Waiting for opponent guess",
                    null, null, null, null, null);
        }

        public static GameResult retry() {
            return new GameResult("RETRY", null, "Both chose the same. Please guess again.",
                    null, null, null, null, null);
        }

        public static GameResult round(String coin, String pointTo, int scoreA, int scoreB) {
            return new GameResult("ROUND", null, null, coin, pointTo, null, scoreA, scoreB);
        }

        public static GameResult over(String winner, int scoreA, int scoreB) {
            return new GameResult("OVER", null, null, null, null, winner, scoreA, scoreB);
        }

        public static GameResult error(int code, String msg) {
            return new GameResult("ERROR", code, msg, null, null, null, null, null);
        }
    }
}
