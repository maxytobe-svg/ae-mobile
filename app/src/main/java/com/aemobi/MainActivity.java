package com.aemobi;

import android.app.Activity;
import android.graphics.Insets;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.system.Os;
import android.system.OsConstants;
import android.view.WindowInsets;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

public class MainActivity extends Activity {
    private static final StringBuilder LOG = new StringBuilder();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final List<Process> SLEEPERS = new ArrayList<>();
    private static boolean started;
    private static TextView view;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        TextView text = new TextView(this);
        text.setTextSize(16);
        text.setPadding(32, 32, 32, 32);
        text.setTextIsSelectable(true);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(text);
        scroll.setOnApplyWindowInsetsListener((v, insets) -> {
            Insets bars = insets.getInsets(
                    WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });
        setContentView(scroll);
        view = text;
        view.setText(LOG);

        if (!started) {
            started = true;
            File files = getApplicationContext().getFilesDir();
            File libs = new File(getApplicationInfo().nativeLibraryDir);
            int target = getApplicationInfo().targetSdkVersion;
            new Thread(() -> runTests(files, libs, target)).start();
        }
    }

    private static void log(String line) {
        MAIN.post(() -> {
            LOG.append(line).append('\n');
            if (view != null) view.setText(LOG);
        });
    }

    private static void runTests(File files, File libs, int target) {
        log("Android API " + Build.VERSION.SDK_INT + ", targetSdk " + target);
        log("Device: " + Build.MODEL);
        log("Page size: " + Os.sysconf(OsConstants._SC_PAGESIZE));
        log("");

        File probe = new File(libs, "libprobe.so");
        File library = new File(libs, "libprobeload.so");
        if (!probe.exists() || !library.exists()) {
            log("STOP: program=" + probe.exists() + ", library=" + library.exists()
                    + " in " + libs);
            return;
        }
        String p = probe.getPath();

        log("1. exec nativeLibraryDir: " + exec(p, "info"));

        try {
            File copy = copy(probe, new File(files, "probe_exec"));
            copy.setExecutable(true);
            log("2. exec app files: " + exec(copy.getPath(), "info"));
            log("3. linker64 + app files: "
                    + exec("/system/bin/linker64", copy.getPath(), "info"));

            log("4a. System.load from APK (control): " + load(library));
            File ro = copy(library, new File(files, "load_ro.so"));
            ro.setReadOnly();
            log("4b. System.load read-only copy: " + load(ro));
            File rw = copy(library, new File(files, "load_rw.so"));
            rw.setWritable(true);
            log("4c. System.load writable copy: " + load(rw));

            File dro = copy(library, new File(files, "dl_ro.so"));
            dro.setReadOnly();
            log("5a. dlopen read-only copy: " + exec(p, "dlopen", dro.getPath()));
            File drw = copy(library, new File(files, "dl_rw.so"));
            drw.setWritable(true);
            log("5b. dlopen writable copy: " + exec(p, "dlopen", drw.getPath()));
        } catch (IOException e) {
            log("Copy error: " + e);
        }

        log("6. JIT (RW then RX): " + exec(p, "jit"));
        log("7. JIT (RWX): " + exec(p, "rwx"));
        log("8. map app file as code: "
                + exec(p, "map", new File(files, "map.bin").getPath()));
        log("9. map, modify, execute: "
                + exec(p, "mapmod", new File(files, "mapmod.bin").getPath()));

        startSleepers(p);
    }

    private static File copy(File from, File to) throws IOException {
        Files.deleteIfExists(to.toPath());
        Files.copy(from.toPath(), to.toPath());
        return to;
    }

    private static String load(File lib) {
        try {
            System.load(lib.getPath());
            return "OK";
        } catch (Throwable e) {
            return "FAIL " + e.getMessage();
        }
    }

    private static String exec(String... command) {
        try {
            Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
            if (!process.waitFor(10, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                return "FAIL timeout";
            }
            try (InputStream in = process.getInputStream()) {
                String out = new String(in.readAllBytes(), StandardCharsets.UTF_8).trim();
                int code = process.exitValue();
                return code == 0 ? out : out + " [exit " + code + "]";
            }
        } catch (IOException e) {
            return "FAIL " + e.getMessage();
        } catch (InterruptedException e) {
            return "FAIL interrupted";
        }
    }

    private static void startSleepers(String probe) {
        try {
            for (int i = 0; i < 5; i++) {
                SLEEPERS.add(new ProcessBuilder(probe, "sleep").start());
            }
        } catch (IOException e) {
            log("10. start error: " + e.getMessage());
        }
        log("10. started processes: " + SLEEPERS.size() + "/5 (wait 3 minutes)");
        MAIN.postDelayed(() -> countSleepers("1 min"), 60_000);
        MAIN.postDelayed(() -> {
            countSleepers("3 min");
            for (Process process : SLEEPERS) process.destroy();
            log("DONE");
        }, 180_000);
    }

    private static void countSleepers(String when) {
        int alive = 0;
        for (Process process : SLEEPERS) {
            if (process.isAlive()) alive++;
        }
        log("10. alive after " + when + ": " + alive + "/" + SLEEPERS.size());
    }
}
