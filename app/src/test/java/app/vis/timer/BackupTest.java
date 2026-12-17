package app.vis.timer;

import org.junit.Test;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import static org.junit.Assert.*;

public class BackupTest {
    @Test public void retainsMillisecondsAndMultipleHangs() throws IOException {
        List<BackupFile.Attempt> values = Arrays.asList(
                new BackupFile.Attempt(1750000000345L, 40001),
                new BackupFile.Attempt(1750000100345L, 40002));
        BackupFile backup = new BackupFile(values);
        List<BackupFile.Attempt> restored = BackupFile.parse(BackupFile.read(new ByteArrayInputStream(backup.bytes)));
        assertEquals(2, restored.size());
        assertEquals(40001, restored.get(0).duration);
        assertEquals(1750000100345L, restored.get(1).start);
        assertArrayEquals(backup.bytes, new BackupFile(restored).bytes);
        assertTrue(BackupFile.parse(new BackupFile(Collections.emptyList()).bytes).isEmpty());
    }

    @Test public void rejectsTruncatedCorruptedOrForeignFiles() throws IOException {
        byte[] file = new BackupFile(Collections.singletonList(new BackupFile.Attempt(1750000000000L, 30009))).bytes;
        assertThrows(IOException.class, () -> BackupFile.parse(Arrays.copyOf(file,file.length-2)));
        file[10] ^= 1;
        assertThrows(IOException.class, () -> BackupFile.parse(file));
        assertThrows(IOException.class, () -> BackupFile.parse("other data".getBytes()));
        assertThrows(IOException.class, () -> BackupFile.read(new ByteArrayInputStream(new byte[4194305])));
    }

    @Test public void invalidDurationsFailEvenWithValidChecksum() throws IOException {
        BackupFile file = new BackupFile(Collections.singletonList(new BackupFile.Attempt(1750000000000L, -10)));
        assertThrows(IOException.class, () -> BackupFile.parse(file.bytes));
    }
}
