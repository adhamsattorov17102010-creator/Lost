using System;
using System.Diagnostics;
using System.Windows;
using System.Windows.Controls;
using System.Windows.Controls.Primitives;
using System.Windows.Input;
using System.Windows.Media;

static class Motion {
    public static bool manual;
    public static bool Reduced { get { return manual || !SystemParameters.ClientAreaAnimation; } }

    // Subscribe only during movement. A clock must never retain an unloaded window.
    internal sealed class Frames {
        readonly Func<double,bool> update;
        readonly Stopwatch watch = new Stopwatch();
        public Frames(FrameworkElement view, Func<double,bool> step) {
            update = step;
            view.Unloaded += (s,e) => Stop();
        }
        public void Start() {
            if (watch.IsRunning) return;
            watch.Restart();
            CompositionTarget.Rendering += Tick;
        }
        void Tick(object sender, EventArgs e) {
            if (!watch.IsRunning) return;
            double dt = watch.Elapsed.TotalSeconds;
            watch.Restart();
            if (!update(dt)) Stop();
        }
        public void Stop() {
            if (!watch.IsRunning) return;
            CompositionTarget.Rendering -= Tick;
            watch.Stop();
        }
    }

    // Retarget from the current displacement AND velocity on rapid taps.
    public static void Press(FrameworkElement view, double sx, double sy,
                             Action<double,bool> paint = null, FrameworkElement input = null) {
        input = input ?? view;
        var spring = new Kinetics.Spring();
        var scale = new ScaleTransform();
        view.RenderTransformOrigin = new Point(.5,.5);
        view.RenderTransform = scale;
        bool down = false;
        Action draw = () => {
            double p = Math.Max(-.05, Math.Min(1.05, spring.x));
            scale.ScaleX = 1 - sx*p;
            scale.ScaleY = 1 - sy*p;
            if (paint != null) paint(p,down);
        };
        var frames = new Frames(view, dt => {
            if (Reduced) spring.reset(0);
            bool more = !Reduced && spring.step(dt,38,.755,.001);
            draw();
            return more;
        });
        Action<bool> set = pressed => {
            if (pressed == down) return;
            down = pressed;
            if (Reduced) { frames.Stop(); spring.reset(0); }
            else { spring.target = pressed ? 1 : 0; frames.Start(); }
            draw();
        };
        input.PreviewMouseLeftButtonDown += (s,e) => set(true);
        input.AddHandler(UIElement.PreviewMouseLeftButtonUpEvent,
            new MouseButtonEventHandler((s,e) => set(false)),true);
        input.LostMouseCapture += (s,e) => set(false);
        input.MouseLeave += (s,e) => set(false);
        input.PreviewKeyDown += (s,e) => {
            if (e.Key == Key.Space || e.Key == Key.Enter) set(true);
        };
        input.PreviewKeyUp += (s,e) => {
            if (e.Key == Key.Space || e.Key == Key.Enter) set(false);
        };
        view.IsVisibleChanged += (s,e) => {
            if (!(bool)e.NewValue) { frames.Stop(); down = false; spring.reset(0); draw(); }
        };
    }
    public static void SliderFeedback(Slider slider) {
        Brush normal = slider.Foreground;
        Press(slider,0,-.18,(p,down) => slider.Foreground = down ? Brushes.White : normal);
    }

    // Average the most recent pointer samples instead of relying on a single mouse delta.
    internal sealed class Speed {
        double x, time, lastSpeed;
        public void Begin(double position) {
            x = position; time = Now(); lastSpeed = 0;
        }
        static double Now() { return (double)Stopwatch.GetTimestamp()/Stopwatch.Frequency; }
        public void Add(double position) {
            double next = Now(), dt = next-time;
            if (dt < .001) return;
            double v = Math.Max(-6500, Math.Min(6500, (position-x)/dt));
            lastSpeed = (dt > .09 ? 0 : lastSpeed) + (1-Math.Exp(-34*dt)) *
                        (v - (dt > .09 ? 0 : lastSpeed));
            x=position; time=next;
        }
        public double Release() { return lastSpeed*Math.Exp(-35*Math.Max(0,Now()-time-.016)); }
    }
}

// Shared by the playlist and all app-owned scrollable menus.
sealed class Glide : ScrollViewer {
    readonly Kinetics.Travel travel = new Kinetics.Travel();
    readonly StackPanel panel;
    readonly ScaleTransform stretch = new ScaleTransform();
    readonly TranslateTransform shift = new TranslateTransform();
    readonly Motion.Frames frames;
    readonly Motion.Speed speed = new Motion.Speed();
    bool tracking, dragging, grabbed;
    double first, previous;
    public Glide(StackPanel content) {
        panel = content;
        Content = content;
        var group = new TransformGroup();
        group.Children.Add(stretch); group.Children.Add(shift);
        panel.RenderTransform = group;
        VerticalScrollBarVisibility = ScrollBarVisibility.Auto;
        HorizontalScrollBarVisibility = ScrollBarVisibility.Disabled;
        CanContentScroll = false;
        PanningMode = PanningMode.None;
        Stylus.SetIsPressAndHoldEnabled(this,false);
        Stylus.SetIsFlicksEnabled(this,false);
        frames = new Motion.Frames(this,dt => {
            Bounds();
            if (travel.reduced) travel.stopAt(travel.axis.x);
            else travel.step(dt);
            Display();
            return travel.active();
        });
        PreviewMouseLeftButtonDown += Down;
        PreviewMouseMove += MovePointer;
        AddHandler(PreviewMouseLeftButtonUpEvent,new MouseButtonEventHandler(Up),true);
        LostMouseCapture += (s,e) => {
            if (tracking && e.OriginalSource == this && !IsMouseCaptured) End(true);
        };
        MouseLeave += (s,e) => {
            if (tracking && !IsMouseCaptured && Mouse.Captured == null) End(true);
        };
        Unloaded += (s,e) => Stop();
        IsVisibleChanged += (s,e) => { if (!(bool)e.NewValue) Stop(); };
        PreviewKeyDown += (s,e) => Stop();
    }
    // One position drives the track and the content. The thumb always follows the true offset,
    // including while the wheel spring is settling. A direct drag owns the offset immediately.
    public FrameworkElement WithTrail(Brush accent) {
        VerticalScrollBarVisibility = ScrollBarVisibility.Hidden;
        var container = new DockPanel();
        var lane = new Grid {
            Width=15, Background=Brushes.Transparent, Cursor=Cursors.Hand,
            Margin=new Thickness(0,3,0,3), ClipToBounds=true, Visibility=Visibility.Collapsed
        };
        var rail = new Border { Width=3, Background=accent, Opacity=.15, CornerRadius=new CornerRadius(2) };
        var shiftY = new TranslateTransform();
        var thumb = new Border {
            Width=6, Height=24, Opacity=.78, Background=accent,
            VerticalAlignment=VerticalAlignment.Top, CornerRadius=new CornerRadius(5),
            RenderTransform=shiftY
        };
        lane.Children.Add(rail);
        lane.Children.Add(thumb);
        DockPanel.SetDock(lane,Dock.Right);
        container.Children.Add(lane);
        container.Children.Add(this);
        bool held=false;
        double grabAt=0, track=0;
        Action refresh = () => {
            bool show=ScrollableHeight>.5 && ViewportHeight>0;
            lane.Visibility=show ? Visibility.Visible : Visibility.Collapsed;
            if (!show) return;
            double height=lane.ActualHeight;
            thumb.Height=Math.Min(height*.55,Math.Min(44,Math.Max(20,height*ViewportHeight/ExtentHeight)));
            track=Math.Max(0,height-thumb.Height);
            shiftY.Y=track*VerticalOffset/ScrollableHeight;
        };
        ScrollChanged += (s,e) => refresh();
        lane.SizeChanged += (s,e) => refresh();
        var shape=new Border { Width=6, Background=accent, CornerRadius=new CornerRadius(5),
                               IsHitTestVisible=false };
        thumb.Background=Brushes.Transparent;
        thumb.Child=shape;
        Motion.Press(shape,-.45,0,(p,down) => {
            shape.Background=down ? Brushes.White : accent;
            thumb.Opacity=down || lane.IsMouseOver ? 1 : .78;
        },lane);
        lane.MouseEnter += (s,e) => { thumb.Opacity=1; rail.Opacity=.27; };
        lane.MouseLeave += (s,e) => { if(!held) thumb.Opacity=.78; rail.Opacity=.15; };
        lane.MouseLeftButtonDown += (s,e) => {
            e.Handled=true;
            if(track<=0) return;
            double y=e.GetPosition(lane).Y;
            Align();
            grabAt=y-shiftY.Y;
            if (grabAt>=-3 && grabAt<=thumb.Height+3) {
                Stop();
                held=lane.CaptureMouse();
            } else {
                travel.focus((y-thumb.Height*.5)*ScrollableHeight/track);
                Schedule();
            }
        };
        lane.MouseMove += (s,e) => {
            if(!held || track<=0) return;
            Bounds();
            travel.stopAt((e.GetPosition(lane).Y-grabAt)*ScrollableHeight/track);
            Display();
        };
        lane.MouseLeftButtonUp += (s,e) => { if (held) lane.ReleaseMouseCapture(); e.Handled=true; };
        lane.LostMouseCapture += (s,e) => { held=false; thumb.Opacity=lane.IsMouseOver ? 1 : .78; };
        lane.PreviewMouseWheel += (s,e) => { if (!held) OnPreviewMouseWheel(e); };
        System.Windows.Automation.AutomationProperties.SetName(lane,"Scroll playlist");
        return container;
    }
    void Bounds() {
        travel.reduced = Motion.Reduced;
        travel.bounds(ScrollableHeight,ViewportHeight,1);
    }
    void Align() {
        Bounds();
        if (!travel.active() && !travel.held) travel.stopAt(VerticalOffset);
    }
    void Display() {
        double offset = travel.bound(travel.axis.x);
        if (Math.Abs(VerticalOffset - offset) > .01) ScrollToVerticalOffset(offset);
        double pull = travel.pull();
        stretch.CenterY = pull >= 0 ? 0 : panel.ActualHeight;
        stretch.ScaleY = 1 + .72 * Math.Abs(pull) / Math.Max(1,ViewportHeight);
        shift.Y = .28 * pull;
    }
    void Schedule() {
        Display();
        if (travel.active()) frames.Start();
        else frames.Stop();
    }
    public void Stop() {
        frames.Stop();
        tracking = dragging = grabbed = false;
        if (IsMouseCaptured) ReleaseMouseCapture();
        Bounds();
        travel.stopAt(VerticalOffset);
        shift.Y = 0;
        stretch.ScaleY = 1;
    }
    public void Reveal(FrameworkElement item, bool centered) {
        if (!IsVisible || item == null || item.Parent != panel || tracking) return;
        if (!panel.IsArrangeValid) UpdateLayout();
        Align();
        double top = VisualTreeHelper.GetOffset(item).Y;
        if (!centered && top >= VerticalOffset && top + item.ActualHeight <= VerticalOffset + ViewportHeight)
            return;
        travel.focus(top + (item.ActualHeight-ViewportHeight)*.5);
        Schedule();
    }
    protected override void OnPreviewMouseWheel(MouseWheelEventArgs e) {
        if (ScrollableHeight <= 0 || SystemParameters.WheelScrollLines == 0 || tracking) return;
        e.Handled = true;
        Align();
        double step = SystemParameters.WheelScrollLines < 0 ? ViewportHeight :
                      Math.Min(ViewportHeight,26.0*SystemParameters.WheelScrollLines);
        travel.wheel(-step*e.Delta/120.0);
        Schedule();
    }
    bool InteractiveInput(DependencyObject o) {
        while (o != null && o != this) {
            if (o is ScrollBar || o is TextBoxBase || o is Slider) return true;
            o = o is Visual ? VisualTreeHelper.GetParent(o) : LogicalTreeHelper.GetParent(o);
        }
        return false;
    }
    void Down(object sender, MouseButtonEventArgs e) {
        if (InteractiveInput(e.OriginalSource as DependencyObject)) { Stop(); return; }
        Align();
        grabbed = travel.active();
        frames.Stop();
        travel.grab();
        first = previous = e.GetPosition(this).Y;
        speed.Begin(-first);
        tracking = true; dragging = false;
        if (grabbed) { e.Handled = true; if (!CaptureMouse()) End(true); }
    }
    void MovePointer(object sender, MouseEventArgs e) {
        if (!tracking) return;
        if (e.LeftButton != MouseButtonState.Pressed) { End(true); return; }
        double y = e.GetPosition(this).Y;
        if (!dragging) {
            double slop = Math.Max(4,SystemParameters.MinimumVerticalDragDistance);
            if (Math.Abs(y-first)<=slop) return;
            dragging = true;
            if (!CaptureMouse()) { End(true); return; }
            previous = first + Math.Sign(y-first)*slop;
        }
        speed.Add(-y);
        travel.move(previous-y);
        previous = y;
        Display(); e.Handled = true;
    }
    void Up(object sender, MouseButtonEventArgs e) {
        if (!tracking) return;
        if (dragging || grabbed) e.Handled = true;
        End(false);
    }
    void End(bool cancel) {
        if (!tracking) return;
        tracking = false;
        if (IsMouseCaptured) ReleaseMouseCapture();
        Bounds();
        travel.release(dragging,speed.Release(),cancel);
        dragging = grabbed = false;
        Schedule();
    }
}
