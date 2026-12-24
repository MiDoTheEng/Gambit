package com.midotheeng.gambit.chess;

import java.util.ArrayList;
import java.util.List;

/**
 * Immutable chess position with full legal move generation, FEN, SAN and UCI.
 * Squares: 0 = a1 ... 7 = h1, 56 = a8 ... 63 = h8.
 * Pieces: +1..+6 white P N B R Q K, -1..-6 black.
 */
public final class Position {
    public static final int P = 1, N = 2, B = 3, R = 4, Q = 5, K = 6;
    public static final String START = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1";

    // castling bits
    private static final int WK = 1, WQ = 2, BK = 4, BQ = 8;

    final int[] sq = new int[64];
    public final int side; // 1 white, -1 black
    final int castling;
    final int ep; // en-passant target square or -1
    final int halfmove;
    final int fullmove;

    private Position(int[] board, int side, int castling, int ep, int halfmove, int fullmove) {
        System.arraycopy(board, 0, this.sq, 0, 64);
        this.side = side;
        this.castling = castling;
        this.ep = ep;
        this.halfmove = halfmove;
        this.fullmove = fullmove;
    }

    public static Position start() { return fromFen(START); }

    public int pieceAt(int s) { return sq[s]; }
    public boolean whiteToMove() { return side == 1; }
    public int fullmoveNumber() { return fullmove; }

    // ---------------- FEN ----------------

    public static Position fromFen(String fen) {
        String[] f = fen.trim().split("\\s+");
        int[] b = new int[64];
        int rank = 7, file = 0;
        for (char c : f[0].toCharArray()) {
            if (c == '/') { rank--; file = 0; }
            else if (Character.isDigit(c)) file += c - '0';
            else {
                int t = "pnbrqk".indexOf(Character.toLowerCase(c)) + 1;
                if (t <= 0) throw new IllegalArgumentException("bad fen " + fen);
                b[rank * 8 + file] = Character.isUpperCase(c) ? t : -t;
                file++;
            }
        }
        int side = f.length > 1 && f[1].equals("b") ? -1 : 1;
        int cast = 0;
        if (f.length > 2) {
            if (f[2].contains("K")) cast |= WK;
            if (f[2].contains("Q")) cast |= WQ;
            if (f[2].contains("k")) cast |= BK;
            if (f[2].contains("q")) cast |= BQ;
        }
        int ep = f.length > 3 && !f[3].equals("-") ? squareOf(f[3]) : -1;
        int hm = f.length > 4 ? Integer.parseInt(f[4]) : 0;
        int fm = f.length > 5 ? Integer.parseInt(f[5]) : 1;
        return new Position(b, side, cast, ep, hm, fm);
    }

    public String toFen() {
        StringBuilder sb = new StringBuilder();
        for (int r = 7; r >= 0; r--) {
            int empty = 0;
            for (int f = 0; f < 8; f++) {
                int p = sq[r * 8 + f];
                if (p == 0) { empty++; continue; }
                if (empty > 0) { sb.append(empty); empty = 0; }
                char c = "pnbrqk".charAt(Math.abs(p) - 1);
                sb.append(p > 0 ? Character.toUpperCase(c) : c);
            }
            if (empty > 0) sb.append(empty);
            if (r > 0) sb.append('/');
        }
        sb.append(side == 1 ? " w " : " b ");
        String c = "";
        if ((castling & WK) != 0) c += "K";
        if ((castling & WQ) != 0) c += "Q";
        if ((castling & BK) != 0) c += "k";
        if ((castling & BQ) != 0) c += "q";
        sb.append(c.isEmpty() ? "-" : c);
        sb.append(' ').append(ep >= 0 ? squareName(ep) : "-");
        sb.append(' ').append(halfmove).append(' ').append(fullmove);
        return sb.toString();
    }

    public static int squareOf(String s) {
        return (s.charAt(1) - '1') * 8 + (s.charAt(0) - 'a');
    }

    public static String squareName(int s) {
        return "" + (char) ('a' + (s & 7)) + (char) ('1' + (s >> 3));
    }

    // ---------------- Attacks ----------------

    private static final int[][] KNIGHT = {{1, 2}, {2, 1}, {2, -1}, {1, -2}, {-1, -2}, {-2, -1}, {-2, 1}, {-1, 2}};
    private static final int[][] KING = {{1, 0}, {1, 1}, {0, 1}, {-1, 1}, {-1, 0}, {-1, -1}, {0, -1}, {1, -1}};
    private static final int[][] DIAG = {{1, 1}, {1, -1}, {-1, 1}, {-1, -1}};
    private static final int[][] ORTH = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    /** Is square s attacked by side `by` (1 or -1)? */
    public boolean attacked(int s, int by) {
        int f = s & 7, r = s >> 3;
        // pawns
        int pr = r - by; // attacking pawn sits one rank "behind" from its own perspective
        if (pr >= 0 && pr < 8) {
            if (f > 0 && sq[pr * 8 + f - 1] == by * P) return true;
            if (f < 7 && sq[pr * 8 + f + 1] == by * P) return true;
        }
        for (int[] d : KNIGHT) {
            int nf = f + d[0], nr = r + d[1];
            if (nf >= 0 && nf < 8 && nr >= 0 && nr < 8 && sq[nr * 8 + nf] == by * N) return true;
        }
        for (int[] d : KING) {
            int nf = f + d[0], nr = r + d[1];
            if (nf >= 0 && nf < 8 && nr >= 0 && nr < 8 && sq[nr * 8 + nf] == by * K) return true;
        }
        for (int[] d : DIAG) {
            int nf = f + d[0], nr = r + d[1];
            while (nf >= 0 && nf < 8 && nr >= 0 && nr < 8) {
                int p = sq[nr * 8 + nf];
                if (p != 0) {
                    if (p == by * B || p == by * Q) return true;
                    break;
                }
                nf += d[0]; nr += d[1];
            }
        }
        for (int[] d : ORTH) {
            int nf = f + d[0], nr = r + d[1];
            while (nf >= 0 && nf < 8 && nr >= 0 && nr < 8) {
                int p = sq[nr * 8 + nf];
                if (p != 0) {
                    if (p == by * R || p == by * Q) return true;
                    break;
                }
                nf += d[0]; nr += d[1];
            }
        }
        return false;
    }

    public int kingSquare(int s) {
        for (int i = 0; i < 64; i++) if (sq[i] == s * K) return i;
        return -1;
    }

    public boolean inCheck() {
        int k = kingSquare(side);
        return k >= 0 && attacked(k, -side);
    }

    // ---------------- Move generation ----------------

    private void addPawnMove(List<Move> out, int from, int to) {
        int r = to >> 3;
        if (r == 7 || r == 0) {
            for (int pr : new int[]{Q, R, B, N}) out.add(new Move(from, to, pr));
        } else out.add(new Move(from, to, 0));
    }

    private List<Move> pseudo() {
        List<Move> out = new ArrayList<>(48);
        for (int s = 0; s < 64; s++) {
            int p = sq[s];
            if (p == 0 || Integer.signum(p) != side) continue;
            int t = Math.abs(p), f = s & 7, r = s >> 3;
            switch (t) {
                case P: {
                    int nr = r + side;
                    if (nr < 0 || nr > 7) break;
                    int one = nr * 8 + f;
                    if (sq[one] == 0) {
                        addPawnMove(out, s, one);
                        int startRank = side == 1 ? 1 : 6;
                        int two = (r + 2 * side) * 8 + f;
                        if (r == startRank && sq[two] == 0) out.add(new Move(s, two, 0));
                    }
                    for (int df = -1; df <= 1; df += 2) {
                        int nf = f + df;
                        if (nf < 0 || nf > 7) continue;
                        int to = nr * 8 + nf;
                        if (sq[to] != 0 && Integer.signum(sq[to]) == -side) addPawnMove(out, s, to);
                        else if (to == ep) out.add(new Move(s, to, 0));
                    }
                    break;
                }
                case N: jumps(out, s, KNIGHT); break;
                case K: jumps(out, s, KING); castles(out, s); break;
                case B: slides(out, s, DIAG); break;
                case R: slides(out, s, ORTH); break;
                case Q: slides(out, s, DIAG); slides(out, s, ORTH); break;
            }
        }
        return out;
    }

    private void jumps(List<Move> out, int s, int[][] dirs) {
        int f = s & 7, r = s >> 3;
        for (int[] d : dirs) {
            int nf = f + d[0], nr = r + d[1];
            if (nf < 0 || nf > 7 || nr < 0 || nr > 7) continue;
            int to = nr * 8 + nf;
            if (sq[to] == 0 || Integer.signum(sq[to]) == -side) out.add(new Move(s, to, 0));
        }
    }

    private void slides(List<Move> out, int s, int[][] dirs) {
        int f = s & 7, r = s >> 3;
        for (int[] d : dirs) {
            int nf = f + d[0], nr = r + d[1];
            while (nf >= 0 && nf < 8 && nr >= 0 && nr < 8) {
                int to = nr * 8 + nf;
                if (sq[to] == 0) out.add(new Move(s, to, 0));
                else {
                    if (Integer.signum(sq[to]) == -side) out.add(new Move(s, to, 0));
                    break;
                }
                nf += d[0]; nr += d[1];
            }
        }
    }

    private void castles(List<Move> out, int s) {
        if (side == 1 && s == 4) {
            if ((castling & WK) != 0 && sq[5] == 0 && sq[6] == 0 && sq[7] == R
                    && !attacked(4, -1) && !attacked(5, -1) && !attacked(6, -1)) out.add(new Move(4, 6, 0));
            if ((castling & WQ) != 0 && sq[3] == 0 && sq[2] == 0 && sq[1] == 0 && sq[0] == R
                    && !attacked(4, -1) && !attacked(3, -1) && !attacked(2, -1)) out.add(new Move(4, 2, 0));
        } else if (side == -1 && s == 60) {
            if ((castling & BK) != 0 && sq[61] == 0 && sq[62] == 0 && sq[63] == -R
                    && !attacked(60, 1) && !attacked(61, 1) && !attacked(62, 1)) out.add(new Move(60, 62, 0));
            if ((castling & BQ) != 0 && sq[59] == 0 && sq[58] == 0 && sq[57] == 0 && sq[56] == -R
                    && !attacked(60, 1) && !attacked(59, 1) && !attacked(58, 1)) out.add(new Move(60, 58, 0));
        }
    }

    public List<Move> legalMoves() {
        List<Move> res = new ArrayList<>();
        for (Move m : pseudo()) {
            Position n = play(m);
            int k = n.kingSquare(side);
            if (k >= 0 && !n.attacked(k, -side)) res.add(m);
        }
        return res;
    }

    public boolean isCheckmate() { return inCheck() && legalMoves().isEmpty(); }
    public boolean isStalemate() { return !inCheck() && legalMoves().isEmpty(); }

    /** Plays a move without checking legality. */
    public Position play(Move m) {
        int[] b = sq.clone();
        int p = b[m.from];
        int t = Math.abs(p);
        int captured = b[m.to];
        int newEp = -1;
        b[m.to] = m.promo != 0 ? side * m.promo : p;
        b[m.from] = 0;
        if (t == P) {
            if (m.to == ep && captured == 0) b[m.to - 8 * side] = 0; // en passant
            if (Math.abs(m.to - m.from) == 16) newEp = (m.to + m.from) / 2;
        }
        if (t == K && Math.abs(m.to - m.from) == 2) {
            if (m.to == 6) { b[5] = b[7]; b[7] = 0; }
            else if (m.to == 2) { b[3] = b[0]; b[0] = 0; }
            else if (m.to == 62) { b[61] = b[63]; b[63] = 0; }
            else if (m.to == 58) { b[59] = b[56]; b[56] = 0; }
        }
        int c = castling;
        if (m.from == 4 || m.to == 4) c &= ~(WK | WQ);
        if (m.from == 60 || m.to == 60) c &= ~(BK | BQ);
        if (m.from == 0 || m.to == 0) c &= ~WQ;
        if (m.from == 7 || m.to == 7) c &= ~WK;
        if (m.from == 56 || m.to == 56) c &= ~BQ;
        if (m.from == 63 || m.to == 63) c &= ~BK;
        int hm = (t == P || captured != 0) ? 0 : halfmove + 1;
        int fm = side == -1 ? fullmove + 1 : fullmove;
        return new Position(b, -side, c, newEp, hm, fm);
    }

    // ---------------- UCI / SAN ----------------

    public Move parseUci(String u) {
        if (u == null || u.length() < 4) return null;
        int from = squareOf(u.substring(0, 2)), to = squareOf(u.substring(2, 4));
        int promo = u.length() > 4 ? "pnbrqk".indexOf(Character.toLowerCase(u.charAt(4))) + 1 : 0;
        for (Move m : legalMoves()) if (m.from == from && m.to == to && m.promo == promo) return m;
        return null;
    }

    public String san(Move m) {
        int p = sq[m.from];
        int t = Math.abs(p);
        String s;
        if (t == K && Math.abs(m.to - m.from) == 2) {
            s = (m.to & 7) == 6 ? "O-O" : "O-O-O";
        } else {
            boolean capture = sq[m.to] != 0 || (t == P && m.to == ep);
            StringBuilder sb = new StringBuilder();
            if (t == P) {
                if (capture) sb.append((char) ('a' + (m.from & 7)));
            } else {
                sb.append("PNBRQK".charAt(t - 1));
                boolean sameFile = false, sameRank = false, ambiguous = false;
                for (Move o : legalMoves()) {
                    if (o.to == m.to && o.from != m.from && sq[o.from] == p) {
                        ambiguous = true;
                        if ((o.from & 7) == (m.from & 7)) sameFile = true;
                        if ((o.from >> 3) == (m.from >> 3)) sameRank = true;
                    }
                }
                if (ambiguous) {
                    if (!sameFile) sb.append((char) ('a' + (m.from & 7)));
                    else if (!sameRank) sb.append((char) ('1' + (m.from >> 3)));
                    else sb.append(squareName(m.from));
                }
            }
            if (capture) sb.append('x');
            sb.append(squareName(m.to));
            if (m.promo != 0) sb.append('=').append("PNBRQK".charAt(m.promo - 1));
            s = sb.toString();
        }
        Position n = play(m);
        if (n.inCheck()) s += n.legalMoves().isEmpty() ? "#" : "+";
        return s;
    }

    private static String cleanSan(String s) {
        s = s.replaceAll("[+#!?]", "").replace("0-0-0", "O-O-O").replace("0-0", "O-O");
        return s.replace("=", "");
    }

    public Move parseSan(String san) {
        Move fast = parseSanFast(san);
        if (fast != null) return fast;
        String want = cleanSan(san);
        for (Move m : legalMoves()) if (cleanSan(san(m)).equals(want)) return m;
        return null;
    }

    /** Direct SAN parse: matches piece, destination, disambiguation and promotion without generating SAN for every move. */
    private Move parseSanFast(String san) {
        String s = san.replaceAll("[+#!?]", "").replace("0-0-0", "O-O-O").replace("0-0", "O-O").trim();
        List<Move> legal = legalMoves();
        if (s.equals("O-O") || s.equals("O-O-O")) {
            int file = s.equals("O-O") ? 6 : 2;
            for (Move m : legal) if (Math.abs(sq[m.from]) == K && Math.abs(m.to - m.from) == 2 && (m.to & 7) == file) return m;
            return null;
        }
        s = s.replace("=", "");
        if (s.length() < 2) return null;
        int promo = 0;
        char last = s.charAt(s.length() - 1);
        if ("QRBN".indexOf(last) >= 0 && s.length() >= 3 && Character.isDigit(s.charAt(s.length() - 2))) {
            promo = "PNBRQK".indexOf(last) + 1;
            s = s.substring(0, s.length() - 1);
        }
        int type = P;
        if ("NBRQK".indexOf(s.charAt(0)) >= 0) { type = "PNBRQK".indexOf(s.charAt(0)) + 1; s = s.substring(1); }
        if (s.length() < 2) return null;
        String dest = s.substring(s.length() - 2);
        if (dest.charAt(0) < 'a' || dest.charAt(0) > 'h' || dest.charAt(1) < '1' || dest.charAt(1) > '8') return null;
        int to = squareOf(dest);
        String dis = s.substring(0, s.length() - 2).replace("x", "");
        int dFile = -1, dRank = -1;
        for (char c : dis.toCharArray()) {
            if (c >= 'a' && c <= 'h') dFile = c - 'a';
            else if (c >= '1' && c <= '8') dRank = c - '1';
            else return null;
        }
        Move found = null;
        for (Move m : legal) {
            if (m.to != to || Math.abs(sq[m.from]) != type) continue;
            if (dFile >= 0 && (m.from & 7) != dFile) continue;
            if (dRank >= 0 && (m.from >> 3) != dRank) continue;
            if (m.promo != promo && !(promo == 0 && m.promo == Q)) continue;
            if (found != null) return null; // ambiguous: let the slow path decide
            found = m;
        }
        return found;
    }
}
