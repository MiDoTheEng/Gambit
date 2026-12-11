package com.midotheeng.gambit.chess;

import java.util.ArrayList;
import java.util.List;

/** Turns PGN movetext (or a plain SAN list) into a list of legal moves. */
public final class Pgn {
    private Pgn() {}

    public static String header(String pgn, String tag) {
        String key = "[" + tag + " \"";
        int i = pgn.indexOf(key);
        if (i < 0) return null;
        int j = pgn.indexOf('"', i + key.length());
        return j < 0 ? null : pgn.substring(i + key.length(), j);
    }

    /** Strips headers, comments, variations, NAGs, move numbers and the result. */
    public static List<String> sanTokens(String pgn) {
        StringBuilder body = new StringBuilder();
        for (String line : pgn.split("\n")) {
            if (line.trim().startsWith("[")) continue;
            body.append(line).append(' ');
        }
        String s = body.toString();
        StringBuilder clean = new StringBuilder();
        int paren = 0;
        boolean brace = false;
        for (char c : s.toCharArray()) {
            if (brace) { if (c == '}') brace = false; continue; }
            if (c == '{') { brace = true; continue; }
            if (c == '(') { paren++; continue; }
            if (c == ')') { paren--; continue; }
            if (paren > 0) continue;
            clean.append(c);
        }
        List<String> out = new ArrayList<>();
        for (String tok : clean.toString().split("\\s+")) {
            if (tok.isEmpty()) continue;
            tok = tok.replaceAll("^\\d+\\.+", "");
            if (tok.isEmpty() || tok.startsWith("$")) continue;
            if (tok.equals("1-0") || tok.equals("0-1") || tok.equals("1/2-1/2") || tok.equals("*")) continue;
            out.add(tok);
        }
        return out;
    }

    /** Replays SAN tokens; stops at the first illegal/unknown token. */
    public static List<Move> replay(Position start, List<String> sans) {
        List<Move> moves = new ArrayList<>();
        Position p = start;
        for (String san : sans) {
            Move m = p.parseSan(san);
            if (m == null) break;
            moves.add(m);
            p = p.play(m);
        }
        return moves;
    }
}
