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

    /**
     * Finds the board in a photo (e.g. a diagram on a book page). Step 1: in each direction, edges between
     * squares repeat at a fixed spacing, which gives candidate grids. Step 2: the right grid is the one whose
     * squares alternate light and dark like a chessboard (measured near each square's corners, away from pieces).
     * Returns corners (top-left, top-right, bottom-right, bottom-left) or null.
     */
    public static float[] detect(int[] argb, int w, int h) {
        float[] g = new float[w * h];
        for (int i = 0; i < w * h; i++) {
            int c = argb[i];
            g[i] = 0.299f * ((c >> 16) & 255) + 0.587f * ((c >> 8) & 255) + 0.114f * (c & 255);
        }
        // integral image for fast box means
        double[] ii = new double[(w + 1) * (h + 1)];
        for (int y = 0; y < h; y++) {
            double row = 0;
            for (int x = 0; x < w; x++) { row += g[y * w + x]; ii[(y + 1) * (w + 1) + x + 1] = ii[y * (w + 1) + x + 1] + row; }
        }
        double[] px = new double[w], py = new double[h];
        for (int y = 1; y < h - 1; y++)
            for (int x = 1; x < w - 1; x++) {
                px[x] += Math.abs(g[y * w + x + 1] - g[y * w + x - 1]);
                py[y] += Math.abs(g[(y + 1) * w + x] - g[(y - 1) * w + x]);
            }
        java.util.List<int[]> cx = candidates(px, 8), cy = candidates(py, 8);
        double best = Double.NEGATIVE_INFINITY;
        int[] pick = null; // x0, y0, sx, sy
        // a strong guess in one direction, then every start and a near-square spacing in the other
        for (int[] a : cx) {
            for (int sy = (int) (a[1] * 0.88); sy <= (int) Math.ceil(a[1] * 1.12); sy++)
                for (int y0 = 0; y0 + 8 * sy < h; y0 += 1) {
                    double sc = checker(ii, w, a[0], y0, a[1], sy);
                    if (sc > best) { best = sc; pick = new int[]{a[0], y0, a[1], sy}; }
                }
        }
        for (int[] b : cy) {
            for (int sx = (int) (b[1] * 0.88); sx <= (int) Math.ceil(b[1] * 1.12); sx++)
                for (int x0 = 0; x0 + 8 * sx < w; x0 += 1) {
                    double sc = checker(ii, w, x0, b[0], sx, b[1]);
                    if (sc > best) { best = sc; pick = new int[]{x0, b[0], sx, b[1]}; }
                }
        }
        if (pick == null) return null;
        // fine-tune all four numbers a little
        boolean moved = true;
        while (moved) {
            moved = false;
            int[][] steps = {{1,0,0,0},{-1,0,0,0},{0,1,0,0},{0,-1,0,0},{0,0,1,0},{0,0,-1,0},{0,0,0,1},{0,0,0,-1}};
            for (int[] d : steps) {
                int[] t = {pick[0] + d[0], pick[1] + d[1], pick[2] + d[2], pick[3] + d[3]};
                if (t[0] < 0 || t[1] < 0 || t[2] < 4 || t[3] < 4 || t[0] + 8 * t[2] >= w || t[1] + 8 * t[3] >= h) continue;
                double sc = checker(ii, w, t[0], t[1], t[2], t[3]);
                if (sc > best + 1e-9) { best = sc; pick = t; moved = true; }
            }
        }
        float x0 = pick[0], y0 = pick[1], x1 = pick[0] + 8f * pick[2], y1 = pick[1] + 8f * pick[3];
        float[] out = new float[]{x0, y0, x1, y0, x1, y1, x0, y1};
        // tilted photo: let each corner move on its own to fit the board better
        double q = checkerQuad(ii, w, h, out);
        for (int step = Math.max(2, pick[2] / 4); step >= 1; step /= 2) {
            boolean better = true;
            while (better) {
                better = false;
                for (int i = 0; i < 8; i++)
                    for (int dir = -1; dir <= 1; dir += 2) {
                        float[] t = out.clone();
                        t[i] += dir * step;
                        double sc = checkerQuad(ii, w, h, t);
                        if (sc > q + 1e-9) { q = sc; out = t; better = true; }
                    }
            }
        }
        return out;
    }

    /** Same as checker() but for any four-sided board outline (tilted photos). */
    private static double checkerQuad(double[] ii, int w, int h, float[] c) {
        double[] m = new double[64];
        double total = 0;
        double[][] rel = {{0.12, 0.12}, {0.88, 0.12}, {0.12, 0.88}, {0.88, 0.88}};
        for (int r = 0; r < 8; r++)
            for (int col = 0; col < 8; col++) {
                double v = 0;
                for (double[] p : rel) {
                    double u = (col + p[0]) / 8.0, t = (r + p[1]) / 8.0;
                    double x = (1 - u) * (1 - t) * c[0] + u * (1 - t) * c[2] + u * t * c[4] + (1 - u) * t * c[6];
                    double y = (1 - u) * (1 - t) * c[1] + u * (1 - t) * c[3] + u * t * c[5] + (1 - u) * t * c[7];
                    double cell = Math.hypot(c[2] - c[0], c[3] - c[1]) / 8.0;
                    int half = Math.max(1, (int) (cell * 0.06));
                    int bx0 = (int) Math.max(0, Math.min(w - 2, x - half)), by0 = (int) Math.max(0, Math.min(h - 2, y - half));
                    int bx1 = (int) Math.max(bx0 + 1, Math.min(w, x + half)), by1 = (int) Math.max(by0 + 1, Math.min(h, y + half));
                    v += box(ii, w, bx0, by0, bx1, by1);
                }
                m[r * 8 + col] = v / 4;
                total += m[r * 8 + col];
            }
        double mean = total / 64;
        double[] rm = new double[8], cm = new double[8];
        for (int r = 0; r < 8; r++) for (int col = 0; col < 8; col++) { rm[r] += m[r * 8 + col] / 8; cm[col] += m[r * 8 + col] / 8; }
        double sum = 0, e2 = 0;
        for (int r = 0; r < 8; r++)
            for (int col = 0; col < 8; col++) {
                double e = m[r * 8 + col] - rm[r] - cm[col] + mean;
                sum += ((r + col) % 2 == 0 ? 1 : -1) * e;
                e2 += e * e;
            }
        double amp = Math.abs(sum) / 64;
        return Math.abs(sum) / Math.sqrt(64 * e2 + 1e-9) * Math.min(1.0, amp / 12.0);
    }

    private static double box(double[] ii, int w, int x0, int y0, int x1, int y1) {
        int W = w + 1;
        double s = ii[y1 * W + x1] - ii[y0 * W + x1] - ii[y1 * W + x0] + ii[y0 * W + x0];
        return s / Math.max(1, (x1 - x0) * (y1 - y0));
    }

    /** How strongly the grid's squares alternate light/dark (patches near each corner of each square). */
    private static double checker(double[] ii, int w, int x0, int y0, int sx, int sy) {
        int h = ii.length / (w + 1) - 1;
        double sum = 0, total = 0;
        double[] m = new double[64];
        int ps = Math.max(1, (int) (sx * 0.12)), off = Math.max(1, (int) (sx * 0.06));
        for (int r = 0; r < 8; r++)
            for (int c = 0; c < 8; c++) {
                int ax = x0 + c * sx, ay = y0 + r * sy;
                double v = 0;
                int[][] pts = {{ax + off, ay + off}, {ax + sx - off - ps, ay + off}, {ax + off, ay + sy - off - ps}, {ax + sx - off - ps, ay + sy - off - ps}};
                for (int[] p : pts) {
                    int bx0 = Math.max(0, Math.min(w - 1, p[0])), by0 = Math.max(0, Math.min(h - 1, p[1]));
                    int bx1 = Math.max(bx0 + 1, Math.min(w, p[0] + ps)), by1 = Math.max(by0 + 1, Math.min(h, p[1] + ps));
                    v += box(ii, w, bx0, by0, bx1, by1);
                }
                m[r * 8 + c] = v / 4;
                total += m[r * 8 + c];
            }
        // remove what's explained by whole rows or whole columns (lines of text do that);
        // a chessboard is what's left: light and dark alternating in both directions at once
        double mean = total / 64;
        double[] rm = new double[8], cm = new double[8];
        for (int r = 0; r < 8; r++) for (int c = 0; c < 8; c++) { rm[r] += m[r * 8 + c] / 8; cm[c] += m[r * 8 + c] / 8; }
        double e2 = 0;
        for (int r = 0; r < 8; r++)
            for (int c = 0; c < 8; c++) {
                double e = m[r * 8 + c] - rm[r] - cm[c] + mean;
                sum += ((r + c) % 2 == 0 ? 1 : -1) * e;
                e2 += e * e;
            }
        double amp = Math.abs(sum) / 64;
        double corr = Math.abs(sum) / Math.sqrt(64 * e2 + 1e-9);
        return corr * Math.min(1.0, amp / 12.0);
    }

    /** The strongest (start, spacing) choices of 9 evenly spaced edge lines in a profile, best first. */
    private static java.util.List<int[]> candidates(double[] p, int keep) {
        int n = p.length;
        double[] q = new double[n];
        double mean = 0;
        for (int i = 0; i < n; i++) {
            double m = 0;
            for (int d = -2; d <= 2; d++) { int k = i + d; if (k >= 0 && k < n) m = Math.max(m, p[k]); }
            q[i] = m;
            mean += p[i];
        }
        mean /= n;
        java.util.List<double[]> all = new java.util.ArrayList<>();
        int minP = Math.max(6, n / 40), maxP = n / 8;
        for (int sp = minP; sp <= maxP; sp++) {
            double bestSc = Double.NEGATIVE_INFINITY; int bestSt = -1;
            for (int st = 0; st + 8 * sp < n; st++) {
                double sc = 0;
                for (int k = 0; k <= 8; k++) sc += q[st + k * sp];
                if (sc > bestSc) { bestSc = sc; bestSt = st; }
            }
            if (bestSt >= 0) all.add(new double[]{bestSt, sp, bestSc - 9 * mean});
            // also keep a second, well separated start for this spacing
            double sc2 = Double.NEGATIVE_INFINITY; int st2 = -1;
            for (int st = 0; st + 8 * sp < n; st++) {
                if (Math.abs(st - bestSt) < sp * 2) continue;
                double sc = 0;
                for (int k = 0; k <= 8; k++) sc += q[st + k * sp];
                if (sc > sc2) { sc2 = sc; st2 = st; }
            }
            if (st2 >= 0) all.add(new double[]{st2, sp, sc2 - 9 * mean});
        }
        all.sort((a, b) -> Double.compare(b[2], a[2]));
        java.util.List<int[]> out = new java.util.ArrayList<>();
        for (double[] a : all) { out.add(new int[]{(int) a[0], (int) a[1]}); if (out.size() >= keep) break; }
        return out;
    }
}
