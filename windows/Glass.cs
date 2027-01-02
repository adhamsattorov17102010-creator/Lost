using System;

// Stored values are transparency percentages. Keep a visible way back to the app.
static class Glass {
    public const int MAX = 80, MAIN = 12, MINI = 10;
    public static int clamp(int percent) { return Math.Max(0, Math.Min(MAX, percent)); }
    public static float opacity(int percent) { return (100 - clamp(percent)) / 100f; }

    // Map each scan line of the circular artwork to the corresponding chord of
    // the capsule. The centre keeps the entire note. Only the vinyl rim extends.
    public static void render(int[] src, int side, int[] pixels, int width, int height) {
        bool wide = width >= height;
        int across = wide ? height : width, along = wide ? width : height;
        double extra = (double)(along - across) / across;
        double scale = 1 + Math.Min(.18, extra * .4);
        double centre = side * .5, radius = centre * .971;
        for (int row = 0; row < across; row++) {
            double v = (2.0 * row + 1) / across - 1;
            double edge = Math.Sqrt(1 - v * v);
            double inner = .79 * edge, mid = inner * scale;
            double stretch = (edge - inner) / (extra + edge - mid);
            int y = (int)(centre + radius * v);
            for (int col = 0; col < along; col++) {
                double u = (2.0 * col + 1 - along) / across;
                double distance = Math.Abs(u);
                double source = distance <= mid ? distance / scale
                    : Math.Min(edge, inner + (distance - mid) * stretch);
                int x = (int)(centre + (u < 0 ? -source : source) * radius);
                pixels[wide ? row * width + col : col * width + row] =
                    src[wide ? y * side + x : x * side + y] | unchecked((int)0xff000000);
            }
        }
    }
}
