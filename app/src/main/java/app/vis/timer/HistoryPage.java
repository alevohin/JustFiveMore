package app.vis.timer;

import android.app.AlertDialog;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.time.LocalDate;
import java.util.Map;
import java.util.function.Consumer;

import static android.view.ViewGroup.LayoutParams.*;
import static app.vis.timer.Ui.*;

final class HistoryPage {
    private final Ui ui;
    private final History history;
    private final Consumer<LocalDate> navigate;

    HistoryPage(Ui ui, History history, Consumer<LocalDate> navigate) {
        this.ui = ui;
        this.history = history;
        this.navigate = navigate;
    }

    void draw(LinearLayout page, LocalDate week, Runnable backupMenu) {
        LinearLayout header = ui.row();
        header.addView(ui.image(R.drawable.back, "К таймеру", PAPER, () -> navigate.accept(null)),
                ui.dp(48), ui.dp(48));
        ui.gap(header,6);
        header.addView(ui.label("История",26, PAPER,true));
        ui.stretch(header);
        header.addView(ui.button("Копия", R.drawable.cloud, LIME, CARD, backupMenu));
        page.addView(header, MATCH_PARENT, WRAP_CONTENT);
        ui.gap(page,16);

        Map<LocalDate,History.Day> days = history.days(week, week.plusWeeks(1));
        long[] totals = new long[7];
        int count = 0;
        long total = 0;
        for (LocalDate day : days.keySet()) {
            History.Day stats = days.get(day);
            totals[day.getDayOfWeek().getValue()-1] = stats.total;
            count += stats.entries.size();
            total += stats.total;
        }

        LinearLayout card = ui.column();
        card.setBackground(ui.background(CARD,26));
        card.setPadding(ui.dp(6), ui.dp(6), ui.dp(6), ui.dp(20));
        LinearLayout dates = ui.row();
        dates.addView(ui.image(R.drawable.prev, "Предыдущая неделя", PAPER,
                () -> navigate.accept(week.minusWeeks(1))), ui.dp(48), ui.dp(48));
        LocalDate last = week.plusDays(6);
        TextView range = ui.label(week.format(Times.SHORT) + " – " + last.format(Times.SHORT)
                + " " + last.getYear(), 16, PAPER, true);
        range.setGravity(Gravity.CENTER);
        dates.addView(range, ui.share());
        boolean hasNext = !week.plusWeeks(1).isAfter(LocalDate.now());
        ImageView next = ui.image(R.drawable.next, "Следующая неделя", hasNext ? PAPER : LINE,
                () -> navigate.accept(week.plusWeeks(1)));
        next.setEnabled(hasNext);
        dates.addView(next, ui.dp(48), ui.dp(48));
        card.addView(dates, MATCH_PARENT, WRAP_CONTENT);
        ui.gap(card,8);
        TextView duration = ui.label(Times.clock(total), 36, LIME, true);
        duration.setGravity(Gravity.CENTER);
        card.addView(duration, MATCH_PARENT, WRAP_CONTENT);
        TextView summary = ui.label(Times.attempts(count) + " за неделю",14,MUTED,false);
        summary.setGravity(Gravity.CENTER);
        card.addView(summary, MATCH_PARENT, WRAP_CONTENT);
        ui.gap(card,16);
        card.addView(new Chart(ui, totals, week), MATCH_PARENT, ui.dp(155));
        page.addView(card, MATCH_PARENT, WRAP_CONTENT);

        if (days.isEmpty()) {
            ui.gap(page,38);
            page.addView(ui.label("За эту неделю подходов нет",17,PAPER,true), WRAP_CONTENT, WRAP_CONTENT);
            ui.gap(page,10);
            TextView desc = ui.label("Сохраните первый подход,\nи он появится здесь.",15,MUTED,false);
            desc.setGravity(Gravity.CENTER);
            page.addView(desc);
        }
        days.forEach((day, stats) -> {
            ui.gap(page,24);
            LinearLayout row = ui.row();
            row.addView(ui.label(Times.day(day), 18, PAPER,true),ui.share());
            row.addView(ui.label(Times.attempts(stats.entries.size()) + "  ·  " + Times.clock(stats.total),
                    14, MUTED,false));
            page.addView(row, MATCH_PARENT, WRAP_CONTENT);
            ui.gap(page,10);
            LinearLayout entries = ui.column();
            entries.setBackground(ui.background(CARD,22));
            for (History.Entry entry : stats.entries) {
                if (entries.getChildCount() != 0) {
                    View line = new View(ui.context);
                    line.setBackgroundColor(LINE);
                    entries.addView(line, MATCH_PARENT, 1);
                }
                String start = entry.start.format(Times.CLOCK);
                LinearLayout item = ui.row();
                item.setPadding(ui.dp(18), 0,ui.dp(5), 0);
                item.addView(ui.label(start,16,MUTED,false), ui.share());
                item.addView(ui.label(Times.precise(entry.duration),21,PAPER,true));
                ui.gap(item, 10);
                item.addView(ui.image(R.drawable.trash, "Удалить подход в " + start, MUTED, () ->
                        new AlertDialog.Builder(ui.context).setTitle("Удалить подход?")
                                .setMessage(day.format(Times.DATE) + " в " + start + "  ·  " +
                                        Times.precise(entry.duration))
                                .setNegativeButton("Отмена",null)
                                .setPositiveButton("Удалить", (dialog, which) -> {
                                    history.delete(entry.id);
                                    navigate.accept(week);
                                }).show()), ui.dp(48), ui.dp(48));
                entries.addView(item, MATCH_PARENT, ui.dp(62));
            }
            page.addView(entries, MATCH_PARENT, WRAP_CONTENT);
        });
    }

    private static final class Chart extends View {
        private static final String[] NAMES = {"Пн","Вт","Ср","Чт","Пт","Сб","Вс"};
        private final long[] totals;
        private final int today;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float d;
        private long max = 1;

        Chart(Ui ui, long[] totals, LocalDate week) {
            super(ui.context);
            this.totals = totals;
            today = (int)(LocalDate.now().toEpochDay() - week.toEpochDay());
            d = getResources().getDisplayMetrics().density;
            p.setTextAlign(Paint.Align.CENTER);
            p.setTypeface(Typeface.DEFAULT_BOLD);
            StringBuilder description = new StringBuilder("Время по дням. ");
            for (int i = 0; i < 7; i++) {
                max = Math.max(max, totals[i]);
                description.append(NAMES[i]).append(" ").append(Times.clock(totals[i])).append(". ");
            }
            setContentDescription(description);
        }

        @Override protected void onDraw(Canvas c) {
            float step = getWidth()/7f;
            float base = getHeight() - 34*d;
            float w = step * .26f;
            p.setColor(LINE);
            p.setStrokeWidth(d);
            for (int i = 0; i < 3; i++) {
                float y = base - i * (base - 23*d)/2;
                c.drawLine(10*d,y,getWidth()-10*d,y,p);
            }
            for (int i = 0; i < 7; i++) {
                float x = (i+.5f)*step;
                float height = totals[i] == 0 ? 4*d : Math.max(8*d,(base-23*d)*totals[i]/max);
                p.setColor(totals[i] == 0 ? 0xff515557 : LIME);
                c.drawRoundRect(x-w,base-height,x+w,base,5*d,5*d,p);
                if (totals[i] != 0) {
                    p.setColor(PAPER);
                    p.setTextSize(Math.min(step / 3.2f,12*d));
                    c.drawText(Times.clock(totals[i]),x,base-height-7*d,p);
                }
                p.setColor(i == today ? LIME : MUTED);
                p.setTextSize(13*d);
                c.drawText(NAMES[i],x,base+24*d,p);
            }
        }
    }
}
