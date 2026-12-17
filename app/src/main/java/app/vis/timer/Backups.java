package app.vis.timer;

import android.app.AlertDialog;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ProviderInfo;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Only the document chosen by the user is accessible. All provider I/O runs in order. */
final class Backups {
    static final int CREATE = 40, OPEN = 41;
    private static final int ACCESS = Intent.FLAG_GRANT_READ_URI_PERMISSION
            | Intent.FLAG_GRANT_WRITE_URI_PERMISSION;
    private static final ExecutorService IO = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final String CONFLICT = "Копия изменилась. Откройте её заново для объединения.";
    private static final String ERROR = "Не удалось обновить копию. Проверьте подключение и доступ к файлу. История на телефоне сохранена.";
    private final Context app;
    private final SharedPreferences prefs;
    private final ContentResolver resolver;

    Backups(Context context) {
        app = context.getApplicationContext();
        prefs = app.getSharedPreferences("backups", Context.MODE_PRIVATE);
        resolver = app.getContentResolver();
    }

    static void update(Context context) {
        Backups backups = new Backups(context);
        IO.execute(() -> backups.sync(false));
    }

    private Uri selected() {
        String value = prefs.getString("uri", null);
        return value == null ? null : Uri.parse(value);
    }

    void menu(MainActivity activity) {
        Uri uri = selected();
        String info = "Выберите папку на телефоне или в Google Диске. В файл попадут даты и длительность сохранённых подходов. " +
                "После каждого изменения история обновляется в выбранном файле.\n\n" +
                "На новом телефоне откройте тот же файл. Используйте один телефон для записи.";
        if (uri != null) {
            ProviderInfo provider = app.getPackageManager().resolveContentProvider(uri.getAuthority(), 0);
            String location = provider == null ? "Файл истории" : provider.loadLabel(app.getPackageManager()).toString();
            String date = Instant.ofEpochMilli(prefs.getLong("written", 0)).atZone(ZoneId.systemDefault())
                    .format(DateTimeFormatter.ofPattern("d MMMM, HH:mm", Times.RU));
            String error = prefs.getString("error", "");
            info = location + "\nПоследняя запись в файл " + date + "\n" +
                    (error.isEmpty() ? "Автообновление включено." : error) +
                    "\n\nПеред сменой телефона проверьте, что файл доступен на новом устройстве.";
        }
        String[] actions = uri == null
                ? new String[]{"Создать копию", "Открыть копию"}
                : new String[]{"Создать другую копию", "Открыть копию", "Проверить и обновить", "Отключить автообновление"};
        AlertDialog.Builder builder = new AlertDialog.Builder(activity).setTitle("Копия истории");
        android.widget.TextView description = new android.widget.TextView(activity);
        int edge = Math.round(24 * activity.getResources().getDisplayMetrics().density);
        description.setPadding(edge, edge, edge, edge/2);
        description.setTextColor(Ui.PAPER);
        description.setTextSize(15);
        description.setText(info);
        builder.setCustomTitle(description).setItems(actions, (dialog, index) -> {
            switch (index) {
                case 0 -> choose(activity, CREATE);
                case 1 -> new AlertDialog.Builder(activity).setTitle("Открыть копию")
                        .setMessage("Подходы из файла добавятся к истории без повторов. Если доступна запись, файл станет основной копией и будет обновляться автоматически.")
                        .setPositiveButton("Выбрать файл", (d, which) -> choose(activity, OPEN))
                        .setNegativeButton("Отмена", null).show();
                case 2 -> IO.execute(() -> sync(true));
                case 3 -> IO.execute(() -> {
                    Uri old = selected();
                    prefs.edit().clear().apply();
                    release(old);
                    message("Автообновление отключено. Файл сохранён.");
                });
            }
        }).setNegativeButton("Закрыть", null).show();
    }

    private void choose(MainActivity activity, int action) {
        Intent picker = new Intent(action == CREATE ? Intent.ACTION_CREATE_DOCUMENT : Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .addFlags(ACCESS | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
                .setType(action == CREATE ? "application/octet-stream" : "*/*");
        if (action == CREATE) picker.putExtra(Intent.EXTRA_TITLE, "JustFiveMore.vis");
        try {
            activity.startActivityForResult(picker, action);
        } catch (android.content.ActivityNotFoundException e) {
            message("На телефоне нет приложения для выбора файла.");
        }
    }

    private void release(Uri uri) {
        if (uri == null) return;
        try {
            resolver.releasePersistableUriPermission(uri, ACCESS);
        } catch (SecurityException ignored) {
            // Access may already have been revoked by the storage provider.
        }
    }

    private void message(String text) {
        MAIN.post(() -> Toast.makeText(app, text, Toast.LENGTH_LONG).show());
    }

    private byte[] read(Uri uri) throws IOException {
        try (InputStream in = resolver.openInputStream(uri)) {
            return BackupFile.read(in);
        }
    }

    private void write(Uri uri, BackupFile snapshot) throws IOException {
        try (OutputStream out = resolver.openOutputStream(uri, "wt")) {
            if (out == null) throw new IOException("Нет доступа к файлу");
            out.write(snapshot.bytes);
        }
    }

    private void connected(Uri uri, BackupFile snapshot) {
        Uri old = selected();
        prefs.edit().putString("uri", uri.toString()).putString("fingerprint", snapshot.fingerprint)
                .putLong("written", System.currentTimeMillis()).remove("error").apply();
        if (!uri.equals(old)) release(old);
    }

    void selected(int action, Intent data, Runnable refresh) {
        Uri uri = data.getData();
        if (uri == null || !"content".equals(uri.getScheme())) return;
        IO.execute(() -> {
            boolean restore = action == OPEN;
            try (History db = new History(app)) {
                if (restore) {
                    List<BackupFile.Attempt> rows = BackupFile.parse(read(uri));
                    int count = db.merge(rows);
                    MAIN.post(refresh);
                    message("Добавлено подходов — " + count);
                    if (!persist(uri, data.getFlags())) {
                        message("Доступно только чтение. Для автообновления создайте новую копию.");
                        sync(false);
                        return;
                    }
                    connected(uri, new BackupFile(rows));
                    sync(false);
                } else {
                    BackupFile snapshot = new BackupFile(db.saved());
                    write(uri, snapshot);
                    if (persist(uri, data.getFlags())) {
                        connected(uri, snapshot);
                        message("Копия создана. Автообновление включено.");
                    } else {
                        message("Копия создана. Хранилище не разрешило автообновление.");
                    }
                }
            } catch (IOException | RuntimeException e) {
                message(restore ? "Не удалось открыть копию Just Five More. Проверьте файл и доступ к нему." : ERROR);
            }
        });
    }

    private boolean persist(Uri uri, int flags) {
        if ((flags & ACCESS) != ACCESS) return false;
        try {
            resolver.takePersistableUriPermission(uri, ACCESS);
            return true;
        } catch (SecurityException e) {
            return false;
        }
    }

    private void sync(boolean manual) {
        Uri uri = selected();
        if (uri == null) return;
        try (History db = new History(app)) {
            BackupFile local = new BackupFile(db.saved());
            String previous = prefs.getString("fingerprint", "");
            if (!manual && !prefs.contains("error") && local.fingerprint.equals(previous)) return;
            byte[] current = read(uri);
            if (!Arrays.equals(current, local.bytes)) {
                // A second phone may have written a newer copy. Don't silently overwrite it.
                if (!new BackupFile(BackupFile.parse(current)).fingerprint.equals(previous)) {
                    failed(CONFLICT, manual);
                    return;
                }
                write(uri, local);
            }
            connected(uri, local);
            if (manual) message("Копия актуальна.");
        } catch (IOException | RuntimeException e) {
            failed(ERROR, manual);
        }
    }

    private void failed(String error, boolean manual) {
        if (manual || !error.equals(prefs.getString("error", null))) message(error);
        prefs.edit().putString("error", error).apply();
    }
}
