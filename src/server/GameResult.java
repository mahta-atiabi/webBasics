package server;
import protocol.Json;


public class GameResult {
    public enum Type { INFO, ROUND, OVER, SAME, NOT_IN_GAME }

    public final Type type;
    public final String message;
    public final String coin;
    public final String pointTo;
    public final String winner;
    public final int scoreA;
    public final int scoreB;

    private GameResult(Type type, String message, String coin, String pointTo, String winner, int scoreA, int scoreB) {
        this.type = type;
        this.message = message;
        this.coin = coin;
        this.pointTo = pointTo;
        this.winner = winner;
        this.scoreA = scoreA;
        this.scoreB = scoreB;
    }

    public static GameResult info(String msg) { return new GameResult(Type.INFO, msg, "", "", "", 0, 0); }
    public static GameResult sameChoice() { return new GameResult(Type.SAME, "Both players chose the same option. Please make a new guess.", "", "", "", 0, 0); }
    public static GameResult round(String coin, String pointTo, int a, int b) { return new GameResult(Type.ROUND, "", coin, pointTo, "", a, b); }
    public static GameResult over(String winner, int a, int b) { return new GameResult(Type.OVER, "", "", "", winner, a, b); }
    public static GameResult errorNotInGame() { return new GameResult(Type.NOT_IN_GAME, "", "", "", "", 0, 0); }
}
