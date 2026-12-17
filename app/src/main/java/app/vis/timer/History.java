package app.vis.timer;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class History extends SQLiteOpenHelper {
    static final class Entry {
        final long id, duration;
        final LocalDateTime start;

        Entry(Cursor row) {
            id = row.getLong(0);
            start = LocalDateTime.ofInstant(Instant.ofEpochMilli(row.getLong(1)), ZoneId.systemDefault());
            duration = row.getLong(2);
        }
    }

    static final class Day {
        final List<Entry> entries = new ArrayList<>();
        long total, best;

        void add(Entry entry) {
            entries.add(entry);
            total += entry.duration;
            best = Math.max(best, entry.duration);
        }
    }

    private final Context app;

    History(Context context) {
        super(context, "vis.db", null, 1);
        app = context.getApplicationContext();
    }

    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE hangs (id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "started INTEGER NOT NULL, duration INTEGER NOT NULL, saved INTEGER NOT NULL DEFAULT 0)");
        db.execSQL("CREATE INDEX by_start ON hangs(saved, started DESC)");
    }

    @Override public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {}

    // Keep an unanswered result across screen lock, process death and relaunch.
    void draft(long started, long duration) {
        ContentValues values = new ContentValues();
        values.put("started", started);
        values.put("duration", duration);
        getWritableDatabase().insertOrThrow("hangs", null, values);
    }

    long best() {
        return android.database.DatabaseUtils.longForQuery(getReadableDatabase(),
                "SELECT coalesce(max(duration),0) FROM hangs WHERE saved=1", null);
    }

    Entry pending() {
        try (Cursor rows = getReadableDatabase().rawQuery(
                "SELECT id, started, duration FROM hangs WHERE saved=0 LIMIT 1", null)) {
            return rows.moveToFirst() ? new Entry(rows) : null;
        }
    }

    void save(long id) {
        getWritableDatabase().execSQL("UPDATE hangs SET saved=1 WHERE id=?", new Object[]{id});
        Backups.update(app);
    }

    void delete(long id) {
        getWritableDatabase().delete("hangs", "id=?", new String[]{Long.toString(id)});
        Backups.update(app);
    }

    List<BackupFile.Attempt> saved() {
        List<BackupFile.Attempt> rows = new ArrayList<>();
        try (Cursor cursor = getReadableDatabase().rawQuery(
                "SELECT started,duration FROM hangs WHERE saved=1 ORDER BY started,duration", null)) {
            while (cursor.moveToNext()) {
                rows.add(new BackupFile.Attempt(cursor.getLong(0), cursor.getLong(1)));
            }
        }
        return rows;
    }

    int merge(List<BackupFile.Attempt> rows) {
        SQLiteDatabase db = getWritableDatabase();
        int added = 0;
        db.beginTransaction();
        try (android.database.sqlite.SQLiteStatement insert = db.compileStatement(
                "INSERT INTO hangs(started,duration,saved) SELECT ?1,?2,1 WHERE NOT EXISTS " +
                "(SELECT 1 FROM hangs WHERE saved=1 AND started=?1 AND duration=?2)")) {
            for (BackupFile.Attempt row : rows) {
                insert.bindLong(1, row.start);
                insert.bindLong(2, row.duration);
                added += insert.executeUpdateDelete();
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        return added;
    }

    Map<LocalDate, Day> days(LocalDate from, LocalDate until) {
        ZoneId zone = ZoneId.systemDefault();
        String[] range = {
                Long.toString(from.atStartOfDay(zone).toInstant().toEpochMilli()),
                Long.toString(until.atStartOfDay(zone).toInstant().toEpochMilli())
        };
        Map<LocalDate, Day> days = new LinkedHashMap<>();
        try (Cursor rows = getReadableDatabase().rawQuery(
                "SELECT id, started, duration FROM hangs WHERE saved=1 AND started>=? AND started<? " +
                        "ORDER BY started DESC, id DESC", range)) {
            while (rows.moveToNext()) {
                Entry entry = new Entry(rows);
                days.computeIfAbsent(entry.start.toLocalDate(), key -> new Day()).add(entry);
            }
        }
        return days;
    }
}
