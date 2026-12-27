package com.modmenu;

import android.content.Context;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

public class Menu {
    public static native void nativeToggle(int id, boolean state);

    public static void show(final Context ctx) {
        new Handler(Looper.getMainLooper()).post(new Runnable() {
            @Override
            public void run() {
                try {
                    create(ctx);
                } catch (Throwable t) {
                    t.printStackTrace();
                }
            }
        });
    }

    private static void create(final Context ctx) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(ctx)) {
                Toast.makeText(ctx, "Grant 'Display over other apps' for Mod Menu", Toast.LENGTH_LONG).show();
                return;
            }

            final WindowManager wm = (WindowManager) ctx.getSystemService(Context.WINDOW_SERVICE);
            final LinearLayout root = new LinearLayout(ctx);
            root.setOrientation(LinearLayout.VERTICAL);
            root.setBackgroundColor(0xCC000000);
            root.setPadding(30, 20, 30, 20);

            final LinearLayout list = new LinearLayout(ctx);
            list.setOrientation(LinearLayout.VERTICAL);

            TextView title = new TextView(ctx);
            title.setText("Ninja Arashi 3 Mod Menu [Tap to Hide]");
            title.setTextColor(Color.WHITE);
            title.setTextSize(14);
            title.setPadding(10, 10, 10, 10);

            final String[] names = {
                "God Mode (Unlimited HP)",
                "Infinite Double Jump",
                "Zero Skill Timers (Dash/Bush/Log)",
                "Multi Kunai (Power Card Spam)",
                "Free Purchase (Unlimited Currency)"
            };

            for (int i = 0; i < names.length; i++) {
                CheckBox cb = new CheckBox(ctx);
                cb.setText(names[i]);
                cb.setTextColor(Color.WHITE);
                cb.setTextSize(13);
                final int idx = i;
                cb.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                        nativeToggle(idx, isChecked);
                    }
                });
                list.addView(cb);
            }

            root.addView(title);
            root.addView(list);

            title.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    list.setVisibility(list.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE);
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
            lp.x = 30;
            lp.y = 120;

            title.setOnTouchListener(new View.OnTouchListener() {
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
