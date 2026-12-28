import android.app.ActivityManagerNative;
import android.os.ServiceManager;

import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/**
 * Off-car checks of what Car Sound does with the owner's tone, speed compensation and volume
 * when the car's driver profile changes: the engine's own Amp and Engine against a car that
 * saves and loads its settings per driver as the head unit's audio service does. Each engine
 * run is a class loader of its own, so a restart starts from nothing but the files.
 *   java -cp <this, test/fake, android.jar> DriverTest <the engine's classes> <its data folder>
 */
public final class DriverTest {
    static int failed;
    static File classes, dir;

    static void check(String what, boolean ok) {
        System.out.println((ok ? "ok    " : "FAIL  ") + what);
        if (!ok) failed++;
    }

    static void tone(String what, int[] got, int... want) {
        check(what + (Arrays.equals(got, want) ? "" : ": " + Arrays.toString(got) + ", not " + Arrays.toString(want)), Arrays.equals(got, want));
    }

    /** the car: a switch is known at once, and loaded by the audio service "lag" ticks later */
    public static final class Car {
        final Map<String, String> db = new HashMap<String, String>();
        final int[] now = new int[70];
        int stream = 22, usb = 7, voice = 7;   // the source playing: 22, 27 (USB) or 6 (voice), and the volumes of the last two
        int volume, driver = 1, loaded = 1, lag = 1, due = -1, toneWrites, dscWrites, cap = 99, ampType = 3;
        boolean together;        // one volume for its sources (groups 3, 4 and 34), saved for each
        int switchDuring = -1;   // the driver changes, and is loaded, in the middle of the engine's tick

        Car() {
            own(0, 10, 10, 10);
            own(1, 10, 10, 10);
            own(2, 8, 10, 10);
            load();
        }

        void own(int d, int b, int m, int t) {
            db.put("s8_" + d, "" + b);
            db.put("s9_" + d, "" + m);
            db.put("s10_" + d, "" + t);
            db.put("s47_" + d, "1");
            db.put("v_" + d, d == 2 ? "12" : "20");
            db.put("other_" + d, d == 1 ? "34" : "7");   // other sources' volumes (groups 4 and 34)
            db.put("usb_" + d, "7");
            db.put("navi_" + d, "7");
            db.put("v_SLOT0_" + d, db.get("v_" + d));    // the volume per paired phone: this one's, and another's
            db.put("v_SLOT1_" + d, "9");
        }

        int[] stored(int d) {
            return new int[] { Integer.parseInt(db.get("s8_" + d)), Integer.parseInt(db.get("s9_" + d)), Integer.parseInt(db.get("s10_" + d)) };
        }

        int[] tone() { return new int[] { now[8], now[9], now[10] }; }

        void load() {
            loaded = driver;
            due = -1;
            for (int t : new int[] { 8, 9, 10, 47 }) now[t] = Integer.parseInt(db.get("s" + t + "_" + loaded));
            volume = Math.min(cap, Integer.parseInt(db.get("v_" + loaded)));
            usb = Integer.parseInt(db.get("usb_" + loaded));
            voice = Integer.parseInt(db.get("navi_" + loaded));
        }

        void switchTo(int d) {
            driver = d;
            due = lag;
        }

        void second() {
            save();
            if (due >= 0 && due-- == 0) load();
        }

        void set(int type, int v) {
            now[type] = v;
            db.put("s" + type + "_" + loaded, "" + v);
        }

        // what the engine calls
        public int getUserType() { return driver; }
        public int getAmpType() { return ampType; }
        public int getSoundSetting(int type) { return now[type]; }
        public void setBassMidTreb(int b, int m, int t) { toneWrites++; set(8, b); set(9, m); set(10, t); }
        public void setSound(int type, int v) { dscWrites++; set(type, v); }
        public String getUserSettingName(int type, int d) { return "s" + type + "_" + d; }
        public int getCurStreamType() { return stream; }
        public int getVolume(int stream, int flags) { return getVolumeOfVolumeGroup(new Stream(stream).getVolumeGroup()); }
        public String getUserVolumeGroupName(int g, int d, int slot) { return (g == 3 ? "v" : g == 4 ? "other" : g == 34 ? "usb" : "navi") + (slot < 0 ? "" : "_SLOT" + slot) + "_" + d; }
        public int getVolumeSlotLengthOfVolumeGroup(int g) { return g == 3 ? 2 : 0; }
        public Stream getStreamTypeParameter(int stream) { return new Stream(stream); }

        public void setVolume(int stream, int v, int ui) {
            if (System.nanoTime() - setAt > 500000000L) save();
            toSave.clear();   // the car that saves them together saves half a second later, and only the last one set
            setAt = System.nanoTime();
            if (stream == 6) store("navi_", voice = v);
            else if (stream == 27 && !together) store("usb_", usb = v);
            else music(v);
            if (!together) save();
        }

        final Map<String, String> toSave = new HashMap<String, String>();
        long setAt;

        void store(String name, int v) { toSave.put(name + loaded, "" + v); }

        void save() {
            db.putAll(toSave);
            toSave.clear();
        }

        void music(int v) {
            volume = v;
            store("v_", v);
            store("v_SLOT0_", v);
            if (together) store("other_", v);
            if (together) store("usb_", v);
        }

        public int getVolumeOfVolumeGroup(int g) { return g == 6 ? voice : g == 3 || together ? volume : g == 34 ? usb : Integer.parseInt(db.get("other_" + loaded)); }

        public boolean getUserMuteState() {
            if (switchDuring >= 0) {
                driver = switchDuring;
                switchDuring = -1;
                load();
            }
            return false;
        }
    }

    public static final class Stream {
        final int type;

        Stream(int type) { this.type = type; }

        public int getVolumeGroup() { return type == 27 ? 34 : type == 6 ? 6 : 3; }
    }

    /** one run of the engine: +3 bass steps, whatever the owner's tone */
    static final class Run {
        final Car car;
        final Class<?> amp, engine;
        final Object cfg;
        double speedMB;

        Run(Car car) throws Exception {
            this.car = car;
            ActivityManagerNative.system = car.db;
            URLClassLoader l = new URLClassLoader(new URL[] { classes.toURI().toURL() }, DriverTest.class.getClassLoader());
            amp = l.loadClass("com.carsound.engine.Amp");
            engine = l.loadClass("com.carsound.engine.Engine");
            cfg = l.loadClass("com.carsound.Config").getConstructor().newInstance();
            set(cfg, "bands", new int[] { 300, 165, 30, 0, 0 });
            set(cfg, "lift", "amp");
            field(engine, "cfg").set(null, cfg);
            field(engine, "bose").set(null, true);
            field(engine, "audio").set(null, car);
            call(amp, "loadProfile");
            Object profile = field(amp, "profile").get(null);
            profile.getClass().getMethod("put", String.class, int.class).invoke(profile, "min_interval_s", 0);   // the ticks here take no time
        }

        static Field field(Class<?> c, String n) throws Exception {
            Field f = c.getDeclaredField(n);
            f.setAccessible(true);
            return f;
        }

        static void set(Object o, String n, Object v) throws Exception { field(o.getClass(), n).set(o, v); }

        void call(Class<?> c, String n, Object... a) throws Exception {
            for (Method m : c.getDeclaredMethods()) {
                if (!m.getName().equals(n) || m.getParameterTypes().length != a.length) continue;
                m.setAccessible(true);
                try {
                    m.invoke(null, a);
                } catch (InvocationTargetException e) {
                    throw (Exception) e.getCause();
                }
                return;
            }
            throw new NoSuchMethodException(n);
        }

        Run seconds(int n) throws Exception {
            for (int i = 0; i < n; i++) {
                car.second();
                field(engine, "audio").set(null, car);
                call(amp, "tick", cfg, speedMB, 0.0, 0.0, false, true);
                field(engine, "audio").set(null, car);
                call(engine, "dsc");
            }
            return this;
        }

        int[] bands() throws Exception { return (int[]) field(amp, "bandsNow").get(null); }

        /** the loudness enhancer's gain for the speed volume, as Engine.apply has it */
        double enhancer() throws Exception { return field(amp, "ampVolume").getBoolean(null) ? 0 : speedMB; }

        /** the most the speed volume adds in the next n seconds (mB): the car's volume steps over the owner's volume, and the enhancer */
        double loudest(int n, int own) throws Exception {
            double most = 0;
            for (int i = 0; i < n; i++) {
                seconds(1);
                most = Math.max(most, (car.volume - own) * 100 + enhancer());
            }
            return most;
        }

        void off() throws Exception {
            set(cfg, "on", false);
            seconds(2);
            set(cfg, "on", true);
        }

        /** the engine stops, as its main does it (1.0.0 has the three calls there) */
        void stop() throws Exception {
            field(engine, "audio").set(null, car);
            try {
                call(engine, "giveBack");
            } catch (NoSuchMethodException e) {
                call(engine, "restoreDsc");
                call(amp, "restoreVolume");
                call(amp, "restore");
            }
            car.save();
        }
    }

    /** a new car and no files */
    static Car car(boolean drivers, boolean settings) {
        dir.mkdirs();
        for (File f : dir.listFiles()) f.delete();
        Car c = new Car();
        ServiceManager.drivers = drivers ? c : null;
        ActivityManagerNative.closed = !settings;
        return c;
    }

    static boolean files(String... names) {
        String[] have = dir.list();
        Arrays.sort(have);
        Arrays.sort(names);
        return Arrays.equals(have, names);
    }

    static void file(String name, String text) throws Exception {
        Files.write(new File(dir, name).toPath(), text.getBytes("UTF-8"));
    }

    public static void main(String[] a) throws Exception {
        classes = new File(a[0]);
        dir = new File(a[1]);

        // the reported sequence: a boost on driver 1, a switch to driver 2 and back, off
        Car c = car(true, true);
        Run r = new Run(c).seconds(10);
        tone("driver 1's bass is boosted", c.tone(), 13, 10, 10);
        c.switchTo(2);
        r.seconds(1);
        tone("a switch: driver 1's own tone is back in the car's settings at once", c.stored(1), 10, 10, 10);
        r.seconds(2);
        tone("nothing is written into driver 2 while the switch settles", c.stored(2), 8, 10, 10);
        r.seconds(17);
        tone("driver 2 is boosted", c.tone(), 13, 10, 10);
        check("with one write for each driver", c.toneWrites == 2);
        c.switchTo(1);
        r.seconds(20);
        tone("back on driver 1: boosted", c.tone(), 13, 10, 10);
        tone("back on driver 1: driver 2's own tone is in the car's settings", c.stored(2), 8, 10, 10);
        r.off();
        tone("off: driver 1's own tone", c.tone(), 10, 10, 10);
        c.switchTo(2);
        r.set(r.cfg, "on", false);
        r.seconds(20);
        tone("off: driver 2's own tone", c.tone(), 8, 10, 10);
        check("nothing left to put back", files());

        // the same when the car's settings can't be reached: put back when the driver is back
        c = car(true, false);
        r = new Run(c).seconds(10);
        c.switchTo(2);
        r.seconds(20);
        check("no way to the settings: driver 1's own tone is kept", files("tone-original-1", "tone-original-2"));
        c.switchTo(1);
        r.seconds(20);
        r.off();
        tone("no way to the settings: driver 1's own tone when back and off", c.tone(), 10, 10, 10);
        r.set(r.cfg, "on", false);
        c.switchTo(2);
        r.seconds(20);
        tone("no way to the settings: driver 2's too", c.tone(), 8, 10, 10);
        check("no way to the settings: nothing left to put back", files());

        // stopped on another driver than the one that was boosted
        c = car(true, true);
        r = new Run(c).seconds(10);
        c.switchTo(2);
        r.seconds(20).stop();
        tone("stopped on driver 2: driver 1 has their own tone", c.stored(1), 10, 10, 10);
        tone("stopped on driver 2: and driver 2", c.stored(2), 8, 10, 10);

        // stopped right after a switch, before the engine or the car's audio service has looked
        c = car(true, true);
        c.lag = 0;
        r = new Run(c).seconds(10);
        c.switchTo(2);
        c.second();
        r.stop();
        tone("stopped right after a switch: driver 1's own", c.stored(1), 10, 10, 10);
        tone("stopped right after a switch: driver 2's own", c.stored(2), 8, 10, 10);

        // a slow car: the last driver's tone isn't taken for the new one's
        c = car(true, true);
        r = new Run(c).seconds(10);
        c.lag = 9;
        c.switchTo(2);
        r.seconds(30).stop();
        tone("a car that takes 9 s to switch: driver 2's own", c.stored(2), 8, 10, 10);
        tone("a car that takes 9 s to switch: driver 1's own", c.stored(1), 10, 10, 10);

        // the driver changes in the middle of a tick, just before the engine writes
        c = car(true, true);
        r = new Run(c).seconds(4);
        c.switchDuring = 2;
        r.seconds(1);
        tone("a switch just before a write: not written into driver 2", c.stored(2), 8, 10, 10);
        r.seconds(20).stop();
        tone("a switch just before a write: driver 2's own at the end", c.stored(2), 8, 10, 10);
        tone("a switch just before a write: driver 1's own at the end", c.stored(1), 10, 10, 10);

        // there and back within the settle time
        c = car(true, true);
        r = new Run(c).seconds(10);
        c.switchTo(2);
        r.seconds(2);
        c.switchTo(1);
        r.seconds(20);
        tone("there and back quickly: boosted", c.tone(), 13, 10, 10);
        r.stop();
        tone("there and back quickly: driver 1's own", c.stored(1), 10, 10, 10);
        tone("there and back quickly: driver 2 untouched", c.stored(2), 8, 10, 10);

        // the owner's change in Sound settings is still followed
        c = car(true, true);
        r = new Run(c).seconds(10);
        c.set(10, 12);
        r.seconds(2).stop();
        tone("treble changed in Sound settings: it's the owner's", c.tone(), 10, 10, 12);
        c = car(true, true);
        c.driver = 2;
        c.load();
        r = new Run(c).seconds(10);
        c.set(10, 12);
        r.seconds(2).stop();
        tone("treble changed on driver 2: their own bass stays theirs", c.tone(), 8, 10, 12);

        // changed in the last second before the engine stops, or before a switch
        c = car(true, true);
        r = new Run(c).seconds(10);
        c.set(10, 12);
        r.stop();
        tone("treble changed just before a stop: it's the owner's, without the boost", c.tone(), 10, 10, 12);
        c = car(true, true);
        r = new Run(c).seconds(10);
        c.set(10, 12);
        c.switchTo(2);
        r.seconds(20);
        tone("treble changed just before a switch: it's driver 1's", c.stored(1), 10, 10, 12);
        tone("treble changed just before a switch: driver 2 is boosted", c.tone(), 13, 10, 10);
        r.stop();
        tone("treble changed just before a switch: driver 2's own", c.stored(2), 8, 10, 10);

        // the power cut while boosted
        c = car(true, true);
        new Run(c).seconds(10);
        r = new Run(c).seconds(10);
        check("a power cut: the boost the car already has isn't written again", c.toneWrites == 1);
        r.stop();
        tone("a power cut, the same driver: their own tone", c.tone(), 10, 10, 10);
        c = car(true, true);
        new Run(c).seconds(10);
        c.driver = 2;
        c.load();
        r = new Run(c).seconds(10);
        tone("a power cut, then driver 2: driver 1's own tone", c.stored(1), 10, 10, 10);
        r.stop();
        tone("a power cut, then driver 2: driver 2's own tone", c.stored(2), 8, 10, 10);

        // files from 1.0.0
        c = car(true, true);
        c.own(1, 13, 10, 10);
        c.load();
        file("tone-original", "9,10,11");
        file("dsc-original", "1");
        file("volume-state", "22 17 3 20\n");
        c.now[47] = 0;
        r = new Run(c).seconds(20);
        r.stop();
        tone("1.0.0's tone-original is the current driver's", c.tone(), 9, 10, 11);
        check("1.0.0's dsc-original too", c.now[47] == 1);
        check("1.0.0's volume-state too", c.volume == 17);
        check("1.0.0's files are gone", files());

        // files from 1.0.0, left by a power cut on driver 1, and the first start of this version on driver 2
        c = car(true, true);
        c.set(8, 13);
        c.setVolume(22, 23, 0);
        file("tone-original", "10,10,10");
        file("volume-state", "22 20 3 23\n");
        c.driver = 2;
        c.load();
        r = new Run(c).seconds(20);
        tone("1.0.0's files are driver 1's: their own tone", c.stored(1), 10, 10, 10);
        check("1.0.0's files are driver 1's: their volume", c.db.get("v_1").equals("20"));
        r.stop();
        tone("1.0.0's files are driver 1's: driver 2's own tone", c.tone(), 8, 10, 10);
        check("1.0.0's files are driver 1's: driver 2's own volume", c.volume == 12);
        check("1.0.0's files are driver 1's: gone", files());

        // no room on the disk: a file can't be written, but still renamed and deleted
        c = car(true, true);
        c.set(8, 13);
        file("tone-original", "10,10,10");
        for (int d = 0; d < 3; d++) new File(dir, "tone-original-" + d + ".tmp").mkdir();
        r = new Run(c).seconds(10);
        check("a full disk: 1.0.0's record is still there", new File(dir, "tone-original").isFile() || new File(dir, "tone-original-1").isFile());
        r.stop();
        tone("a full disk: driver 1's own tone from 1.0.0's record", c.tone(), 10, 10, 10);
        c = car(true, true);
        for (int d = 0; d < 3; d++) {
            new File(dir, "tone-original-" + d + ".tmp").mkdir();
            new File(dir, "dsc-original-" + d + ".tmp").mkdir();
        }
        r = new Run(c);
        r.set(r.cfg, "dsc", "off");
        r.seconds(10);
        tone("a full disk: no boost without a record of the owner's tone", c.tone(), 10, 10, 10);
        check("a full disk: nor the speed compensation", c.now[47] == 1);

        // no driver profiles: as 1.0.0
        c = car(false, true);
        r = new Run(c).seconds(1);
        tone("no driver profiles: boosted in the first second", c.tone(), 13, 10, 10);
        check("no driver profiles: 1.0.0's file", files("tone-original") && new String(Files.readAllBytes(new File(dir, "tone-original").toPath())).equals("10,10,10"));
        r = new Run(c).seconds(3);
        r.stop();
        tone("no driver profiles: the owner's tone after a restart", c.tone(), 10, 10, 10);
        check("no driver profiles: no file left", files());

        // the driver is only told later
        c = car(false, true);
        r = new Run(c).seconds(3);
        ServiceManager.drivers = c;
        r.seconds(3);
        check("the driver told later: the tone kept is theirs", files("tone-original-1"));
        check("the driver told later: no new write", c.toneWrites == 1);
        ServiceManager.drivers = null;
        try {
            Run.field(r.engine, "drivers").set(null, null);
        } catch (NoSuchFieldException e) {   // 1.0.0 never asks
        }
        c.switchTo(2);
        r.seconds(10);
        tone("the driver can't be read any more: nothing is written", c.stored(2), 8, 10, 10);

        // a power cut while boosted, and the driver or the amplifier type isn't known in the first second
        for (int late = 0; late < 2; late++) {
            String what = late == 0 ? "a power cut, the driver told a second late: " : "a power cut, the amplifier type a second late: ";
            c = car(true, true);
            r = new Run(c);
            r.speedMB = 500;
            r.seconds(10);
            r = new Run(c);
            r.speedMB = 500;
            if (late == 0) ServiceManager.drivers = null;
            else {
                c.ampType = -1;
                Run.field(r.amp, "ampType").set(null, -1);
            }
            r.seconds(1);
            ServiceManager.drivers = c;
            c.ampType = 3;
            r.seconds(20);
            check(what + "the speed steps aren't added twice", c.volume == 25);
            r.speedMB = 0;
            r.seconds(20).stop();
            tone(what + "driver 1's own tone", c.tone(), 10, 10, 10);
            check(what + "driver 1's own volume", c.volume == 20);
        }

        // the speed compensation
        c = car(true, true);
        c.db.put("s47_2", "0");
        r = new Run(c);
        r.set(r.cfg, "dsc", "off");
        r.seconds(10);
        check("speed compensation off for driver 1", c.now[47] == 0);
        c.switchTo(2);
        r.seconds(20);
        check("driver 1's speed compensation is on again in the car's settings", c.db.get("s47_1").equals("1"));
        check("driver 2 has it off already: not written", c.dscWrites == 1);
        r.stop();
        check("driver 2 keeps it off", c.db.get("s47_2").equals("0"));

        // what Android does while the car's settings aren't known to be the driver's yet: as in 1.0.0
        c = car(true, true);
        r = new Run(c);
        r.speedMB = 500;
        check("an engine start at speed: never louder than the speed curve", r.loudest(20, 20) <= 500);
        r = new Run(c);
        r.set(r.cfg, "bands", new int[] { 300, -300, 0, 0, 0 });
        r.speedMB = 500;
        r.seconds(1);
        check("a restart at speed: the equalizer's cuts from the first second", r.bands()[1] < 0);
        check("a restart at speed: never louder than the speed curve", r.loudest(20, 20) <= 500);
        c = car(true, true);
        r = new Run(c);
        r.set(r.cfg, "lift", "android");
        r.speedMB = 500;
        r.seconds(1);
        check("Android's equalizer alone: the owner's bands from the first second", r.bands()[0] == 300);
        check("Android's equalizer alone: the speed volume is the loudness enhancer's", r.enhancer() == 500);

        // the volume steps
        c = car(true, true);
        r = new Run(c);
        r.speedMB = 500;
        r.seconds(20);
        check("driver 1's volume has 5 speed steps", c.volume == 25);
        c.switchTo(2);
        r.seconds(20);
        check("driver 2's volume has 5 on top of their own", c.volume == 17);
        r.speedMB = 0;
        c.switchTo(1);
        r.seconds(20);
        check("back on driver 1, standing: their own volume", c.volume == 20);
        c.switchTo(2);
        r.seconds(20);
        check("and driver 2's", c.volume == 12);
        r.speedMB = 500;
        r.seconds(10);
        c.switchTo(1);
        r.seconds(20);
        c.cap = 10;
        c.switchTo(2);
        r.speedMB = 0;
        r.seconds(20);
        check("the car starts driver 2 at a lower volume than was left: not lowered further", c.volume == 10);

        // a power cut with speed steps on, and the car starts at another volume
        c = car(true, true);
        r = new Run(c);
        r.speedMB = 800;
        r.seconds(20);
        check("driver 1's volume has 8 speed steps", c.volume == 28);
        c.cap = 15;
        c.load();
        r = new Run(c).seconds(20);
        check("the car limits its start volume to 15: that's the volume", c.volume == 15);
        c = car(true, false);
        r = new Run(c);
        r.speedMB = 800;
        r.seconds(20);
        c.switchTo(2);
        r.speedMB = 0;
        r.seconds(20);
        c.cap = 15;
        c.switchTo(1);
        r.seconds(20);
        check("driver 1 is back, limited to 15: that's the volume", c.volume == 15);
        c.setVolume(22, 14, 9);
        new Run(c).seconds(20);
        check("then 14 by the knob, and a power cut: 14", c.volume == 14);
        c = car(true, true);
        r = new Run(c);
        r.speedMB = 800;
        r.seconds(20);
        c.volume = 27;   // the car hadn't saved the last step
        new Run(c).seconds(30);
        check("a power cut before the car saved the last step: driver 1's own volume", c.volume == 20);

        // the knob while the steps stay the same, and a power cut
        for (int d = 0; d < 2; d++) {
            c = car(d == 1, true);
            r = new Run(c);
            r.speedMB = 800;
            r.seconds(20);
            c.setVolume(22, 32, 9);
            r.seconds(2);
            r = new Run(c);
            r.speedMB = 800;
            r.seconds(30);
            check((d == 1 ? "" : "no driver profiles: ") + "turned up by 4 at speed, and a power cut: no louder", c.volume == 32);
            r.speedMB = 0;
            r.seconds(20);
            check((d == 1 ? "" : "no driver profiles: ") + "turned up by 4 at speed, and a power cut: the owner's own at rest", c.volume == 24);
        }

        // another source at speed, on a car with one volume for its media sources
        for (int cut = 0; cut < 2; cut++) {
            String what = "one volume for the media sources: " + (cut == 0 ? "" : "a power cut, ");
            c = car(cut == 1, true);
            c.together = true;
            r = new Run(c);
            r.speedMB = 500;
            r.seconds(20);
            c.stream = 27;
            if (cut == 1) r = new Run(c);
            r.speedMB = 500;
            check(what + "another source at speed: no louder", r.loudest(20, 20) <= 500 && c.volume == 25);
            c.stream = 6;
            r.seconds(5);
            c.stream = 22;
            check(what + "after a voice and back: no louder", r.loudest(20, 20) <= 500 && c.volume == 25);
            c.stream = 27;
            c.setVolume(27, 27, 9);
            r.seconds(5);
            r.speedMB = 0;
            r.seconds(20);
            check(what + "another source and the knob: the owner's own at rest", c.volume == 22);
        }

        // the steps in the volume of a source that doesn't play now
        for (int kind = 0; kind < 3; kind++) {
            String what = kind == 0 ? "no driver profiles: " : kind == 1 ? "" : "a car that saves its sources' volumes together: ";
            c = car(kind > 0, true);
            c.together = kind == 2;
            r = new Run(c);
            r.speedMB = 1400;
            r.seconds(20);
            c.stream = 6;
            r.seconds(20);
            check(what + "a voice at speed: the music's volume keeps its steps", c.volume == 34 && c.voice == 21);
            r.speedMB = 500;
            r.seconds(kind == 2 ? 20 : 1);
            check(what + "slower while the voice speaks: no more steps in the music's than the speed gives", c.volume == 25);
            r.stop();
            check(what + "stopped on another source: the steps are off both", c.volume == 20 && c.voice == 7);
            check(what + "stopped on another source: saved too", c.db.get("v_1").equals("20") && c.db.get("navi_1").equals("7"));
            check(what + "stopped on another source: nothing left to put back", files());
        }
        c = car(true, true);
        r = new Run(c);
        r.speedMB = 1400;
        r.seconds(20);
        c.setVolume(22, 32, 9);
        r.stop();
        check("turned down by 2 just before a stop: the owner's own, without the steps", c.volume == 18);

        // the steps are put back in what the car stored for the driver who left
        for (int groups = 0; groups < 2; groups++) {
            String what = groups == 0 ? "" : "a car that saves its sources' volumes together: ";
            c = car(true, true);
            c.together = groups == 1;
            r = new Run(c);
            r.speedMB = 1400;
            r.seconds(20);
            check(what + "driver 1's volume has 14 speed steps", c.volume == 34 && c.db.get("v_1").equals("34"));
            c.switchTo(2);
            r.speedMB = 0;
            r.seconds(1);
            check(what + "a switch: driver 1's own volume is back in the car's settings", c.db.get("v_1").equals("20"));
            check(what + "a switch: the other sources' volumes", c.db.get("other_1").equals(groups == 0 ? "34" : "20") && c.db.get("usb_1").equals(groups == 0 ? "7" : "20"));
            check(what + "a switch: a phone's volume", c.db.get("v_SLOT0_1").equals("20") && c.db.get("v_SLOT1_1").equals("9"));
            r.seconds(10);
            c.switchTo(1);
            c.second();
            c.second();
            check(what + "driver 1 back while parked: at 20 at once", c.volume == 20);
            check(what + "driver 1 back while parked: never above 20", r.loudest(20, 20) <= 0 && c.volume == 20);
        }
        c = car(true, true);
        c.db.put("usb_1", "" + (c.usb = 34));   // as the other sources: the car's default, that nobody touched
        r = new Run(c);
        r.speedMB = 1400;
        r.seconds(20);
        c.switchTo(2);
        r.seconds(1);
        check("the other sources all at the volume with steps: only the source that had them is lowered",
                c.db.get("v_1").equals("20") && c.db.get("other_1").equals("34") && c.db.get("usb_1").equals("34"));

        c = car(true, true);
        r = new Run(c);
        r.speedMB = 1400;
        r.seconds(20);
        c.switchTo(2);
        r.seconds(2).stop();
        check("stopped on driver 2: driver 1's own volume", c.db.get("v_1").equals("20"));
        check("stopped on driver 2: nothing left to put back", files());
        c = car(true, true);
        r = new Run(c);
        r.speedMB = 1400;
        r.seconds(20);
        c.driver = 2;
        c.load();
        new Run(c).seconds(10);
        check("a power cut, then driver 2: driver 1's own volume", c.db.get("v_1").equals("20"));
        c = car(true, true);
        r = new Run(c);
        r.speedMB = 1400;
        r.seconds(20);
        c.db.put("v_1", "11");   // set while Car Sound was away
        c.driver = 2;
        c.load();
        new Run(c).seconds(10);
        check("a power cut, then driver 2: a volume driver 1 set since is left", c.db.get("v_1").equals("11"));

        System.out.println(failed == 0 ? "drivers: all passed" : "drivers: " + failed + " FAILED");
        System.exit(failed == 0 ? 0 : 1);
    }
}
