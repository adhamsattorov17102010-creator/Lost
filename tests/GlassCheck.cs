using System;
class GlassCheck {
    public static void Main() {
        for(int percent = -10; percent <= 110; percent++) {
            if (Math.Abs(Glass.opacity(percent) - (100-Math.Min(80,Math.Max(0,percent)))/100.0) > .0001)
                throw new Exception("Bad transparency");
        }
        int[] src = new int[512*512];
        for(int k=0;k<src.Length;k++) src[k]=k;
        int[] dst = new int[720*576];
        int hash=0;
        int[] sizes = {30,32,38,44,60,79,90,144,176,180,288,352,576};
        foreach(int w in sizes) foreach(int h in sizes) {
            Glass.render(src,512,dst,w,h);
            for(int i=0;i<w*h;i++) {
                int value=dst[i] & 0xffffff;
                double x=value%512-255.5, y=value/512-255.5;
                if ((dst[i]>>24)!=-1 || x*x+y*y>250*250)
                    throw new Exception("Image bounds");
                hash=(hash*31)^value;
            }
            int p=dst[(h/2)*w+w/2]&0xffffff;
            if (Math.Abs(p%512-256)>10||Math.Abs(p/512-256)>10)
                throw new Exception("Bad centre");
        }
        Console.WriteLine("169 sizes, opacity and image coverage OK: " + hash);
    }
}
