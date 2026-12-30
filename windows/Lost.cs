using System;
using System.IO;
using System.Collections.Generic;
using System.Reflection;
using System.Windows;
using System.Windows.Controls;
using System.Windows.Input;
using System.Windows.Media;
using System.Windows.Media.Imaging;
using System.Windows.Markup;
using System.Windows.Threading;
using System.Windows.Shell;
using System.Threading.Tasks;
[assembly:AssemblyVersion("1.1.0.0")]
class Lost : Window {
    string dir = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData),
                              "LostPublic");
    Catalog q;
    int index, theme = 1;
    bool ready, on, busy, closing, updating;
    Song Current {
        get { return index < 0 || index >= q.songs.Count ? null : q.songs[index]; }
    }
    string[] names = { "AMOLED", "Forest", "Purple", "Ocean", "Ember", "Rose" },
             colors = { "FFFFFF", "6FFAC0", "CEA2FF", "7EDAFF", "FFB57C", "FF9FBE" },
             bases = { "000000", "030E0B", "0C0816", "040C16", "110A07", "12080E" };
    static Brush B(string hex) {
        return (Brush) new BrushConverter().ConvertFromString("#" + hex);
    }
    Brush accent, ink, gray = B("B1B9C4");
    Brush tint(string a) {
        return B(a + colors[theme]);
    }
    Brush grad(Brush a, Brush b) {
        return new LinearGradientBrush(((SolidColorBrush)a).Color, ((SolidColorBrush)b).Color, 53);
    }
    MediaPlayer player;
    TextBlock title, time, total, count, status;
    Button play, import;
    Slider vol = new Slider(), seek = new Slider();
    StackPanel list;
    Glide scroll;
    Window bubble;
    DispatcherTimer timer = new DispatcherTimer();
    static Stream resource(string n) {
        return Assembly.GetExecutingAssembly().GetManifestResourceStream(n);
    }
    static BitmapImage IconPic() {
        var b = new BitmapImage();
        using (var f = resource("icon")) {
            b.BeginInit();
            b.CacheOption = BitmapCacheOption.OnLoad;
            b.StreamSource = f;
            b.EndInit();
        }
        b.Freeze();
        return b;
    }
    class Glide : ScrollViewer {
        bool moving;
        double target, x;
        System.Diagnostics.Stopwatch watch = new System.Diagnostics.Stopwatch();
        public Glide(StackPanel panel) {
            Content = panel;
            VerticalScrollBarVisibility = ScrollBarVisibility.Auto;
            CanContentScroll = false;
            PanningMode = PanningMode.VerticalOnly;
            PreviewMouseDown += (s, e) => Stop();
            Unloaded += (s, e) => Stop();
            PreviewTouchDown += (s, e) => Stop();
        }
        protected override void OnPreviewMouseWheel(MouseWheelEventArgs e) {
            if (ScrollableHeight <= 0 || SystemParameters.WheelScrollLines == 0)
                return;
            if (!moving)
                x = target = VerticalOffset;
            double step = SystemParameters.WheelScrollLines < 0
                              ? ViewportHeight
                              : Math.Min(ViewportHeight, 26.0 * SystemParameters.WheelScrollLines);
            target = Math.Max(0, Math.Min(ScrollableHeight, target - step * e.Delta / 120.0));
            e.Handled = true;
            if (!SystemParameters.ClientAreaAnimation) {
                ScrollToVerticalOffset(target);
                return;
            }
            if (!moving) {
                moving = true;
                watch.Restart();
                CompositionTarget.Rendering += Frame;
            }
        }
        void Frame(object s, EventArgs e) {
            target = Math.Min(target, ScrollableHeight);
            x += (target - x) * (1 - Math.Exp(-22 * watch.Elapsed.TotalSeconds));
            watch.Restart();
            if (Math.Abs(target - x) < .35) {
                x = target;
                Stop();
            }
            ScrollToVerticalOffset(x);
        }
        public void Stop() {
            if (moving) {
                CompositionTarget.Rendering -= Frame;
                moving = false;
                watch.Stop();
            }
        }
    }
    ControlTemplate buttonStyle = (ControlTemplate)XamlReader.Parse(
        @"<ControlTemplate xmlns='http://schemas.microsoft.com/winfx/2006/xaml/presentation' TargetType='Button'><Border CornerRadius='25' BorderBrush='{TemplateBinding BorderBrush}' BorderThickness='{TemplateBinding BorderThickness}' Background='{TemplateBinding Background}'><Grid><Border Name='wash' CornerRadius='25'/><ContentPresenter Margin='{TemplateBinding Padding}' VerticalAlignment='Center' HorizontalAlignment='{TemplateBinding HorizontalContentAlignment}'/></Grid></Border><ControlTemplate.Triggers><Trigger Property='IsMouseOver' Value='True'><Setter TargetName='wash' Property='Background' Value='#18FFFFFF'/></Trigger></ControlTemplate.Triggers></ControlTemplate>");
    TextBlock text(string s, double size, Brush b) {
        return new TextBlock { Text = s, FontSize = size, Foreground = b,
                               VerticalAlignment = VerticalAlignment.Center,
                               TextTrimming = TextTrimming.CharacterEllipsis };
    }
    Button btn(string s, Action click, int width = 0) {
        var b = new Button { Content = s,
                             Height = 40,
                             FontSize = 15,
                             Padding = new Thickness(8, 0, 8, 0),
                             Background = Brushes.Transparent,
                             BorderBrush = Brushes.Transparent,
                             BorderThickness = new Thickness(1),
                             Foreground = Brushes.White,
                             Template = buttonStyle,
                             Focusable = false,
                             Cursor = Cursors.Hand };
        if (width > 0)
            b.Width = width;
        if (click != null)
            b.Click += (o, e) => click();
        return b;
    }
    void add(DockPanel p, FrameworkElement v, Dock d) {
        DockPanel.SetDock(v, d);
        p.Children.Add(v);
    }
    Border disc() {
        var g = new Grid();
        for (int j = 0; j < 6; j++) {
            var circle = new Border { CornerRadius = new CornerRadius(40),
                                      Margin = new Thickness(j < 4    ? j * 3
                                                             : j == 4 ? 16
                                                                      : 22),
                                      BorderBrush = B("35FFFFFF"), BorderThickness = new Thickness(.8) };
            if (j == 0)
                circle.Background = new LinearGradientBrush(
                    new GradientStopCollection { new GradientStop(Colors.Black, 0),
                                                 new GradientStop(((SolidColorBrush)accent).Color, .26),
                                                 new GradientStop(Colors.Black, .45),
                                                 new GradientStop(Colors.DimGray, .8),
                                                 new GradientStop(Colors.Black, 1) },
                    45);
            if (j == 4)
                circle.Background = accent;
            if (j == 5)
                circle.Background = Brushes.Black;
            g.Children.Add(circle);
        }
        return new Border { Child = g, Width = 50, Height = 50, Margin = new Thickness(0, 0, 14, 0) };
    }
    int mode = -1;
    double restoredHeight = 455;
    bool compact {
        get { return mode != 2; }
    }
    void SwitchSize() {
        if (WindowState == WindowState.Maximized)
            WindowState = WindowState.Normal;
        if (Height < Fit.SmallH) {
            Height = Math.Min(restoredHeight, SystemParameters.WorkArea.Height);
        } else {
            restoredHeight = Height;
            Height = Fit.MinH;
        }
        var area = SystemParameters.WorkArea;
        if (Top >= area.Top && Top < area.Bottom && Top + Height > area.Bottom)
            Top = Math.Max(area.Top, area.Bottom - Height);
    }
    void FitWindow() {
        if (!IsLoaded || WindowState == WindowState.Minimized || ActualWidth <= 0 || ActualHeight <= 0)
            return;
        int next = Fit.Mode(ActualWidth, ActualHeight);
        if (next != mode) {
            mode = next;
            UI();
        }
    }
    FrameworkElement Mark(string path, Brush fill, double width, double height) {
        return new System.Windows.Shapes.Path { Width = width,
                                                Height = height,
                                                Stretch = Stretch.Fill,
                                                Data = Geometry.Parse(path),
                                                Fill = fill,
                                                IsHitTestVisible = false,
                                                HorizontalAlignment = HorizontalAlignment.Center,
                                                VerticalAlignment = VerticalAlignment.Center };
    }
    Button Symbol(string label, string path, Action click, int box, int w, int h) {
        var b = btn("", click, box);
        b.Padding = new Thickness(0);
        b.Height = box;
        b.ToolTip = label;
        b.Content = Mark(path, Brushes.White, w, h);
        System.Windows.Automation.AutomationProperties.SetName(b, label);
        return b;
    }
    const string triangle = "M0,0 L12,7 0,14 Z", pauseBars = "M0,0 H4 V14 H0 Z M8,0 H12 V14 H8 Z";
    ControlTemplate rail = (ControlTemplate)XamlReader.Parse(
        @"<ControlTemplate xmlns='http://schemas.microsoft.com/winfx/2006/xaml/presentation' TargetType='Slider'>
 <Grid Height='18' Background='Transparent'>
 <Border Height='3' Background='#3AFFFFFF' CornerRadius='1.5' Margin='4,0'/>
 <Track Name='PART_Track' Orientation='Horizontal'>
 <Track.DecreaseRepeatButton><RepeatButton Focusable='False' Command='Slider.DecreaseLarge' Foreground='{TemplateBinding Foreground}'><RepeatButton.Template><ControlTemplate TargetType='RepeatButton'><Border Background='Transparent'><Border Height='3' Background='{TemplateBinding Foreground}' CornerRadius='1.5'/></Border></ControlTemplate></RepeatButton.Template></RepeatButton></Track.DecreaseRepeatButton>
 <Track.Thumb><Thumb Width='10' Background='{TemplateBinding Foreground}'><Thumb.Template><ControlTemplate TargetType='Thumb'><Border Background='Transparent'><Ellipse Height='10' Fill='{TemplateBinding Background}'/></Border></ControlTemplate></Thumb.Template></Thumb></Track.Thumb>
 <Track.IncreaseRepeatButton><RepeatButton Focusable='False' Command='Slider.IncreaseLarge'><RepeatButton.Template><ControlTemplate TargetType='RepeatButton'><Border Background='Transparent'/></ControlTemplate></RepeatButton.Template></RepeatButton></Track.IncreaseRepeatButton>
 </Track></Grid></ControlTemplate>");
    void UI() {
        double old = scroll == null ? 0 : scroll.VerticalOffset;
        accent = B(colors[theme]);
        ink = B(bases[theme]);
        Background = ink;
        bool small = compact, tiny = mode == 0;
        int inset = Fit.Inset(mode), pad = Fit.Card(mode);
        var root = new DockPanel { Margin = new Thickness(inset, small ? 6 : 9, inset, small ? 8 : 13) };
        var glow = new Border { Child = root };
        if (theme != 0)
            glow.Background = new RadialGradientBrush(
                ((SolidColorBrush)tint("28")).Color,
                Colors.Transparent) { Center = new Point(.95, 0), GradientOrigin = new Point(.95, 0),
                                      RadiusX = .96, RadiusY = .62 };
        Content = glow;
        var head = new DockPanel { Height = small ? 32 : 43, Background = Brushes.Transparent };
        add(root, head, Dock.Top);
        int headSize = small ? 28 : 32;
        add(head, new Image { Source = Icon, Width = headSize - 2, Height = headSize - 2 }, Dock.Left);
        add(head,
            Symbol("Close", "M0,1 L1,0 6,5 11,0 12,1 7,6 12,11 11,12 6,7 1,12 0,11 5,6 Z", Close,
                   headSize, 10, 10),
            Dock.Right);
        add(head,
            Symbol("Maximize or restore", "M0,0 H12 V12 H0 Z M1,1 V11 H11 V1 Z", Max, headSize, 10, 10),
            Dock.Right);
        add(head, Symbol("Floating circle", "M0,0 H10 V1 H0 Z", Mini, headSize, 11, 1), Dock.Right);
        add(head,
            Symbol(tiny ? "Show playlist (Ctrl+M)" : "Compact player (Ctrl+M)",
                   tiny ? "M0,0 H14 V2 H0 Z M0,5 H14 V7 H0 Z M0,10 H14 V12 H0 Z"
                        : "M0,0 H16 V12 H0 Z M1,1 V11 H15 V1 Z M8,5 H14 V10 H8 Z",
                   SwitchSize, headSize, 14, 11),
            Dock.Right);
        var settings = btn("•••", Settings, small ? 34 : 40);
        settings.Height = small ? 26 : 31;
        settings.FontSize = 12;
        settings.Padding = new Thickness(1);
        settings.Background = grad(B("20FFFFFF"), B("06FFFFFF"));
        settings.BorderBrush = B("26FFFFFF");
        settings.ToolTip = "Themes and removed songs";
        add(head, settings, Dock.Right);
        var name = text(" Lost", small ? 17 : 21, Brushes.White);
        name.FontWeight = FontWeights.SemiBold;
        head.Children.Add(name);
        head.MouseLeftButtonDown += (s, e) => {
            if (e.ClickCount == 2)
                Max();
            else
                DragMove();
        };
        var tools = new DockPanel { Margin = new Thickness(0, small ? 3 : 6, 0, small ? 5 : 9),
                                    Visibility = tiny ? Visibility.Collapsed : Visibility.Visible };
        add(root, tools, Dock.Top);
        import = btn(busy ? "Adding…" : "+  Add songs", Import, small ? 94 : 108);
        import.Height = small ? 28 : 34;
        import.FontSize = small ? 12.5 : 14;
        import.Foreground = accent;
        import.Background = grad(tint("24"), tint("0A"));
        import.BorderBrush = tint("3A");
        add(tools, import, Dock.Right);
        count = text("", small ? 12 : 13, gray);
        tools.Children.Add(count);
        var controls = new StackPanel();
        var card = new Border { Margin = new Thickness(0, small ? 5 : 9, 0, 0),
                                CornerRadius = new CornerRadius(small ? 18 : 24),
                                Background = grad(tint("20"), B("0AFFFFFF")),
                                BorderBrush = B("33FFFFFF"),
                                BorderThickness = new Thickness(1),
                                Padding = new Thickness(pad, small ? 8 : 12, pad, small ? 7 : 10),
                                Child = controls };
        add(root, card, Dock.Bottom);
        var line = new DockPanel { Height = small ? 23 : 40 };
        controls.Children.Add(line);
        if (!small)
            add(line,
                new Viewbox { Width = 38, Height = 38, Child = disc(),
                              Margin = new Thickness(0, 0, 10, 0) },
                Dock.Left);
        repeat = btn("", () => {
            loop = !loop;
            ShowLoop();
            Preferences(true);
        }, small ? 57 : 68);
        repeat.Height = small ? 23 : 31;
        repeat.FontSize = small ? 11.5 : 13;
        repeat.Padding = new Thickness(2, 0, 2, 0);
        repeat.Margin = new Thickness(5, 0, 0, 0);
        add(line, repeat, Dock.Right);
        ShowLoop();
        var meta = new StackPanel { VerticalAlignment = VerticalAlignment.Center };
        line.Children.Add(meta);
        status = text("", 10, accent);
        if (!small)
            meta.Children.Add(status);
        title = text("", small ? 15 : 17, Brushes.White);
        title.FontWeight = FontWeights.SemiBold;
        meta.Children.Add(title);
        var bar =
            new DockPanel { Margin = new Thickness(0, small ? 2 : 7, 0, small ? 4 : 6), Height = 19 };
        controls.Children.Add(bar);
        add(bar, time = text(Clock(seek.Value), small ? 11.5 : 12, gray), Dock.Left);
        add(bar, total = text("0:00", small ? 11.5 : 12, gray), Dock.Right);
        double prev = seek.Value, max = seek.Maximum;
        seek = new Slider { Template = rail,
                            Foreground = accent,
                            Maximum = max,
                            Value = prev,
                            Margin = new Thickness(8, 0, 8, 0),
                            IsMoveToPointEnabled = true };
        var overlay = new Grid { Margin = seek.Margin };
        seek.Margin = new Thickness(0);
        seek.Opacity = 0;
        System.Windows.Automation.AutomationProperties.SetName(seek, "Track position");
        overlay.Children.Add(new Wave(seek));
        overlay.Children.Add(seek);
        bar.Children.Add(overlay);
        seek.ValueChanged += (s, e) => {
            if (!updating && ready) {
                player.Position = TimeSpan.FromSeconds(seek.Value);
                time.Text = Clock(seek.Value);
            }
        };
        var footer = new DockPanel();
        controls.Children.Add(footer);
        var row = new StackPanel { Orientation = Orientation.Horizontal };
        add(footer, row, Dock.Left);
        int side = small ? 35 : 45;
        row.Children.Add(
            Symbol("Previous", "M0,0 H2 V12 H0 Z M13,0 L3,6 13,12 Z", () => Step(-1), side, 12, 12));
        int diam = Fit.Play(mode);
        play = btn("", Toggle, diam);
        play.Height = diam;
        play.Padding = new Thickness(0);
        play.Background = grad(Brushes.White, accent);
        play.Foreground = Brushes.Black;
        row.Children.Add(play);
        row.Children.Add(
            Symbol("Next", "M0,0 L10,6 0,12 Z M11,0 H13 V12 H11 Z", () => Step(1), side, 12, 12));
        var volume =
            new DockPanel { Width = Fit.Vol(mode) + 22, VerticalAlignment = VerticalAlignment.Center,
                            HorizontalAlignment = HorizontalAlignment.Right };
        footer.Children.Add(volume);
        var sound =
            Mark("M0,4 H4 L9,0 V14 L4,10 H0 Z M11,4 Q15,7 11,10 L12,11 Q17,7 12,3 Z", gray, 14, 13);
        sound.Margin = new Thickness(0, 0, 7, 0);
        add(volume, sound, Dock.Left);
        vol = new Slider { Template = rail,   Foreground = accent,         Maximum = 100,
                           Value = vol.Value, IsMoveToPointEnabled = true, ToolTip = "Volume" };
        vol.ValueChanged += (s, e) => {
            if (player != null)
                player.Volume = vol.Value / 100;
        };
        volume.Children.Add(vol);
        list = new StackPanel();
        scroll = new Glide(list);
        scroll.Visibility = tiny ? Visibility.Collapsed : Visibility.Visible;
        root.Children.Add(scroll);
        Render();
        scroll.ScrollToVerticalOffset(old);
    }
    void Render() {
        list.Children.Clear();
        count.Text = "  Playlist   ·   " + q.songs.Count + " tracks";
        if (Current == null) {
            var first = btn("Choose music from your PC", Import);
            first.Foreground = accent;
            first.Background = tint("15");
            list.Children.Add(first);
            if (q.hidden.Count > 0)
                list.Children.Add(btn("Restore removed songs", RestoreSongs));
        }
        for (int j = 0; j < q.songs.Count; j++) {
            int k = j;
            Song t = q.songs[j];
            bool chosen = j == index;
            var b = btn("", null);
            b.Height = Fit.Row(mode);
            b.Margin = new Thickness(0, 0, 3, compact ? 2 : 3);
            b.HorizontalContentAlignment = HorizontalAlignment.Stretch;
            b.Padding = new Thickness(compact ? 9 : 13, 0, compact ? 9 : 13, 0);
            b.Background = chosen ? grad(tint("35"), tint("13")) : grad(B("10FFFFFF"), B("05FFFFFF"));
            b.BorderBrush = chosen ? tint("60") : B("0FFFFFFF");
            var line = new DockPanel();
            b.Content = line;
            var num = text(chosen ? "♫" : (j + 1).ToString("00"), compact ? 11.5 : 12.5,
                           chosen ? accent : gray);
            num.Width = compact ? 27 : 31;
            add(line, num, Dock.Left);
            add(line, text("  " + t.time, compact ? 11.5 : 12.5, gray), Dock.Right);
            var label = text(t.name, compact ? 13.5 : 15, chosen ? accent : Brushes.White);
            if (chosen)
                label.FontWeight = FontWeights.SemiBold;
            line.Children.Add(label);
            b.ToolTip = t.name + "  ·  Right-click or hold for options";
            var hold = new DispatcherTimer { Interval = TimeSpan.FromMilliseconds(520) };
            bool handled = false;
            hold.Tick += (s, e) => {
                hold.Stop();
                if (b.IsMouseOver && Mouse.LeftButton == MouseButtonState.Pressed) {
                    handled = true;
                    b.ReleaseMouseCapture();
                    Options(t);
                }
            };
            b.PreviewMouseLeftButtonDown += (s, e) => {
                handled = false;
                hold.Start();
            };
            b.PreviewMouseLeftButtonUp += (s, e) => hold.Stop();
            b.MouseLeave += (s, e) => hold.Stop();
            b.Unloaded += (s, e) => hold.Stop();
            b.PreviewMouseRightButtonUp += (s, e) => {
                e.Handled = true;
                Options(t);
            };
            b.Click += (s, e) => {
                if (!handled) {
                    if (k == index)
                        Toggle();
                    else
                        Load(k, true, 0);
                }
            };
            list.Children.Add(b);
        }
        Sync();
    }
    void Sync() {
        status.Text = Current == null ? "OFFLINE PLAYER" : on ? "NOW PLAYING" : "PAUSED";
        play.Content =
            Mark(on ? pauseBars : triangle, Brushes.Black, compact ? 10 : 12, compact ? 12 : 14);
        play.ToolTip = on ? "Pause" : "Play";
        title.Text = Current == null ? "Add your first song" : Current.name;
        title.ToolTip = title.Text;
        total.Text = Current == null ? "0:00" : Current.time;
    }
    Window Sheet(string caption, int height, out StackPanel body) {
        var w = new Window { Owner = this,
                             Title = caption,
                             FontFamily = this.FontFamily,
                             Width = Math.Max(268, Math.Min(ActualWidth - 10, 304)),
                             Height = height,
                             WindowStyle = WindowStyle.None,
                             AllowsTransparency = true,
                             Background = Brushes.Transparent,
                             ResizeMode = ResizeMode.NoResize,
                             ShowInTaskbar = false,
                             WindowStartupLocation = WindowStartupLocation.CenterOwner };
        var root = new DockPanel();
        w.Content = new Border { Background = grad(B("24272B"), ink),
                                 CornerRadius = new CornerRadius(19),
                                 BorderBrush = tint("68"),
                                 BorderThickness = new Thickness(1),
                                 Padding = new Thickness(12),
                                 Child = root };
        var head = new DockPanel { Margin = new Thickness(5, 0, 0, 6) };
        add(root, head, Dock.Top);
        add(head, btn("×", w.Close, 40), Dock.Right);
        head.Children.Add(text(caption, 15, accent));
        body = new StackPanel();
        root.Children.Add(new Glide(body));
        w.PreviewKeyDown += (s, e) => {
            if (e.Key == Key.Escape)
                w.Close();
        };
        return w;
    }
    void Menu(string caption, List<string> items, Action<int> click) {
        StackPanel body;
        var w = Sheet(caption, Math.Min(356, 85 + items.Count * 35), out body);
        for (int j = 0; j < items.Count; j++) {
            int k = j;
            var b = btn("", () => {
                w.Close();
                click(k);
            });
            b.HorizontalContentAlignment = HorizontalAlignment.Stretch;
            b.Height = 34;
            b.Content =
                text(items[j], 13.5, items[j].StartsWith("Remove from") ? B("FFA4AA") : Brushes.White);
            body.Children.Add(b);
        }
        w.ShowDialog();
    }
    void Settings() {
        Menu("Lost", new List<string> { "Theme   ·   " + names[theme], "Removed songs" }, i => {
            if (i == 1)
                RestoreSongs();
            else
                Menu("Theme", new List<string>(names), j => {
                    theme = j;
                    try {
                        File.WriteAllText(Path.Combine(dir, "theme.txt"), j.ToString());
                    } catch {
                    }
                    UI();
                });
        });
    }
    void RestoreSongs() {
        var songs = new List<Song>(q.hidden);
        if (songs.Count == 0) {
            MessageBox.Show(this, "No removed songs.");
            return;
        }
        Menu("Restore a song", songs.ConvertAll(s => s.name), i => Edit(songs[i], "restore"));
    }
    void Options(Song t) {
        int j = q.songs.IndexOf(t);
        if (j < 0)
            return;
        var opts = new List<string>();
        if (j > 0)
            opts.Add("Move up");
        if (j + 1 < q.songs.Count)
            opts.Add("Move down");
        opts.AddRange(new[] { "Choose position", "Rename", "Remove from playlist" });
        Menu(t.name, opts, i => {
            string action = opts[i];
            if (action == "Rename") {
                StackPanel body;
                var w = Sheet("Rename song", 200, out body);
                var input = new TextBox { Text = t.name,
                                          MaxLength = 180,
                                          Background = ink,
                                          Foreground = Brushes.White,
                                          CaretBrush = accent,
                                          BorderBrush = accent,
                                          Padding = new Thickness(8),
                                          FontSize = 16 };
                body.Children.Add(input);
                Action save = () => {
                    if (input.Text.Trim().Length > 0) {
                        w.Close();
                        Edit(t, "rename", 0, input.Text);
                    }
                };
                body.Children.Add(btn("Save", save));
                input.KeyDown += (s, e) => {
                    if (e.Key == Key.Enter)
                        save();
                };
                w.Loaded += (s, e) => {
                    input.Focus();
                    input.SelectAll();
                };
                w.ShowDialog();
            } else if (action == "Choose position") {
                var positions = new List<string>();
                int n = 0;
                foreach (var song in q.songs) positions.Add((++n) + "    " + song.name);
                Menu("Choose position", positions, k => Edit(t, "move", k));
            } else if (action.StartsWith("Remove"))
                Edit(t, "remove");
            else
                Edit(t, "move", j + (action == "Move up" ? -1 : 1));
        });
    }
    void Edit(Song t, string action, int to = 0, string newName = "", List<Song> additions = null) {
        Song old = Current;
        try {
            q.Change(t, action, to, newName, additions);
        } catch {
            MessageBox.Show(this, "Could not save the playlist. Check available space.");
            return;
        }
        int next = old == null ? -1 : q.songs.FindIndex(s => s.key == old.key);
        if (next < 0)
            Load(Math.Max(0, Math.Min(index, q.songs.Count - 1)), on, 0);
        else {
            index = next;
            Render();
        }
        int j = q.songs.IndexOf(t);
        if (j >= 0) {
            scroll.Stop();
            ((FrameworkElement)list.Children[j]).BringIntoView();
        }
    }
    string Clock(double seconds) {
        return (int)seconds / 60 + ":" + ((int)seconds % 60).ToString("00");
    }
    void Step(int d) {
        int n = q.songs.Count;
        if (n > 0)
            Load((index + d + n) % n, true, 0);
    }
    void Toggle() {
        if (Current == null) {
            Import();
            return;
        }
        if (!ready) {
            Load(index, true, 0);
            return;
        }
        on = !on;
        if (on)
            player.Play();
        else
            player.Pause();
        Sync();
    }
    void Load(int n, bool start, int pos) {
        ready = false;
        on = start && q.songs.Count > 0;
        index = q.songs.Count == 0 ? -1 : n;
        if (player != null)
            player.Close();
        seek.Value = 0;
        time.Text = "0:00";
        Render();
        if (Current == null)
            return;
        scroll.Stop();
        ((FrameworkElement)list.Children[index]).BringIntoView();
        var m = player = new MediaPlayer();
        try {
            string path = Path.Combine(dir, Current.key);
            m.Volume = vol.Value / 100;
            m.MediaOpened += (s, e) => {
                if (player != m || closing)
                    return;
                seek.Maximum =
                    m.NaturalDuration.HasTimeSpan ? m.NaturalDuration.TimeSpan.TotalSeconds : 360;
                if (pos > 0 && pos < seek.Maximum - 1)
                    m.Position = TimeSpan.FromSeconds(pos);
                ready = true;
                if (on)
                    m.Play();
            };
            m.MediaEnded += (s, e) => {
                if (m == player && !closing && Current != null)
                    Load((index + 1) % q.songs.Count, Catalog.ContinueAfter(index, q.songs.Count, loop),
                         0);
            };
            m.MediaFailed += (s, e) => {
                if (m == player) {
                    ready = on = false;
                    Sync();
                    status.Text = "PLAYBACK FAILED";
                }
            };
            m.Open(new Uri(path));
        } catch {
            on = false;
            Sync();
            status.Text = "CANNOT OPEN TRACK";
        }
    }
    async Task<string> Duration(string path) {
        var promise =
            new TaskCompletionSource<string>(TaskCreationOptions.RunContinuationsAsynchronously);
        var probe = new MediaPlayer();
        probe.MediaOpened += (s, e) =>
            promise.TrySetResult(probe.NaturalDuration.HasTimeSpan
                                     ? Clock(Math.Round(probe.NaturalDuration.TimeSpan.TotalSeconds))
                                     : null);
        probe.MediaFailed += (s, e) => promise.TrySetResult(null);
        try {
            probe.Open(new Uri(path));
            await Task.WhenAny(promise.Task, Task.Delay(10000));
            return promise.Task.IsCompleted ? promise.Task.Result : null;
        } finally {
            probe.Close();
        }
    }
    async void Import() {
        if (busy)
            return;
        var picker =
            new Microsoft.Win32.OpenFileDialog { Title = "Add songs to Lost", Multiselect = true,
                                                 Filter = "Music|*.mp3;*.m4a;*.wav;*.wma;*.aac;*.flac" };
        if (picker.ShowDialog(this) != true)
            return;
        busy = true;
        import.Content = "Adding…";
        var additions = new List<Song>();
        foreach (string source in picker.FileNames) {
            string ext = Path.GetExtension(source).ToLowerInvariant();
            if (Array.IndexOf(new[] { ".mp3", ".m4a", ".wav", ".wma", ".aac", ".flac" }, ext) < 0)
                continue;
            string key = "local-" + Guid.NewGuid().ToString("N") + ext;
            string dest = Path.Combine(dir, key);
            try {
                await Task.Run(() => File.Copy(source, dest));
                string length = await Duration(dest);
                if (length == null)
                    throw new IOException();
                additions.Add(new Song(key, Path.GetFileNameWithoutExtension(source), length));
            } catch {
                try {
                    File.Delete(dest);
                } catch {
                }
            }
        }
        busy = false;
        import.Content = "+  Add songs";
        if (additions.Count > 0)
            Edit(additions[0], "add", 0, "", additions);
        if (additions.Count < picker.FileNames.Length)
            MessageBox.Show(this, "Some files could not be added. Check audio support and free space.");
    }
    void Max() {
        WindowState = WindowState == WindowState.Maximized ? WindowState.Normal : WindowState.Maximized;
    }
    bool loop;
    Button repeat;
    int miniW = 38, miniH = 38;
    double miniX = double.NaN, miniY = double.NaN;
    void Preferences(bool save) {
        string path = Path.Combine(dir, "player-settings.txt");
        try {
            if (save)
                File.WriteAllLines(path, new[] { loop.ToString(), miniW.ToString(), miniH.ToString() });
            else if (File.Exists(path)) {
                var lines = File.ReadAllLines(path);
                loop = bool.Parse(lines[0]);
                miniW = Math.Max(30, Math.Min(176, int.Parse(lines[1])));
                miniH = Math.Max(30, Math.Min(140, int.Parse(lines[2])));
            }
        } catch (IOException) {
        } catch (UnauthorizedAccessException) {
        } catch (FormatException) {
        } catch (OverflowException) {
        } catch (IndexOutOfRangeException) {
        }
    }
    void ShowLoop() {
        repeat.Background = loop ? tint("36") : Brushes.Transparent;
        repeat.BorderBrush = loop ? tint("99") : B("30FFFFFF");
        repeat.Foreground = loop ? accent : gray;
        repeat.Content = loop ? "Loop ✓" : "Loop";
        repeat.ToolTip = loop ? "Turn off playlist repeat" : "Repeat entire playlist";
        System.Windows.Automation.AutomationProperties.SetName(
            repeat, loop ? "Playlist loop on" : "Playlist loop off");
    }
    sealed class Wave : FrameworkElement {
        readonly Slider slider;
        public Wave(Slider source) {
            slider = source;
            IsHitTestVisible = false;
            slider.ValueChanged += (s, e) => InvalidateVisual();
        }
        protected override void OnRender(DrawingContext dc) {
            double length = ActualWidth - 10, cy = ActualHeight / 2;
            if (length < 1)
                return;
            double fraction = slider.Maximum > 0 ? slider.Value / slider.Maximum : 0;
            double end = 5 + length * fraction;
            var curve = new StreamGeometry();
            using (var g = curve.Open()) {
                g.BeginFigure(new Point(5, cy), false, false);
                for (int j = 1; j <= Math.Ceiling(length); j++) {
                    double x = Math.Min(j, length);
                    double gain = Math.Min(1, Math.Min(x, length - x) / 9);
                    double y = cy + gain * 3.0 * Math.Sin(x * Math.PI / 10);
                    g.LineTo(new Point(5 + x, y), true, true);
                }
            }
            curve.Freeze();
            dc.PushOpacity(.29);
            dc.DrawGeometry(null, new Pen(slider.Foreground, 1.7), curve);
            dc.Pop();
            dc.PushClip(new RectangleGeometry(new Rect(0, 0, end, ActualHeight)));
            dc.DrawGeometry(null, new Pen(slider.Foreground, 2.3), curve);
            dc.Pop();
            dc.DrawRoundedRectangle(slider.Foreground, new Pen(Brushes.Black, 1),
                                    new Rect(end - 3, cy - 8, 6, 16), 3, 3);
        }
    }
    void Mini() {
        if (closing || bubble != null)
            return;
        var area = SystemParameters.WorkArea;
        var face = new Border {
            Background = grad(B("282D34"), B("050608")), BorderThickness = new Thickness(1),
            BorderBrush = accent, CornerRadius = new CornerRadius(Math.Min(miniW, miniH) / 2.0),
            Child = new Image { Source = Icon, Stretch = Stretch.Uniform, Margin = new Thickness(2) }
        };
        var w = bubble =
            new Window { Width = miniW,
                         Height = miniH,
                         WindowStyle = WindowStyle.None,
                         AllowsTransparency = true,
                         Background = Brushes.Transparent,
                         ResizeMode = ResizeMode.NoResize,
                         ShowInTaskbar = false,
                         Topmost = true,
                         Left = double.IsNaN(miniX) ? area.Right - miniW - 16 : miniX,
                         Top = double.IsNaN(miniY) ? area.Bottom - miniH - 70 : miniY,
                         Content = face,
                         ToolTip = "Click to open · Drag the rim to resize · Right-click to reset" };
        int dx = 0, dy = 0;
        bool held = false, moved = false;
        double origX = 0, origY = 0, width = 0, height = 0;
        Point press = new Point();
        Func<MouseEventArgs, Point> absolute = e => {
            var pt = w.PointToScreen(e.GetPosition(w));
            return PresentationSource.FromVisual(w).CompositionTarget.TransformFromDevice.Transform(pt);
        };
        Action<Point> hit = p => {
            dx = p.X < 6 ? -1 : p.X > w.Width - 6 ? 1 : 0;
            dy = p.Y < 6 ? -1 : p.Y > w.Height - 6 ? 1 : 0;
            w.Cursor = dx == 0    ? (dy == 0 ? Cursors.Hand : Cursors.SizeNS)
                       : dy == 0  ? Cursors.SizeWE
                       : dx == dy ? Cursors.SizeNWSE
                                  : Cursors.SizeNESW;
        };
        w.MouseLeftButtonDown += (s, e) => {
            hit(e.GetPosition(w));
            press = absolute(e);
            origX = w.Left;
            origY = w.Top;
            width = w.Width;
            height = w.Height;
            moved = false;
            held = w.CaptureMouse();
        };
        w.MouseMove += (s, e) => {
            if (!held) {
                hit(e.GetPosition(w));
                return;
            }
            Vector delta = absolute(e) - press;
            if (!moved && delta.Length < 3)
                return;
            moved = true;
            if (dx == 0 && dy == 0) {
                w.Left = Math.Max(SystemParameters.VirtualScreenLeft,
                                  Math.Min(SystemParameters.VirtualScreenLeft +
                                               SystemParameters.VirtualScreenWidth - width,
                                           origX + delta.X));
                w.Top = Math.Max(SystemParameters.VirtualScreenTop,
                                 Math.Min(SystemParameters.VirtualScreenTop +
                                              SystemParameters.VirtualScreenHeight - height,
                                          origY + delta.Y));
            } else {
                w.Width = Math.Round(Math.Max(30, Math.Min(176, width + dx * delta.X)));
                w.Height = Math.Round(Math.Max(30, Math.Min(140, height + dy * delta.Y)));
                if (dx < 0)
                    w.Left = origX + width - w.Width;
                if (dy < 0)
                    w.Top = origY + height - w.Height;
                face.CornerRadius = new CornerRadius(Math.Min(w.Width, w.Height) / 2);
            }
        };
        w.LostMouseCapture += (s, e) => held = false;
        w.MouseLeftButtonUp += (s, e) => {
            if (!held)
                return;
            held = false;
            w.ReleaseMouseCapture();
            if (!moved) {
                w.Close();
                return;
            }
            miniW = (int)w.Width;
            miniH = (int)w.Height;
            miniX = w.Left;
            miniY = w.Top;
            Preferences(true);
        };
        w.MouseRightButtonUp += (s, e) => {
            w.Width = w.Height = miniW = miniH = 38;
            face.CornerRadius = new CornerRadius(19);
            Preferences(true);
        };
        w.Closed += (s, e) => {
            bubble = null;
            if (!closing) {
                Show();
                if (WindowState == WindowState.Minimized)
                    WindowState = WindowState.Normal;
                Activate();
            }
        };
        Hide();
        w.Show();
    }
    public Lost() {
        Directory.CreateDirectory(dir);
        Preferences(false);
        q = new Catalog(dir);
        FontFamily = new FontFamily("Segoe UI Variable Text, Calibri, Segoe UI");
        TextOptions.SetTextFormattingMode(this, TextFormattingMode.Display);
        Title = "Lost";
        Icon = IconPic();
        Width = 355;
        Height = 455;
        MinWidth = Fit.MinW;
        MinHeight = Fit.MinH;
        MaxHeight = SystemParameters.WorkArea.Height;
        WindowStartupLocation = WindowStartupLocation.CenterScreen;
        WindowStyle = WindowStyle.None;
        ResizeMode = ResizeMode.CanResize;
        UseLayoutRounding = true;
        WindowChrome.SetWindowChrome(
            this,
            new WindowChrome { CaptionHeight = 0, ResizeBorderThickness = new Thickness(6),
                               GlassFrameThickness = new Thickness(0),
                               CornerRadius = new CornerRadius(0), UseAeroCaptionButtons = false });
        try {
            int t = int.Parse(File.ReadAllText(Path.Combine(dir, "theme.txt")));
            if (t >= 0 && t < 6)
                theme = t;
        } catch {
        }
        int pos = 0;
        vol.Maximum = 100;
        vol.Value = 75;
        string file = Path.Combine(dir, "resume.txt");
        try {
            var data = File.ReadAllLines(file);
            index = q.songs.FindIndex(s => s.key == data[0]);
            if (index >= 0)
                pos = int.Parse(data[1]);
            else
                index = 0;
            vol.Value = int.Parse(data[2]);
            Width = int.Parse(data[3]);
            Height = int.Parse(data[4]);
        } catch {
        }
        mode = Fit.Mode(Width, Height);
        UI();
        SizeChanged += (s, e) => FitWindow();
        Loaded += (s, e) => {
            FitWindow();
            Load(index, false, pos);
        };
        StateChanged += (s, e) => {
            if (WindowState == WindowState.Minimized)
                Mini();
        };
        PreviewKeyDown += (s, e) => {
            if (e.Key == Key.M && Keyboard.Modifiers == ModifierKeys.Control) {
                if (!e.IsRepeat)
                    SwitchSize();
                e.Handled = true;
            }
            if (e.Key == Key.Space) {
                Toggle();
                e.Handled = true;
            }
            if (e.Key == Key.Escape)
                Mini();
        };
        timer.Interval = TimeSpan.FromMilliseconds(250);
        timer.Tick += (s, e) => {
            if (ready && !seek.IsMouseCaptureWithin) {
                updating = true;
                seek.Value = player.Position.TotalSeconds;
                time.Text = Clock(seek.Value);
                updating = false;
            }
        };
        timer.Start();
        Closing += (s, e) => {
            if (busy) {
                e.Cancel = true;
                MessageBox.Show("Wait for import to finish.");
                return;
            }
            closing = true;
            timer.Stop();
            try {
                File.WriteAllLines(
                    file, new[] { Current == null ? "" : Current.key, ((int)seek.Value).ToString(),
                                  ((int)vol.Value).ToString(), ((int)RestoreBounds.Width).ToString(),
                                  ((int)RestoreBounds.Height).ToString() });
            } catch {
            }
            if (player != null)
                player.Close();
            if (bubble != null)
                bubble.Close();
        };
    }
    [STAThread]
    static void Main() {
        bool single;
        using (var instance = new System.Threading.Mutex(true, "LostPublicInstance", out single)) {
            if (!single) {
                MessageBox.Show("Lost is already open. Check the floating icon.");
                return;
            }
            var app = new Application();
            app.ShutdownMode = ShutdownMode.OnMainWindowClose;
            app.Run(new Lost());
        }
    }
}
