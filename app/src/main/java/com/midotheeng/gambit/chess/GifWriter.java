package com.midotheeng.gambit.chess;

import java.io.IOException;
import java.io.OutputStream;

/**
 * Minimal animated GIF89a writer: one global 256-colour palette, LZW compression, loops forever.
 * Frames are given as ARGB pixels and mapped to the palette through a 32x32x32 lookup table.
 */
public final class GifWriter {
    private final OutputStream out;
    private final int w, h;
    private final int[] palette;     // 256 RGB colours
    private final byte[] lut = new byte[32 * 32 * 32];

    public GifWriter(OutputStream out, int w, int h, int[] palette) throws IOException {
        this.out = out;
        this.w = w;
        this.h = h;
        this.palette = palette;
        for (int r = 0; r < 32; r++)
            for (int g = 0; g < 32; g++)
                for (int b = 0; b < 32; b++) {
                    int rr = r * 8 + 4, gg = g * 8 + 4, bb = b * 8 + 4;
                    int best = 0, bestD = Integer.MAX_VALUE;
                    for (int i = 0; i < 256; i++) {
                        int c = palette[i];
                        int dr = ((c >> 16) & 255) - rr, dg = ((c >> 8) & 255) - gg, db = (c & 255) - bb;
                        int d = dr * dr * 3 + dg * dg * 4 + db * db * 2;
                        if (d < bestD) { bestD = d; best = i; }
                    }
                    lut[(r << 10) | (g << 5) | b] = (byte) best;
                }
        writeHeader();
    }

    /** Fixed palette: the exact colours we draw with first, then a colour cube for antialiased edges. */
    public static int[] palette(int[] exact) {
        int[] p = new int[256];
        int n = 0;
        for (int c : exact) if (n < 256) p[n++] = c & 0xFFFFFF;
        for (int i = 0; i < 16 && n < 256; i++) { int v = i * 17; p[n++] = (v << 16) | (v << 8) | v; } // greys
        outer:
        for (int r = 0; r < 6; r++)
            for (int g = 0; g < 6; g++)
                for (int b = 0; b < 6; b++) {
                    if (n >= 256) break outer;
                    p[n++] = ((r * 51) << 16) | ((g * 51) << 8) | (b * 51);
                }
        return p;
    }

    private void writeShort(int v) throws IOException { out.write(v & 255); out.write((v >> 8) & 255); }

    private void writeHeader() throws IOException {
        out.write("GIF89a".getBytes("US-ASCII"));
        writeShort(w);
        writeShort(h);
        out.write(0xF7); // global colour table, 8 bits
        out.write(0);
        out.write(0);
        for (int c : palette) { out.write((c >> 16) & 255); out.write((c >> 8) & 255); out.write(c & 255); }
        // loop forever
        out.write(0x21); out.write(0xFF); out.write(11);
        out.write("NETSCAPE2.0".getBytes("US-ASCII"));
        out.write(3); out.write(1); writeShort(0); out.write(0);
    }

    /** Adds a frame shown for delayMs milliseconds. */
    public void frame(int[] argb, int delayMs) throws IOException {
        byte[] idx = new byte[w * h];
        for (int i = 0; i < idx.length; i++) {
            int c = argb[i];
            idx[i] = lut[(((c >> 19) & 31) << 10) | (((c >> 11) & 31) << 5) | ((c >> 3) & 31)];
        }
        out.write(0x21); out.write(0xF9); out.write(4);
        out.write(0x04); // disposal: leave in place
        writeShort(Math.max(2, delayMs / 10));
        out.write(0); out.write(0);
        out.write(0x2C);
        writeShort(0); writeShort(0); writeShort(w); writeShort(h);
        out.write(0);
        lzw(idx);
    }

    public void finish() throws IOException {
        out.write(0x3B);
        out.flush();
    }

    // ---------- LZW ----------
    private final byte[] block = new byte[255];
    private int blockLen, bitBuf, bitCount;

    private void emit(int code, int size) throws IOException {
        bitBuf |= code << bitCount;
        bitCount += size;
        while (bitCount >= 8) {
            block[blockLen++] = (byte) (bitBuf & 255);
            bitBuf >>>= 8;
            bitCount -= 8;
            if (blockLen == 255) { out.write(255); out.write(block, 0, 255); blockLen = 0; }
        }
    }

    private void lzw(byte[] data) throws IOException {
        final int minSize = 8, clear = 256, eoi = 257;
        out.write(minSize);
        blockLen = 0; bitBuf = 0; bitCount = 0;
        final int HSIZE = 5003;
        int[] hashKey = new int[HSIZE];
        int[] hashCode = new int[HSIZE];
        java.util.Arrays.fill(hashKey, -1);
        int size = minSize + 1, next = eoi + 1;
        emit(clear, size);
        int prefix = data[0] & 255;
        for (int i = 1; i < data.length; i++) {
            int c = data[i] & 255;
            int key = (prefix << 8) | c;
            int hi = (key * 31 + 7) % HSIZE; if (hi < 0) hi += HSIZE;
            boolean found = false;
            while (hashKey[hi] != -1) {
                if (hashKey[hi] == key) { prefix = hashCode[hi]; found = true; break; }
                hi = (hi + 1) % HSIZE;
            }
            if (found) continue;
            emit(prefix, size);
            if (next < 4096) {
                hashKey[hi] = key;
                hashCode[hi] = next++;
                if (next > (1 << size) && size < 12) size++;
            } else {
                emit(clear, size);
                java.util.Arrays.fill(hashKey, -1);
                size = minSize + 1;
                next = eoi + 1;
            }
            prefix = c;
        }
        emit(prefix, size);
        emit(eoi, size);
        if (bitCount > 0) { block[blockLen++] = (byte) (bitBuf & 255); bitBuf = 0; bitCount = 0; }
        if (blockLen > 0) { out.write(blockLen); out.write(block, 0, blockLen); }
        out.write(0);
    }
}
