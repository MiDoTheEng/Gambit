package com.midotheeng.gambit.chess;

public final class Move {
    public final int from, to, promo;

    public Move(int from, int to, int promo) {
        this.from = from;
        this.to = to;
        this.promo = promo;
    }

    public String uci() {
        String s = Position.squareName(from) + Position.squareName(to);
        if (promo != 0) s += "pnbrqk".charAt(promo - 1);
        return s;
    }

    @Override public boolean equals(Object o) {
        if (!(o instanceof Move)) return false;
        Move m = (Move) o;
        return m.from == from && m.to == to && m.promo == promo;
    }

    @Override public int hashCode() { return from * 4096 + to * 8 + promo; }

    @Override public String toString() { return uci(); }
}
