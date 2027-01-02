using System;
using System.IO;
using System.Collections.Generic;

// Keep glass.bin (or its legacy predecessor) in place. A playlist entry stores a key, never a second audio file.
sealed class Playlists {
    public readonly List<Catalog> all = new List<Catalog>();
    public readonly Catalog original;
    readonly string dir, index;
    public Playlists(string dir) {
        this.dir = dir;
        original = new Catalog(dir);
        all.Add(original);
        index = Path.Combine(dir,"tabs.bin");
        if (!File.Exists(index)) return;
        using (var r = new BinaryReader(File.OpenRead(index))) {
            if (r.ReadString()!="LostTabs1") throw new InvalidDataException();
            int count=r.ReadInt32();
            for (int j=0;j<count;j++) {
                string id=r.ReadString(), name=r.ReadString();
                Guid valid;
                if (!Guid.TryParseExact(id,"N",out valid)) throw new InvalidDataException();
                var item=new Catalog(dir,id,name);
                item.archived=r.ReadBoolean();
                all.Add(item);
            }
        }
    }
    public Catalog Get(string id) {
        return all.Find(item=>!item.archived && item.id==id) ?? original;
    }
    public bool Available(string title,Catalog except) {
        return title.Trim().Length>0 && !all.Exists(item=>item!=except &&
            string.Equals(item.title,title.Trim(),StringComparison.OrdinalIgnoreCase));
    }
    public Catalog Create(string title) {
        if (!Available(title,null)) throw new ArgumentException();
        var item=new Catalog(dir,Guid.NewGuid().ToString("N"),title.Trim());
        all.Add(item);
        try { Save(); } catch { all.Remove(item); throw; }
        return item;
    }
    public void Change(Catalog item,string title,bool archived) {
        if (item==original || !Available(title,item)) throw new ArgumentException();
        string old=item.title;
        bool prev=item.archived;
        item.title=title.Trim();
        item.archived=archived;
        try { Save(); } catch { item.title=old; item.archived=prev; throw; }
    }
    void Save() {
        string temp=index+".tmp";
        using(var w=new BinaryWriter(File.Create(temp))) {
            w.Write("LostTabs1");
            w.Write(all.Count-1);
            foreach(var item in all) if(item!=original) {
                w.Write(item.id);w.Write(item.title);w.Write(item.archived);
            }
        }
        if(File.Exists(index)) File.Replace(temp,index,index+".bak");
        else File.Move(temp,index);
    }
}
