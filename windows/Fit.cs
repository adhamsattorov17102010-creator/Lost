using System;
class Fit {
    public const int MinW = 280, MinH = 164, SmallH = 255;
    public static int Mode(double w, double h) {
        return h < SmallH ? 0 : w < 420 || h < 565 ? 1 : 2;
    }
    public static int Row(int mode) {
        return mode == 2 ? 43 : 35;
    }
    public static int Play(int mode) {
        return mode == 2 ? 44 : 34;
    }
    public static int Inset(int mode) {
        return mode == 2 ? 15 : 10;
    }
    public static int Card(int mode) {
        return mode == 2 ? 13 : 9;
    }
    public static int Vol(int mode) {
        return mode == 2 ? 110 : 76;
    }
}
