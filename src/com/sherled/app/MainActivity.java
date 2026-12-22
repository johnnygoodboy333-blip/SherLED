package com.sherled.app;

import android.app.Activity;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.Button;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

public class MainActivity extends Activity {

    // Quest 3 (eureka) / 3S (panther) headset LED channels, sysfs brightness 0-255.
    private static final String RED_LED = "/sys/class/leds/red/brightness";
    private static final String GREEN_LED = "/sys/class/leds/green/brightness";
    private static final String BLUE_LED = "/sys/class/leds/blue/brightness";

    private static final String[] ROOT_MANAGER_APPS = {
        "com.sukisu.nova",
        "com.topjohnwu.magisk",
        "eu.chainfire.supersu",
        "com.noshufou.android.su",
        "com.koushikdutta.superuser",
        "com.kingouser.com",
        "me.weishu.kernelsu"
    };

    private static final String[] SU_PATHS = {
        "su",
        "/system/bin/su",
        "/system/xbin/su",
        "/sbin/su",
        "/su/bin/su",
        "/vendor/bin/su",
        "/data/adb/ksu/bin/su",
        "/debug_ramdisk/su"
    };

    private TextView rootStatus, statusLine, colorHex, redVal, greenVal, blueVal;
    private View ledPreview;
    private SeekBar redSeek, greenSeek, blueSeek;
    private Button btnApply, btnRecheck, btnOpenManager;
    private Switch rainbowSwitch;

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private boolean isRooted = false;

    private volatile boolean rainbowOn = false;
    private Process rainbowProc;
    private OutputStream rainbowOut;
    private Thread rainbowThread;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        rootStatus = findViewById(R.id.rootStatus);
        statusLine = findViewById(R.id.statusLine);
        colorHex = findViewById(R.id.colorHex);
        ledPreview = findViewById(R.id.ledPreview);
        redSeek = findViewById(R.id.redSeek);
        greenSeek = findViewById(R.id.greenSeek);
        blueSeek = findViewById(R.id.blueSeek);
        redVal = findViewById(R.id.redVal);
        greenVal = findViewById(R.id.greenVal);
        blueVal = findViewById(R.id.blueVal);
        btnApply = findViewById(R.id.btnApply);
        btnRecheck = findViewById(R.id.btnRecheck);
        btnOpenManager = findViewById(R.id.btnOpenManager);
        rainbowSwitch = findViewById(R.id.rainbowSwitch);

        SharedPreferences prefs = getSharedPreferences("sherled", MODE_PRIVATE);
        redSeek.setProgress(prefs.getInt("r", 59));
        greenSeek.setProgress(prefs.getInt("g", 130));
        blueSeek.setProgress(prefs.getInt("b", 246));
        updatePreviewFromSliders();

        SeekBar.OnSeekBarChangeListener seekListener = new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                updatePreviewFromSliders();
            }
            @Override public void onStartTrackingTouch(SeekBar sb) {}
            @Override public void onStopTrackingTouch(SeekBar sb) {
                applySliderColor();
            }
        };
        redSeek.setOnSeekBarChangeListener(seekListener);
        greenSeek.setOnSeekBarChangeListener(seekListener);
        blueSeek.setOnSeekBarChangeListener(seekListener);

        btnApply.setOnClickListener(v -> applySliderColor());
        btnRecheck.setOnClickListener(v -> checkRoot());

        wirePreset(R.id.presetOff, 0, 0, 0);
        wirePreset(R.id.presetRed, 255, 0, 0);
        wirePreset(R.id.presetGreen, 0, 255, 0);
        wirePreset(R.id.presetBlue, 0, 0, 255);
        wirePreset(R.id.presetCyan, 0, 255, 255);
        wirePreset(R.id.presetPurple, 160, 0, 255);
        wirePreset(R.id.presetOrange, 255, 128, 0);
        wirePreset(R.id.presetWhite, 255, 255, 255);

        rainbowSwitch.setOnCheckedChangeListener((button, checked) -> {
            if (checked) startRainbow(); else stopRainbow();
        });

        checkRoot();
    }

    @Override
    protected void onDestroy() {
        stopRainbow();
        super.onDestroy();
    }

    private void wirePreset(int id, int r, int g, int b) {
        findViewById(id).setOnClickListener(v -> {
            redSeek.setProgress(r);
            greenSeek.setProgress(g);
            blueSeek.setProgress(b);
            updatePreviewFromSliders();
            applyRGB(r, g, b);
        });
    }

    private int[] sliderRGB() {
        return new int[]{redSeek.getProgress(), greenSeek.getProgress(), blueSeek.getProgress()};
    }

    private void updatePreviewFromSliders() {
        int[] rgb = sliderRGB();
        updatePreview(rgb[0], rgb[1], rgb[2]);
    }

    private void updatePreview(int r, int g, int b) {
        ledPreview.setBackgroundColor(Color.rgb(r, g, b));
        colorHex.setText(String.format(Locale.US, "#%02X%02X%02X", r, g, b));
        redVal.setText(String.valueOf(r));
        greenVal.setText(String.valueOf(g));
        blueVal.setText(String.valueOf(b));
    }

    private void applySliderColor() {
        if (rainbowOn) return;
        int[] rgb = sliderRGB();
        getSharedPreferences("sherled", MODE_PRIVATE).edit()
                .putInt("r", rgb[0]).putInt("g", rgb[1]).putInt("b", rgb[2]).apply();
        applyRGB(rgb[0], rgb[1], rgb[2]);
    }

    private void applyRGB(int r, int g, int b) {
        if (!isRooted) {
            setStatus("Not rooted yet - grant root to SherLED, then try again");
            return;
        }
        setStatus("Writing LED color via root...");
        new Thread(() -> {
            boolean ok = tryRunAsRoot(rgbCommand(r, g, b, " && "));
            mainHandler.post(() -> setStatus(ok
                    ? "LED set to " + String.format(Locale.US, "#%02X%02X%02X", r, g, b)
                    : "Write failed - paths missing or SELinux is blocking sysfs writes"));
        }).start();
    }

    private static String rgbCommand(int r, int g, int b, String joiner) {
        return "echo " + r + " > " + RED_LED + joiner
             + "echo " + g + " > " + GREEN_LED + joiner
             + "echo " + b + " > " + BLUE_LED;
    }

    private void startRainbow() {
        if (rainbowOn) return;
        if (!isRooted) {
            setStatus("Not rooted yet - grant root to SherLED, then try again");
            rainbowSwitch.setChecked(false);
            return;
        }
        rainbowOn = true;
        setControlsEnabled(false);
        setStatus("Rainbow running - toggle off to stop");
        rainbowThread = new Thread(() -> {
            try {
                Process proc = null;
                for (String suPath : SU_PATHS) {
                    try {
                        proc = Runtime.getRuntime().exec(new String[]{suPath});
                        break;
                    } catch (Exception ignored) {
                        // next su path
                    }
                }
                if (proc == null) throw new IllegalStateException("no su binary");
                rainbowProc = proc;
                rainbowOut = proc.getOutputStream();

                float hue = 0f;
                while (rainbowOn) {
                    int color = Color.HSVToColor(new float[]{hue, 1f, 1f});
                    int r = Color.red(color), g = Color.green(color), b = Color.blue(color);
                    String line = rgbCommand(r, g, b, "; ") + "\n";
                    rainbowOut.write(line.getBytes(StandardCharsets.UTF_8));
                    rainbowOut.flush();
                    final int fr = r, fg = g, fb = b;
                    mainHandler.post(() -> updatePreview(fr, fg, fb));
                    hue = (hue + 2f) % 360f;
                    Thread.sleep(30);
                }
            } catch (Exception e) {
                if (rainbowOn) {
                    mainHandler.post(() -> {
                        setStatus("Rainbow stopped - root shell closed (" + e.getMessage() + ")");
                        rainbowSwitch.setChecked(false);
                    });
                }
            } finally {
                stopRainbowShell();
            }
        });
        rainbowThread.start();
    }

    private void stopRainbow() {
        rainbowOn = false;
        stopRainbowShell();
        if (rainbowSwitch != null && rainbowSwitch.isChecked()) rainbowSwitch.setChecked(false);
        setControlsEnabled(true);
    }

    private synchronized void stopRainbowShell() {
        try { if (rainbowOut != null) rainbowOut.close(); } catch (Exception ignored) {}
        try { if (rainbowProc != null) rainbowProc.destroy(); } catch (Exception ignored) {}
        rainbowOut = null;
        rainbowProc = null;
    }

    private void setControlsEnabled(boolean enabled) {
        redSeek.setEnabled(enabled);
        greenSeek.setEnabled(enabled);
        blueSeek.setEnabled(enabled);
        btnApply.setEnabled(enabled);
    }

    private void checkRoot() {
        rootStatus.setText("Checking root status...");
        btnOpenManager.setVisibility(View.GONE);
        new Thread(() -> {
            boolean rooted = tryRunAsRoot("id");
            String leds = rooted ? runAsRootCaptureOutput("ls /sys/class/leds") : null;
            String managerPkg = null;
            String managerLabel = null;
            if (!rooted) {
                PackageManager pm = getPackageManager();
                for (String pkg : ROOT_MANAGER_APPS) {
                    try {
                        ApplicationInfo info = pm.getApplicationInfo(pkg, 0);
                        managerPkg = pkg;
                        managerLabel = pm.getApplicationLabel(info).toString();
                        break;
                    } catch (PackageManager.NameNotFoundException ignored) {
                        // keep looking
                    }
                }
            }
            final String foundPkg = managerPkg;
            final String foundLabel = managerLabel;
            final boolean ledOk = leds != null && leds.contains("red") && leds.contains("green") && leds.contains("blue");
            mainHandler.post(() -> {
                isRooted = rooted;
                if (isRooted && ledOk) {
                    rootStatus.setText("ROOTED  \u2014  LED channels found, ready");
                    rootStatus.setBackgroundColor(0xFF0B2A4A);
                    rootStatus.setTextColor(0xFF60A5FA);
                } else if (isRooted) {
                    rootStatus.setText("ROOTED  \u2014  LED channels not found at red/green/blue");
                    rootStatus.setBackgroundColor(0xFF111C2E);
                    rootStatus.setTextColor(0xFFFBBF24);
                } else if (foundPkg != null) {
                    rootStatus.setText(foundLabel + " found, but hasn't granted access yet");
                    rootStatus.setBackgroundColor(0xFF111C2E);
                    rootStatus.setTextColor(0xFFF87171);
                    btnOpenManager.setText(foundLabel.toUpperCase(Locale.US));
                    btnOpenManager.setVisibility(View.VISIBLE);
                    btnOpenManager.setOnClickListener(v -> {
                        android.content.Intent launch = getPackageManager().getLaunchIntentForPackage(foundPkg);
                        if (launch != null) startActivity(launch);
                    });
                } else {
                    rootStatus.setText("NOT ROOTED  \u2014  root with Tiramisu first, then recheck");
                    rootStatus.setBackgroundColor(0xFF111C2E);
                    rootStatus.setTextColor(0xFFF87171);
                }
            });
        }).start();
    }

    private void setStatus(String text) {
        mainHandler.post(() -> statusLine.setText(text));
    }

    private boolean tryRunAsRoot(String cmd) {
        for (String suPath : SU_PATHS) {
            try {
                Process p = Runtime.getRuntime().exec(new String[]{suPath, "-c", cmd});
                if (p.waitFor() == 0) return true;
            } catch (Exception ignored) {
                // next su path
            }
        }
        return false;
    }

    private String runAsRootCaptureOutput(String cmd) {
        for (String suPath : SU_PATHS) {
            try {
                Process p = Runtime.getRuntime().exec(new String[]{suPath, "-c", cmd});
                BufferedReader out = new BufferedReader(new InputStreamReader(p.getInputStream()));
                StringBuilder sb = new StringBuilder();
                String l;
                while ((l = out.readLine()) != null) sb.append(l).append("\n");
                if (p.waitFor() == 0) return sb.toString();
            } catch (Exception ignored) {
                // next su path
            }
        }
        return null;
    }
}
