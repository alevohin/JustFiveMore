package app.vis.timer;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import static android.view.ViewGroup.LayoutParams.*;

final class Ui {
    static final int PAPER = 0xfff6f7f5, MUTED = 0xffa8acae, LIME = 0xffcefa60,
            INK = 0xff101214, CARD = 0xff202326, LINE = 0xff363a3c;
    final Activity context;

    Ui(Activity context) {
        this.context = context;
    }

    int dp(float value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    LinearLayout box(int direction) {
        LinearLayout box = new LinearLayout(context);
        box.setOrientation(direction);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setBaselineAligned(false);
        return box;
    }

    LinearLayout column() { return box(LinearLayout.VERTICAL); }
    LinearLayout row() { return box(LinearLayout.HORIZONTAL); }

    void gap(LinearLayout box, int size) {
        box.addView(new View(context), dp(size), dp(size));
    }

    void stretch(LinearLayout box) {
        box.addView(new View(context), new LinearLayout.LayoutParams(0,0,1));
    }

    LinearLayout.LayoutParams share() {
        return new LinearLayout.LayoutParams(0, WRAP_CONTENT, 1);
    }

    TextView label(String text, int size, int color, boolean bold) {
        TextView view = new TextView(context);
        view.setText(text);
        view.setTextColor(color);
        view.setTextSize(size);
        view.setTypeface(bold ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        view.setLetterSpacing(bold ? -.025f : 0f);
        view.setIncludeFontPadding(false);
        view.setGravity(Gravity.CENTER_VERTICAL);
        return view;
    }

    Drawable background(int color, int radius) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(color);
        bg.setCornerRadius(dp(radius));
        return bg;
    }

    void click(View view, int color, int radius, Runnable action) {
        view.setBackground(new RippleDrawable(ColorStateList.valueOf(0x337f857b),
                background(color, radius), background(PAPER, radius)));
        view.setOnClickListener(v -> action.run());
    }

    Drawable icon(int resource, int color) {
        Drawable icon = context.getDrawable(resource).mutate();
        icon.setTint(color);
        return icon;
    }

    ImageView image(int res, String title, int tint, Runnable action) {
        ImageView view = new ImageView(context);
        view.setImageDrawable(icon(res, tint));
        view.setScaleType(ImageView.ScaleType.CENTER);
        view.setContentDescription(title);
        click(view, 0, 24, action);
        return view;
    }

    TextView button(String title, int icon, int tint, int bg, Runnable action) {
        TextView view = label(title, 15, bg == LIME ? INK : PAPER, true);
        view.setGravity(Gravity.CENTER);
        view.setMinHeight(dp(48));
        view.setPadding(dp(13),0,dp(13),0);
        if (icon != 0) {
            view.setCompoundDrawablesRelativeWithIntrinsicBounds(icon(icon, tint), null, null, null);
            view.setCompoundDrawablePadding(dp(8));
        }
        click(view, bg, 32, action);
        view.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View host,
                    android.view.accessibility.AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName(Button.class.getName());
            }
        });
        return view;
    }

    LinearLayout stats(History.Day day) {
        LinearLayout row = row();
        String[] labels = {"Всего", "Подходы", "Лучший"};
        String[] values = { Times.clock(day.total), Integer.toString(day.entries.size()),
                day.entries.isEmpty() ? "—" : Times.clock(day.best) };
        for (int i = 0; i < 3; i++) {
            if (i > 0) {
                View line = new View(context);
                line.setBackgroundColor(LINE);
                row.addView(line, dp(1), dp(37));
            }
            LinearLayout col = column();
            col.setGravity(Gravity.CENTER);
            col.addView(label(values[i], 24, PAPER, true), WRAP_CONTENT, WRAP_CONTENT);
            gap(col, 3);
            col.addView(label(labels[i], 13, MUTED, false), WRAP_CONTENT, WRAP_CONTENT);
            row.addView(col, share());
        }
        return row;
    }
}
