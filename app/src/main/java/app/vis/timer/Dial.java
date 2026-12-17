package app.vis.timer;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.SystemClock;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.SeekBar;

import java.util.function.IntConsumer;
import java.util.function.LongConsumer;

@SuppressLint("ViewConstructor") // Created in code with session state and callbacks, never inflated.
final class Dial extends FrameLayout {
    private static final int INK = 0xff141909, LIME = 0xffcefa60;
    private static final Typeface BOLD = Typeface.create("sans-serif", Typeface.BOLD);
    private static final Typeface MEDIUM = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    private final Paint brush = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path play = new Path();
    private final SeekBar slider;
    private final Session session;
    private final long result;
    private long downAt;
    private float downX, downY;
    private int delay;
    private RadialGradient fill;
    private final Runnable held = () -> {
        if (isPressed()) performLongClick();
    };

    Dial(Context context, int seconds, Session active, long duration,
         IntConsumer change, Runnable start, LongConsumer stop) {
        super(context);
        session = active;
        result = duration;
        delay = seconds;
        setWillNotDraw(false);
        setFocusable(result < 0);
        play.moveTo(0, -9);
        play.lineTo(14, 0);
        play.lineTo(0, 9);
        play.close();

        if (active == null && result < 0) {
            setOnClickListener(v -> start.run());
            slider = new SeekBar(context);
            slider.setMax(10);
            slider.setProgress(seconds);
            slider.setContentDescription("Задержка старта в секундах");
            slider.setLayoutDirection(LAYOUT_DIRECTION_LTR);
            slider.setProgressTintList(ColorStateList.valueOf(INK));
            slider.setProgressBackgroundTintList(ColorStateList.valueOf(0x44141909));
            slider.setBackground(null);
            GradientDrawable thumb = new GradientDrawable();
            thumb.setShape(GradientDrawable.OVAL);
            thumb.setColor(INK);
            thumb.setSize(dp(23), dp(23));
            slider.setThumb(thumb);
            slider.setThumbOffset(dp(11.5f));
            slider.setPadding(dp(13), 0, dp(13), 0);
            slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override public void onProgressChanged(SeekBar bar, int value, boolean user) {
                    if (!user) return;
                    delay = value;
                    change.accept(value);
                    updateLabel();
                    invalidate();
                    performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                }
                @Override public void onStartTrackingTouch(SeekBar bar) {}
                @Override public void onStopTrackingTouch(SeekBar bar) {}
            });
            addView(slider);
        } else {
            slider = null;
            if (session != null) {
                setOnLongClickListener(v -> {
                    stop.accept(downAt > 0 ? downAt : SystemClock.elapsedRealtime());
                    return true;
                });
            }
        }
        updateLabel();
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void updateLabel() {
        if (session != null) setContentDescription("Удерживайте, чтобы остановить таймер");
        else if (result >= 0) setContentDescription("Время подхода " + Times.precise(result));
        else setContentDescription("Старт через " + delay + " с");
    }

    @Override public CharSequence getAccessibilityClassName() {
        return Button.class.getName();
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        int size = MeasureSpec.getSize(widthSpec);
        if (MeasureSpec.getMode(heightSpec) != MeasureSpec.UNSPECIFIED) {
            size = Math.min(size, MeasureSpec.getSize(heightSpec));
        }
        setMeasuredDimension(size, size);
        if (slider != null) {
            slider.measure(MeasureSpec.makeMeasureSpec((int)(size * .55f), MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(dp(48), MeasureSpec.EXACTLY));
        }
    }

    @Override protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        if (slider == null) return;
        int x = (getWidth() - slider.getMeasuredWidth()) / 2;
        int y = Math.round(getHeight() * .625f) - slider.getMeasuredHeight() / 2;
        slider.layout(x, y, x + slider.getMeasuredWidth(), y + slider.getMeasuredHeight());
    }

    // Ordinary taps use the platform click handler. During timing only performLongClick can stop the dial.
    @SuppressLint("ClickableViewAccessibility")
    @Override public boolean onTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN && Math.hypot(event.getX() - getWidth()/2f,
                event.getY() - getHeight()/2f) > getWidth()/2f) return false;
        if (session == null) return super.onTouchEvent(event);
        switch (action) {
            case MotionEvent.ACTION_DOWN:
                downAt = SystemClock.elapsedRealtime();
                downX = event.getX();
                downY = event.getY();
                setPressed(true);
                postDelayed(held, 650);
                break;
            case MotionEvent.ACTION_MOVE:
                int slop = ViewConfiguration.get(getContext()).getScaledTouchSlop();
                if (Math.hypot(event.getX()-downX, event.getY()-downY) < slop * 2) break;
                // A scrolling or pocket gesture should never finish a hang.
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                setPressed(false);
                downAt = 0;
                removeCallbacks(held);
        }
        return true;
    }

    @Override protected void onDetachedFromWindow() {
        removeCallbacks(held);
        super.onDetachedFromWindow();
    }

    private void text(Canvas c, String label, float x, float center, float size,
                      int color, Typeface font, float tracking) {
        brush.setStyle(Paint.Style.FILL);
        brush.setColor(color);
        brush.setTypeface(font);
        brush.setTextSize(size);
        brush.setLetterSpacing(tracking);
        brush.setTextAlign(Paint.Align.CENTER);
        c.drawText(label, x, center - (brush.ascent()+brush.descent())/2, brush);
    }

    @Override protected void onDraw(Canvas c) {
        super.onDraw(c);
        // Design coordinates are relative to a 360-unit dial.
        float scale = getWidth() / 360f;
        c.save();
        c.scale(scale, scale);
        long now = SystemClock.elapsedRealtime();
        long elapsed = session == null ? result : now - session.startMs;
        boolean running = session != null && elapsed >= 0;
        boolean dark = running || result >= 0;
        int ink = dark ? LIME : INK;
        if (fill == null) fill = new RadialGradient(115, 65, 320, 0xffddff80, 0xffbef04e, Shader.TileMode.CLAMP);
        brush.setStyle(Paint.Style.FILL);
        brush.setColor(dark ? 0xff202427 : LIME);
        if (!dark) brush.setShader(fill);
        c.drawCircle(180, 180, 179, brush);
        brush.setShader(null);

        float fraction = session == null ? 1f : running ? (elapsed % 60000) / 60000f
                : Math.min(1f, -elapsed / (Math.max(1, delay)*1000f));
        brush.setStrokeCap(Paint.Cap.ROUND);
        for (int i = 0; i < 60; i++) {
            boolean major = i % 5 == 0;
            brush.setStrokeWidth(major ? 2.6f : 1.6f);
            brush.setColor(dark ? (i < fraction*60 ? LIME : 0xff494e4e)
                    : i < fraction*60 ? (major ? 0x90141909 : 0x48141909) : 0x18141909);
            c.drawLine(180, 14, 180, major ? 26 : 20, brush);
            c.rotate(6, 180, 180);
        }

        if (slider != null) {
            text(c, "ДО СТАРТА", 180, 74, 14, INK, BOLD, .13f);
            text(c, String.valueOf(delay), 174, 143, 118, INK, BOLD, -.06f);
            text(c, "с", delay == 10 ? 249 : 221, 175, 29, INK, MEDIUM, 0);
            text(c, "0", 73, 225, 16, INK, MEDIUM, 0);
            text(c, "10", 290, 225, 16, INK, MEDIUM, 0);
            text(c, "Старт", 194, 282, 24, INK, BOLD, -.02f);
            c.translate(135, 282);
            brush.setStrokeJoin(Paint.Join.ROUND);
            brush.setStyle(Paint.Style.FILL_AND_STROKE);
            brush.setStrokeWidth(2.5f);
            c.drawPath(play, brush);
        } else {
            String title = result >= 0 ? "РЕЗУЛЬТАТ" : running ? "ВРЕМЯ" : "ПРИГОТОВЬТЕСЬ";
            text(c, title, 180, result < 0 ? 95 : 111, 14, ink, BOLD, .12f);
            if (dark) {
                String time = Times.clock(elapsed);
                float size = time.length() < 5 ? 92 : time.length() == 5 ? 75 : 60;
                float baseline = result < 0 ? 210 : 226;
                brush.setTextAlign(Paint.Align.LEFT);
                brush.setLetterSpacing(-.04f);
                brush.setTextSize(size);
                float width = brush.measureText(time);
                float x = 180 - (width + 41)/2;
                brush.setColor(0xfff8faf5);
                c.drawText(time, x, baseline, brush);
                brush.setTextSize(46);
                brush.setColor(ink);
                c.drawText("," + elapsed / 100 % 10, x + width + 2, baseline, brush);
            } else {
                text(c, String.valueOf(-session.seconds(now)), 180, 176, 113, ink, BOLD, -.05f);
            }
            if (session != null) {
                text(c, running ? "Стоп" : "Отмена", 180, 282, 21, ink, BOLD, 0);
                if (isPressed()) {
                    brush.setStyle(Paint.Style.STROKE);
                    brush.setStrokeWidth(6);
                    c.drawArc(4,4,356,356,-90,Math.min(360,360f*(now-downAt)/650),false,brush);
                }
                postInvalidateDelayed(isPressed() ? 16 : 100 - Math.floorMod(elapsed, 100L));
            }
        }
        if (slider != null && isPressed()) {
            brush.setColor(0x16141909);
            brush.setStyle(Paint.Style.FILL);
            c.drawCircle(180, 180, 179, brush);
        }
        c.restore();
    }
}
