using System;
using System.IO;
using System.Collections.Generic;
class Song {
    public readonly string key, name, time;
    public Song(string k, string n, string t) {
        key = k;
        name = n;
        time = t;
    }
}
class Catalog {
    public List<Song> songs = new List<Song>(), hidden = new List<Song>();
    public static bool ContinueAfter(int current, int count, bool loop) {
        return current >= 0 && current < count && (current + 1 < count || loop);
    }
    string path;
    public readonly string id;
    public string title;
    public bool archived;
    public Catalog(string dir) : this(dir, "", "Lost") {}
    public Catalog(string dir, string id, string title) {
        this.id = id;
        this.title = title;
        path = Path.Combine(dir, id == "" ? "glass.bin" : "list-" + id + ".bin");
        if (!File.Exists(path))
            return;
        using (var r = new BinaryReader(File.OpenRead(path))) {
            if (r.ReadString() != "Lost2")
                throw new InvalidDataException();
            Read(r, songs);
            Read(r, hidden);
        }
    }
    void Read(BinaryReader r, List<Song> list) {
        int n = r.ReadInt32();
        while (n-- > 0) {
            var s = new Song(r.ReadString(), r.ReadString(), r.ReadString());
            if (Path.GetFileName(s.key) != s.key)
                throw new InvalidDataException();
            list.Add(s);
        }
    }
    public void Change(Song s, string action, int to = 0, string title = "", List<Song> added = null) {
        var a = new List<Song>(songs);
        var b = new List<Song>(hidden);
        int i = a.IndexOf(s);
        if (action == "add") {
            var keys = new HashSet<string>();
            foreach (var item in a) keys.Add(item.key);
            foreach (var item in added) if (keys.Add(item.key)) a.Add(item);
            b.RemoveAll(item => keys.Contains(item.key));
        } else if (action == "restore") {
            if (b.Remove(s))
                a.Add(s);
        } else if (i >= 0) {
            if (action == "move") {
                a.RemoveAt(i);
                a.Insert(Math.Max(0, Math.Min(a.Count, to)), s);
            }
            if (action == "remove") {
                a.RemoveAt(i);
                b.Add(s);
            }
            if (action == "rename" && title.Trim() != "")
                a[i] = new Song(s.key, title.Trim(), s.time);
        }
        string temp = path + ".tmp";
        using (var w = new BinaryWriter(File.Create(temp))) {
            w.Write("Lost2");
            foreach (var list in new[] { a, b }) {
                w.Write(list.Count);
                foreach (var t in list) {
                    w.Write(t.key);
                    w.Write(t.name);
                    w.Write(t.time);
                }
            }
        }
        if (File.Exists(path))
            File.Replace(temp, path, path + ".bak");
        else
            File.Move(temp, path);
        songs = a;
        hidden = b;
    }
}
