package server;

public class GameState {

    private final String playerA;
    private final String playerB;

    private int scoreA;
    private int scoreB;

    private String guessA;
    private String guessB;

    public GameState(String a, String b) {
        this.playerA = a;
        this.playerB = b;
        this.scoreA = 0;
        this.scoreB = 0;
    }

    public boolean isPlayer(String u) {
        return playerA.equals(u) || playerB.equals(u);
    }

    public String other(String u) {
        if (playerA.equals(u)) {
            return playerB;
        }
        if (playerB.equals(u)) {
            return playerA;
        }
        return null;
    }

    public void setGuess(String user, String choice) {
        if (playerA.equals(user)) {
            guessA = choice;
        }
        if (playerB.equals(user)) {
            guessB = choice;
        }
    }

    public boolean bothGuessed() {
        return guessA != null && guessB != null;
    }

    public void clearGuesses() {
        guessA = null;
        guessB = null;
    }

    public void addPointToA() {
        scoreA++;
    }

    public void addPointToB() {
        scoreB++;
    }

    public String playerA() {
        return playerA;
    }

    public String playerB() {
        return playerB;
    }

    public int scoreA() {
        return scoreA;
    }

    public int scoreB() {
        return scoreB;
    }

    public String choiceA() {
        return guessA;
    }

    public String choiceB() {
        return guessB;
    }
}
