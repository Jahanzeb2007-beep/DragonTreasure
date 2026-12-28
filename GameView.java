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
    private final Bitmap[] art = new Bitmap[11];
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
            oval(c, cx, cy, 5 * u, 5 * u, 0xFFFFC53D); ball(c, cx, cy, 5 * u);
        }
        for (int i = fly.size() - 1; i >= 0; i--) {
            float[] f = fly.get(i);
            f[0] += f[2] * dt; f[1] += f[3] * dt; f[3] += 180 * u * dt; f[4] -= dt;
            if (f[4] <= 0) { fly.remove(i); continue; }
            oval(c, f[0], f[1], 2.5f * u, 2.5f * u, 0xFFFFD760); ball(c, f[0], f[1], 2.5f * u);
        }
        c.restore();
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

    public GameView(Context c) {
        super(c);
        String[] n = {"game.jpg", "win.jpg", "players.jpg", "i0.png", "i1.png", "i2.png", "i3.png", "i4.png", "i5.png", "i6.png", "i7.png"};
        new Thread(() -> {
            for (int i = 0; i < n.length; i++) {
                try (java.io.InputStream in = c.getAssets().open(n[i])) { art[i] = BitmapFactory.decodeStream(in); }
                catch (java.io.IOException e) { throw new RuntimeException(e); }
                loaded = i + 1;
            }
        }).start();
        for (float[] d : dust) reset(d, rand.nextFloat());
        store = c.getSharedPreferences("dragon", Context.MODE_PRIVATE);
        saved = store.getLong("coins", 12500);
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
        float l = w * 0.12f, top = h * 0.82f, high = w * 0.035f;
        p.setColor(0x44FFFFFF); c.drawRoundRect(l, top, w - l, top + high, high, high, p);
        p.setColor(0xFFFFB020); c.drawRoundRect(l, top, l + (w - 2 * l) * k, top + high, high, high, p);
        p.setColor(Color.WHITE); p.setTextSize(w * 0.04f);
        c.drawText("Loading... " + (int) (k * 100) + "%", cx, top + high * 3, p);
    }

    @Override protected void onDraw(Canvas c) {
        if (!ready) {
            if (start == 0) start = android.os.SystemClock.elapsedRealtime();
            float k = Math.min((android.os.SystemClock.elapsedRealtime() - start) / 3000f, loaded / (float) art.length);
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
                    if (a[5].equals("GO")) spinning = true;
                    p.setTextSize(f(a[3])); p.setColor(Integer.parseInt(a[4])); p.setShadowLayer(4, 0, 2, Color.BLACK);
                    c.drawText(a[5], f(a[1]), f(a[2]) + f(a[3]) * 0.35f, p);
                    break;
            }
        }
        c.restore();
        embers(c, spinning ? 0.02f : 0.004f);
        long now_ = coins();
        if (now_ != saved) { saved = now_; store.edit().putLong("coins", saved).apply(); }
        postInvalidateOnAnimation();
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (!ready || e.getAction() != MotionEvent.ACTION_DOWN) return true;
        if (nap) { napTouch(e.getX(), e.getY()); return true; }
        int r = touch(e.getX() / sx, e.getY() / sy);
        if (r == 1) pool.play(snd[0], 1, 1, 1, 0, 1);
        if (r == 2 && getContext() instanceof Activity) ((Activity) getContext()).finish();
        return true;
    }
}
