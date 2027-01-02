using System;
class CheckFit {
    static void Main() {
        int n = 0;
        for (int w = Fit.MinW; w <= 1000; w++)
            for (int h = Fit.MinH; h <= 850; h++) {
                int m = Fit.Mode(w, h), outer = w - 2 * Fit.Inset(m);
                int inside = outer - 2 * Fit.Card(m) - 2;
                int need = 2 * (m == 2 ? 45 : 35) + Fit.Play(m) + Fit.Vol(m) + 22;
                int header = m == 2 ? 43 : 32;
                int card =
                    m == 2 ? 9 + 2 + 22 + 40 + 7 + 19 + 6 + 45 : 5 + 2 + 15 + 23 + 2 + 19 + 4 + 35;
                int content = h - (m == 2 ? 22 : 14) - header - card;
                if (inside < need || outer < (m == 2 ? 32 * 4 + 40 + 64 + 30 + 56 : 26 * 4 + 34 + 52 + 24 + 44) ||
                    content < 0)
                    throw new Exception("controls");
                if (m > 0 && content < (m == 2 ? 49 : 36) + Fit.Row(m))
                    throw new Exception("playlist");
                n++;
            }
        Console.WriteLine(n + " logical viewport sizes checked");
    }
}
