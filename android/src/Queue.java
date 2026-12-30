package app.lost.offline;
import java.io.*;
import java.nio.file.*;
import java.util.*;
class Queue {
    static class Song {
        final String key, name, time;
        Song(String k, String n, String t) {
            key = k;
            name = n;
            time = t;
        }
    }
    final File dir, file;
    ArrayList<Song> songs = new ArrayList<>(), hidden = new ArrayList<>();
    static boolean continueAfter(int current, int count, boolean loop) {
        return current >= 0 && current < count && (current + 1 < count || loop);
    }
    int revision;
    Queue(File d) throws IOException {
        dir = d;
        file = new File(d, "glass.bin");
        if (file.exists()) {
            try (DataInputStream in = new DataInputStream(new FileInputStream(file))) {
                if (!in.readUTF().equals("Lost2"))
                    throw new IOException();
                for (ArrayList<Song> list : Arrays.asList(songs, hidden)) {
                    int n = in.readInt();
                    for (int j = 0; j < n; j++)
                        list.add(new Song(in.readUTF(), in.readUTF(), in.readUTF()));
                }
            }
        }
    }
    int find(String key) {
        for (int j = 0; j < songs.size(); j++)
            if (songs.get(j).key.equals(key))
                return j;
        return -1;
    }
    void change(String key, String action, int position, String title, List<Song> added)
        throws IOException {
        ArrayList<Song> a = new ArrayList<>(songs), b = new ArrayList<>(hidden);
        int i = find(key);
        if (action.equals("add"))
            a.addAll(added);
        else if (action.equals("restore")) {
            for (Song s : hidden)
                if (s.key.equals(key)) {
                    a.add(s);
                    b.remove(s);
                    break;
                }
        } else if (i >= 0) {
            Song s = a.get(i);
            if (action.equals("move"))
                a.add(Math.max(0, Math.min(position, a.size() - 1)), a.remove(i));
            if (action.equals("rename") && !title.trim().isEmpty())
                a.set(i, new Song(key, title.trim(), s.time));
            if (action.equals("remove"))
                b.add(a.remove(i));
        }
        File temp = new File(dir, "glass.tmp");
        try (FileOutputStream f = new FileOutputStream(temp);
            DataOutputStream out = new DataOutputStream(new BufferedOutputStream(f))) {
            out.writeUTF("Lost2");
            for (ArrayList<Song> list : Arrays.asList(a, b)) {
                out.writeInt(list.size());
                for (Song s : list) {
                    out.writeUTF(s.key);
                    out.writeUTF(s.name);
                    out.writeUTF(s.time);
                }
            }
            out.flush();
            f.getFD().sync();
        }
        Files.move(temp.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE,
            StandardCopyOption.REPLACE_EXISTING);
        songs = a;
        hidden = b;
        revision++;
    }
}
