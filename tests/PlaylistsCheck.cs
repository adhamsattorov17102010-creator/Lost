using System;
using System.IO;
using System.Collections.Generic;
class PlaylistsCheck {
    static void Check(bool ok) { if(!ok) throw new Exception("Playlist mismatch"); }
    static void Main() {
        string d=Directory.CreateDirectory(Path.Combine(Path.GetTempPath(),Guid.NewGuid().ToString())).FullName;
        var legacy=new Catalog(d);
        Check(legacy.songs.Count==0);
        var fixtures=new List<Song>();
        for(int j=0;j<10;j++) fixtures.Add(new Song("local-"+j+".wav","Track "+j,"1:00"));
        legacy.Change(null,"add",0,"",fixtures);
        var local=new Song("local-old.flac","Old import","1:10");
        legacy.Change(null,"add",0,"",new List<Song>{local});
        legacy.Change(local,"move",0);
        legacy.Change(legacy.songs[7],"remove");
        string original=Convert.ToBase64String(File.ReadAllBytes(Path.Combine(d,"glass.bin")));
        var lists=new Playlists(d);
        Check(lists.original.songs.Count==10 && lists.original.songs[0].key==local.key);
        var first=lists.Create("Focus");
        var second=lists.Create("Road");
        Check(first.songs.Count==0 && second.hidden.Count==0 && !lists.Available(" focus ",null));
        first.Change(null,"add",0,"",new List<Song>{local,lists.original.songs[8],local});
        Check(first.songs.Count==2);
        first.Change(local,"remove");
        first.Change(null,"add",0,"",new List<Song>{local});
        Check(first.hidden.Count==0 && first.songs[1].key==local.key);
        first.Change(local,"rename",0,"Night");
        lists.Change(first,"Evening",true);
        var again=new Playlists(d);
        Check(again.Get(first.id)==again.original && again.all[1].archived);
        again.Change(again.all[1],"Night",false);
        var tail=new Playlists(d);
        Check(tail.Get(first.id).songs[1].name=="Night");
        Check(tail.Get(second.id).songs.Count==0);
        Check(tail.original.songs[0].name=="Old import");
        Check(original==Convert.ToBase64String(File.ReadAllBytes(Path.Combine(d,"glass.bin"))));
        Console.WriteLine("Windows playlist isolation, archival, migration, sharing and restore passed");
        Directory.Delete(d,true);
    }
}
