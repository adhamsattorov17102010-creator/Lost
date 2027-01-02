package app.lost.offline;

/** Pixels, seconds and radians. No frame-count assumptions. */
final class Kinetics {
    static final class Spring {
        double x, v, target;
        void reset(double position) { x = target = position; v = 0; }
        // A release projects a short distance. The same spring can be paused,
        // caught and relaunched without letting a floating control leave the display.
        void toss(double from, double speed, double low, double high, double density) {
            reset(from);
            if (Math.abs(speed) < 125*density) return;
            v = Math.max(-3000*density, Math.min(3000*density,speed));
            target = Math.min(high, Math.max(low, from+v*.083));
            if (target == from) v=0;
        }
        boolean glide(double seconds, double low, double high) {
            target = Math.min(high, Math.max(low,target));
            boolean more = step(seconds,19,.84,.18);
            if (x < low || x > high) {
                reset(Math.max(low, Math.min(high,x)));
                return false;
            }
            return more;
        }
        // Exact solution of x'' + 2ζω x' + ω²(x-target) = 0, 0 < ζ < 1.
        // Changing the destination never zeroes the velocity.
        boolean step(double seconds, double omega, double damping, double tolerance) {
            double a = damping * omega, b = omega * Math.sqrt(1 - damping * damping);
            double z = x - target, decay = Math.exp(-a * seconds);
            double c = Math.cos(b * seconds), s = Math.sin(b * seconds) / b;
            x = target + decay * (z * c + (v + a*z) * s);
            v = decay * (v*c - (a*v + omega*omega*z)*s);
            if (Math.abs(x-target) < tolerance && Math.abs(v) < tolerance * omega) {
                reset(target);
                return false;
            }
            return true;
        }
    }

    /** The list has a single velocity through free travel, edge contact and return. */
    static final class Travel {
        private static final int IDLE = 0, COAST = 1, RETURN = 2, FOCUS = 3;
        private static final double FRICTION = 5.3;
        final Spring axis = new Spring();
        private int mode;
        double max, limit, density;
        boolean held, reduced;
        void bounds(double range, double viewport, double pxPerDp) {
            density = pxPerDp;
            max = Math.max(0, range);
            limit = Math.max(1, Math.min(76*density, viewport * .18));
            if (mode == IDLE && !held) axis.reset(bound(axis.x));
            if (mode == RETURN || mode == FOCUS) axis.target = bound(axis.target);
        }
        double bound(double y) { return Math.min(max, Math.max(0, y)); }
        boolean active() { return mode != IDLE && !held; }
        void stopAt(double y) {
            axis.reset(bound(y));
            held = false;
            mode = IDLE;
        }
        void grab() { held = true; }
        void move(double delta) {
            mode = IDLE;
            axis.x += delta;
            if (reduced) axis.x = bound(axis.x);
            else axis.x = Math.max(-4*limit, Math.min(max + 4*limit, axis.x));
        }
        void release(boolean dragged, double velocity, boolean cancelled) {
            held = false;
            if (reduced) { stopAt(axis.x); return; }
            // Touching an animation pauses it. A new drag supplies its own launch
            // velocity. A grab without displacement retains the incoming momentum.
            if (!cancelled && !dragged && mode != IDLE) return;
            axis.v = dragged && !cancelled ? velocity : 0;
            if (axis.x < 0 || axis.x > max) {
                axis.target = bound(axis.x);
                mode = RETURN;
            } else if (Math.abs(axis.v) > 12 * density) {
                mode = COAST;
            } else stopAt(axis.x);
        }
        void focus(double y) {
            if (reduced) { stopAt(y); return; }
            held = false;
            axis.target = bound(y);
            mode = FOCUS;
        }
        // Stretch is bounded even after a fast fling. Near the edge its slope
        // is 1, so a grab or reversal doesn't cause a discontinuity.
        double pull() {
            double d = bound(axis.x) - axis.x;
            return d == 0 ? 0 : d / (1 + Math.abs(d) / limit);
        }
        void step(double dt) {
            if (!active() || dt <= 0) return;
            if (mode == COAST) {
                double f = Math.exp(-FRICTION*dt);
                double next = axis.x + axis.v * (1-f) / FRICTION;
                if (next >= 0 && next <= max) {
                    axis.x = next;
                    axis.v *= f;
                    if (Math.abs(axis.v) < 9 * density) stopAt(axis.x);
                    return;
                }
                // Integrate exactly to impact before handing the remainder to the spring.
                double edge = bound(next);
                double ratio = Math.min(1, Math.max(f, 1 - (edge-axis.x)*FRICTION/axis.v));
                dt = Math.max(0, dt + Math.log(ratio)/FRICTION);
                axis.x = axis.target = edge;
                axis.v *= ratio;
                mode = RETURN;
            }
            if (!axis.step(dt, mode == FOCUS ? 17 : 23, mode == FOCUS ? .91 : .8, .12*density))
                stopAt(axis.target);
        }
    }
}
