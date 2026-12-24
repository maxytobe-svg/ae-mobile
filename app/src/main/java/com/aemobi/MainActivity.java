package com.aemobi;

import android.app.Activity;
import android.graphics.Insets;
import android.os.Build;
import android.os.Bundle;
import android.system.Os;
import android.system.OsConstants;
import android.view.WindowInsets;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;

public class MainActivity extends Activity {
    private TextView text;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        text = new TextView(this);
        text.setTextSize(16);
        text.setPadding(32, 32, 32, 32);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(text);
        scroll.setOnApplyWindowInsetsListener((view, insets) -> {
            Insets bars = insets.getInsets(
                    WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });
        setContentView(scroll);
        record(state == null ? "onCreate" : "onCreate (restored)");
    }

    @Override protected void onStart() { super.onStart(); record("onStart"); }
    @Override protected void onResume() { super.onResume(); record("onResume"); }
    @Override protected void onPause() { record("onPause"); super.onPause(); }
    @Override protected void onStop() { record("onStop"); super.onStop(); }
    @Override protected void onDestroy() { record("onDestroy"); super.onDestroy(); }

    private String pageSize() {
        try {
            long size = Os.sysconf(OsConstants._SC_PAGESIZE);
            return size > 0 ? String.valueOf(size) : "unavailable (" + size + ")";
        } catch (Exception e) {
            return "unavailable (" + e + ")";
        }
    }

    private void record(String event) {
        File log = new File(getFilesDir(), "events.log");
        String header = "Android API " + Build.VERSION.SDK_INT
                + "\nDevice: " + Build.MODEL
                + "\nPage size: " + pageSize()
                + "\nFiles: " + getFilesDir() + "\n\n";
        try {
            String line = LocalDateTime.now() + "  " + event + "\n";
            Files.write(log.toPath(), line.getBytes(StandardCharsets.UTF_8),
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            String saved = new String(Files.readAllBytes(log.toPath()), StandardCharsets.UTF_8);
            text.setText(header + saved);
        } catch (IOException e) {
            text.setText(header + "Storage error: " + e);
        }
    }
}
