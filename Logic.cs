namespace DragonTreasure;

// Offline rules: no server. Virtual practice coins only.
public static class Logic
{
    // clockwise from the top
    public static readonly int[] Mult = { 45, 5, 10, 5, 25, 5, 15, 5 };
    public const double WinChance = 0.70;   // chance the result is one of YOUR picks
    public static int Day => (int)(DateTime.Today - new DateTime(2025, 1, 1)).TotalDays;

    // New weights every date; items frequent yesterday become rarer today.
    public static double[] Weights(int day, int[] yesterday)
    {
        var r = new Random(day * 7919);
        double total = Math.Max(1, yesterday.Sum());
        return Mult.Select((m, i) => (1.0 / m) * (0.7 + r.NextDouble() * 0.6) / (1 + 2 * yesterday[i] / total)).ToArray();
    }

    public static int Result(long[] bets, double[] w)
    {
        var all = Enumerable.Range(0, 8).ToList();
        if (bets.Sum() == 0) return Pick(all, w);
        bool win = Random.Shared.NextDouble() < WinChance;
        var pool = all.Where(i => (bets[i] > 0) == win).ToList();
        return Pick(pool.Count > 0 ? pool : all, w);
    }

    static int Pick(List<int> pool, double[] w)
    {
        double x = Random.Shared.NextDouble() * pool.Sum(i => w[i]);
        foreach (var i in pool) if ((x -= w[i]) <= 0) return i;
        return pool[^1];
    }
}
