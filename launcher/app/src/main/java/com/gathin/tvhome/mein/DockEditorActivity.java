package com.gathin.tvhome.mein;

import android.app.Activity;
import android.os.Bundle;
import android.widget.Toast;

/** Platzhalter, folgt im nächsten Teilschritt von Phase 2. */
public class DockEditorActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Toast.makeText(this, "Kommt im nächsten Schritt", Toast.LENGTH_SHORT).show();
        finish();
    }
}
