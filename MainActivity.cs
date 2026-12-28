using Android.App;
using Android.OS;

[assembly: Application(Label = "Dragon Treasure", Icon = "@drawable/icon")]

namespace DragonTreasure;

[Activity(Label = "Dragon Treasure", MainLauncher = true,
    ScreenOrientation = Android.Content.PM.ScreenOrientation.Portrait,
    Theme = "@android:style/Theme.Black.NoTitleBar.Fullscreen")]
public class MainActivity : Activity
{
    protected override void OnCreate(Bundle b)
    {
        base.OnCreate(b);
        SetContentView(new GameView(this, Finish));
    }
}
