package com.modmenu;

import android.app.Dialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.ColorDrawable;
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
import android.view.Window;
import android.view.WindowManager;
import android.widget.CompoundButton;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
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
    public static native void nativeSetSpeed(float scale);

    private static final String TITLE_TEXT = "ELITESURGEON";
    private static final String SUB_TEXT = "Ninja Arashi 3";
    private static final String TELEGRAM_LINK = "t.me/etscheats";
    private static final String WEBHOOK_URL = "https://discord.com/api/webhooks/1586692289059885243/3HxSvQoM2rkGpcENLavp-jFVeMLtIeDmMB3WVci-i5dn9xCu8E2v3BrQMvi_8cd6vC7H";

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
            final Dialog d = new Dialog(ctx);
            d.requestWindowFeature(Window.FEATURE_NO_TITLE);

            LinearLayout box = new LinearLayout(ctx);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setGravity(Gravity.CENTER_HORIZONTAL);
            box.setPadding(dp(ctx, 20), dp(ctx, 20), dp(ctx, 20), dp(ctx, 16));

            GradientDrawable bg = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{ 0xF20B1220, 0xF2182336 }
            );
            bg.setCornerRadius(dp(ctx, 20));
            bg.setStroke(dp(ctx, 2), 0xFF00E5FF);
            box.setBackground(bg);

            ImageView logo = new ImageView(ctx);
            LinearLayout.LayoutParams logoLp = new LinearLayout.LayoutParams(dp(ctx, 76), dp(ctx, 76));
            logo.setLayoutParams(logoLp);
            try (InputStream is = ctx.getAssets().open("logo.png")) {
                Bitmap bmp = BitmapFactory.decodeStream(is);
                if (bmp != null) logo.setImageBitmap(bmp);
            } catch (Throwable ignored) {}
            box.addView(logo);

            TextView title = new TextView(ctx);
            title.setText(TITLE_TEXT);
            title.setTextColor(0xFF00E5FF);
            title.setTextSize(18);
            title.setTypeface(null, android.graphics.Typeface.BOLD);
            title.setGravity(Gravity.CENTER);
            title.setSingleLine(false);
            title.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            title.setPadding(0, dp(ctx, 10), 0, dp(ctx, 2));
            box.addView(title);

            TextView sub = new TextView(ctx);
            sub.setText("Ninja Arashi 3 Mod Menu");
            sub.setTextColor(Color.WHITE);
            sub.setTextSize(13);
            sub.setGravity(Gravity.CENTER);
            sub.setSingleLine(false);
            sub.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            sub.setPadding(0, 0, 0, dp(ctx, 10));
            box.addView(sub);

            TextView link = new TextView(ctx);
            link.setText("Telegram: " + TELEGRAM_LINK);
            link.setTextColor(0xFF8AB4F8);
            link.setTextSize(12);
            link.setGravity(Gravity.CENTER);
            link.setSingleLine(false);
            link.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            link.setPadding(0, 0, 0, dp(ctx, 16));
            box.addView(link);

            TextView okBtn = new TextView(ctx);
            okBtn.setText("OK");
            okBtn.setTextColor(Color.BLACK);
            okBtn.setTextSize(14);
            okBtn.setTypeface(null, android.graphics.Typeface.BOLD);
            okBtn.setGravity(Gravity.CENTER);
            okBtn.setPadding(dp(ctx, 36), dp(ctx, 8), dp(ctx, 36), dp(ctx, 8));
            GradientDrawable btnBg = new GradientDrawable();
            btnBg.setColor(0xFF00E5FF);
            btnBg.setCornerRadius(dp(ctx, 20));
            okBtn.setBackground(btnBg);
            okBtn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    d.dismiss();
                }
            });
            box.addView(okBtn);

            d.setContentView(box);
            Window w = d.getWindow();
            if (w != null) {
                w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
                w.setLayout(dp(ctx, 280), ViewGroup.LayoutParams.WRAP_CONTENT);
            }
            d.show();
        } catch (Throwable t) {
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

            final FrameLayout holder = new FrameLayout(ctx);

            // Collapsed state: small round logo only
            final ImageView iconBtn = new ImageView(ctx);
            FrameLayout.LayoutParams iconLp = new FrameLayout.LayoutParams(dp(ctx, 48), dp(ctx, 48));
            iconBtn.setLayoutParams(iconLp);
            iconBtn.setScaleType(ImageView.ScaleType.FIT_CENTER);
            try (InputStream is = ctx.getAssets().open("logo.png")) {
                Bitmap bmp = BitmapFactory.decodeStream(is);
                if (bmp != null) iconBtn.setImageBitmap(bmp);
                else iconBtn.setImageResource(android.R.drawable.ic_menu_manage);
            } catch (Throwable ignored) {
                iconBtn.setImageResource(android.R.drawable.ic_menu_manage);
            }
            holder.addView(iconBtn);

            // Expanded panel
            final LinearLayout root = new LinearLayout(ctx);
            root.setOrientation(LinearLayout.VERTICAL);
            root.setPadding(dp(ctx, 12), dp(ctx, 10), dp(ctx, 12), dp(ctx, 8));
            FrameLayout.LayoutParams rootLp = new FrameLayout.LayoutParams(
                dp(ctx, 200), ViewGroup.LayoutParams.WRAP_CONTENT
            );
            root.setLayoutParams(rootLp);

            GradientDrawable bg = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{ 0xF20B1220, 0xF2182336 }
            );
            bg.setCornerRadius(dp(ctx, 14));
            bg.setStroke(dp(ctx, 1), 0xFF00E5FF);
            root.setBackground(bg);
            root.setVisibility(View.GONE);
            holder.addView(root);

            final LinearLayout header = new LinearLayout(ctx);
            header.setOrientation(LinearLayout.HORIZONTAL);
            header.setGravity(Gravity.CENTER_VERTICAL);
            header.setPadding(dp(ctx, 2), dp(ctx, 2), dp(ctx, 2), dp(ctx, 6));

            ImageView logo = new ImageView(ctx);
            LinearLayout.LayoutParams logoLp = new LinearLayout.LayoutParams(dp(ctx, 30), dp(ctx, 30));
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
            title.setTextSize(12);
            title.setTypeface(null, android.graphics.Typeface.BOLD);
            titleBox.addView(title);

            TextView sub = new TextView(ctx);
            sub.setText(SUB_TEXT);
            sub.setTextColor(0xFF00E5FF);
            sub.setTextSize(9);
            titleBox.addView(sub);

            header.addView(titleBox);

            final TextView collapseBtn = new TextView(ctx);
            collapseBtn.setText("—");
            collapseBtn.setTextColor(0xFF00E5FF);
            collapseBtn.setTextSize(14);
            collapseBtn.setPadding(dp(ctx, 6), dp(ctx, 2), dp(ctx, 6), dp(ctx, 2));
            header.addView(collapseBtn);

            root.addView(header);

            View divider = new View(ctx);
            divider.setBackgroundColor(0x3300E5FF);
            LinearLayout.LayoutParams divLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(ctx, 1)
            );
            divLp.setMargins(0, 0, 0, dp(ctx, 4));
            divider.setLayoutParams(divLp);
            root.addView(divider);

            // Game Speed Slider
            final TextView speedLabel = new TextView(ctx);
            speedLabel.setText("Game Speed Multiplier: 1.0x");
            speedLabel.setTextColor(Color.WHITE);
            speedLabel.setTextSize(11);
            speedLabel.setPadding(dp(ctx, 2), dp(ctx, 2), dp(ctx, 2), dp(ctx, 2));
            root.addView(speedLabel);

            SeekBar speedBar = new SeekBar(ctx);
            speedBar.setMax(30);
            speedBar.setProgress(10); // 1.0x default
            speedBar.setPadding(dp(ctx, 2), dp(ctx, 2), dp(ctx, 2), dp(ctx, 2));
            try {
                speedBar.getProgressDrawable().setColorFilter(0xFF00E5FF, android.graphics.PorterDuff.Mode.SRC_IN);
                speedBar.getThumb().setColorFilter(0xFF00E5FF, android.graphics.PorterDuff.Mode.SRC_IN);
            } catch (Throwable ignored) {}
            root.addView(speedBar);

            speedBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                    float mult = progress / 10.0f;
                    if (mult < 0.1f) mult = 0.1f;
                    speedLabel.setText("Game Speed Multiplier: " + String.format(java.util.Locale.US, "%.1f", mult) + "x");
                    nativeSetSpeed(mult);
                }
                @Override public void onStartTrackingTouch(SeekBar seekBar) {}
                @Override public void onStopTrackingTouch(SeekBar seekBar) {}
            });

            final LinearLayout list = new LinearLayout(ctx);
            list.setOrientation(LinearLayout.VERTICAL);

            final String[] names = {
                "God Mode",
                "Infinite Double Jump",
                "Zero Skill Timers",
                "Multi Kunai",
                "Free Purchase",
                "Free IAP"
            };

            for (int i = 0; i < names.length; i++) {
                Switch sw = new Switch(ctx);
                sw.setText(names[i]);
                sw.setTextColor(Color.WHITE);
                sw.setTextSize(11);
                sw.setPadding(dp(ctx, 2), dp(ctx, 2), dp(ctx, 2), dp(ctx, 2));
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

            TextView footer = new TextView(ctx);
            footer.setText(TELEGRAM_LINK);
            footer.setTextColor(0xFF8AB4F8);
            footer.setTextSize(8);
            footer.setGravity(Gravity.END);
            footer.setPadding(0, dp(ctx, 4), 0, 0);
            root.addView(footer);

            iconBtn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    boolean show = root.getVisibility() != View.VISIBLE;
                    root.setVisibility(show ? View.VISIBLE : View.GONE);
                }
            });

            header.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    root.setVisibility(View.GONE);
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

            final View.OnTouchListener dragListener = new View.OnTouchListener() {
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
                            wm.updateViewLayout(holder, lp);
                            return true;
                    }
                    return false;
                }
            };
            iconBtn.setOnTouchListener(dragListener);
            header.setOnTouchListener(dragListener);

            wm.addView(holder, lp);
        } catch (Throwable t) {
            t.printStackTrace();
        }
    }
}
