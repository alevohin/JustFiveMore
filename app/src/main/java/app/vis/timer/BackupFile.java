package app.vis.timer;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** A versioned list of saved attempts. Timestamps are epoch milliseconds, independent of timezone. */
final class BackupFile {
    private static final String MAGIC = "VIS/1\n";
    private static final int LIMIT = 4 * 1024 * 1024;
    final byte[] bytes;
    final String fingerprint;

    static final class Attempt {
        final long start;
        final long duration;

        Attempt(long start, long duration) {
            this.start = start;
            this.duration = duration;
        }
    }

    BackupFile(List<Attempt> rows) throws IOException {
        StringBuilder text = new StringBuilder(MAGIC);
        for (Attempt row : rows) {
            text.append(row.start).append(',').append(row.duration).append('\n');
        }
        fingerprint = digest(text.toString());
        bytes = text.append(fingerprint).append('\n').toString().getBytes(StandardCharsets.US_ASCII);
        if (bytes.length > LIMIT) throw new IOException("Слишком большой файл");
    }

    private static String digest(String text) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256")
                    .digest(text.getBytes(StandardCharsets.US_ASCII));
            StringBuilder hex = new StringBuilder(64);
            for (byte b : hash) hex.append(Integer.toHexString(256 + (b & 255)), 1, 3);
            return hex.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new AssertionError(e);
        }
    }

    static byte[] read(InputStream input) throws IOException {
        if (input == null) throw new IOException("Нет доступа к файлу");
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        for (int n; (n = input.read(buffer)) != -1;) {
            if (bytes.size() + n > LIMIT) throw new IOException("Слишком большой файл");
            bytes.write(buffer, 0, n);
        }
        return bytes.toByteArray();
    }

    static List<Attempt> parse(byte[] bytes) throws IOException {
        String text = new String(bytes, StandardCharsets.US_ASCII);
        int trailer = text.length() - 65;
        if (!text.startsWith(MAGIC) || trailer < MAGIC.length() || !text.endsWith("\n")
                || text.charAt(trailer - 1) != '\n'
                || !text.substring(trailer, trailer + 64).equals(digest(text.substring(0, trailer)))) {
            throw new IOException("Неверная подпись копии");
        }
        List<Attempt> rows = new ArrayList<>();
        for (int i = MAGIC.length(); i < trailer;) {
            int end = text.indexOf('\n', i);
            String line = text.substring(i, end);
            int comma = line.indexOf(',');
            if (comma < 1 || line.length() > 28) throw new IOException("Неверный формат");
            try {
                long time = Long.parseLong(line.substring(0, comma));
                long duration = Long.parseLong(line.substring(comma + 1));
                if (time < 1 || time > 253402300799999L || duration < 1 || duration > 86400000L) {
                    throw new IOException("Неверная дата или длительность");
                }
                rows.add(new Attempt(time, duration));
            } catch (NumberFormatException e) {
                throw new IOException(e);
            }
            i = end + 1;
        }
        if (!Arrays.equals(bytes, new BackupFile(rows).bytes)) throw new IOException("Неверная запись");
        return rows;
    }
}
