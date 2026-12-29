package com.nemesis.dimwit.core;

/**
 * The car's light sensor (Lamp_AutoLtSnsrHorVal) as an amount of light, L: 0 is dark, more is brighter.
 *
 * Read from the head unit's own day/night rule (VideoSetupService, 260903). It knows two sensor types with the same
 * steps, the second counted from 256: day to night at 5 or 261, night to day at 46 or 296. Which type a car has can't
 * be asked, so it's told from the readings: one that is never under 256 is the second. What a sunny day reads isn't
 * known yet (TO CHECK with light.csv), so the picture's right end grows with what has been seen.
 */
public final class Light {
    /** the car's own day/night rule, as L */
    public static final int NIGHT = 5, DAY = 46;
    private static final int SECOND = 256, SURE = 3;

    private int low;            // readings under 256, up to SURE
    private boolean any;
    public int most = 1023;     // the picture's right end

    /** "low,most", kept between starts */
    public Light(String saved) {
        try {
            String[] x = saved.split(",");
            low = Math.max(0, Math.min(SURE, Integer.parseInt(x[0])));
            most = Math.max(1023, Math.min(65535, Integer.parseInt(x[1])));
        } catch (RuntimeException e) { }   // nothing kept yet
    }

    public String save() { return low + "," + most; }

    public static boolean valid(int raw) { return raw >= 0 && raw <= 65535; }

    /** a reading from the car: how much light it is */
    public int read(int raw) {
        any = true;
        if (raw > 0 && raw < SECOND && low < SURE) low++;     // a 0 tells nothing: either type says it when it knows nothing
        int l = of(raw);
        while (l > most && most < 65535) most = most * 2 + 1;
        return l;
    }

    /** the second type doesn't go under 256, so what does is taken as it is from the first reading on: it was 0 for the first few, as on an EV6 in a garage */
    public int of(int raw) { return low < SURE && raw >= SECOND ? raw - SECOND : raw; }

    public boolean any() { return any; }

    /** where an amount of light is on the picture, 0 to 1: by the eye's own scale, where each doubling is a step alike */
    public double at(double l) { return Math.log(1 + Math.max(0, l)) / Math.log(1 + most); }

    public double from(double x) { return Math.exp(Math.max(0, Math.min(1, x)) * Math.log(1 + most)) - 1; }
}
