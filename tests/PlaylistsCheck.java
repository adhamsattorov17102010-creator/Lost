package app.lost.offline;
import java.io.*;
import java.util.*;
import java.nio.file.*;
public class PlaylistsCheck {
    static void check(boolean result) { if(!result) throw new AssertionError(); }
    public static void main(String[] args) throws Exception {
        File dir = Files.createTempDirectory("lost-tabs").toFile();
        Queue legacy = new Queue(dir);
        check(legacy.songs.isEmpty());
        ArrayList<Queue.Song> fixtures = new ArrayList<>();
        for (int j=0;j<10;j++) fixtures.add(new Queue.Song("local-"+j+".audio","Track "+j,"1:00"));
        legacy.change("","add",0,"",fixtures);
        Queue.Song local = new Queue.Song("local-old.audio","Old import","1:10");
        legacy.change("","add",0,"",Arrays.asList(local));
        legacy.change(local.key,"move",0,"",null);
        legacy.change("local-7.audio","remove",0,"",null);
        byte[] original = Files.readAllBytes(legacy.file.toPath());
        Playlists lists = new Playlists(dir);
        check(lists.original.songs.size()==10 && lists.original.find(local.key)==0);
        Queue first = lists.create("Focus");
        Queue second = lists.create("Road");
        check(first.songs.isEmpty() && second.hidden.isEmpty() && !lists.available(" focus ",null));
        first.change("","add",0,"",Arrays.asList(local,lists.original.songs.get(8),local));
        check(first.songs.size()==2);
        first.change(local.key,"remove",0,"",null);
        first.change("","add",0,"",Arrays.asList(local));
        check(first.hidden.isEmpty() && first.find(local.key)==1);
        first.change(local.key,"rename",0,"Night",null);
        lists.change(first,"Evening",true);
        Playlists again = new Playlists(dir);
        check(again.get(first.id)==again.original && again.all.get(1).archived);
        again.change(again.all.get(1),"Night",false);
        Playlists tail = new Playlists(dir);
        check(tail.get(first.id).songs.get(1).name.equals("Night"));
        check(tail.get(second.id).songs.isEmpty());
        check(tail.original.songs.get(0).name.equals("Old import"));
        check(Arrays.equals(original,Files.readAllBytes(legacy.file.toPath())));
        System.out.println("Android playlist isolation, archival, migration, sharing and restore passed");
    }
}
