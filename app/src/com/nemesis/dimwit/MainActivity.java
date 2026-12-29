package com.nemesis.dimwit;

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
        if (getIntent().getBooleanExtra("road", false)) panel.open(2);
    }

    /** opened by a held star key while it was already there */
    @Override protected void onNewIntent(android.content.Intent i) { super.onNewIntent(i); if (i.getBooleanExtra("road", false)) panel.open(2); }

    private final Runnable again = new Runnable() { @Override public void run() { panel.invalidate(); panel.postDelayed(this, 500); } };

    @Override protected void onResume() { super.onResume(); Keeper.open = true; again.run(); }
    @Override protected void onPause() { super.onPause(); Keeper.open = false; panel.removeCallbacks(again); panel.settle(); }
}
