package app.lost.offline;
class GlassCheck {
    public static void main(String[] args) {
        for(int percent = -10; percent <= 110; percent++) {
            if (Math.abs(Glass.opacity(percent) - (100-Math.min(80,Math.max(0,percent)))/100.0) > .0001)
                throw new AssertionError("Bad transparency");
        }
        int[] src = new int[512*512];
        for(int k=0;k<src.length;k++) src[k]=k;
        int[] dst = new int[720*576];
        int hash=0;
        int[] sizes = {30,32,38,44,60,79,90,144,176,180,288,352,576};
        for(int w:sizes) for(int h:sizes) {
            Glass.render(src,512,dst,w,h);
            for(int i=0;i<w*h;i++) {
                int value=dst[i] & 0xffffff;
                double x=value%512-255.5, y=value/512-255.5;
                if ((dst[i]>>24)!=-1 || x*x+y*y>250*250)
                    throw new AssertionError("Image bounds");
                hash=(hash*31)^value;
            }
            int p=dst[(h/2)*w+w/2]&0xffffff;
            if (Math.abs(p%512-256)>10||Math.abs(p/512-256)>10)
                throw new AssertionError("Bad centre");
        }
        System.out.println("169 sizes, opacity and image coverage OK: " + hash);
    }
}
