using Android.Content;
using Android.Graphics;
using Android.Views;
using Android.Media;

namespace DragonTreasure;

public class GameView : View
{
    static readonly int[,] Pos = { {459,465},{715,555},{838,755},{733,975},{478,1075},{222,940},{105,760},{215,565} };
    static readonly int[] Chips = { 100, 500, 1000, 5000 }, ChipX = { 145, 360, 585, 795 };
    readonly Paint p = new(PaintFlags.AntiAlias | PaintFlags.FilterBitmap);
    readonly Bitmap game, win, players;
    readonly Bitmap[] icon = new Bitmap[8];
    readonly ISharedPreferences store;
    readonly ToneGenerator tone = new(Android.Media.Stream.Music, 60);
    readonly Action exit;
    readonly long[] bets = new long[8];
    readonly List<int> last = new();
    readonly string[] names;
    List<(string Name, long Net)> board = new();
    long coins, played, won;
    int chip, result = -1, screen, page;   // screen: 0 game, 1 winners, 2 players
    double t;                              // 0-15 bet, 15-18 spin, 18-24 winners
    long prev;
    float s = 1, ox, oy;

    public GameView(Context c, Action onExit) : base(c)
    {
        exit = onExit;
        Bitmap Load(string n) { using var st = c.Assets.Open(n); return BitmapFactory.DecodeStream(st); }
        game = Load("game.jpg"); win = Load("win.jpg"); players = Load("players.jpg");
        for (int i = 0; i < 8; i++) icon[i] = Load($"i{i}.png");
        store = c.GetSharedPreferences("dragon", FileCreationMode.Private);
        coins = store.GetLong("coins", 12500);
        string[] first = { "Jahanzeb", "Stay Away", "Ali", "Sara", "Ahmed", "Hina" };
        names = Enumerable.Range(0, 127).Select(i => (i < 6 ? first[i] : $"Player {i + 1}") + " (bot)").ToArray();
    }

    long Staked => bets.Sum();
    static string N(long v) => v.ToString("N0");

    void Text(Canvas c, string s_, float x, float y, float size, Color col)
    {
        p.Color = col; p.TextSize = size; p.TextAlign = Paint.Align.Center;
        p.SetTypeface(Typeface.DefaultBold);
        p.SetShadowLayer(4, 0, 2, Color.Black);
        c.DrawText(s_, x, y + size * 0.35f, p);
        p.ClearShadowLayer();
    }

    void Fit(Canvas c, Bitmap b)
    {
        s = Math.Min(Width / (float)b.Width, Height / (float)b.Height);
        ox = (Width - b.Width * s) / 2; oy = (Height - b.Height * s) / 2;
        c.Save(); c.Translate(ox, oy); c.Scale(s, s);
        p.Color = Color.White;
        c.DrawBitmap(b, 0, 0, p);
    }

    void Tick()
    {
        long now = Android.OS.SystemClock.ElapsedRealtime();
        if (prev > 0) t += Math.Min(now - prev, 100) / 1000.0;
        prev = now;
        if (t >= 15 && result < 0) result = Logic.Result(bets, Weights());
        if (t >= 18 && board.Count == 0) Settle();
        if (t >= 24) NewRound();
    }

    double[] Weights() => Logic.Weights(Logic.Day,
        Enumerable.Range(0, 8).Select(i => store.GetInt($"c{Logic.Day - 1}_{i}", 0)).ToArray());

    void Settle()
    {
        played = Staked;
        won = bets[result] * Logic.Mult[result];
        coins += won - played;
        var key = $"c{Logic.Day}_{result}";
        store.Edit().PutLong("coins", coins).PutInt(key, store.GetInt(key, 0) + 1).Apply();
        Array.Clear(bets);
        last.Insert(0, result); if (last.Count > 6) last.RemoveAt(6);
        board = names.Select(n =>
        {
            int pick = Random.Shared.Next(8); long amt = Chips[Random.Shared.Next(3)];
            return (n, pick == result ? amt * Logic.Mult[pick] : -amt);
        }).ToList();
        if (played > 0) board.Add(("You", won > 0 ? won : -played));
        board = board.OrderByDescending(x => x.Net).ToList();
        screen = 1;
        tone.StartTone(won > 0 ? Tone.PropAck : Tone.PropNack, 300);
    }

    void NewRound()
    {
        t = 0; result = -1; board.Clear();
        if (screen == 1) screen = 0;
        if (coins < 100) { coins = 10000; store.Edit().PutLong("coins", coins).Apply(); }
    }

    protected override void OnDraw(Canvas c)
    {
        Tick();
        c.DrawColor(Color.Rgb(25, 8, 55));
        if (screen == 1) DrawWinners(c);
        else if (screen == 2) DrawPlayers(c);
        else DrawGame(c);
        c.Restore();
        PostInvalidateDelayed(33);
    }

    void DrawGame(Canvas c)
    {
        Fit(c, game);
        Text(c, N(board.Count > 0 ? coins : coins - Staked), 204, 217, 32, Color.Gold);
        Text(c, N(board.Count > 0 ? played : Staked), 512, 217, 32, Color.Pink);
        Text(c, N(won), 813, 217, 32, Color.LightGreen);
        Text(c, t < 15 ? $"{(int)Math.Ceiling(15 - t)}s" : "GO", 551, 322, 44, Color.Gold);

        // spin: highlight runs round the ring and stops on the result
        int hi = -1;
        if (result >= 0)
        {
            double k = Math.Min((t - 15) / 2.5, 1);
            hi = (int)((24 + result) * (1 - Math.Pow(1 - k, 3))) % 8;
        }
        for (int i = 0; i < 8; i++)
        {
            int x = Pos[i, 0], y = Pos[i, 1];
            if (i == hi)
            {
                p.SetStyle(Paint.Style.Stroke); p.StrokeWidth = 10; p.Color = Color.Yellow;
                c.DrawCircle(x, y, 82 + 5 * (float)Math.Sin(t * 10), p);
                p.SetStyle(Paint.Style.Fill);
            }
            if (bets[i] > 0)
            {
                p.Color = Color.Gold; c.DrawCircle(x + 74, y - 18, 36, p);
                p.Color = Color.Rgb(30, 15, 50); c.DrawCircle(x + 74, y - 18, 30, p);
                Text(c, bets[i] >= 1000 ? $"{bets[i] / 1000.0:0.#}K" : $"{bets[i]}", x + 74, y - 18, 24, Color.White);
            }
        }
        p.SetStyle(Paint.Style.Stroke); p.StrokeWidth = 8; p.Color = Color.White;
        c.DrawCircle(ChipX[chip], 1335, 70, p);
        p.SetStyle(Paint.Style.Fill);
        for (int i = 0; i < last.Count; i++)
        {
            p.Color = Color.White;
            c.DrawBitmap(icon[last[i]], null, new RectF(190 + i * 115, 1505, 280 + i * 115, 1580), p);
        }
        Text(c, "Practice coins, no cash value. Your picks hit 70% of rounds.", 470, 1645, 24, Color.White);
    }

    void DrawWinners(Canvas c)
    {
        Fit(c, win);
        int[] x = { 515, 231, 802 }, ny = { 573, 595, 595 }, ay = { 637, 652, 652 };
        for (int i = 0; i < 3; i++)
        {
            Text(c, board[i].Name, x[i], ny[i], 24, Color.Rgb(60, 20, 60));
            Text(c, Sign(board[i].Net), x[i] + 25, ay[i], 30, Color.White);
        }
        int[] y = { 778, 887, 994, 1098 };
        for (int i = 0; i < 4; i++)
        {
            var row = board[i + 3];
            Text(c, row.Name, 480, y[i], 30, Color.White);
            Text(c, Sign(row.Net), 750, y[i], 32, row.Net > 0 ? Color.Gold : Color.Rgb(255, 90, 90));
        }
        int rank = board.FindIndex(r => r.Name == "You") + 1;
        Text(c, rank > 0 ? $"You are No. {rank}" : "You did not play", 512, 1283, 52, Color.Gold);
        if (rank > 0) Text(c, $"Played {N(played)}  " + (won > 0 ? $"Won {N(won)}" : "You lost"), 512, 1335, 30, Color.White);
        Text(c, "Other players are computer bots", 540, 1443, 26, Color.White);
    }
    static string Sign(long v) => v > 0 ? "+" + N(v) : "Lost " + N(-v);

    void DrawPlayers(Canvas c)
    {
        Fit(c, players);
        int[] y = { 421, 517, 605, 693, 780, 866, 951, 1034 };
        for (int i = 0; i < 8; i++)
        {
            int n = page * 8 + i;
            if (n > 127) break;
            Text(c, n == 0 ? "You" : $"{n + 1}. {names[n - 1]}", 625, y[i], 28, Color.White);
        }
        Text(c, "128", 820, 311, 34, Color.Gold);
        Text(c, "128", 414, 1144, 46, Color.Gold);
        Text(c, $"Tap list for more ({page + 1}/16). Demo bots, offline.", 606, 1245, 28, Color.White);
    }

    public override bool OnTouchEvent(MotionEvent e)
    {
        if (e.Action != MotionEventActions.Down) return true;
        float x = (e.GetX() - ox) / s, y = (e.GetY() - oy) / s;
        bool Near(int cx, int cy, int r) => (x - cx) * (x - cx) + (y - cy) * (y - cy) < r * r;
        if (screen == 1) { if (Near(955, 180, 70)) screen = 0; }
        else if (screen == 2)
        {
            if (Near(1045, 222, 70)) screen = 0;
            else if (y > 390 && y < 1070) page = (page + 1) % 16;
        }
        else if (x < 180 && y < 120) exit();
        else if (x > 760 && y < 120) { screen = 2; page = 0; }
        else
        {
            for (int i = 0; i < 4; i++) if (Near(ChipX[i], 1335, 85)) chip = i;
            for (int i = 0; i < 8; i++)
                if (t < 15 && Near(Pos[i, 0], Pos[i, 1], 90) && coins - Staked >= Chips[chip])
                {
                    bets[i] += Chips[chip];
                    tone.StartTone(Tone.PropBeep, 80);
                }
        }
        return true;
    }
}
