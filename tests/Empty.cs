using System;
using System.IO;
using System.Collections.Generic;

class Empty {
    static void Main() {
        string dir =
            Directory.CreateDirectory(Path.Combine(Path.GetTempPath(), Guid.NewGuid().ToString()))
                .FullName;
        for (int n = 0; n <= 30; n++) {
            for (int current = -1; current <= n; current++) {
                bool valid = current >= 0 && current < n;
                if (Catalog.ContinueAfter(current, n, true) != valid ||
                    Catalog.ContinueAfter(current, n, false) != (valid && current < n - 1))
                    throw new Exception("Repeat and stop behavior");
            }
        }
        try {
            var q = new Catalog(dir);
            if (q.songs.Count != 0 || q.hidden.Count != 0)
                throw new Exception("Expected a fresh playlist");
            var a = new Song("local-a.mp3", "A", "1:01");
            var b = new Song("local-b.wav", "B", "2:00");
            q.Change(null, "add", added: new List<Song> { a, b });
            q.Change(b, "move", 0);
            q.Change(b, "rename", 0, "New title");
            q = new Catalog(dir);
            if (q.songs[0].name != "New title")
                throw new Exception("Saved order or name");
            while (q.songs.Count != 0) q.Change(q.songs[0], "remove");
            q = new Catalog(dir);
            if (q.songs.Count != 0 || q.hidden.Count != 2)
                throw new Exception("Removal");
            q.Change(q.hidden[0], "restore");
            if (new Catalog(dir).songs[0].name != "New title")
                throw new Exception("Restore");
            Console.WriteLine("Windows playlist tests passed");
        } finally {
            Directory.Delete(dir, true);
        }
    }
}
