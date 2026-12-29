package com.nemesis.evenlight;

import android.app.Activity;
import android.os.Bundle;
import android.view.Window;

public final class MainActivity extends Activity {
    private Panel panel;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        panel = new Panel(this);
        setContentView(panel);
        Keeper.start(this);
    }

    private final Runnable again = new Runnable() { @Override public void run() { panel.invalidate(); panel.postDelayed(this, 500); } };

    @Override protected void onResume() { super.onResume(); Keeper.open = true; again.run(); }
    @Override protected void onPause() { super.onPause(); Keeper.open = false; panel.removeCallbacks(again); panel.settle(); }
}
