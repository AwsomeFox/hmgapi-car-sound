# Changelog

## 1.0.1

- **Your own tone is kept per driver profile.** The car saves Bass, Mid and Treble for the driver
  profile in use, whoever sets them, so 1.0.0's boosts were saved too, and it took a driver change
  for a change in the Sound settings: after a switch and back, turning Car Sound off could leave
  one driver with too little bass and the other with Car Sound's boost. Now Car Sound waits about
  5 seconds after a driver change (and after its own start) for the car to load that driver's
  settings, keeps each driver's own tone, and puts the last driver's back in what the car saved
  for them (or, if it can't, when they are back). The same goes for the car's speed compensation
  and the volume's speed steps.
- One tone control changed in the Sound settings no longer changes your own value of the others,
  and a change made in the last second before Car Sound stops is kept.
- After a power cut, a volume the car or you set since is taken as it is: the speed steps from
  before aren't taken off it.
- On a car with one volume for all its media sources, another source at speed no longer gets the
  speed steps a second time (each new source made the car louder, and it stayed louder).
- The speed steps also come off the volume of a source that isn't playing (music during a call or
  a voice, the radio during Android Auto): when you slow down, and when Car Sound is turned off or
  removed. They stayed there until that source played again. A volume turned in the last second
  before Car Sound stops no longer keeps its steps.
- If the car can't say which driver it has any more, Car Sound leaves its settings alone until it
  can. A car without driver profiles works as before.
- Car Sound's record of your own settings is written whole and onto the disk before the first
  tone boost, so a power cut can't leave it empty; without room for it there is no tone boost.
  1.0.0's record goes to the driver whose saved tone or volume has its boost, where that shows.
- After a restart, a boost the car still has isn't written again.
- A tone 1.0.0 already mixed up can't be told from your own: check Bass, Mid and Treble in the
  Sound settings once for each driver, with Car Sound off.
- Tested off the car only, against a model of the car's audio service.

## 1.0.0

From a first full drive with 0.5.0: the volume barely rose with speed, the equalizer and the bass
lifts fought each other, and the level dropped when the equalizer came in after the music started.
The cause is Android 4.4's equalizer, which turns its whole output down by its largest boost.

- **All Android audio, from the start:** the effects are on Android's output mix now, attached
  when the engine starts, so nothing changes when music begins, and everything Android plays is
  tuned. "Phone audio only" (Car page) keeps the old way. If Android holds the mix's effects off
  (another app's effect on an audio session, or one whose app was killed), Car Sound tunes phone
  audio per session until the head unit restarts, and says so.
- **The car's amplifier makes the boosts** (Car page; the default on the Bose system): the
  equalizer's shape is split into the car's own Bass/Mid/Treble steps plus cuts in Android's
  equalizer (which never turn the music down), the speed and loudness lifts are steps on top,
  and the **speed volume is the car's own volume**, like the knob, on every source. Your knob
  setting stays the base: move it and Car Sound follows. Your own Bass/Mid/Treble come back
  when Car Sound is off.
- **Presets retuned** for it: boosts of +7 dB at most and a deeper low-mid cut (less mud), so
  the amplifier keeps room for the speed and loudness lifts.
- **Speed presets as real dB,** the volume rising faster the faster you go: High is +9.5 dB at
  80 mph, Max +13.5 dB (the range is now +15 dB). Bass follows at a third to a half of it.
- **Loudness page simplified:** Off, Low, Medium or High, and the volume where the lift ends.
  The lift follows the volume as it is, speed steps included.
- The Speed and Car pages fit under the car's status bar.
- The engine stops through its stop file instead of being killed, and releases effects an
  earlier engine left on an audio session.
- After updating from 0.5.0, restart the head unit once: the old engine is killed by the
  update, which leaves Android's output mix effects suspended until then.

## 0.5.0

- **Clip guard:** a meter at the end of Car Sound's chain watches the peak it sends on; while it
  reaches full scale (clipping), the speed volume backs off 1 dB a second, up to 6 dB, and comes
  back once it's clear. The Car page shows the peak and the seconds clipped in the last minute.
- **Speed presets:** Low, Medium (the new default), High and Max, or your own curves.
- **Loudness** (new page): bass and treble lifted when the volume is low, as ears lose them,
  from the car's volume for the source playing. Off by default.
- **The car's amplifier:** the speed and loudness lifts can be made with the car's own Bass and
  Treble, in steps on top of your setting, instead of Android's equalizer. The amplifier comes
  after Android and has its own headroom; the lifts then reach every source. Profiles by
  amplifier type (head unit, Mobis, Harman, Bose) aren't measured yet: see docs/AMPLIFIER.md.
- **Car page** (was Bose): the car's own Bass, Mid and Treble as set or flat while Car Sound is
  on (put back when it's off); the car's speed compensation (Bose DSC, or Speed Dependent
  Volume on other amplifiers, shown only when the car has it); the clip guard.
- **Save car report** (left rail): a text file for a GitHub issue, on a USB stick if one is in,
  without serial numbers, the VIN, Bluetooth names or song details.
- HMG-API 1.1.0-rc.8: Android's audio effects load again (rc.8 starts services in a way that
  drops the library path).
- For testing over adb: `sim.sh` (a simulated speed while parked) and `amp.sh` (amplifier sweeps,
  test profiles, car reports).

## 0.1.1

- Cars without the Bose system: the Bose page is hidden, and Car Sound never touches the Bose
  speed compensation setting. The engine asks the car whether it has Bose DSC the same way the
  car's own Sound settings do.
- Head units whose equalizer has other bands than Android's usual five: the five settings are
  spread over the bands it has, by frequency, within the levels it takes.
- The status says when the car's audio can't be tuned (Android's audio effects fail) and when
  HMG-API has no speed for the car.
- Finds Android Auto and CarPlay audio from a sub-process of either app too.

## 0.1.0

First public release.

- A 5-band equalizer (60 Hz to 14 kHz, ±12 dB) and bass boost on Android Auto and CarPlay audio,
  with eight presets tuned for the 2024 Ioniq 5 Limited's Bose system: Recommended, Deep bass,
  Harman car, Highway, Clear, Low volume, Voices and Flat.
- Speed tuning: volume, bass and treble each follow their own curve, set by dragging five points
  (20, 35, 50, 65 and 80 mph). The car's speed comes from HMG-API (`vehicle.read: speed`).
- Bose Dynamic Speed Compensation: leave it as set in the car, off while Car Sound runs, or on.
  "As set in the car" puts back what you had, across restarts.
- A Car Sound tile in the app menu (it shows after the head unit restarts).
- Radio and Bluetooth audio are left as they are; turned off or removed, the sound is as before.
- Needs HMG-API 1.1.0 (its release candidates work).
