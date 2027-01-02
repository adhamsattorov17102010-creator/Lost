using System;

/** Pixels, seconds and radians. No frame-count assumptions. */
static class Kinetics {
    public sealed class Spring {
        public double x, v, target;
        public void reset(double position) { x = target = position; v = 0; }
        // A release projects a short distance. The same spring can be paused,
        // caught and relaunched without letting a floating control leave the display.
        public void toss(double from, double speed, double low, double high, double density) {
            reset(from);
            if (Math.Abs(speed) < 125*density) return;
            v = Math.Max(-3000*density, Math.Min(3000*density,speed));
            target = Math.Min(high, Math.Max(low, from+v*.083));
            if (target == from) v=0;
        }
        public bool glide(double seconds, double low, double high) {
            target = Math.Min(high, Math.Max(low,target));
            bool more = step(seconds,19,.84,.18);
            if (x < low || x > high) {
                reset(Math.Max(low, Math.Min(high,x)));
                return false;
            }
            return more;
        }
        // Exact solution of x'' + 2ζω x' + ω²(x-target) = 0, 0 < ζ < 1.
        // Changing the destination never zeroes the velocity.
        public bool step(double seconds, double omega, double damping, double tolerance) {
            double a = damping * omega, b = omega * Math.Sqrt(1 - damping * damping);
            double z = x - target, decay = Math.Exp(-a * seconds);
            double c = Math.Cos(b * seconds), s = Math.Sin(b * seconds) / b;
            x = target + decay * (z * c + (v + a*z) * s);
            v = decay * (v*c - (a*v + omega*omega*z)*s);
            if (Math.Abs(x-target) < tolerance && Math.Abs(v) < tolerance * omega) {
                reset(target);
                return false;
            }
            return true;
        }
    }

    /** The list has a single velocity through free travel, edge contact and return. */
    public sealed class Travel {
        private const int IDLE = 0, COAST = 1, RETURN = 2, FOCUS = 3;
        private const double FRICTION = 5.3;
        public readonly Spring axis = new Spring();
        private int mode;
        public double max, limit, density;
        public bool held, reduced;
        public void bounds(double range, double viewport, double pxPerDp) {
            density = pxPerDp;
            max = Math.Max(0, range);
            limit = Math.Max(1, Math.Min(76*density, viewport * .18));
            if (mode == IDLE && !held) axis.reset(bound(axis.x));
            if (mode == RETURN || mode == FOCUS) axis.target = bound(axis.target);
        }
        public double bound(double y) { return Math.Min(max, Math.Max(0, y)); }
        public bool active() { return mode != IDLE && !held; }
        public void stopAt(double y) {
            axis.reset(bound(y));
            held = false;
            mode = IDLE;
        }
        public void grab() { held = true; }
        public void move(double delta) {
            mode = IDLE;
            axis.x += delta;
            if (reduced) axis.x = bound(axis.x);
            else axis.x = Math.Max(-4*limit, Math.Min(max + 4*limit, axis.x));
        }
        public void release(bool dragged, double velocity, bool cancelled) {
            held = false;
            if (reduced) { stopAt(axis.x); return; }
            // Touching an animation pauses it. A new drag supplies its own launch
            // velocity. A grab without displacement retains the incoming momentum.
            if (!cancelled && !dragged && mode != IDLE) return;
            axis.v = dragged && !cancelled ? velocity : 0;
            if (axis.x < 0 || axis.x > max) {
                axis.target = bound(axis.x);
                mode = RETURN;
            } else if (Math.Abs(axis.v) > 12 * density) {
                mode = COAST;
            } else stopAt(axis.x);
        }
        // Mouse-wheel input accumulates around a spring destination. Preserve speed
        // across notches, including the final impulse at the edge.
        public void wheel(double amount) {
            double next = (mode == FOCUS ? axis.target : axis.x) + amount;
            if (reduced) { stopAt(next); return; }
            if ((axis.x <= 0 && amount < 0) || (axis.x >= max && amount > 0)) {
                axis.target = bound(next);
                axis.v = Math.Max(-2400,Math.Min(2400,axis.v + amount*13));
                mode = RETURN;
                held = false;
            } else focus(next);
        }
        public void focus(double y) {
            if (reduced) { stopAt(y); return; }
            held = false;
            axis.target = bound(y);
            mode = FOCUS;
        }
        // Stretch is bounded even after a fast fling. Near the edge its slope
        // is 1, so a grab or reversal doesn't cause a discontinuity.
        public double pull() {
            double d = bound(axis.x) - axis.x;
            return d == 0 ? 0 : d / (1 + Math.Abs(d) / limit);
        }
        public void step(double dt) {
            if (!active() || dt <= 0) return;
            if (mode == COAST) {
                double f = Math.Exp(-FRICTION*dt);
                double next = axis.x + axis.v * (1-f) / FRICTION;
                if (next >= 0 && next <= max) {
                    axis.x = next;
                    axis.v *= f;
                    if (Math.Abs(axis.v) < 9 * density) stopAt(axis.x);
                    return;
                }
                // Integrate exactly to impact before handing the remainder to the spring.
                double edge = bound(next);
                double ratio = Math.Min(1, Math.Max(f, 1 - (edge-axis.x)*FRICTION/axis.v));
                dt = Math.Max(0, dt + Math.Log(ratio)/FRICTION);
                axis.x = axis.target = edge;
                axis.v *= ratio;
                mode = RETURN;
            }
            if (!axis.step(dt, mode == FOCUS ? 17 : 23, mode == FOCUS ? .91 : .8, .12*density))
                stopAt(axis.target);
        }
    }
}
