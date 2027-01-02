package app.lost.offline;
final class KineticsCheck {
    private static void require(boolean value) { if (!value) throw new AssertionError(); }
    public static void main(String[] args) {
        double reference=-1;
        for (int fps : new int[]{30,60,90,120,144}) {
            Kinetics.Spring p = new Kinetics.Spring();
            p.target=1;
            double peak=0;
            for(int j=0;j<fps;j++) { p.step(1.0/fps,38,.755,.001); peak=Math.max(peak,p.x); }
            require(p.x==1 && peak>=1 && peak<1.04);
            p.target=0;
            p.step(.04,38,.755,.001);
            double velocity=p.v;
            p.target=1; require(p.v==velocity && velocity<0);
            Kinetics.Travel t = new Kinetics.Travel();
            t.bounds(1000,460,1);
            t.release(true,3800,false);
            for(int j=0;j<fps/2;j++) t.step(1.0/fps);
            if(reference<0) reference=t.axis.x;
            require(Math.abs(t.axis.x-reference)<.001);
            for(double initial : new double[]{-8500,-3000,-75,48,3400,8600}) {
                t.stopAt(450);
                t.release(true,initial,false);
                for(int j=0;j<fps*3;j++) {
                    t.step(1.0/fps);
                    require(Math.abs(t.pull())<=t.limit);
                    if(j==3) {
                        double x=t.axis.x, v=t.axis.v;
                        t.grab();t.step(.5);t.release(false,0,false);
                        require(x==t.axis.x && v==t.axis.v);
                    }
                }
                require(!t.active() && t.axis.x==t.bound(t.axis.x));
            }
            t.reduced=true;
            t.stopAt(0); t.grab(); t.move(-120); t.release(true,-1800,false);
            require(t.pull()==0 && t.axis.x==0 && !t.active());
            t.focus(700); require(t.axis.x==700 && !t.active());
        }
        System.out.println("Spring, coast, re-grab, edges and reduced motion passed at 30, 60, 90, 120 and 144 Hz");
    }
}
