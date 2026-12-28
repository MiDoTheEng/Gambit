package com.midotheeng.gambit.chess;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * Reads a chess diagram with no internet and no key: the board is straightened from four corners,
 * cut into 64 squares, and each square is classified by a small neural network trained on 25 piece designs
 * drawn on light, grey and hatched squares (like printed diagrams).
 * Classes: 0 empty, 1..6 white P N B R Q K, 7..12 black p n b r q k.
 */
public final class SquareReader {
    private static final double INSET = 0.05;
    private final int in, hid, out;
    private final float[] w1, b1, w2, b2;

    public SquareReader(InputStream model) throws IOException {
        java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
        byte[] buf = new byte[65536];
        int n;
        while ((n = model.read(buf)) > 0) bo.write(buf, 0, n);
        byte[] all = bo.toByteArray();
        ByteBuffer bb = ByteBuffer.wrap(all).order(ByteOrder.LITTLE_ENDIAN);
        in = bb.getInt(); hid = bb.getInt(); out = bb.getInt();
        w1 = read(bb, in * hid); b1 = read(bb, hid); w2 = read(bb, hid * out); b2 = read(bb, out);
    }

    private static float[] read(ByteBuffer bb, int n) {
        float[] a = new float[n];
        for (int i = 0; i < n; i++) a[i] = bb.getFloat();
        return a;
    }

    /** Shape (gradient histogram) + brightness features of one 32x32 grey square. Must match training. */
    public static float[] features(float[] x) {
        float[] gx = new float[1024], gy = new float[1024];
        for (int r = 0; r < 32; r++)
            for (int c = 1; c < 31; c++) gx[r * 32 + c] = x[r * 32 + c + 1] - x[r * 32 + c - 1];
        for (int r = 1; r < 31; r++)
            for (int c = 0; c < 32; c++) gy[r * 32 + c] = x[(r + 1) * 32 + c] - x[(r - 1) * 32 + c];
        float[] hist = new float[8 * 8 * 9];
        for (int r = 0; r < 32; r++)
            for (int c = 0; c < 32; c++) {
                float a = gx[r * 32 + c], b = gy[r * 32 + c];
                float mag = (float) Math.sqrt(a * a + b * b);
                double ang = Math.atan2(b, a);
                ang = ang % Math.PI;
                if (ang < 0) ang += Math.PI;
                int bin = Math.min((int) (ang / Math.PI * 9), 8);
                hist[((r / 4) * 8 + (c / 4)) * 9 + bin] += mag;
            }
        float[] f = new float[7 * 7 * 36 + 256];
        int k = 0;
        float[] v = new float[36];
        for (int i = 0; i < 7; i++)
            for (int j = 0; j < 7; j++) {
                int n = 0;
                for (int di = 0; di < 2; di++)
                    for (int dj = 0; dj < 2; dj++)
                        for (int o = 0; o < 9; o++) v[n++] = hist[((i + di) * 8 + (j + dj)) * 9 + o];
                double s = 0;
                for (float q : v) s += q * q;
                // a floor in the normalisation keeps faint noise on an empty square from looking like a shape
                double norm = Math.sqrt(s + 400.0 * 400.0);
                for (int q = 0; q < 36; q++) f[k++] = (float) Math.min(v[q] / norm, 0.2) * 3f;
            }
        double mean = 0;
        for (float q : x) mean += q;
        mean /= 1024;
        double var = 0;
        for (float q : x) var += (q - mean) * (q - mean);
        double sd = Math.sqrt(var / 1024);
        for (int r = 0; r < 16; r++)
            for (int c = 0; c < 16; c++) {
                double s = x[(2 * r) * 32 + 2 * c] + x[(2 * r) * 32 + 2 * c + 1] + x[(2 * r + 1) * 32 + 2 * c] + x[(2 * r + 1) * 32 + 2 * c + 1];
                f[k++] = (float) ((s / 4 - mean) / (sd + 8.0));
            }
        return f;
    }

    /** Class probabilities for one square. */
    public float[] probs(float[] square32) {
        float[] f = features(square32);
        float[] h = new float[hid];
        for (int j = 0; j < hid; j++) h[j] = b1[j];
        for (int i = 0; i < in; i++) {
            float fi = f[i];
            if (fi == 0f) continue;
            int base = i * hid;
            for (int j = 0; j < hid; j++) h[j] += fi * w1[base + j];
        }
        for (int j = 0; j < hid; j++) if (h[j] < 0) h[j] = 0;
        float[] o = new float[out];
        for (int k = 0; k < out; k++) o[k] = b2[k];
        for (int j = 0; j < hid; j++) {
            float hj = h[j];
            if (hj == 0f) continue;
            for (int k = 0; k < out; k++) o[k] += hj * w2[j * out + k];
        }
        float mx = Float.NEGATIVE_INFINITY;
        for (float q : o) mx = Math.max(mx, q);
        double s = 0;
        for (int k = 0; k < out; k++) { o[k] = (float) Math.exp(o[k] - mx); s += o[k]; }
        for (int k = 0; k < out; k++) o[k] /= (float) s;
        return o;
    }

    /**
     * Straightens the board from four corners (top-left, top-right, bottom-right, bottom-left in the photo)
     * and returns the 64 squares as pieces: index 0 = a1 … 63 = h8 (White assumed at the bottom).
     */
    public int[] readBoard(int[] argb, int w, int h, float[] corners) {
        double[] H = homography(corners);
        int[] board = new int[64];
        float[] sq = new float[1024];
        for (int row = 0; row < 8; row++)
            for (int col = 0; col < 8; col++) {
                for (int y = 0; y < 32; y++)
                    for (int x = 0; x < 32; x++) {
                        // sample slightly inside each square so the lines between squares stay out
                        double u = (col + INSET + (x + 0.5) / 32.0 * (1 - 2 * INSET)) / 8.0;
                        double v = (row + INSET + (y + 0.5) / 32.0 * (1 - 2 * INSET)) / 8.0;
                        double den = H[6] * u + H[7] * v + 1;
                        double px = (H[0] * u + H[1] * v + H[2]) / den;
                        double py = (H[3] * u + H[4] * v + H[5]) / den;
                        sq[y * 32 + x] = grey(argb, w, h, px, py);
                    }
                float[] p = probs(sq);
                int best = 0;
                for (int k = 1; k < p.length; k++) if (p[k] > p[best]) best = k;
                int piece = best == 0 ? 0 : (best <= 6 ? best : -(best - 6));
                board[(7 - row) * 8 + col] = piece;
            }
        return board;
    }

    private static float grey(int[] argb, int w, int h, double x, double y) {
        x -= 0.5; y -= 0.5;
        int x0 = (int) Math.floor(x), y0 = (int) Math.floor(y);
        double fx = x - x0, fy = y - y0;
        double s = 0;
        for (int dy = 0; dy <= 1; dy++)
            for (int dx = 0; dx <= 1; dx++) {
                int xx = Math.max(0, Math.min(w - 1, x0 + dx)), yy = Math.max(0, Math.min(h - 1, y0 + dy));
                int c = argb[yy * w + xx];
                double g = 0.299 * ((c >> 16) & 255) + 0.587 * ((c >> 8) & 255) + 0.114 * (c & 255);
                s += g * (dx == 1 ? fx : 1 - fx) * (dy == 1 ? fy : 1 - fy);
            }
        return (float) s;
    }

    /** Maps the unit square (0,0),(1,0),(1,1),(0,1) to the four photo corners. */
    static double[] homography(float[] c) {
        double[][] A = new double[8][9];
        double[][] src = {{0, 0}, {1, 0}, {1, 1}, {0, 1}};
        for (int i = 0; i < 4; i++) {
            double u = src[i][0], v = src[i][1], x = c[2 * i], y = c[2 * i + 1];
            A[2 * i] = new double[]{u, v, 1, 0, 0, 0, -u * x, -v * x, x};
            A[2 * i + 1] = new double[]{0, 0, 0, u, v, 1, -u * y, -v * y, y};
        }
        for (int col = 0; col < 8; col++) {
            int piv = col;
            for (int r = col + 1; r < 8; r++) if (Math.abs(A[r][col]) > Math.abs(A[piv][col])) piv = r;
            double[] tmp = A[col]; A[col] = A[piv]; A[piv] = tmp;
            for (int r = 0; r < 8; r++) {
                if (r == col || A[col][col] == 0) continue;
                double fct = A[r][col] / A[col][col];
                for (int k = col; k < 9; k++) A[r][k] -= fct * A[col][k];
            }
        }
        double[] H = new double[8];
        for (int i = 0; i < 8; i++) H[i] = A[i][8] / A[i][i];
        return H;
    }
}
