package app.lost.offline;
// Identical gestures in logical pixels for the Android and Windows solvers.
class MotionTrace {
    public static void main(String[] args) {
        for (int fps : new int[]{30,60,90,120,144}) {
            Kinetics.Spring button = new Kinetics.Spring(), orb = new Kinetics.Spring();
            Kinetics.Travel list = new Kinetics.Travel();
            list.bounds(700,440,1);
            list.release(true,3600,false);
            orb.toss(70,1900,0,350,1);
            button.target=1;
            for (int i=0;i<fps*4;i++) {
                if(i==fps/8) {button.target=0; list.grab();}
                if(i==fps/6) button.target=1;
                if(i==fps/3) list.release(false,0,false);
                if(i==fps/2) button.target=0;
                if(i==fps) list.focus(654);
                if(i==fps+fps/2) {list.grab();list.move(151);list.release(true,380,false);}
                if(i==fps*2) {list.grab();list.move(-278);list.release(true,-2650,false);}
                if(i==fps*3) {list.grab();list.move(-108);list.release(true,0,false);}
                double dt=1.0/fps;
                list.step(dt); button.step(dt,38,.755,.001); orb.glide(dt,0,350);
                System.out.println(fps+" "+i+" "+button.x+" "+list.axis.x+" "+list.axis.v+" "+list.pull()+" "+orb.x);
            }
        }
    }
}
