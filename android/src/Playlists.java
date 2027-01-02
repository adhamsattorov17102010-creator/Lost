package app.lost.offline;

import java.io.*;
import java.nio.file.*;
import java.util.*;

/** The default playlist always keeps the pre-2.0 file. Tracks across lists share one audio key. */
final class Playlists {
    final ArrayList<Queue> all = new ArrayList<>();
    final File dir, index;
    final Queue original;
    Playlists(File dir) throws IOException {
        this.dir = dir;
        original = new Queue(dir);
        all.add(original);
        index = new File(dir, "tabs.bin");
        if (!index.exists()) return;
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(new FileInputStream(index)))) {
            if (!in.readUTF().equals("LostTabs1")) throw new IOException();
            int count = in.readInt();
            for (int j=0; j<count; j++) {
                String id = in.readUTF(), title = in.readUTF();
                if (!id.matches("[a-f0-9-]{36}")) throw new IOException();
                Queue item = new Queue(dir,id,title);
                item.archived = in.readBoolean();
                all.add(item);
            }
        }
    }
    Queue get(String id) {
        for (Queue item:all) if (!item.archived && item.id.equals(id)) return item;
        return original;
    }
    boolean available(String title, Queue except) {
        if (title.trim().isEmpty()) return false;
        for (Queue item:all)
            if (item != except && item.title.equalsIgnoreCase(title.trim())) return false;
        return true;
    }
    Queue create(String title) throws IOException {
        if (!available(title,null)) throw new IllegalArgumentException();
        Queue item = new Queue(dir,UUID.randomUUID().toString(),title.trim());
        all.add(item);
        try { save(); } catch (IOException e) { all.remove(item); throw e; }
        return item;
    }
    void change(Queue item, String title, boolean archived) throws IOException {
        if (item == original || !available(title,item)) throw new IllegalArgumentException();
        String old = item.title;
        boolean prev = item.archived;
        item.title = title.trim();
        item.archived = archived;
        try { save(); } catch (IOException e) { item.title=old; item.archived=prev; throw e; }
    }
    private void save() throws IOException {
        File temp = new File(dir,"tabs.tmp");
        try(DataOutputStream out=new DataOutputStream(new BufferedOutputStream(new FileOutputStream(temp)))) {
            out.writeUTF("LostTabs1");
            out.writeInt(all.size()-1);
            for (Queue item:all) if (item != original) {
                out.writeUTF(item.id);out.writeUTF(item.title);out.writeBoolean(item.archived);
            }
        }
        Files.move(temp.toPath(),index.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
    }
}
