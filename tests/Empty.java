package app.lost.offline;
import java.io.File;
import java.nio.file.Files;
import java.util.Arrays;

class Empty {
    public static void main(String[] args) throws Exception {
        File dir = Files.createTempDirectory("lost-test").toFile();
        for (int n = 0; n <= 30; n++) {
            for (int current = -1; current <= n; current++) {
                boolean valid = current >= 0 && current < n;
                if (Queue.continueAfter(current, n, true) != valid
                    || Queue.continueAfter(current, n, false) != (valid && current < n - 1))
                    throw new AssertionError("Repeat and stop behavior");
            }
        }
        try {
            Queue q = new Queue(dir);
            if (!q.songs.isEmpty() || !q.hidden.isEmpty())
                throw new AssertionError("Fresh playlist");
            q.change("", "add", 0, "",
                Arrays.asList(
                    new Queue.Song("local-a", "A", "1:01"), new Queue.Song("local-b", "B", "2:00")));
            q.change("local-b", "move", 0, "", null);
            q.change("local-b", "rename", 0, "New title", null);
            q = new Queue(dir);
            if (!q.songs.get(0).name.equals("New title"))
                throw new AssertionError("Saved order or name");
            while (!q.songs.isEmpty()) q.change(q.songs.get(0).key, "remove", 0, "", null);
            q = new Queue(dir);
            if (!q.songs.isEmpty() || q.hidden.size() != 2)
                throw new AssertionError("Removal");
            q.change("local-b", "restore", 0, "", null);
            if (!new Queue(dir).songs.get(0).name.equals("New title"))
                throw new AssertionError("Restore");
            System.out.println("Android playlist tests passed");
        } finally {
            for (File f : dir.listFiles()) f.delete();
            dir.delete();
        }
    }
}
