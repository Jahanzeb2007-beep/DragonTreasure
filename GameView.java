package com.dragontreasure.game;

import android.app.Activity;
import android.content.*;
import android.graphics.*;
import android.media.*;
import android.view.*;

public class GameView extends View {
    static { System.loadLibrary("dragon"); }
    static native void load(long coins);
    static native long coins();
    static native String step(double dt);
    static native int touch(float x, float y);

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Bitmap[] art = new Bitmap[12];
    private final SharedPreferences store;
    private final SoundPool pool = new SoundPool.Builder().setMaxStreams(6).build();
    private final int[] snd = new int[5];
    private long prev, saved;
    private float sx = 1, sy = 1;

    // loading + 3D effects
    private volatile int loaded;
    private long start;
    private boolean ready, spinning;
    private float tilt;
    private final Camera cam = new Camera();
    private final Matrix m = new Matrix(), sm = new Matrix();
    private final RadialGradient gloss = new RadialGradient(-0.3f, -0.35f, 1.3f,
        new int[]{0x99FFFFFF, 0x00FFFFFF, 0x88000000}, new float[]{0, 0.45f, 1}, Shader.TileMode.CLAMP);
    private final float[][] dust = new float[90][3]; // x, y, depth
    private final java.util.Random rand = new java.util.Random();

    // Dragon ki Neend: take gold while the dragon snores, run before it wakes
    private boolean nap = true;
    private float noise, phase, shake, woke, time = 60;
    private int loot, bank, combo, best = -1;
    private String msg = "Jab ZZZ dikhe tab khazana chhuo!";
    private final java.util.ArrayList<float[]> fly = new java.util.ArrayList<>();

    private boolean snoring() { return Math.sin(phase) > 0; }
    private void play(int i, float rate) { pool.play(snd[i], 1, 1, 1, 0, rate); }
    private void oval(Canvas c, float x, float y, float rx, float ry, int col) {
        p.setColor(col); c.drawOval(x - rx, y - ry, x + rx, y + ry, p);
    }
    private void tri(Canvas c, int col, float... v) {
        Path path = new Path(); path.moveTo(v[0], v[1]); path.lineTo(v[2], v[3]); path.lineTo(v[4], v[5]); path.close();
        p.setColor(col); c.drawPath(path, p);
    }
    private void label(Canvas c, String t, float x, float y, float size, int col) {
        p.setColor(col); p.setTextSize(size); c.drawText(t, x, y, p);
    }

    private void napGame(Canvas c, float dt) {
        float w = getWidth(), h = getHeight(), u = w / 100;
        boolean over = time <= 0;
        if (!over) {
            time -= dt;
            phase += dt * (2.2f + bank / 3000f);
            noise = Math.max(0, noise - dt * 4);
            if (time <= 0) {
                time = 0; loot = 0; play(3, 1);
                if (bank > best) { best = bank; store.edit().putInt("napBest", best).apply(); }
            }
        }
        woke = Math.max(0, woke - dt); shake = Math.max(0, shake - dt * 3);
        boolean safe = snoring();
        float breath = (float) Math.sin(phase);
        c.drawColor(woke > 0 ? 0xFF4A0A12 : 0xFF150833);
        c.save();
        c.translate((rand.nextFloat() - 0.5f) * shake * 6 * u, (rand.nextFloat() - 0.5f) * shake * 6 * u);
        embers(c, woke > 0 ? 0.03f : 0.003f);
        float x = w / 2, y = h * 0.42f, b = 1 + breath * 0.05f;
        // wings, body, head
        float lift = (woke > 0 ? 18 : 4 * breath) * u;
        tri(c, 0xFF6B1F7A, x - 15 * u, y, x - 48 * u, y - 22 * u - lift, x - 38 * u, y + 12 * u);
        tri(c, 0xFF6B1F7A, x + 15 * u, y, x + 48 * u, y - 22 * u - lift, x + 38 * u, y + 12 * u);
        oval(c, x, y + 6 * u, 30 * u * b, 21 * u * b, 0xFF2E9E6B);
        oval(c, x, y + 11 * u, 18 * u * b, 13 * u * b, 0xFFF2C66D);
        float hy = y - 15 * u - breath * u;
        tri(c, 0xFFFFE9B0, x - 14 * u, hy - 6 * u, x - 20 * u, hy - 24 * u, x - 5 * u, hy - 11 * u);
        tri(c, 0xFFFFE9B0, x + 14 * u, hy - 6 * u, x + 20 * u, hy - 24 * u, x + 5 * u, hy - 11 * u);
        oval(c, x, hy, 18 * u, 14 * u, 0xFF37B87C);
        ball(c, x, hy, 14 * u);
        for (int d = -1; d <= 1; d += 2) {
            float ex = x + d * 7 * u;
            if (woke > 0 || noise > 75) { oval(c, ex, hy - 2 * u, 4 * u, 3.5f * u, 0xFFFFE000); oval(c, ex, hy - 2 * u, u, 3 * u, 0xFF000000); }
            else oval(c, ex, hy - 2 * u, 4 * u, 0.6f * u, 0xFF0B3D28);
            oval(c, x + d * 3 * u, hy + 7 * u, u, u, 0xFF0B3D28);
        }
        if (safe && woke <= 0 && !over)
            for (int i = 0; i < 3; i++) {
                float k = (phase / 3 + i / 3f) % 1;
                label(c, "Z", x + 20 * u + k * 18 * u, hy - k * 24 * u, (4 + 6 * k) * u, 0xFF9FE8FF);
            }
        // treasure pile
        float ty = h * 0.66f;
        for (int i = 0; i < 24; i++) {
            float cx = x + (i % 8 - 3.5f) * 8 * u + (i / 8) * 2 * u, cy = ty + 6 * u - (i / 8) * 5 * u;
            gem(c, cx, cy, 4.5f * u);
        }
        for (int i = fly.size() - 1; i >= 0; i--) {
            float[] f = fly.get(i);
            f[0] += f[2] * dt; f[1] += f[3] * dt; f[3] += 180 * u * dt; f[4] -= dt;
            if (f[4] <= 0) { fly.remove(i); continue; }
            gem(c, f[0], f[1], 2.5f * u);
        }
        c.restore();
        box(c, 3 * u, h * 0.015f, 22 * u, h * 0.048f, 0xFFB0207A);
        label(c, "X Exit", 12.5f * u, h * 0.039f, 4 * u, Color.WHITE);
        label(c, "Time " + (int) Math.ceil(time) + "   Bank " + bank + "   Best " + best, x, h * 0.07f, 4.5f * u, 0xFFFFFFFF);
        label(c, "Haath mein: " + loot + (combo > 1 ? "  x" + Math.min(combo, 5) : ""), x, h * 0.12f, 6 * u, 0xFFFFD760);
        p.setColor(0x44FFFFFF); c.drawRoundRect(10 * u, h * 0.15f, 90 * u, h * 0.15f + 3 * u, 2 * u, 2 * u, p);
        p.setColor(noise > 70 ? 0xFFFF4040 : 0xFF40E090); c.drawRoundRect(10 * u, h * 0.15f, (10 + 0.8f * noise) * u, h * 0.15f + 3 * u, 2 * u, 2 * u, p);
        label(c, over ? "Khel khatam! Score " + bank + " - chhuo, dobara" : msg, x, h * 0.76f, 4.2f * u, safe ? 0xFF90EE90 : 0xFFFF9090);
        p.setColor(0xFFFFB020); c.drawRoundRect(15 * u, h * 0.80f, 85 * u, h * 0.87f, 6 * u, 6 * u, p);
        label(c, "BHAAGO! (bank)", x, h * 0.845f, 5.5f * u, 0xFF2A0A00);
        label(c, "Classic table >", x, h * 0.94f, 4 * u, 0xFFB9A8E8);
    }

    private void napTouch(float x, float y) {
        float w = getWidth(), h = getHeight(), u = w / 100;
        if (y < h * 0.055f && x < 25 * u) { exit(); return; }
        if (y > h * 0.90f) { nap = false; prev = 0; return; }
        if (time <= 0) { time = 60; bank = loot = combo = 0; noise = woke = 0; return; }
        if (woke > 0) return;
        if (y > h * 0.79f && y < h * 0.89f) {
            if (loot > 0) { bank += loot; loot = combo = 0; noise = 0; msg = "Khazana mehfooz!"; play(3, 1.2f); }
        } else if (y > h * 0.55f && y < h * 0.75f) {
            if (snoring()) {
                combo++; loot += 100 * Math.min(combo, 5); noise += 7; msg = "Shabash! Chupke se...";
                play(0, 1 + Math.min(combo, 8) * 0.08f);
                for (int i = 0; i < 8; i++)
                    fly.add(new float[]{x, y, (rand.nextFloat() - 0.5f) * 70 * u, -(40 + rand.nextFloat() * 60) * u, 0.9f});
            } else { combo = 0; noise += 34; shake = 0.5f; msg = "Shhh! Dragon hil gaya!"; play(1, 0.7f); }
            if (noise >= 100) { loot = combo = 0; noise = 0; woke = 1.8f; shake = 1.5f; msg = "DRAGON JAAG GAYA!"; play(4, 1); }
        }
    }

    private boolean table;
    private String ruby = "";
    private static final int[] GIFT = {50000, 100000, 500000}, NEED = {0, 1000, 3000};

    private long today() { return System.currentTimeMillis() / 86400000L; }
    private void exit() { if (getContext() instanceof Activity) ((Activity) getContext()).finishAndRemoveTask(); }
    private void box(Canvas c, float l, float t, float r, float b, int col) {
        p.setStyle(Paint.Style.FILL); p.setColor(0xFFFFC53D); c.drawRoundRect(l - 4, t - 4, r + 4, b + 4, 34, 34, p);
        p.setColor(col); c.drawRoundRect(l, t, r, b, 30, 30, p);
    }
    private void gem(Canvas c, float x, float y, float r) {
        p.setColor(Color.WHITE);
        c.drawBitmap(art[11], null, new RectF(x - r * 1.3f, y - r * 1.3f, x + r * 1.3f, y + r * 1.3f), p);
    }
    // drawn over the background picture, in picture coordinates (941 x 2091)
    private void overlay(Canvas c, long now) {
        p.clearShadowLayer(); p.setStyle(Paint.Style.FILL); p.setColor(Color.BLACK);
        p.setShader(new LinearGradient(0, 0, 0, 230, new int[]{0xFF12052B, 0xFF12052B, 0x0012052B}, null, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, 941, 230, p);
        p.setShader(new LinearGradient(0, 1790, 0, 2091, 0x0012052B, 0xFF12052B, Shader.TileMode.CLAMP));
        c.drawRect(0, 1790, 941, 2091, p);
        p.setShader(null);
        box(c, 230, 90, 710, 180, 0xFF5B1E8C);
        label(c, "DRAGON KI NEEND  >", 470, 150, 40, 0xFFFFE27A);
        box(c, 45, 374, 292, 450, 0xFF2A0F52);
        gem(c, 88, 412, 30);
        label(c, "Game Ruby", 205, 405, 30, Color.WHITE);
        label(c, ruby, 205, 442, 34, 0xFFFFD700);
        float pulse = (float) Math.sin(now / 250.0) * 3;
        box(c, 772 - pulse, 256 - pulse, 914 + pulse, 318 + pulse, 0xFFB0207A);
        label(c, "\u263A 128", 843, 300, 38, Color.WHITE);
        String[] name = {"Daily", "Silver", "Gold"};
        for (int i = 0; i < 3; i++) {
            float l = 40 + i * 300, mid = l + 130;
            boolean taken = store.getLong("gift" + i, 0) == today(), open = !taken && best >= NEED[i];
            box(c, l, 1830, l + 260, 2010, open ? 0xFF7A2AA8 : 0xFF2B1747);
            gem(c, mid, 1875 + (open ? pulse * 2 : 0), 32);
            label(c, name[i] + " +" + GIFT[i] / 1000 + "K", mid, 1950, 32, Color.WHITE);
            label(c, taken ? "Mil gaya" : open ? "CLAIM" : "Neend " + NEED[i], mid, 1993, 30, open ? 0xFF90EE90 : 0xFFB9A8E8);
        }
    }
    private boolean overlayTouch(float x, float y) {
        if (x < 190 && y > 240 && y < 345) { exit(); return true; }
        if (y > 80 && y < 190 && x > 220 && x < 720) { nap = true; prev = 0; return true; }
        if (y > 1825 && y < 2015) {
            int i = Math.max(0, Math.min(2, (int) ((x - 20) / 300)));
            if (store.getLong("gift" + i, 0) != today() && best >= NEED[i]) {
                load(coins() + GIFT[i]);
                store.edit().putLong("gift" + i, today()).apply();
                play(3, 1.2f);
            }
            return true;
        }
        return false;
    }

    private static final String RUBY = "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";

    public GameView(Context c) {
        super(c);
        String[] n = {"game.jpg", "win.jpg", "players.jpg", "i0.png", "i1.png", "i2.png", "i3.png", "i4.png", "i5.png", "i6.png", "i7.png"};
        byte[] icon = android.util.Base64.decode(RUBY, android.util.Base64.DEFAULT);
        art[11] = BitmapFactory.decodeByteArray(icon, 0, icon.length);
        new Thread(() -> {
            for (int i = 0; i < n.length; i++) {
                try (java.io.InputStream in = c.getAssets().open(n[i])) { art[i] = BitmapFactory.decodeStream(in); }
                catch (java.io.IOException e) { throw new RuntimeException(e); }
                loaded = i + 1;
            }
        }).start();
        for (float[] d : dust) reset(d, rand.nextFloat());
        store = c.getSharedPreferences("dragon", Context.MODE_PRIVATE);
        saved = store.getLong("ruby", 10000000);
        load(saved);
        int[] raw = {R.raw.coin, R.raw.tick, R.raw.count, R.raw.win, R.raw.lose};
        for (int i = 0; i < 5; i++) snd[i] = pool.load(c, raw[i], 1);
        p.setTypeface(Typeface.DEFAULT_BOLD);
        p.setTextAlign(Paint.Align.CENTER);
    }

    private static float f(String s) { return Float.parseFloat(s); }

    private void reset(float[] d, float z) {
        d[0] = rand.nextFloat() * 2 - 1; d[1] = rand.nextFloat() * 2 - 1; d[2] = 0.1f + z;
    }

    // embers flying towards the player (perspective = x / depth)
    private void embers(Canvas c, float speed) {
        float w = getWidth(), h = getHeight();
        p.setStyle(Paint.Style.FILL);
        for (float[] d : dust) {
            d[2] -= speed;
            if (d[2] < 0.1f) reset(d, 1);
            float x = w / 2 + d[0] * w * 0.25f / d[2], y = h / 2 + d[1] * h * 0.25f / d[2];
            int a = (int) (200 * Math.max(0, 1.1f - d[2]));
            p.setColor(Color.argb(a, 255, 190, 70));
            c.drawCircle(x, y, Math.min(w * 0.003f / d[2], w * 0.012f), p);
        }
    }

    private void ball(Canvas c, float x, float y, float r) {
        sm.setScale(r, r); sm.postTranslate(x, y);
        gloss.setLocalMatrix(sm);
        p.setShader(gloss); p.setColor(Color.BLACK);
        c.drawCircle(x, y, r, p);
        p.setShader(null);
    }

    private void loading(Canvas c, float k) {
        float w = getWidth(), h = getHeight();
        long t = android.os.SystemClock.elapsedRealtime();
        c.drawColor(0xFF12052B);
        embers(c, 0.008f);
        float r = w * 0.2f, cx = w / 2, cy = h * 0.4f;
        // 3D spinning gold coin
        cam.save(); cam.rotateY((t % 2400) * 0.15f); cam.getMatrix(m); cam.restore();
        m.preTranslate(-cx, -cy); m.postTranslate(cx, cy);
        c.save(); c.concat(m);
        p.setColor(0xFFFFC53D); c.drawCircle(cx, cy, r, p);
        p.setColor(0xFF7A2E0E); c.drawCircle(cx, cy, r * 0.78f, p);
        p.setColor(0xFFFFE27A); p.setTextSize(r * 0.9f);
        c.drawText("DT", cx, cy + r * 0.32f, p);
        ball(c, cx, cy, r);
        c.restore();
        p.setColor(0xFFFFD760); p.setTextSize(w * 0.085f);
        c.drawText("DRAGON TREASURE", cx, h * 0.63f, p);
        p.setTextSize(w * 0.035f); c.drawText("version 4", cx, h * 0.95f, p);
        float l = w * 0.12f, top = h * 0.82f, high = w * 0.035f;
        p.setColor(0x44FFFFFF); c.drawRoundRect(l, top, w - l, top + high, high, high, p);
        p.setColor(0xFFFFB020); c.drawRoundRect(l, top, l + (w - 2 * l) * k, top + high, high, high, p);
        p.setColor(Color.WHITE); p.setTextSize(w * 0.04f);
        c.drawText("Loading... " + (int) (k * 100) + "%", cx, top + high * 3, p);
    }

    @Override protected void onDraw(Canvas c) {
        if (!ready) {
            if (start == 0) start = android.os.SystemClock.elapsedRealtime();
            float k = Math.min((android.os.SystemClock.elapsedRealtime() - start) / 3000f, loaded / 11f);
            loading(c, k);
            ready = k >= 1;
            postInvalidateOnAnimation();
            return;
        }
        long now = android.os.SystemClock.elapsedRealtime();
        double dt = prev > 0 ? Math.min(now - prev, 100) / 1000.0 : 0;
        prev = now;
        if (nap) {
            if (best < 0) best = store.getInt("napBest", 0);
            napGame(c, (float) dt);
            postInvalidateOnAnimation();
            return;
        }
        String frame = step(dt);
        tilt += ((spinning ? 1 : 0) - tilt) * 0.08f;
        spinning = false;
        c.drawColor(0xFF12052B);
        c.save();
        float mx = getWidth() / 2f, my = getHeight() / 2f;
        cam.save();
        cam.rotateX(14 * tilt);
        cam.rotateY((float) Math.sin(now / 350.0) * 7 * tilt);
        cam.getMatrix(m); cam.restore();
        m.preTranslate(-mx, -my); m.postTranslate(mx, my);
        c.concat(m);
        table = false;
        if (best < 0) best = store.getInt("napBest", 0);
        for (String line : frame.split("\n")) {
            String[] a = line.split("\\|", 6);
            p.setStyle(Paint.Style.FILL);
            p.clearShadowLayer();
            switch (a[0]) {
                case "S":
                    pool.play(snd[Integer.parseInt(a[1])], 1, 1, 1, 0, 1);
                    break;
                case "B": {
                    int id = Integer.parseInt(a[1]);
                    float x = f(a[2]), y = f(a[3]), w = f(a[4]), h = f(a[5]);
                    if (id == 0) table = true;
                    if (id < 3) { // full screen background
                        sx = getWidth() / w; sy = getHeight() / h;
                        c.scale(sx, sy);
                    }
                    p.setColor(Color.WHITE);
                    c.drawBitmap(art[id], null, new RectF(x, y, x + w, y + h), p);
                    break;
                }
                case "C":
                    p.setColor(Integer.parseInt(a[4]));
                    c.drawCircle(f(a[1]), f(a[2]), f(a[3]), p);
                    if (f(a[3]) >= 8 && Color.alpha(Integer.parseInt(a[4])) == 255) ball(c, f(a[1]), f(a[2]), f(a[3]));
                    break;
                case "R":
                    p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(f(a[4])); p.setColor(Integer.parseInt(a[5]));
                    c.drawCircle(f(a[1]), f(a[2]), f(a[3]), p);
                    break;
                case "T":
                    if (table && f(a[1]) == 204 && f(a[2]) == 426) { ruby = a[5]; break; }
                    if (a[5].equals("GO")) spinning = true;
                    p.setTextSize(f(a[3])); p.setColor(Integer.parseInt(a[4])); p.setShadowLayer(4, 0, 2, Color.BLACK);
                    c.drawText(a[5], f(a[1]), f(a[2]) + f(a[3]) * 0.35f, p);
                    break;
            }
        }
        if (table) overlay(c, now);
        c.restore();
        embers(c, spinning ? 0.02f : 0.004f);
        long now_ = coins();
        if (now_ != saved) { saved = now_; store.edit().putLong("ruby", saved).apply(); }
        postInvalidateOnAnimation();
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (!ready || e.getAction() != MotionEvent.ACTION_DOWN) return true;
        if (nap) { napTouch(e.getX(), e.getY()); return true; }
        if (table && overlayTouch(e.getX() / sx, e.getY() / sy)) return true;
        int r = touch(e.getX() / sx, e.getY() / sy);
        if (r == 1) pool.play(snd[0], 1, 1, 1, 0, 1);
        if (r == 2 && getContext() instanceof Activity) ((Activity) getContext()).finish();
        return true;
    }
}
