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
[assembly:AssemblyVersion("2.0.0.0")]
class Lost : Window {
    string dir = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData),
                              "LostPublic");
    Playlists tabs;
    Catalog q,shown;
    Wave wave;
    int Active { get { return q==shown ? index : -1; } }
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
    int mainTransparency = Glass.MAIN, miniTransparency = Glass.MINI;
    Border glow;
    Brush PlayerGlass() {
        var b = ink.Clone();
        b.Opacity = Glass.opacity(mainTransparency);
        return b;
    }
    void UpdateGlass() {
        Background = PlayerGlass();
        if (glow != null && glow.Background != null)
            glow.Background.Opacity = Glass.opacity(mainTransparency);
    }
    Brush accent, ink, gray = B("B1B9C4");
    Brush tint(string a) {
        return B(a + colors[theme]);
    }
    Brush grad(Brush a, Brush b) {
        return new LinearGradientBrush(((SolidColorBrush)a).Color, ((SolidColorBrush)b).Color, 53);
    }
    MediaPlayer player;
    TextBlock title, time, total, status;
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
    ControlTemplate buttonStyle = (ControlTemplate)XamlReader.Parse(
        @"<ControlTemplate xmlns='http://schemas.microsoft.com/winfx/2006/xaml/presentation' TargetType='Button'><Border CornerRadius='25' BorderBrush='{TemplateBinding BorderBrush}' BorderThickness='{TemplateBinding BorderThickness}' Background='{TemplateBinding Background}'><Grid><Border Name='wash' CornerRadius='25'/><ContentPresenter Margin='{TemplateBinding Padding}' VerticalAlignment='Center' HorizontalAlignment='{TemplateBinding HorizontalContentAlignment}'/></Grid></Border><ControlTemplate.Triggers><Trigger Property='IsMouseOver' Value='True'><Setter TargetName='wash' Property='Background' Value='#18FFFFFF'/></Trigger><Trigger Property='IsPressed' Value='True'><Setter TargetName='wash' Property='Background' Value='#4A82E5CC'/></Trigger></ControlTemplate.Triggers></ControlTemplate>");
    TextBlock text(string s, double size, Brush b) {
        return new TextBlock { Text = s, FontSize = size, Foreground = b,
                               VerticalAlignment = VerticalAlignment.Center,
                               TextTrimming = TextTrimming.CharacterEllipsis };
    }
    Button btn(string s, Action click, int width = 0, double sx = .079, double sy = .079) {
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
        Motion.Press(b, sx, sy);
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

        bool small = compact, tiny = mode == 0;
        int inset = Fit.Inset(mode), pad = Fit.Card(mode);
        var root = new DockPanel { Margin = new Thickness(inset, small ? 6 : 9, inset, small ? 8 : 13) };
        glow = new Border { Child = root };
        if (theme != 0)
            glow.Background = new RadialGradientBrush(
                ((SolidColorBrush)tint("28")).Color,
                Colors.Transparent) { Center = new Point(.95, 0), GradientOrigin = new Point(.95, 0),
                                      RadiusX = .96, RadiusY = .62 };
        UpdateGlass();
        Content = glow;
        var head = new DockPanel { Height = small ? 32 : 43, Background = Brushes.Transparent };
        add(root, head, Dock.Top);
        int headSize = small ? 26 : 32;
        add(head, new Image { Source = Icon, Width = headSize - 2, Height = headSize - 2 }, Dock.Left);
        add(head,
            Symbol("Close", "M0,1 L1,0 6,5 11,0 12,1 7,6 12,11 11,12 6,7 1,12 0,11 5,6 Z", Close,
                   headSize, 10, 10),
            Dock.Right);
        add(head, Symbol("Minimize to taskbar", "M0,0 H10 V1 H0 Z",
                         () => WindowState = WindowState.Minimized, headSize, 11, 1), Dock.Right);
        var mini = btn("", Mini, small ? 52 : 64);
        mini.Height = small ? 25 : 31;
        mini.ToolTip = "Floating mini-player (Esc)";
        mini.Background = grad(tint("32"), tint("12"));
        mini.BorderBrush = tint("70");
        mini.Padding = new Thickness(0);
        var badge = new StackPanel { Orientation = Orientation.Horizontal };
        badge.Children.Add(new System.Windows.Shapes.Ellipse {
            Width = small ? 9 : 11, Height = small ? 9 : 11,
            Stroke = accent, Fill = tint("40"), StrokeThickness = 1.1,
            Margin = new Thickness(0, 0, 4, 0)
        });
        var miniLabel = text("Mini", small ? 11.5 : 13, accent);
        miniLabel.FontWeight = FontWeights.SemiBold;
        badge.Children.Add(miniLabel);
        mini.Content = badge;
        System.Windows.Automation.AutomationProperties.SetName(mini, "Floating mini-player");
        add(head, mini, Dock.Right);
        var settings = btn("•••", Settings, small ? 34 : 40);
        settings.Height = small ? 26 : 31;
        settings.FontSize = 12;
        settings.Padding = new Thickness(1);
        settings.Foreground = gray;
        settings.ToolTip = "Settings, transparency and removed songs";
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
        import = btn(busy ? "Adding…" : "Add songs", AddSongs, small ? 80 : 94);
        import.Height = small ? 28 : 34;
        import.FontSize = small ? 12.5 : 14;
        import.Foreground = accent;
        import.Background = grad(tint("24"), tint("0A"));
        import.BorderBrush = tint("3A");
        add(tools, import, Dock.Right);
        var plus=btn("+",()=>NameTab(null,null),small ? 33 : 38);
        plus.FontSize=small ? 20 : 22;
        plus.Height=small ? 28 : 34;
        plus.Foreground=accent;
        plus.Padding=new Thickness(0);
        plus.ToolTip="New playlist  ·  Right-click for all playlists";
        plus.PreviewMouseRightButtonUp += (s,e)=>{ e.Handled=true; ListSwitcher(); };
        System.Windows.Automation.AutomationProperties.SetName(plus,"New playlist");
        add(tools,plus,Dock.Right);
        tabRow=new StackPanel { Orientation=Orientation.Horizontal };
        tabStrip=new ScrollViewer { Content=tabRow, VerticalScrollBarVisibility=ScrollBarVisibility.Disabled,
            HorizontalScrollBarVisibility=ScrollBarVisibility.Hidden, CanContentScroll=false };
        tabStrip.PreviewMouseWheel+=(s,e)=>{
            tabStrip.ScrollToHorizontalOffset(tabStrip.HorizontalOffset-e.Delta*.6);
            e.Handled=true;
        };
        tools.Children.Add(tabStrip);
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
        var metadata = new DockPanel();
        if (!small)
            add(metadata,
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
        metadata.Children.Add(meta);
        var returnToSong = btn("", ShowCurrent, 0, .018, .026);
        returnToSong.HorizontalContentAlignment = HorizontalAlignment.Stretch;
        returnToSong.Padding = new Thickness(0);
        returnToSong.Height = line.Height;
        returnToSong.BorderThickness = new Thickness(0);
        returnToSong.Content = metadata;
        returnToSong.ToolTip = "Show current track";
        System.Windows.Automation.AutomationProperties.SetName(returnToSong,"Show current track");
        line.Children.Add(returnToSong);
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
        wave = new Wave(seek,()=>ready && on && WindowState!=WindowState.Minimized && !closing);
        overlay.Children.Add(wave);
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
        play = btn("", Toggle, diam, .112, .112);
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
        Motion.SliderFeedback(vol);
        volume.Children.Add(vol);
        list = new StackPanel();
        scroll = new Glide(list);
        scroll.Visibility = tiny ? Visibility.Collapsed : Visibility.Visible;
        root.Children.Add(scroll.WithTrail(accent));
        Render();
        scroll.ScrollToVerticalOffset(old);
    }
    void ShowCurrent() {
        if (Current == null) return;
        if (q!=shown) SwitchTab(q);
        if (mode == 0 && Height<Fit.SmallH) SwitchSize();
        Dispatcher.BeginInvoke(DispatcherPriority.Loaded, new Action(() => {
            if (q==shown && index >= 0 && index < list.Children.Count)
                scroll.Reveal((FrameworkElement)list.Children[index],true);
        }));
    }
    int highlighted = -1;
    void MarkRow(int position, bool chosen) {
        if (position < 0 || position >= shown.songs.Count) return;
        var button = (Button)list.Children[position];
        var stack = (DockPanel)button.Content;
        var number = (TextBlock)stack.Children[0];
        var name = (TextBlock)stack.Children[2];
        number.Text = chosen ? "♫" : (position+1).ToString("00");
        number.Foreground = chosen ? accent : gray;
        name.Foreground = chosen ? accent : Brushes.White;
        name.FontWeight = chosen ? FontWeights.SemiBold : FontWeights.Normal;
        button.Background = chosen ? grad(tint("35"), tint("13")) : grad(B("10FFFFFF"), B("05FFFFFF"));
        button.BorderBrush = chosen ? tint("60") : B("0FFFFFFF");
    }
    void Render() {
        if (mode==0) { Sync(); return; }
        // A playlist edit replaces Catalog.songs. Track selection can keep its views.
        if (list.Tag == shown.songs) {
            if (Active != highlighted) {
                MarkRow(highlighted,false);
                highlighted=Active;
                MarkRow(Active,true);
            }
            Sync();
            return;
        }
        list.Tag = shown.songs;
        highlighted=Active;
        list.Children.Clear();
        ShowTabs();
        if (shown.songs.Count == 0) {
            if (AvailableSongs().Count>0) {
                var existing=btn("Add from other playlists",LibraryPicker);
                existing.Foreground=accent;
                list.Children.Add(existing);
            }
            var first = btn("Choose music from your PC", Import);
            first.Foreground = accent;
            first.Background = tint("15");
            list.Children.Add(first);
            if (shown.hidden.Count > 0)
                list.Children.Add(btn("Restore removed songs", RestoreSongs));
        }
        for (int j = 0; j < shown.songs.Count; j++) {
            int k = j;
            Song t = shown.songs[j];
            bool chosen = j == Active;
            var b = btn("", null, 0, .035, .061);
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
            b.LostMouseCapture += (s,e) => hold.Stop();
            b.Unloaded += (s, e) => hold.Stop();
            b.PreviewMouseRightButtonUp += (s, e) => {
                e.Handled = true;
                Options(t);
            };
            b.Click += (s, e) => {
                if (!handled) {
                    if (k == Active) Toggle();
                    else { q=shown; Load(k,true,0); }
                }
            };
            list.Children.Add(b);
        }
        Sync();
    }
    void Sync() {
        wave.Refresh();
        status.Text = Current == null ? "OFFLINE PLAYER" :
            (on ? "NOW PLAYING" : "PAUSED") + (q==shown ? "" : "  ·  "+q.title);
        play.Content =
            Mark(on ? pauseBars : triangle, Brushes.Black, compact ? 10 : 12, compact ? 12 : 14);
        play.ToolTip = on ? "Pause" : "Play";
        title.Text = Current == null ? "Add your first song" : Current.name;
        title.ToolTip = title.Text + "  ·  Click to show in playlist";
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
        head.Background = Brushes.Transparent;
        head.MouseLeftButtonDown += (s, e) => w.DragMove();
        head.Children.Add(text(caption, 15, accent));
        body = new StackPanel();
        root.Children.Add(new Glide(body).WithTrail(accent));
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
    StackPanel tabRow;
    ScrollViewer tabStrip;
    void ShowTabs() {
        tabRow.Children.Clear();
        foreach (var item in tabs.all) {
            if (item.archived) continue;
            Catalog target=item;
            bool selected=target==shown;
            var b=btn("", () => { if (target==shown) ManageTab(target); else SwitchTab(target); });
            b.Height=compact ? 28 : 34;
            b.MaxWidth=compact ? 118 : 158;
            b.Padding=new Thickness(compact ? 10 : 13,0,compact ? 10 : 13,0);
            b.Margin=new Thickness(0,0,5,0);
            b.Foreground=selected ? ink : gray;
            b.Background=selected ? grad(accent,tint("DB")) : grad(tint("19"),tint("07"));
            b.BorderBrush=selected ? accent : tint("28");
            b.Content=text(item.title+"  ·  "+item.songs.Count,compact ? 12 : 13.5,b.Foreground);
            b.FontWeight=selected ? FontWeights.SemiBold : FontWeights.Normal;
            b.ToolTip=item.title+"  ·  "+item.songs.Count+" songs\nRight-click for options. Ctrl+Tab switches playlists.";
            System.Windows.Automation.AutomationProperties.SetName(b,item.title+" playlist");
            b.PreviewMouseRightButtonUp += (s,e) => { e.Handled=true; ManageTab(target); };
            tabRow.Children.Add(b);
            if (selected) b.Loaded += (s,e) => {
                if (b.Parent == tabRow && shown==target)
                    tabStrip.ScrollToHorizontalOffset(Math.Max(0,VisualTreeHelper.GetOffset(b).X-
                        (tabStrip.ViewportWidth-b.ActualWidth)*.5));
            };
        }
    }
    void SwitchTab(Catalog target) {
        if (shown!=target) {
            scroll.Stop();
            scroll.ScrollToTop();
            shown=target;
        }
        if (mode==0 && Height<Fit.SmallH) SwitchSize();
        list.Tag=null;
        Render();
    }
    void ManageTab(Catalog target) {
        if (target==tabs.original) { ListSwitcher(); return; }
        Menu(target.title,new List<string>{"Rename playlist","Archive playlist","All playlists"},i=>{
            if(i==0) NameTab(target,null);
            else if(i==1) Archive(target,true);
            else ListSwitcher();
        });
    }
    void ListSwitcher() {
        var labels=tabs.all.ConvertAll(item=>(item.archived ? "Restore  ·  " : "")+item.title);
        labels.Add("+  New playlist");
        Menu("Playlists",labels,i=>{
            if (i==tabs.all.Count) { NameTab(null,null); return; }
            var item=tabs.all[i];
            if(item.archived) Archive(item,false); else SwitchTab(item);
        });
    }
    void Archive(Catalog item,bool hide) {
        if (hide && item==q && on) { MessageBox.Show(this,"Pause this playlist first."); return; }
        if (hide && busy) { MessageBox.Show(this,"Wait for the import to finish."); return; }
        try { tabs.Change(item,item.title,hide); }
        catch { MessageBox.Show(this,"Could not save playlists."); return; }
        if (hide && item==q) {
            q=tabs.original;
            Load(0,false,0);
        }
        SwitchTab(hide ? (shown==item ? tabs.original : shown) : item);
    }
    void NameTab(Catalog item,Song first) {
        StackPanel body;
        var w=Sheet(item==null ? "New playlist" : "Rename playlist",196,out body);
        var input=new TextBox { Text=item==null ? "" : item.title, MaxLength=50, FontSize=15,
            Padding=new Thickness(8),Foreground=Brushes.White, Background=ink,
            CaretBrush=accent, BorderBrush=accent };
        body.Children.Add(input);
        var info=text("Enter a playlist name",12,gray);
        info.Margin=new Thickness(6,4,0,2);
        body.Children.Add(info);
        Action save=()=>{
            if(!tabs.Available(input.Text,item)) {
                info.Text=input.Text.Trim()=="" ? "Enter a name" : "That name is already in use";
                info.Foreground=accent;
                return;
            }
            Catalog target=item;
            try {
                if(target==null) target=tabs.Create(input.Text);
                else tabs.Change(target,input.Text,false);
            } catch { info.Text="Unable to save. Check storage."; return; }
            w.Close();
            if(first!=null) Edit(first,"add",0,"",new List<Song>{first},target);
            SwitchTab(target);
        };
        var ok=btn(item==null ? "Create" : "Save",save);
        ok.Foreground=accent;
        ok.Background=tint("17");
        ok.Height=32;
        body.Children.Add(ok);
        input.KeyDown += (s,e) => { if(e.Key==Key.Enter) { e.Handled=true; save(); } };
        w.Loaded += (s,e) => { input.Focus(); input.SelectAll(); };
        w.ShowDialog();
    }
    void AddTo(Song song) {
        var targets=tabs.all.FindAll(item=>!item.archived && item!=shown &&
            !item.songs.Exists(s=>s.key==song.key));
        var labels=targets.ConvertAll(item=>item.title);
        labels.Add("+  New playlist");
        Menu("Add to playlist",labels,i=>{
            if(i==targets.Count) NameTab(null,song);
            else Edit(song,"add",0,"",new List<Song>{song},targets[i]);
        });
    }
    List<Song> AvailableSongs() {
        var seen=new HashSet<string>();
        var songs=new List<Song>();
        foreach(var t in shown.songs) seen.Add(t.key);
        foreach(var item in tabs.all) if(!item.archived)
            foreach(var t in item.songs) if(seen.Add(t.key)) songs.Add(t);
        return songs;
    }
    void AddSongs() {
        if(busy) return;
        if(AvailableSongs().Count==0) { Import(); return; }
        Menu("Add to "+shown.title,new List<string>{"From this PC","From other playlists"},
            i=>{ if(i==0) Import(); else LibraryPicker(); });
    }
    void LibraryPicker() {
        Catalog target=shown;
        var songs=AvailableSongs();
        var chosen=new List<Song>();
        StackPanel body;
        var w=Sheet("Add to "+target.title,Math.Min(390,130+34*songs.Count),out body);
        var ok=btn("Add selected",()=>{
            if(chosen.Count==0) return;
            w.Close();
            Edit(chosen[0],"add",0,"",chosen,target);
        });
        ok.Foreground=accent;
        ok.Height=34;
        ok.Background=tint("20");
        var root=(DockPanel)((Border)w.Content).Child;
        DockPanel.SetDock(ok,Dock.Bottom);
        root.Children.Insert(1,ok);
        foreach(var song in songs) {
            var entry=song;
            var b=btn("",null);
            b.HorizontalContentAlignment=HorizontalAlignment.Stretch;
            b.Height=34;
            var label=text("+    "+entry.name,13.5,Brushes.White);
            b.Content=label;
            b.Click+=(s,e)=>{
                if (!chosen.Remove(entry)) chosen.Add(entry);
                bool check=chosen.Contains(entry);
                label.Text=(check ? "✓    " : "+    ")+entry.name;
                label.Foreground=check ? accent : Brushes.White;
                b.Background=check ? tint("19") : Brushes.Transparent;
                ok.Content="Add ("+chosen.Count+")";
            };
            body.Children.Add(b);
        }
        w.ShowDialog();
    }
    void Settings() {
        Menu("Public · 2.0", new List<string> { "Theme   ·   " + names[theme], "Transparency",
            "Removed songs", "Reduce motion   ·   " + (Motion.manual ? "On" : "System"), "Playlists",
            mode==0 ? "Show playlist  ·  Ctrl+M" : "Compact player  ·  Ctrl+M",
            WindowState==WindowState.Maximized ? "Restore window" : "Maximize" }, i => {
            if (i==6) Max();
            else if (i==5) SwitchSize();
            else if (i==4) ListSwitcher();
            else if (i == 1)
                TransparencySheet();
            else if (i == 2)
                RestoreSongs();
            else if (i == 3) {
                Motion.manual = !Motion.manual;
                if (Motion.Reduced) scroll.Stop();
                wave.Refresh();
                Preferences(true);
            }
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
    Slider TransparencySlider(StackPanel parent, string label, int value, Action<int> change) {
        var row = new DockPanel { Height = 24, Margin = new Thickness(4, 7, 4, 0) };
        var number = text(value + "%", 14, accent);
        number.FontWeight = FontWeights.SemiBold;
        add(row, number, Dock.Right);
        row.Children.Add(text(label, 13.5, Brushes.White));
        parent.Children.Add(row);
        var slider = new Slider { Minimum = 0, Maximum = Glass.MAX, Value = value,
            Template = rail, Foreground = accent, Height = 26,
            Margin = new Thickness(4, 0, 4, 0),
            IsMoveToPointEnabled = true, IsSnapToTickEnabled = true,
            TickFrequency = 1, SmallChange = 1, LargeChange = 5 };
        slider.ValueChanged += (s, e) => {
            int v = (int)Math.Round(slider.Value);
            number.Text = v + "%";
            change(v);
        };
        System.Windows.Automation.AutomationProperties.SetName(slider, label + " transparency");
        Motion.SliderFeedback(slider);
        parent.Children.Add(slider);
        return slider;
    }
    void TransparencySheet() {
        StackPanel body;
        var w = Sheet("Transparency", 316, out body);
        var sample = new StackPanel { Orientation = Orientation.Horizontal,
            HorizontalAlignment = HorizontalAlignment.Center, VerticalAlignment = VerticalAlignment.Center };
        body.Children.Add(new Border { Child = sample, Height = 65, CornerRadius = new CornerRadius(16),
            Background = grad(B("52637D"), B("7ED6AE")) });
        var sampleText = text("Lost      ▶", 14, Brushes.White);
        sampleText.HorizontalAlignment = HorizontalAlignment.Center;
        sampleText.FontWeight = FontWeights.SemiBold;
        var panel = new Border { Background = PlayerGlass(), Width = 96, Height = 39,
            CornerRadius = new CornerRadius(12), Child = sampleText,
            BorderBrush = B("55FFFFFF"), BorderThickness = new Thickness(1) };
        sample.Children.Add(panel);
        var preview = new Border { Width = 60, Height = 39, CornerRadius = new CornerRadius(19.5),
            Background = Cover(60, 39), Opacity = Glass.opacity(miniTransparency),
            Margin = new Thickness(16, 0, 0, 0) };
        sample.Children.Add(preview);
        var main = TransparencySlider(body, "Player background", mainTransparency, v => {
            mainTransparency = v;
            UpdateGlass();
            panel.Background = PlayerGlass();
        });
        var floating = TransparencySlider(body, "Mini-player", miniTransparency, v => {
            miniTransparency = v;
            preview.Opacity = Glass.opacity(v);
        });
        var buttons = new DockPanel { Margin = new Thickness(0, 10, 0, 0) };
        var reset = btn("Reset", () => { main.Value = Glass.MAIN; floating.Value = Glass.MINI; }, 90);
        reset.Height = 34;
        reset.FontSize = 13;
        add(buttons, reset, Dock.Left);
        var done = btn("Done", w.Close, 94);
        done.Height = 34;
        done.FontSize = 13;
        done.Background = accent;
        done.Foreground = Brushes.Black;
        done.HorizontalAlignment = HorizontalAlignment.Right;
        buttons.Children.Add(done);
        body.Children.Add(buttons);
        w.ShowDialog();
        Preferences(true);
    }
    void RestoreSongs() {
        var songs = new List<Song>(shown.hidden);
        if (songs.Count == 0) {
            MessageBox.Show(this, "No removed songs.");
            return;
        }
        Menu("Restore a song", songs.ConvertAll(s => s.name), i => Edit(songs[i], "restore"));
    }
    void Options(Song t) {
        int j = shown.songs.IndexOf(t);
        if (j < 0)
            return;
        var opts = new List<string>();
        if (j > 0)
            opts.Add("Move up");
        if (j + 1 < shown.songs.Count)
            opts.Add("Move down");
        opts.AddRange(new[] { "Choose position", "Rename", "Remove from playlist", "Add to playlist" });
        Menu(t.name, opts, i => {
            string action = opts[i];
            if (action=="Add to playlist") AddTo(t);
            else if (action == "Rename") {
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
                foreach (var song in shown.songs) positions.Add((++n) + "    " + song.name);
                Menu("Choose position", positions, k => Edit(t, "move", k));
            } else if (action.StartsWith("Remove"))
                Edit(t, "remove");
            else
                Edit(t, "move", j + (action == "Move up" ? -1 : 1));
        });
    }
    void Edit(Song t, string action, int to = 0, string newName = "", List<Song> additions = null, Catalog target = null) {
        target=target ?? shown;
        Song old = Current;
        try {
            target.Change(t, action, to, newName, additions);
        } catch {
            MessageBox.Show(this, "Could not save the playlist. Check available space.");
            return;
        }
        if (target!=q) {
            if (old==null && target.songs.Count>0) {
                q=target;
                Load(0,false,0);
            } else Render();
            if (target!=shown) ShowTabs();
            return;
        }
        int next = old == null ? -1 : q.songs.FindIndex(s => s.key == old.key);
        if (next < 0)
            Load(Math.Max(0, Math.Min(index, q.songs.Count - 1)), on, 0);
        else {
            index = next;
            Render();
        }
        WarmNext();
        if (target!=shown) { ShowTabs(); return; }
        int j = q.songs.IndexOf(t);
        if (mode!=0 && j >= 0 && j<list.Children.Count) {
            scroll.Reveal((FrameworkElement)list.Children[j],false);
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
    // Only two decoders may exist: the selected track and a silent next track.
    // Identity checks discard late callbacks after a quick skip or close.
    sealed class Deck {
        public readonly Song song;
        public readonly MediaPlayer media=new MediaPlayer();
        public bool opened;
        public Deck(Song t) { song=t; }
    }
    Deck selected, standby;
    int resumeAt;
    bool warming;
    void Toggle() {
        if (Current==null) {
            if(shown.songs.Count>0) { q=shown; Load(0,true,0); } else AddSongs();
            return;
        }
        if (selected==null) { Load(index,true,resumeAt); return; }
        on=!on;
        if (ready) {
            if(on) { player.Play(); WarmNext(); }
            else player.Pause();
        }
        Sync();
    }
    void WarmNext() {
        if (warming || !ready || !on || closing) return;
        warming=true;
        Dispatcher.BeginInvoke(DispatcherPriority.Background,new Action(()=>{
            warming=false;
            if (closing || !ready || !on || Current==null) return;
            Song next=q.songs.Count>1 ? q.songs[(index+1)%q.songs.Count] : null;
            if (standby!=null) {
                if (next!=null && standby.song.key==next.key) return;
                var old=standby; standby=null; old.media.Close();
            }
            if (next!=null) {
                standby=new Deck(next);
                OpenTrack(standby);
            }
        }));
    }
    void Load(int n,bool start,int pos) {
        ready=false;
        on=start && q.songs.Count>0;
        index=q.songs.Count==0 ? -1 : n;
        resumeAt=pos;
        var old=selected;
        selected=null;
        player=null;
        if(old!=null) old.media.Close();
        if(standby!=null && (Current==null || Current.key!=standby.song.key)) {
            var stale=standby; standby=null; stale.media.Close();
        }
        seek.Value=0;
        time.Text="0:00";
        if(Current!=null) {
            bool cached=standby!=null;
            selected=standby ?? new Deck(Current);
            standby=null;
            player=selected.media;
            player.Volume=vol.Value/100;
            if(selected.opened) StartSelected();
            else if (!cached) OpenTrack(selected);
        }
        Render();
        if (Current!=null && shown==q && mode!=0 && index<list.Children.Count)
            scroll.Reveal((FrameworkElement)list.Children[index],false);
    }
    void StartSelected() {
        if (closing || selected==null || !selected.opened) return;
        seek.Maximum=player.NaturalDuration.HasTimeSpan ? player.NaturalDuration.TimeSpan.TotalSeconds : 360;
        if (resumeAt>0 && resumeAt<seek.Maximum-1) {
            player.Position=TimeSpan.FromSeconds(resumeAt);
            seek.Value=resumeAt;
            time.Text=Clock(resumeAt);
        }
        resumeAt=0;
        ready=true;
        if(on) { player.Play(); WarmNext(); }
        Sync();
    }
    void Failed(Deck deck) {
        if (closing) return;
        if (deck==standby) { standby=null; deck.media.Close(); return; }
        if (deck!=selected) return;
        selected=null;
        player=null;
        ready=on=false;
        deck.media.Close();
        Sync();
        status.Text="PLAYBACK FAILED";
    }
    void OpenTrack(Deck deck) {
        try {
            // The import is already local. MediaOpened signals completion asynchronously.
            string path=Path.Combine(dir,deck.song.key);
            if(closing || (deck!=selected && deck!=standby)) return;
            MediaPlayer m=deck.media;
            m.MediaOpened+=(s,e)=>{
                if (closing || (deck!=selected && deck!=standby)) return;
                deck.opened=true;
                if (deck==selected) StartSelected();
            };
            m.MediaEnded+=(s,e)=>{
                if(deck==selected && !closing && Current!=null)
                    Load((index+1)%q.songs.Count,Catalog.ContinueAfter(index,q.songs.Count,loop),0);
            };
            m.MediaFailed+=(s,e)=>Failed(deck);
            m.Open(new Uri(path));
        } catch { Failed(deck); }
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
        Catalog target=shown;
        var picker =
            new Microsoft.Win32.OpenFileDialog { Title = "Add songs to "+target.title, Multiselect = true,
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
        import.Content = "Add songs";
        if (additions.Count > 0)
            Edit(additions[0], "add", 0, "", additions,target);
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
                File.WriteAllLines(path, new[] { loop.ToString(), miniW.ToString(), miniH.ToString(),
                    mainTransparency.ToString(), miniTransparency.ToString(), Motion.manual.ToString() });
            else if (File.Exists(path)) {
                var lines = File.ReadAllLines(path);
                loop = bool.Parse(lines[0]);
                miniW = Math.Max(30, Math.Min(176, int.Parse(lines[1])));
                miniH = Math.Max(30, Math.Min(140, int.Parse(lines[2])));
                int v;
                if (lines.Length > 3 && int.TryParse(lines[3], out v)) mainTransparency = Glass.clamp(v);
                if (lines.Length > 4 && int.TryParse(lines[4], out v)) miniTransparency = Glass.clamp(v);
                if (lines.Length > 5) bool.TryParse(lines[5],out Motion.manual);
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
        readonly Motion.Frames frames;
        readonly Func<bool> audible;
        double pressure, phase;
        bool pressed;
        public Wave(Slider source,Func<bool> playing) {
            slider=source;
            audible=playing;
            IsHitTestVisible=false;
            frames=new Motion.Frames(this,dt=>{
                if(!CanMove()) return false;
                phase=(phase+Math.Min(.05,dt))%1;
                InvalidateVisual();
                return true;
            });
            slider.ValueChanged += (s,e)=>InvalidateVisual();
            IsVisibleChanged += (s,e)=>Refresh();
            Motion.Press(source,0,0,(level,down)=>{
                pressure=level; pressed=down;
                Refresh();
                InvalidateVisual();
            });
        }
        bool CanMove() { return IsVisible && !pressed && audible() && !Motion.Reduced; }
        public void Refresh() { if(CanMove()) frames.Start(); else frames.Stop(); }
        Pen Stroke(double width) {
            return new Pen(slider.Foreground,width) { StartLineCap=PenLineCap.Round,
                EndLineCap=PenLineCap.Round, LineJoin=PenLineJoin.Round };
        }
        protected override void OnRender(DrawingContext dc) {
            double length=ActualWidth-10, cy=ActualHeight/2;
            if(length<1) return;
            double fraction=slider.Maximum>0 ? slider.Value/slider.Maximum : 0;
            double end=5+length*fraction;
            double radius=2+1.1*pressure, gap=radius+4.6;
            double span=end-gap-5;
            if(end+gap<5+length) {
                dc.PushOpacity(.28);
                dc.DrawLine(Stroke(3),new Point(end+gap,cy),new Point(5+length,cy));
                dc.Pop();
                dc.DrawEllipse(slider.Foreground,null,new Point(5+length,cy),1.9,1.9);
            }
            if(span>0) {
                var curve=new StreamGeometry();
                using(var g=curve.Open()) {
                    g.BeginFigure(new Point(5,cy),false,false);
                    for(double x=.8;x<span;x+=.8) {
                        double gain=Math.Min(1,Math.Min(x,span-x)/8);
                        double y=cy+gain*3.15*Math.Sin(2*Math.PI*(x/20-phase));
                        g.LineTo(new Point(5+x,y),true,true);
                    }
                    g.LineTo(new Point(5+span,cy),true,true);
                }
                curve.Freeze();
                dc.DrawGeometry(null,Stroke(3.2),curve);
            }
            if(pressed || pressure>0) {
                dc.PushOpacity(pressed ? .25 : .15*pressure);
                dc.DrawEllipse(slider.Foreground,null,new Point(end,cy),8+3*pressure,8+2*pressure);
                dc.Pop();
            }
            dc.DrawRoundedRectangle(slider.Foreground,null,new Rect(end-radius,cy-8,2*radius,16),3,3);
        }
    }
    int[] coverSource, coverPixels;
    int coverSide;
    ImageBrush Cover(double width, double height) {
        if (coverSource == null) {
            var source = new FormatConvertedBitmap((BitmapSource)Icon, PixelFormats.Bgra32, null, 0);
            coverSide = source.PixelWidth;
            coverSource = new int[coverSide * coverSide];
            source.CopyPixels(coverSource, coverSide * 4, 0);
        }
        int w = (int)Math.Ceiling(2 * width), h = (int)Math.Ceiling(2 * height);
        if (coverPixels == null || coverPixels.Length < w*h)
            coverPixels = new int[w*h + w*h/3];
        Glass.render(coverSource, coverSide, coverPixels, w, h);
        var image = BitmapSource.Create(w, h, 96, 96, PixelFormats.Bgra32, null, coverPixels, w*4);
        image.Freeze();
        var brush = new ImageBrush(image) { Stretch = Stretch.Fill };
        brush.Freeze();
        return brush;
    }
    void Mini() {
        if (closing || bubble != null)
            return;
        var area = SystemParameters.WorkArea;
        var face = new Border {
            Background = Cover(miniW, miniH),
            BorderThickness = new Thickness(.65), BorderBrush = B("8891FFE1"),
            CornerRadius = new CornerRadius(Math.Min(miniW, miniH) / 2.0),
            Opacity = Glass.opacity(miniTransparency)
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
        w.SizeChanged += (s, e) => {
            if (e.NewSize.Width < 1 || e.NewSize.Height < 1) return;
            face.CornerRadius = new CornerRadius(Math.Min(e.NewSize.Width, e.NewSize.Height) / 2);
            face.Background = Cover(e.NewSize.Width, e.NewSize.Height);
        };
        var normalRim = face.BorderBrush;
        Motion.Press(face,.079,.079,(level,down) => face.BorderBrush = down ? Brushes.White : normalRim,w);
        Stylus.SetIsFlicksEnabled(w,false);
        Stylus.SetIsPressAndHoldEnabled(w,false);
        var xAxis = new Kinetics.Spring();
        var yAxis = new Kinetics.Spring();
        var speedX = new Motion.Speed();
        var speedY = new Motion.Speed();
        bool moving = false, caught = false, resetting = false;
        double left = SystemParameters.VirtualScreenLeft, top = SystemParameters.VirtualScreenTop;
        double right = left + SystemParameters.VirtualScreenWidth, bottom = top + SystemParameters.VirtualScreenHeight;
        Action clamp = () => {
            w.Left = Math.Max(left,Math.Min(right-w.Width,w.Left));
            w.Top = Math.Max(top,Math.Min(bottom-w.Height,w.Top));
        };
        clamp();
        var frames = new Motion.Frames(w,dt => {
            bool more = false;
            if (resetting) {
                if (!Motion.Reduced)
                    more = xAxis.glide(dt,30,176) | yAxis.glide(dt,30,140);
                w.Width = more ? Math.Round(xAxis.x) : 38;
                w.Height = more ? Math.Round(yAxis.x) : 38;
                clamp();
            } else if (!Motion.Reduced) {
                more = xAxis.glide(dt,left,right-w.Width) | yAxis.glide(dt,top,bottom-w.Height);
                w.Left = xAxis.x; w.Top = yAxis.x;
            }
            miniX = w.Left; miniY = w.Top;
            if (!more) moving = resetting = false;
            return more;
        });
        int dx = 0, dy = 0;
        bool held = false, moved = false;
        double origX = 0, origY = 0, width = 0, height = 0;
        Point press = new Point();
        Func<MouseEventArgs, Point> absolute = e => {
            var pt = w.PointToScreen(e.GetPosition(w));
            return PresentationSource.FromVisual(w).CompositionTarget.TransformFromDevice.Transform(pt);
        };
        Action<Point> hit = p => {
            double r = Math.Min(w.Width, w.Height) / 2;
            double x = p.X - w.Width / 2, y = p.Y - w.Height / 2;
            double ex = Math.Max(0, Math.Abs(x) - (w.Width / 2 - r));
            double ey = Math.Max(0, Math.Abs(y) - (w.Height / 2 - r));
            bool rim = ex * ex + ey * ey >= (r - 5) * (r - 5);
            dx = rim && ex > ey * .45 ? Math.Sign(x) : 0;
            dy = rim && ey > ex * .45 ? Math.Sign(y) : 0;
            w.Cursor = dx == 0    ? (dy == 0 ? Cursors.Hand : Cursors.SizeNS)
                       : dy == 0  ? Cursors.SizeWE
                       : dx == dy ? Cursors.SizeNWSE
                                  : Cursors.SizeNESW;
        };
        w.MouseLeftButtonDown += (s, e) => {
            hit(e.GetPosition(w));
            press = absolute(e);
            speedX.Begin(press.X); speedY.Begin(press.Y);
            caught = moving;
            frames.Stop();
            moving = false;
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
            Point point = absolute(e);
            Vector delta = point - press;
            speedX.Add(point.X); speedY.Add(point.Y);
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
                clamp();
            }
        };
        w.LostMouseCapture += (s, e) => held = false;
        w.MouseLeftButtonUp += (s, e) => {
            if (!held)
                return;
            held = false;
            w.ReleaseMouseCapture();
            if (!moved) {
                if (caught && !Motion.Reduced) {
                    moving = true;
                    frames.Start();
                } else w.Close();
                return;
            }
            resetting = false;
            if (dx == 0 && dy == 0 && !Motion.Reduced) {
                xAxis.toss(w.Left,speedX.Release(),left,right-w.Width,1);
                yAxis.toss(w.Top,speedY.Release(),top,bottom-w.Height,1);
                moving = xAxis.v!=0 || yAxis.v!=0;
                if (moving) frames.Start();
            }
            miniW = (int)w.Width;
            miniH = (int)w.Height;
            miniX = w.Left;
            miniY = w.Top;
            Preferences(true);
        };
        w.MouseRightButtonUp += (s, e) => {
            frames.Stop();
            miniW = miniH = 38;
            moving = resetting = !Motion.Reduced && (w.Width!=38 || w.Height!=38);
            if (resetting) {
                xAxis.reset(w.Width); yAxis.reset(w.Height);
                xAxis.target = yAxis.target = 38;
                frames.Start();
            } else {
                w.Width = w.Height = 38;
                clamp();
            }
            miniX = w.Left;
            miniY = w.Top;
            Preferences(true);
        };
        w.Closed += (s, e) => {
            frames.Stop();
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
        tabs = new Playlists(dir);
        shown=q=tabs.original;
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
        AllowsTransparency = true;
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
            if(data.Length>5) q=tabs.Get(data[5]);
            shown=data.Length>6 ? tabs.Get(data[6]) : q;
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
            resumeAt=pos;
            Dispatcher.BeginInvoke(DispatcherPriority.Background,new Action(()=>{
                if(!closing && selected==null && Current!=null) Load(index,false,resumeAt);
            }));
        };
        PreviewKeyDown += (s, e) => {
            if (e.Key==Key.Tab && (Keyboard.Modifiers & ModifierKeys.Control)!=0) {
                var options=tabs.all.FindAll(item=>!item.archived);
                int delta=(Keyboard.Modifiers & ModifierKeys.Shift)!=0 ? -1 : 1;
                if (options.Count>1) SwitchTab(options[(options.IndexOf(shown)+delta+options.Count)%options.Count]);
                e.Handled=true; return;
            }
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
        StateChanged += (s,e) => wave.Refresh();
        timer.Tick += (s, e) => {
            wave.Refresh();
            if (ready && IsVisible && WindowState!=WindowState.Minimized && !seek.IsMouseCaptureWithin) {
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
                    file, new[] { Current == null ? "" : Current.key, (ready ? (int)player.Position.TotalSeconds : resumeAt).ToString(),
                                  ((int)vol.Value).ToString(), ((int)RestoreBounds.Width).ToString(),
                                  ((int)RestoreBounds.Height).ToString(),q.id,shown.id });
            } catch {
            }
            if (player != null) player.Close();
            if (standby != null) standby.media.Close();
            if (bubble != null)
                bubble.Close();
        };
    }
    [STAThread]
    static void Main() {
        bool single;
        using (var instance = new System.Threading.Mutex(true, "LostPublicInstance", out single)) {
            if (!single) {
                MessageBox.Show("Lost is already open. Check the taskbar or floating icon.");
                return;
            }
            var app = new Application();
            app.ShutdownMode = ShutdownMode.OnMainWindowClose;
            app.Run(new Lost());
        }
    }
}
