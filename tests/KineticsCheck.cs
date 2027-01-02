using System;
class KineticsCheck {
    static void Require(bool condition) { if(!condition) throw new Exception("Motion check failed"); }
    static void Main() {
        double reference=-1;
        foreach(int fps in new int[]{30,60,90,120,144}) {
            double dt=1.0/fps;
            var p=new Kinetics.Spring();
            p.target=1;
            double peak=0;
            for(int j=0;j<fps;j++) {p.step(dt,38,.755,.001);peak=Math.Max(peak,p.x);}
            Require(p.x==1 && peak>=1 && peak<1.04);
            p.target=0;
            p.step(.04,38,.755,.001);
            double velocity=p.v;
            p.target=1; Require(p.v==velocity && velocity<0);
            var t=new Kinetics.Travel();
            t.bounds(1000,460,1);
            t.release(true,3800,false);
            for(int j=0;j<fps/2;j++) t.step(dt);
            if(reference<0) reference=t.axis.x;
            Require(Math.Abs(t.axis.x-reference)<.001);
            foreach(double initial in new double[]{-8500,-3000,-75,48,3400,8600}) {
                t.stopAt(450);
                t.release(true,initial,false);
                for(int j=0;j<fps*3;j++) {
                    t.step(dt);
                    Require(Math.Abs(t.pull())<=t.limit);
                    if(j==3) {
                        double x=t.axis.x,v=t.axis.v;
                        t.grab();t.step(.5);t.release(false,0,false);
                        Require(x==t.axis.x && v==t.axis.v);
                    }
                }
                Require(!t.active() && t.axis.x==t.bound(t.axis.x));
                p.toss(100,initial,0,315,1);
                for(int j=0;j<fps;j++) {
                    p.glide(dt,0,315);
                    Require(p.x>=0 && p.x<=315);
                }
                Require(p.v==0);
            }
            t.stopAt(0); t.wheel(-78); t.step(dt); Require(t.pull()>0);
            for(int j=0;j<fps;j++)t.step(dt);
            Require(!t.active() && t.axis.x==0);
            for(int j=0;j<6;j++){t.wheel(78);t.step(dt);}
            for(int j=0;j<fps;j++)t.step(dt);
            Require(!t.active() && t.axis.x==468);
            t.reduced=true;t.stopAt(0);t.grab();t.move(-120);t.release(true,-1800,false);
            Require(t.pull()==0 && t.axis.x==0 && !t.active());
            t.focus(700);t.wheel(78);Require(t.axis.x==778 && !t.active());
        }
        Console.WriteLine("Windows springs, momentum, edge stretch, flick limits, repeated wheel input and reduced motion passed at 30/60/90/120/144 Hz");
    }
}
