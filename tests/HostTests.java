package io.github.vladislavekimtcov.acrylicweather;

import java.io.StringReader;
import java.util.Locale;

/** Plain-JVM checks of the logic that needs no Android: run tests/run.sh. */
public final class HostTests {
    private static int failures;

    private static void eq(Object want, Object got, String what) {
        if (want == null ? got != null : !want.equals(got)) {
            failures++;
            System.out.println("FAIL " + what + ": want <" + want + "> got <" + got + ">");
        }
    }

    public static void main(String[] args) throws Exception {
        // Local epoch seconds round-trip through the civil-date maths.
        long t = Time.parse("2026-11-22T15:15");
        eq(Long.valueOf(Time.days(2026, 11, 22) * 86400 + 15 * 3600 + 15 * 60), t, "parse");
        int[] d = Time.date(t);
        eq("2026-11-22", String.format(Locale.US, "%04d-%02d-%02d", d[0], d[1], d[2]), "date");
        eq("Sunday", Time.DAYS[Time.weekday(t)], "weekday");
        eq("Wednesday", Time.DAYS[Time.weekday(Time.parse("2000-03-01"))], "weekday 2000-03-01");
        eq(Long.valueOf(-1), Time.parse("garbage"), "unreadable time");
        Time.clock24 = false;
        eq("3:15 PM", Time.clock(t), "12 h clock");
        eq("Noon", Time.hourLabel(Time.parse("2026-11-22T12:00")), "noon label");
        Time.clock24 = true;
        eq("15:15", Time.clock(t), "24 h clock");

        Units.imperial = true;
        eq("50°", Units.temp(10), "10 C in F");
        eq("6 mph", Units.speed(10), "10 km/h in mph");
        eq("NW", Units.compass(315), "compass");
        eq("N", Units.compass(359), "compass wraps");
        Units.imperial = false;
        eq("-3°", Units.temp(-3.4), "metric temp");
        eq("1013 hPa", Units.pressure(1013.2), "pressure");
        eq(Boolean.TRUE, Units.defaultImperial(Locale.US), "US is imperial");
        eq(Boolean.FALSE, Units.defaultImperial(Locale.UK), "UK is metric");

        eq("Thunderstorms", Wmo.text(95, true), "storm text");
        eq(Integer.valueOf(Wmo.MOON), Integer.valueOf(Wmo.icon(0, false)), "clear night icon");
        eq(Integer.valueOf(Wmo.SKY_SNOW), Integer.valueOf(Wmo.sky(73)), "snow sky");

        Places p = Places.parse(new StringReader("# comment\nunits=metric\nHome | Somewhere | 40.1 | -88.2\n"
                + "Bad | line | x | y\nFar | Away | 95 | 0\nTwo | Place | -33.9 | 151.2\n"));
        eq(Integer.valueOf(2), Integer.valueOf(p.list.size()), "places kept");
        eq("Home", p.list.get(0).name, "first place");
        eq("metric", p.settings.get("units"), "setting");
        eq("40.1000,-88.2000;-33.9000,151.2000;", p.key(), "key");
        eq(Integer.valueOf(6), Integer.valueOf(Places.parse(new StringReader(Places.DEFAULTS)).list.size()), "defaults parse");

        // What the app writes back after an edit on the TV reads back the same.
        p.list.add(new Places.Place(Places.clean("Odd | name\n"), Places.clean("# Region"), 1.23456, -4.5));
        Places back = Places.parse(new StringReader(p.format()));
        eq(p.key(), back.key(), "format round-trip keys");
        eq("Odd / name", back.list.get(2).name, "pipe cleaned");
        eq("Region", back.list.get(2).region, "leading # cleaned");
        eq("metric", back.settings.get("units"), "settings kept");
        eq(Integer.valueOf(2), Integer.valueOf(back.indexOf(new Places.Place("x", "y", 1.2346, -4.5))), "indexOf by coordinates");

        // SkyLight: dark skies preserve baseline fills; bright skies shift to smoked dark glass.
        eq(Integer.valueOf(0x52FFFFFF), Integer.valueOf(SkyLight.glassFill(0.20f, true, false)), "dark focused fill");
        eq(Integer.valueOf(0x38FFFFFF), Integer.valueOf(SkyLight.glassFill(0.20f, false, true)), "dark current fill");
        eq(Integer.valueOf(0x33000000), Integer.valueOf(SkyLight.glassFill(0.20f, false, false)), "dark unfocused fill");
        int brightFocused = SkyLight.glassFill(0.95f, true, false);
        eq(Boolean.TRUE, Boolean.valueOf((brightFocused >>> 24) >= 0xA0 && SkyLight.luma(brightFocused | 0xFF000000) < 0.15f), "bright focused is dark smoked");
        int brightUnfocused = SkyLight.glassFill(0.95f, false, false);
        eq(Boolean.TRUE, Boolean.valueOf((brightUnfocused >>> 24) >= 0x80 && SkyLight.luma(brightUnfocused | 0xFF000000) < 0.10f), "bright unfocused is deeper smoked");
        eq(Boolean.TRUE, Boolean.valueOf((SkyLight.focusedOuterHairline(0.95f) >>> 24) > 0), "bright focused outer hairline");
        eq(Integer.valueOf(0), Integer.valueOf(SkyLight.focusedOuterHairline(0.30f)), "dark focused has no outer hairline");

        SkyLight light = new SkyLight();
        light.setGradient(0xFF26346E, 0xFFF8E0A0);
        SkyLight.Stats topStats = light.measure(0.3f, 0.05f, 0.9f, 0.25f);
        SkyLight.Stats botStats = light.measure(0.5f, 0.78f, 0.75f, 0.96f);
        eq(Integer.valueOf(SkyLight.TEXT_LIGHT), Integer.valueOf(SkyLight.bareTextMode(topStats)), "dusk top text stays white");
        eq(Integer.valueOf(SkyLight.TEXT_DARK), Integer.valueOf(SkyLight.bareTextMode(botStats)), "dusk bottom text switches to dark ink");
        eq(Integer.valueOf(SkyLight.TEXT_SHADOW), Integer.valueOf(SkyLight.bareTextMode(new SkyLight.Stats(0.35f, 0.42f, 0.55f, 0.95f))), "hotspot text adds shadow");

        System.out.println(failures == 0 ? "all host tests passed" : failures + " failed");
        System.exit(failures == 0 ? 0 : 1);
    }
}
