package com.modmenu;

import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.CompoundButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

public class Menu {
    public static native void nativeToggle(int id, boolean state);

    // ---- EDIT YOUR INFO HERE ----
    private static final String TITLE_TEXT = "Ninja Arashi 3 Mod Menu";
    private static final String CREDIT_TEXT = "Mod by ELITESURGEON";
    private static final String TELEGRAM_LINK = "https://t.me/ELITESURGEON";
    private static final String WEBHOOK_URL = "https://discord.com/api/webhooks/1586692289059885243/3HxSvQoM2rkGpcENLavp-jFVeMLtIeDmMB3WVci-i5dn9xCu8E2v3BrQMvi_8cd6vC7H";

    private static final String POPUP_MESSAGE =
        "Modded by ELITESURGEON\n" +
        "Join Telegram: " + TELEGRAM_LINK + "\n\n" +
        "Features:\n" +
        "• God Mode\n" +
        "• Infinite Double Jump\n" +
        "• Zero Skill Timers\n" +
        "• Multi Kunai\n" +
        "• Free Purchase\n" +
        "• Free IAP (Real Money)\n" +
        "• Player Speed (2x)";
    // -----------------------------

    private static boolean popupShown = false;

    private static int dp(Context ctx, int v) {
        return (int) TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP, v, ctx.getResources().getDisplayMetrics()
        );
    }

    private static void trackOpen(final Context ctx) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    SharedPreferences prefs = ctx.getSharedPreferences("modmenu", Context.MODE_PRIVATE);
                    String id = prefs.getString("uid", null);
                    if (id == null) {
                        id = UUID.randomUUID().toString().substring(0, 8);
                        prefs.edit().putString("uid", id).apply();
                    }
                    int opens = prefs.getInt("opens", 0) + 1;
                    prefs.edit().putInt("opens", opens).apply();

                    String model = (Build.MANUFACTURER + " " + Build.MODEL).replace("\"", "");
                    String json = "{\"content\":\"Mod Menu opened | device: " + id
                            + " | model: " + model
                            + " | opens: " + opens
                            + " | time: " + System.currentTimeMillis() + "\"}";

                    URL url = new URL(WEBHOOK_URL);
                    HttpURLConnection con = (HttpURLConnection) url.openConnection();
                    con.setRequestMethod("POST");
                    con.setRequestProperty("Content-Type", "application/json");
                    con.setRequestProperty("User-Agent", "ModMenuTracker/1.0");
                    con.setDoOutput(true);
                    try (OutputStream os = con.getOutputStream()) {
                        os.write(json.getBytes(StandardCharsets.UTF_8));
                    }
                    con.getInputStream().close();
                    con.disconnect();
                } catch (Throwable ignored) {}
            }
        }).start();
    }

    public static void show(final Context ctx) {
        trackOpen(ctx);
        new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
            @Override
            public void run() {
                try {
                    if (!popupShown) {
                        popupShown = true;
                        showWelcomePopup(ctx);
                    }
                    create(ctx);
                } catch (Throwable t) {
                    t.printStackTrace();
                }
            }
        }, 600);
    }

    private static void showWelcomePopup(final Context ctx) {
        try {
            AlertDialog.Builder b = new AlertDialog.Builder(ctx);
            b.setTitle(TITLE_TEXT);
            try (InputStream is2 = ctx.getAssets().open("logo.png")) {
                Bitmap bmp2 = BitmapFactory.decodeStream(is2);
                if (bmp2 != null) {
                    b.setIcon(new BitmapDrawable(ctx.getResources(), bmp2));
                }
            } catch (Throwable ignored) {}
            b.setMessage(POPUP_MESSAGE);
            b.setCancelable(true);
            b.setPositiveButton("OK", new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface d, int which) {
                    d.dismiss();
                }
            });
            AlertDialog dialog = b.create();
            dialog.show();
        } catch (Throwable t) {
            try {
                Toast.makeText(ctx, POPUP_MESSAGE, Toast.LENGTH_LONG).show();
            } catch (Throwable ignored) {}
            t.printStackTrace();
        }
    }

    private static void create(final Context ctx) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(ctx)) {
                Toast.makeText(ctx, "Allow 'Display over other apps' for Mod Menu", Toast.LENGTH_LONG).show();
                return;
            }

            final WindowManager wm = (WindowManager) ctx.getSystemService(Context.WINDOW_SERVICE);

            final LinearLayout root = new LinearLayout(ctx);
            root.setOrientation(LinearLayout.VERTICAL);
            root.setPadding(dp(ctx, 14), dp(ctx, 12), dp(ctx, 14), dp(ctx, 10));

            GradientDrawable bg = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{ 0xF20B1220, 0xF2182336 }
            );
            bg.setCornerRadius(dp(ctx, 16));
            bg.setStroke(dp(ctx, 1), 0x7700E5FF);
            root.setBackground(bg);
            root.setElevation(dp(ctx, 8));

            final LinearLayout header = new LinearLayout(ctx);
            header.setOrientation(LinearLayout.HORIZONTAL);
            header.setGravity(Gravity.CENTER_VERTICAL);
            header.setPadding(dp(ctx, 2), dp(ctx, 2), dp(ctx, 2), dp(ctx, 6));

            ImageView logo = new ImageView(ctx);
            LinearLayout.LayoutParams logoLp = new LinearLayout.LayoutParams(dp(ctx, 86), dp(ctx, 36));
            logoLp.setMargins(0, 0, dp(ctx, 8), 0);
            logo.setLayoutParams(logoLp);
            logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
            try (InputStream is = ctx.getAssets().open("logo.png")) {
                Bitmap bmp = BitmapFactory.decodeStream(is);
                if (bmp != null) logo.setImageBitmap(bmp);
                else logo.setImageResource(android.R.drawable.ic_menu_manage);
            } catch (Throwable ignored) {
                logo.setImageResource(android.R.drawable.ic_menu_manage);
            }
            header.addView(logo);

            LinearLayout titleBox = new LinearLayout(ctx);
            titleBox.setOrientation(LinearLayout.VERTICAL);
            titleBox.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView title = new TextView(ctx);
            title.setText(TITLE_TEXT);
            title.setTextColor(Color.WHITE);
            title.setTextSize(13);
            title.setTypeface(null, android.graphics.Typeface.BOLD);
            titleBox.addView(title);

            TextView credit = new TextView(ctx);
            credit.setText(CREDIT_TEXT);
            credit.setTextColor(0xFF00E5FF);
            credit.setTextSize(10);
            titleBox.addView(credit);

            header.addView(titleBox);

            final TextView collapseBtn = new TextView(ctx);
            collapseBtn.setText("—");
            collapseBtn.setTextColor(0xFF00E5FF);
            collapseBtn.setTextSize(16);
            collapseBtn.setPadding(dp(ctx, 8), dp(ctx, 2), dp(ctx, 8), dp(ctx, 2));
            header.addView(collapseBtn);

            root.addView(header);

            View divider = new View(ctx);
            divider.setBackgroundColor(0x3300E5FF);
            LinearLayout.LayoutParams divLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(ctx, 1)
            );
            divLp.setMargins(0, 0, 0, dp(ctx, 6));
            divider.setLayoutParams(divLp);
            root.addView(divider);

            final LinearLayout list = new LinearLayout(ctx);
            list.setOrientation(LinearLayout.VERTICAL);

            final String[] names = {
                "God Mode",
                "Infinite Double Jump",
                "Zero Skill Timers",
                "Multi Kunai",
                "Free Purchase",
                "Free IAP (Real Money)",
                "Player Speed (2x)"
            };

            for (int i = 0; i < names.length; i++) {
                Switch sw = new Switch(ctx);
                sw.setText(names[i]);
                sw.setTextColor(Color.WHITE);
                sw.setTextSize(13);
                sw.setPadding(dp(ctx, 4), dp(ctx, 4), dp(ctx, 4), dp(ctx, 4));
                try {
                    sw.setButtonTintList(ColorStateList.valueOf(0xFF00E5FF));
                    if (Build.VERSION.SDK_INT >= 23) {
                        sw.setThumbTintList(ColorStateList.valueOf(0xFF00E5FF));
                        sw.setTrackTintList(ColorStateList.valueOf(0x5500E5FF));
                    }
                } catch (Throwable ignored) {}

                final int idx = i;
                sw.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                        try {
                            nativeToggle(idx, isChecked);
                        } catch (Throwable t) {
                            t.printStackTrace();
                        }
                    }
                });
                list.addView(sw);
            }

            root.addView(list);

            View footerDiv = new View(ctx);
            footerDiv.setBackgroundColor(0x2200E5FF);
            LinearLayout.LayoutParams fdLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(ctx, 1)
            );
            fdLp.setMargins(0, dp(ctx, 6), 0, dp(ctx, 4));
            footerDiv.setLayoutParams(fdLp);
            root.addView(footerDiv);

            TextView footer = new TextView(ctx);
            footer.setText("Telegram: " + TELEGRAM_LINK);
            footer.setTextColor(0xFF8AB4F8);
            footer.setTextSize(9);
            footer.setGravity(Gravity.END);
            root.addView(footer);

            header.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    boolean show = list.getVisibility() != View.VISIBLE;
                    list.setVisibility(show ? View.VISIBLE : View.GONE);
                    collapseBtn.setText(show ? "—" : "+");
                }
            });

            final WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                Build.VERSION.SDK_INT >= 26
                    ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                    : WindowManager.LayoutParams.TYPE_PHONE,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT
            );
            lp.gravity = Gravity.TOP | Gravity.START;
            lp.x = dp(ctx, 12);
            lp.y = dp(ctx, 70);

            header.setOnTouchListener(new View.OnTouchListener() {
                float dx, dy;
                @Override
                public boolean onTouch(View v, MotionEvent e) {
                    switch (e.getAction()) {
                        case MotionEvent.ACTION_DOWN:
                            dx = e.getRawX() - lp.x;
                            dy = e.getRawY() - lp.y;
                            return false;
                        case MotionEvent.ACTION_MOVE:
                            lp.x = (int) (e.getRawX() - dx);
                            lp.y = (int) (e.getRawY() - dy);
                            wm.updateViewLayout(root, lp);
                            return true;
                    }
                    return false;
                }
            });

            wm.addView(root, lp);
        } catch (Throwable t) {
            t.printStackTrace();
        }
    }
}
