package com.yg.amwidget;

import android.graphics.Bitmap;

/** 液态玻璃：把封面缩成小图做几次盒式模糊，再放大成背景。 */
public final class Glass {
    private static Bitmap sSrc;
    private static Bitmap sOut;

    private Glass() { }

    public static synchronized Bitmap blurCached(Bitmap src) {
        if (src == null) return null;
        if (src == sSrc && sOut != null) return sOut;
        Bitmap out = blur(src, 320);
        sSrc = src;
        sOut = out;
        return out;
    }

    public static Bitmap blur(Bitmap src, int size) {
        if (src == null) return null;
        try {
            final int n = 24;
            Bitmap small = Bitmap.createScaledBitmap(src, n, n, true);
            int[] px = new int[n * n];
            small.getPixels(px, 0, n, 0, 0, n, n);
            px = box(px, n);
            px = box(px, n);
            px = box(px, n);
            Bitmap mid = Bitmap.createBitmap(px, n, n, Bitmap.Config.ARGB_8888);
            return Bitmap.createScaledBitmap(mid, size, size, true);
        } catch (Throwable t) {
            return null;
        }
    }

    private static int[] box(int[] src, int n) {
        int[] dst = new int[src.length];
        for (int y = 0; y < n; y++) {
            for (int x = 0; x < n; x++) {
                int r = 0, g = 0, b = 0, a = 0, c = 0;
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dx = -1; dx <= 1; dx++) {
                        int nx = x + dx, ny = y + dy;
                        if (nx < 0 || ny < 0 || nx >= n || ny >= n) continue;
                        int p = src[ny * n + nx];
                        a += (p >>> 24) & 0xff;
                        r += (p >> 16) & 0xff;
                        g += (p >> 8) & 0xff;
                        b += p & 0xff;
                        c++;
                    }
                }
                dst[y * n + x] = ((a / c) << 24) | ((r / c) << 16) | ((g / c) << 8) | (b / c);
            }
        }
        return dst;
    }
}
