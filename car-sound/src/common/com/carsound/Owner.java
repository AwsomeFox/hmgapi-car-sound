package com.carsound;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/**
 * The owner's own tone, per driver profile. The car saves Bass, Mid and Treble (and its speed
 * compensation and volumes) for the driver profile it has at the time, whoever sets them, and
 * loads the other driver's about half a second after a switch. So:
 *   - what the car has right after a switch is that driver's own, not a change made in the Sound
 *     settings: nothing is read as one, or written, until the car has loaded it (SETTLE);
 *   - the driver who left gets their own tone back in what the car stored for them (putBack), or,
 *     if that can't be done, when they are back;
 *   - each driver's own tone is kept in a file of its own, so a restart or a power cut can't lose it.
 * A car without driver profiles, or one that can't say which it has, is UNKNOWN: one tone, as
 * Car Sound 1.0.0 kept it.
 */
public final class Owner {
    public static final int UNKNOWN = -1, DRIVERS = 3;   // 0 guest, 1 and 2 the drivers
    /** once-a-second looks before a driver's tone is taken as loaded, and at most, while it's still the last driver's */
    public static final int SETTLE = 5, SETTLE_MAX = 15;

    /** one of the owner's settings: Car Sound's file per driver, and what the car has stored for one */
    public interface Car {
        int[] kept(int driver);
        /** null: forget it */
        void keep(int driver, int[] own);
        /** UNKNOWN's file is this driver's: renamed, as that needs no room on the disk */
        void give(int driver);
        /** for a driver the car doesn't have now; null when it can't be read */
        int[] stored(int driver);
        void store(int driver, int[] value);
        /** whether 1.0.0's file for own is for the driver whose stored value this is */
        boolean ours(int[] value, int[] own);
    }

    public int driver = UNKNOWN;
    /** the owner's tone while Car Sound changes it, and what Car Sound last sent */
    public int[] base, sent;
    private final Car car;
    private final Map<Integer, int[][]> left = new HashMap<Integer, int[][]>();   // per driver who left: sent, base
    private int[] last, before;   // the car's tone at the last look, and before the switch
    private int wait;

    public Owner(Car car) {
        this.car = car;
    }

    /**
     * Once a second, before anything is written.
     * @param now the driver profile the car has, or UNKNOWN
     * @param cur the car's tone, read before now was (null: can't be read)
     * @param steps what Car Sound added to it, and max the most a control takes
     * @return whether the car's settings are that driver's: false while a switch settles, or when the driver can't be read any more
     */
    public boolean follow(int now, int[] cur, int[] steps, int max) {
        if (now < 0 || now >= DRIVERS) return driver == UNKNOWN;
        if (now != driver) {
            boolean same = driver == UNKNOWN && base != null;   // at work already, and only now told who it is
            if (driver != UNKNOWN && base != null && sent != null) {
                int[] there = car.stored(driver);   // changed in the Sound settings since the last look: still theirs
                if (there != null) {
                    // a control at their own value isn't one: the car hadn't stored the boost yet
                    for (int i = 0; i < there.length; i++) if (there[i] < 0 || there[i] == base[i]) there[i] = sent[i];
                    if (!Arrays.equals(there, sent)) car.keep(driver, base = without(there, steps, max));
                }
                left.put(driver, new int[][] { sent, base });
            }
            driver = now;
            move(car, now, same);
            if (!same) {
                base = null;
                sent = null;
                before = last;
                wait = SETTLE_MAX;
            }
        }
        if (wait > 0) {
            if (cur == null) return false;
            wait--;
            if (wait > SETTLE_MAX - SETTLE || (wait > 0 && Arrays.equals(cur, before))) return false;
            wait = 0;
            int[][] l = left.remove(driver);   // back again: with what Car Sound left, or with their own (put back, or changed since)
            if (l != null) car.keep(driver, Arrays.equals(cur, l[0]) ? l[1] : null);
        }
        last = cur;
        return true;
    }

    /**
     * A setting's files after a switch: the others' are put back, and the one from before the driver
     * was known, or from 1.0.0, goes to the driver it's for.
     * @param same it's this driver's: from this run, or there's no telling
     */
    public static void move(Car car, int now, boolean same) {
        int[] own = car.kept(UNKNOWN);
        if (own != null) {
            int d = same ? now : whose(car, now, own);
            if (d != UNKNOWN && car.kept(d) == null) car.give(d);
            else car.keep(UNKNOWN, null);
        }
        for (int d = 0; d < DRIVERS; d++) if (d != now) putBack(car, d);
    }

    /** the driver 1.0.0's file is for, if the car's stored values can be read: the one there now, or another; UNKNOWN: nobody has a boost left */
    static int whose(Car car, int now, int[] own) {
        for (int i = 0; i < DRIVERS; i++) {
            int d = (now + i) % DRIVERS;
            int[] there = car.stored(d);
            if (there == null) return now;
            if (car.ours(there, own)) return d;
        }
        return UNKNOWN;
    }

    /** a driver who isn't there gets their own value back in what the car stored; the file goes once the car has it */
    static void putBack(Car car, int d) {
        int[] own = car.kept(d);
        if (own == null) return;
        int[] there = car.stored(d);
        if (there == null) return;
        if (!Arrays.equals(there, own)) {
            car.store(d, own);
            if (!Arrays.equals(car.stored(d), own)) return;
        }
        car.keep(d, null);
    }

    /** the tone was changed in the car's Sound settings since Car Sound last set it: the controls that moved are the new base, less the steps Car Sound adds now */
    public boolean changed(int[] cur, int[] steps, int max) {
        if (sent == null || cur == null || Arrays.equals(cur, sent)) return false;
        base = without(cur, steps, max);
        car.keep(driver, base);
        sent = cur.clone();
        return true;
    }

    /** the owner's tone when the car has this one: the controls that aren't as sent, less the steps */
    private int[] without(int[] tone, int[] steps, int max) {
        int[] own = base.clone();
        for (int i = 0; i < own.length; i++) if (tone[i] != sent[i]) own[i] = Math.max(0, Math.min(max, tone[i] - steps[i]));
        return own;
    }

    /** the owner's tone: kept from before, or the one the car has now, kept before Car Sound changes it; null when neither can be read, or it can't be kept */
    public int[] own(int[] cur) {
        if (base == null) base = car.kept(driver);
        if (base == null && cur != null) {
            car.keep(driver, cur);
            if (Arrays.equals(car.kept(driver), cur)) base = cur.clone();
        }
        return base;
    }

    /** the owner's tone to put back, or null: Car Sound hasn't changed it */
    public int[] back() {
        return base != null ? base : car.kept(driver);
    }

    /** the car has the owner's tone again */
    public void done() {
        car.keep(driver, null);
        base = null;
        sent = null;
    }
}
