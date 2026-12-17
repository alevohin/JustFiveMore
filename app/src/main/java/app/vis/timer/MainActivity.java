package app.vis.timer;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ComponentName;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.media.AudioManager;
import android.os.Build;
import android.os.Bundle;
import android.os.IBinder;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.time.LocalDate;
import java.time.DayOfWeek;

import static android.view.ViewGroup.LayoutParams.*;
import static app.vis.timer.Ui.*;

public final class MainActivity extends Activity {
    private Ui ui;
    private SharedPreferences prefs;
    private History history;
    private Backups backups;
    private FrameLayout root;
    private TimerService timer;
    private LocalDate week;
    private boolean starting;
    private final ServiceConnection connection = new ServiceConnection() {
        @Override public void onServiceConnected(ComponentName name, IBinder binder) {
            timer = ((TimerService.Connection) binder).service();
            timer.onChange = MainActivity.this::render;
            starting = false;
            render();
        }

        @Override public void onServiceDisconnected(ComponentName name) {
            timer = null;
        }
    };

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        setVolumeControlStream(AudioManager.STREAM_MUSIC);
        ui = new Ui(this);
        prefs = getSharedPreferences("settings", MODE_PRIVATE);
        history = new History(this);
        backups = new Backups(this);
        Backups.update(this);
        root = new FrameLayout(this);
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
            root.setOnApplyWindowInsetsListener((view, insets) -> {
                android.graphics.Insets bars = insets.getInsets(
                        WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
                return insets;
            });
        }
        setContentView(root);
        if (saved != null && saved.containsKey("week")) week = LocalDate.ofEpochDay(saved.getLong("week"));
        if (Build.VERSION.SDK_INT >= 33 && !prefs.contains("asked") &&
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            prefs.edit().putBoolean("asked", true).apply();
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        }
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if ((requestCode == Backups.CREATE || requestCode == Backups.OPEN)
                && resultCode == RESULT_OK && data != null) {
            backups.selected(requestCode, data, () -> {
                if (!isDestroyed() && !isFinishing()) render();
            });
        }
    }

    @Override protected void onStart() {
        super.onStart();
        bindService(new Intent(this, TimerService.class), connection, BIND_AUTO_CREATE);
    }

    @Override protected void onStop() {
        if (timer != null) timer.onChange = null;
        timer = null;
        unbindService(connection);
        super.onStop();
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        if (week != null) out.putLong("week", week.toEpochDay());
        super.onSaveInstanceState(out);
    }

    @Override protected void onDestroy() {
        history.close();
        super.onDestroy();
    }

    @Override public void onBackPressed() {
        if (week != null) showWeek(null);
        else super.onBackPressed();
    }

    private void showWeek(LocalDate monday) {
        week = monday;
        render();
    }

    private void render() {
        if (timer == null) return;
        starting = false;
        Session session = timer.current();
        History.Entry pending = history.pending();
        if (session != null || pending != null) week = null;

        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setFillViewport(true);
        LinearLayout page = ui.column();
        page.setGravity(Gravity.CENTER_HORIZONTAL);
        int edge = ui.dp(18);
        page.setPadding(edge, ui.dp(14), edge, ui.dp(20));
        scroll.addView(page, MATCH_PARENT, WRAP_CONTENT);
        if (week != null) {
            new HistoryPage(ui, history, this::showWeek).draw(page, week, () -> backups.menu(this));
        } else {
            home(page, session, pending);
        }
        root.removeAllViews();
        int max = ui.dp(week == null ? 486 : 600);
        int width = Math.min(max, getResources().getDisplayMetrics().widthPixels);
        root.addView(scroll, new FrameLayout.LayoutParams(width, MATCH_PARENT, Gravity.CENTER_HORIZONTAL));
    }

    private void home(LinearLayout page, Session session, History.Entry pending) {
        boolean idle = session == null && pending == null;
        LinearLayout top = ui.row();
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.logo);
        top.addView(logo, ui.dp(38), ui.dp(38));
        ui.gap(top, 10);
        TextView title = ui.label(getString(R.string.app_name), 23, PAPER, true);
        title.setSingleLine();
        title.setAutoSizeTextTypeUniformWithConfiguration(12, 23, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        top.addView(title, new LinearLayout.LayoutParams(0, MATCH_PARENT, 1));
        ui.gap(top, 8);
        Runnable open = () -> showWeek(LocalDate.now().with(DayOfWeek.MONDAY));
        if (idle) top.addView(ui.button("История", R.drawable.history, PAPER, CARD, open));
        else top.addView(ui.label(pending == null ? "Тренировка" : "Готово", 15, MUTED, false));
        page.addView(top, MATCH_PARENT, ui.dp(50));
        ui.gap(page, 18);
        ui.stretch(page);
        int delay = prefs.getInt("delay", 5);
        Dial dial = new Dial(this, delay, session, pending == null ? -1 : pending.duration,
                value -> prefs.edit().putInt("delay", value).apply(),
                this::startTimer, now -> {
                    if (timer != null && timer.current() == session) timer.finishAt(now);
                });
        page.addView(dial, MATCH_PARENT, WRAP_CONTENT);
        ui.gap(page, 20);

        if (idle) {
            LinearLayout options = ui.row();
            options.setGravity(Gravity.CENTER);
            boolean voice = prefs.getBoolean("voice", true);
            boolean motion = timer.hasSensor() && prefs.getInt("motion", 2) != 0;
            TextView audio = ui.button(voice ? "Голос" : "Без звука", R.drawable.sound,
                    voice ? LIME : MUTED, CARD, this::toggleVoice);
            audio.setContentDescription(voice ? "Голос включён" : "Голос выключен");
            options.addView(audio);
            ui.gap(options, 10);
            TextView sensor = ui.button(motion ? "Автостоп" : "Вручную", R.drawable.motion,
                    motion ? LIME : MUTED, CARD, this::motionOptions);
            sensor.setContentDescription("Чувствительность автостопа");
            options.addView(sensor);
            page.addView(options);
        } else if (pending != null) {
            page.addView(ui.label("Сохранить результат?", 22, PAPER, true), WRAP_CONTENT, WRAP_CONTENT);
            ui.gap(page, 18);
            LinearLayout actions = ui.row();
            actions.addView(ui.button("Нет", 0, PAPER, CARD, () -> answer(pending, false)), ui.share());
            ui.gap(actions, 12);
            actions.addView(ui.button("Да, сохранить", 0, INK, LIME, () -> answer(pending, true)), ui.share());
            page.addView(actions, MATCH_PARENT, WRAP_CONTENT);
        } else {
            TextView message = ui.label(timer.detecting()
                    ? "Автостоп включён" : "Ручная остановка", 18, PAPER, true);
            page.addView(message, WRAP_CONTENT, WRAP_CONTENT);
            ui.gap(page, 7);
            TextView hint = ui.label("Для остановки удерживайте круг", 15, MUTED, false);
            hint.setGravity(Gravity.CENTER);
            page.addView(hint);
        }
        ui.stretch(page);
        ui.gap(page, 20);
        LocalDate today = LocalDate.now();
        LinearLayout card = ui.column();
        if (idle) ui.click(card, CARD, 26, open);
        else card.setBackground(ui.background(CARD,26));
        card.setPadding(ui.dp(10),ui.dp(16),ui.dp(10),ui.dp(19));
        LinearLayout heading = ui.row();
        heading.setPadding(ui.dp(10),0,ui.dp(10),0);
        heading.addView(ui.label("Сегодня", 17, PAPER, true));
        ui.stretch(heading);
        heading.addView(ui.label(today.format(Times.DATE), 14, MUTED, false));
        card.addView(heading, MATCH_PARENT, WRAP_CONTENT);
        ui.gap(card, 17);
        card.addView(ui.stats(history.days(today, today.plusDays(1))
                .getOrDefault(today, new History.Day())), MATCH_PARENT, WRAP_CONTENT);
        page.addView(card, MATCH_PARENT, WRAP_CONTENT);
    }

    private void startTimer() {
        if (timer == null || starting || timer.current() != null || history.pending() != null) return;
        starting = true;
        startForegroundService(new Intent(this, TimerService.class).setAction(TimerService.START));
    }

    private void answer(History.Entry result, boolean save) {
        if (timer == null) return;
        if (save) history.save(result.id);
        else history.delete(result.id);
        timer.answered();
        render();
    }

    private void toggleVoice() {
        boolean enabled = !prefs.getBoolean("voice", true);
        prefs.edit().putBoolean("voice", enabled).apply();
        render();
    }

    private void motionOptions() {
        if (timer == null) return;
        if (!timer.hasSensor()) {
            new AlertDialog.Builder(this).setTitle("Автостоп недоступен")
                    .setMessage("На телефоне нет акселерометра. Для остановки удерживайте круг.")
                    .setPositiveButton("Понятно", null).show();
            return;
        }
        String[] names = {"Выключен", "Низкая", "Средняя", "Высокая"};
        new AlertDialog.Builder(this).setTitle("Чувствительность автостопа")
                .setSingleChoiceItems(names, prefs.getInt("motion", 2), (dialog, index) -> {
                    prefs.edit().putInt("motion", index).apply();
                    dialog.dismiss();
                    render();
                }).setNegativeButton("Отмена", null).show();
    }
}
