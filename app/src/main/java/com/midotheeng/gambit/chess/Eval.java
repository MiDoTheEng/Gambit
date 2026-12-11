package com.midotheeng.gambit.chess;

/** Engine evaluation from the side to move: centipawns, or moves-to-mate when mate=true. */
public final class Eval {
    public final int score;
    public final boolean mate;
    public final String best; // UCI

    public Eval(int score, boolean mate, String best) {
        this.score = score;
        this.mate = mate;
        this.best = best;
    }

    Eval withBest(String b) { return new Eval(score, mate, b); }

    /** Centipawns with mates mapped to a big number (closer mate = bigger). */
    public int cp() {
        if (!mate) return score;
        if (score == 0) return -10000; // side to move is mated
        return score > 0 ? 10000 - score * 10 : -10000 - score * 10;
    }

    /** Lichess-style winning chances in [-1, 1]. */
    public static double winChance(int cp) {
        int c = Math.max(-1500, Math.min(1500, cp));
        return 2.0 / (1.0 + Math.exp(-0.00368208 * c)) - 1.0;
    }
}
