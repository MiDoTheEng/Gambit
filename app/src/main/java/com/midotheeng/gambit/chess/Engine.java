package com.midotheeng.gambit.chess;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Writer;

/**
 * Thin UCI wrapper around the bundled Stockfish binary.
 * One thread and a small hash keep it light on the battery; it only runs
 * while the app is analysing or checking a puzzle answer, then it is closed.
 */
public final class Engine implements Evaluator, AutoCloseable {
    private final Process proc;
    private final BufferedReader in;
    private final Writer out;
    private final int movetimeMs;

    public Engine(File binary, int movetimeMs) throws IOException {
        this.movetimeMs = movetimeMs;
        binary.setExecutable(true);
        proc = new ProcessBuilder(binary.getAbsolutePath()).redirectErrorStream(true).start();
        in = new BufferedReader(new InputStreamReader(proc.getInputStream()));
        out = new OutputStreamWriter(proc.getOutputStream());
        send("uci");
        waitFor("uciok");
        send("setoption name Threads value 1");
        send("setoption name Hash value 16");
        send("isready");
        waitFor("readyok");
    }

    private void send(String cmd) throws IOException {
        out.write(cmd + "\n");
        out.flush();
    }

    private void waitFor(String token) throws IOException {
        String line;
        while ((line = in.readLine()) != null) if (line.startsWith(token)) return;
        throw new IOException("engine closed");
    }

    public void newGame() throws IOException {
        send("ucinewgame");
        send("isready");
        waitFor("readyok");
    }

    @Override public Eval eval(String fen) throws IOException { return eval(fen, movetimeMs); }

    public Eval eval(String fen, int ms) throws IOException {
        send("position fen " + fen);
        send("go movetime " + ms);
        Eval last = null;
        String line;
        while ((line = in.readLine()) != null) {
            if (line.startsWith("info") && line.contains(" score ") && line.contains(" pv ")
                    && !line.contains("lowerbound") && !line.contains("upperbound")) {
                Eval e = parseInfo(line);
                if (e != null) last = e;
            } else if (line.startsWith("bestmove")) {
                String[] t = line.split("\\s+");
                String best = t.length > 1 ? t[1] : null;
                if (best == null || best.equals("(none)")) return last == null ? new Eval(0, false, null) : last.withBest(null);
                return last == null ? new Eval(0, false, best) : last.withBest(best);
            }
        }
        throw new IOException("engine closed");
    }

    /** Parses "info ... score cp 34 ... pv e2e4 e7e5". Score is from the side to move. */
    public static Eval parseInfo(String line) {
        String[] t = line.split("\\s+");
        Integer score = null;
        boolean mate = false;
        String first = null;
        StringBuilder pvLine = new StringBuilder();
        for (int i = 0; i < t.length - 1; i++) {
            if (t[i].equals("score")) {
                mate = t[i + 1].equals("mate");
                try { score = Integer.parseInt(t[i + 2]); } catch (Exception ex) { return null; }
            } else if (t[i].equals("pv")) {
                first = t[i + 1];
                for (int j = i + 1; j < t.length && j <= i + 8; j++) pvLine.append(j > i + 1 ? " " : "").append(t[j]);
                break;
            }
        }
        if (score == null) return null;
        return new Eval(score, mate, first, pvLine.toString());
    }

    @Override public void close() {
        try { send("quit"); } catch (IOException ignored) {}
        proc.destroy();
    }
}
