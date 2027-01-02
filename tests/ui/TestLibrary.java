package app.lost.offline;

import java.io.*;
import java.util.*;
import org.robolectric.RuntimeEnvironment;

// Only the Robolectric tests create these stubs. Playback uses a simulated media provider.
final class TestLibrary {
    static final int COUNT = 20;
    static void populate() {
        try {
            File dir = RuntimeEnvironment.getApplication().getFilesDir();
            Queue q = new Queue(dir);
            if (!q.songs.isEmpty()) throw new AssertionError("Expected empty install");
            List<Queue.Song> entries = new ArrayList<>();
            for (int i=1; i<=COUNT; i++) {
                String key = "local-" + i + ".wav";
                try (OutputStream out = new FileOutputStream(new File(dir,key))) {
                    out.write(new byte[128]);
                }
                entries.add(new Queue.Song(key,"Track "+i,"2:40"));
            }
            q.change("","add",0,"",entries);
        } catch (IOException e) { throw new AssertionError(e); }
    }
}
