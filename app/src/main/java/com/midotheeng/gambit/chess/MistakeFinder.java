package com.midotheeng.gambit.chess;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Walks one of the user's games and returns the moves where the user threw away
 * a real chunk of winning chances (Lichess "mistake" and "blunder" thresholds).
 */
public final class MistakeFinder {
    public static final double MISTAKE = 0.20;  // drop in winning chances (scale -1..1)
    public static final double BLUNDER = 0.30;

    public static final class Found {
        public final int ply;           // index of the user's move in the game (0 = first move)
        public final String fen;        // position before the user's move
        public final String bestUci, bestSan;
        public final String playedUci, playedSan;
        public final int cpBefore, cpAfter; // from the user's point of view
        public final double drop;
        public final boolean blunder;
        public final String phase;      // opening | middlegame | endgame

        Found(int ply, String fen, String bestUci, String bestSan, String playedUci, String playedSan,
              int cpBefore, int cpAfter, double drop, String phase) {
            this.ply = ply; this.fen = fen; this.bestUci = bestUci; this.bestSan = bestSan;
            this.playedUci = playedUci; this.playedSan = playedSan; this.cpBefore = cpBefore;
            this.cpAfter = cpAfter; this.drop = drop; this.blunder = drop >= BLUNDER; this.phase = phase;
        }
    }

    public interface Progress { void step(int done, int total); }

    /**
     * @param userSide 1 if the user had white, -1 for black
     * @param skipPlies opening plies not worth checking
     */
    public static List<Found> find(Position start, List<Move> moves, int userSide, Evaluator ev,
                                   int skipPlies, Progress progress) throws IOException {
        List<Found> out = new ArrayList<>();
        Position[] pos = new Position[moves.size() + 1];
        pos[0] = start;
        for (int i = 0; i < moves.size(); i++) pos[i + 1] = pos[i].play(moves.get(i));

        Eval[] cache = new Eval[pos.length];
        int total = 0;
        for (int i = skipPlies; i < moves.size(); i++) if (pos[i].side == userSide) total++;
        int done = 0;

        for (int i = skipPlies; i < moves.size(); i++) {
            Position p = pos[i];
            if (p.side != userSide) continue;
            Position after = pos[i + 1];
            if (cache[i] == null) cache[i] = ev.eval(p.toFen());
            Eval before = cache[i];
            Eval aft;
            if (after.isCheckmate()) aft = new Eval(0, true, null);
            else if (after.isStalemate()) aft = new Eval(0, false, null);
            else {
                if (cache[i + 1] == null) cache[i + 1] = ev.eval(after.toFen());
                aft = cache[i + 1];
            }
            done++;
            if (progress != null) progress.step(done, total);

            Move played = moves.get(i);
            if (before.best == null || before.best.equals(played.uci())) continue;
            int cpB = before.cp();
            int cpA = -aft.cp();
            double drop = Eval.winChance(cpB) - Eval.winChance(cpA);
            if (drop < MISTAKE) continue;
            // already completely lost before the move: nothing to learn
            if (cpB < -600) continue;
            Move best = p.parseUci(before.best);
            if (best == null) continue;
            out.add(new Found(i, p.toFen(), best.uci(), p.san(best), played.uci(), p.san(played),
                    cpB, cpA, drop, phase(p, i)));
        }
        return out;
    }

    static String phase(Position p, int ply) {
        int material = 0;
        for (int s = 0; s < 64; s++) {
            int t = Math.abs(p.pieceAt(s));
            if (t == Position.N || t == Position.B) material += 3;
            else if (t == Position.R) material += 5;
            else if (t == Position.Q) material += 9;
        }
        if (material <= 26) return "endgame";
        if (ply < 20) return "opening";
        return "middlegame";
    }
}
