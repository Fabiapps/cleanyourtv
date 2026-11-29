package com.gathin.tvhome.mein;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.BitmapDrawable;
import android.os.Bundle;

import com.gathin.tvhome.MeinBridge;
import com.gathin.tvhome.R;

/** mein-launcher: der neue Startbildschirm (DESIGN.md). Schritt 1: nur das Wallpaper. */
public class HomeActivity extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inScaled = false;
        Bitmap wallpaper = BitmapFactory.decodeResource(getResources(), R.drawable.mein_wallpaper, o);
        getWindow().setBackgroundDrawable(new BitmapDrawable(getResources(), wallpaper));
    }

    @Override
    protected void onResume() {
        super.onResume();
        MeinBridge.setHomeInFront(true);
    }

    @Override
    protected void onPause() {
        MeinBridge.setHomeInFront(false);
        super.onPause();
    }
}
