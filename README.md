[![Build](https://github.com/Eugeniusz-Gienek/Autko/actions/workflows/build.yml/badge.svg)](https://github.com/Eugeniusz-Gienek/Autko/actions/workflows/build.yml)

# Autko

<img src="fastlane/metadata/android/en-US/images/icon.png" width="96" align="right" alt="icon">

Tells you in plain words how your car is doing.

[<img src=".github/badges/apk.png" alt="Download the APK" height="48" align="middle">](https://github.com/Eugeniusz-Gienek/Autko/releases/latest)
[<img src=".github/badges/obtainium.png" alt="Get it on Obtainium" height="48" align="middle">](https://apps.obtainium.imranr.dev/redirect?r=obtainium://app/%7B%22id%22%3A%22io.github.eugeniusz_gienek.autko%22%2C%22url%22%3A%22https%3A%2F%2Fgithub.com%2FEugeniusz-Gienek%2FAutko%22%2C%22author%22%3A%22Eugeniusz-Gienek%22%2C%22name%22%3A%22Autko%22%2C%22additionalSettings%22%3A%22%7B%5C%22includePrereleases%5C%22%3Afalse%7D%22%7D)
[<img src="https://f-droid.org/badge/get-it-on.png" alt="Get it on F-Droid" height="72" align="middle">](https://eugeniusz-gienek.github.io/Autko/fdroid/repo?fingerprint=49F12647FB6FECCB34DE74EB2FBA9667A89D6012E67963707D134ABEDCC123D9)

The first button opens the newest release, tap the file ending in `.apk` there. It's for Android 8 or newer. With Obtainium or F-Droid you also get the updates. [More about that](#download)

There are plenty of apps that read a car's computer, and pretty much all of them are made for people who already know
what a long-term fuel trim is. This one is for everybody else. You plug a small Bluetooth adapter into the car, open
Autko, and it does the rest: finds the adapter, connects, looks at the car and says one of four things. Everything looks
good. A small thing, no rush. Have it checked soon. Don't drive on.

"Autko" is Polish for a little car.

No ads, no account, no tracking. It doesn't even have the internet permission.

<p>
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1.png" width="160" alt="Everything looks good">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/2.png" width="160" alt="The engine misfires, have it checked soon">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/3.png" width="160" alt="What a misfire is and what to do about it">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/4.png" width="160" alt="Starting test: it's not the battery">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/5.png" width="160" alt="The report for the mechanic">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/6.png" width="160" alt="Where the adapter goes in a Mitsubishi Space Star, with arrows">
</p>

## What it does

- **One answer first**, with a color, a sign and a face, and what to do now. The details are one tap away
- **Keeps looking.** As long as the adapter is connected the answer changes by itself, and it says when it looked the last time. If the
  alternator gives up on the way or a new fault appears, you get a notification
- **Explains the fault codes**: what it is, how bad it is, what to do about it. All 9533 generic codes are sorted into a few
  dozen troubles that an owner can do something with
- **Tells if it's the battery.** The starting test watches the voltage while you start the engine. If it needed five tries and
  the battery is fine, it says so, and you don't buy a new battery for nothing. It judges the time while the starter turns, not the
  very first moment, which pulls down every battery. The whole curve is in the report
- **Goes along for the ride.** Leave the adapter in, and Autko notices by itself when you start the engine, tests the battery while the
  starter turns, and remembers how the car is doing. If something gets worse from drive to drive, it tells you before the engine light does.
  With graphs for experts, and every drive as a table for a spreadsheet
- **Two cars, two adapters?** It learns which one belongs to which car, and asks if both are in reach
- **A report for the mechanic**: codes with their official names, what the engine was doing when it happened, all values,
  the car's own tests. Hold it under their nose or send it. It can be in another language than the rest of Autko, for when the
  mechanic doesn't speak yours
- **Shows where the adapter goes**: a picture of the cabin with arrows. Choose the brand, the model and the year, or "I don't know"
  at any step. There's a button for the phone's light, and one for photos of your car on the web
- **Roadside help** if the car can't go on: your insurance's assistance number, tow trucks nearby in your map app, and a message
  to somebody you trust, with your place if you want that
- **Goes on by itself.** Ignition still off, Bluetooth off, adapter not plugged in or not even bought yet: it says what to do, waits and continues.
  There's nothing to configure
- **Earlier checks** stay on the phone with everything that was in them, so you see when a battery gets weaker from month to
  month, and the mechanic can have the report without the adapter
- **One adapter, several cars**: they are told apart by their vehicle number (VIN). Each has its own history, and a name if you like
- **Measures right even if the adapter doesn't.** Many show up to a volt too little, which makes every healthy battery an empty
  one. Autko compares it with what the car's own computer measures. With a multimeter you can also set it by hand. Until one of
  them has confirmed it, there's a "≈" in front of the number, and Autko says "probably" instead of raising an alarm
- Reminds you to take the adapter out. Many fall asleep after a while, but those that don't live off the battery day and night
- For experts: graphs over time, live values, a recording of everything the car can tell, and the connection log
- A few pretend cars with different problems, to try it without a car

## It only reads

Autko never changes or deletes anything in the car, and that includes the fault codes. It's not a missing setting, the part
that talks to the adapter lets nothing but reading requests through ([Elm.java](app/src/main/java/io/github/eugeniusz_gienek/autko/car/Elm.java)),
and there's a test for it.

## What it can't do

It knows what the car's computers know, and through the standard socket that's mostly the engine and what comes out of
the exhaust. Worn brakes, bald tyres, a strange noise: no computer notices those. Airbag and ABS troubles often need the
maker's own protocol, so Autko may not see them. If the car feels wrong, go to a garage, whatever an app says.

## Which adapter

Anything that understands ELM327 commands:

- **Bluetooth LE** (4.0 and newer), like the Vgate iCar Pro: nothing to pair, no PIN. That's the comfortable way
- **Classic Bluetooth**, the older ones: pair it once in the phone's settings, the PIN is mostly 1234 or 0000

Very cheap copies may work or may not. If yours is connected and Autko still doesn't get along with it, "For experts" →
"Send the connection log" helps a lot in an [issue](https://github.com/Eugeniusz-Gienek/Autko/issues). There's no vehicle number in the log. It
holds the last eight times, so you can send it later from home.

The car has to speak OBD2: petrol cars in Europe from about 2001, diesels from about 2004, in the US everything from 1996.
Electric cars mostly don't say much there.

## Download

The buttons are [at the top](#autko). APKs are attached to the [releases](https://github.com/Eugeniusz-Gienek/Autko/releases), for Android 8 and newer.
[Obtainium](https://github.com/ImranR98/Obtainium) can follow them for you.

There's also an F-Droid repository with the same APKs, for F-Droid and the other apps that read F-Droid repos.
[Open it on your phone](https://eugeniusz-gienek.github.io/Autko/fdroid/repo?fingerprint=49F12647FB6FECCB34DE74EB2FBA9667A89D6012E67963707D134ABEDCC123D9), or add it in the app under
Settings → Repositories:

```
https://eugeniusz-gienek.github.io/Autko/fdroid/repo?fingerprint=49F12647FB6FECCB34DE74EB2FBA9667A89D6012E67963707D134ABEDCC123D9
```

It gets a new version a few minutes after the release is out.

## Where the socket is

The list is in [sockets.tsv](app/src/main/assets/sockets.tsv), with the source of every line. The basis is a list of the U.S.
Environmental Protection Agency, which is free but about American cars around the year 2000. I've looked up newer and European ones
one by one, so many are still missing. If yours is, or if it's somewhere else, tell me in an
[issue](https://github.com/Eugeniusz-Gienek/Autko/issues), or add a line to the file.

## Permissions - just these

- **Nearby devices** (Android 12 and newer): to find the adapter and to talk to it
- **Location**, only when you tap "Add where I am" on the roadside page. It looks once, puts it into the message, and that's it.
  On Android 11 and older it also asks at the start, because back then searching for Bluetooth devices counted as finding out where
  you are
- **Notifications**, only if you want the reminder to take the adapter out

## Working on it without a car

I don't have a car myself, so there are three ways to pretend:

- Inside the app: menu → "Try without a car"
- [tools/pretend-adapter](tools/pretend-adapter): turns a Raspberry Pi Pico W or an ESP32 into an adapter with a car behind it.
  Real Bluetooth, no soldering
- A recording of a real car (For experts → "Record this car") can be opened in place of one. The vehicle number isn't in it

If you have a car that Autko gets wrong, such a recording is the best thing you can send.

## Checking the APK

All APKs from here are signed with the same key. To check one with [AppVerifier](https://github.com/soupslurpr/AppVerifier), copy
this:

```
io.github.eugeniusz_gienek.autko
63:CA:23:91:A8:5F:27:16:50:2C:CC:BF:F5:46:C8:BE:7A:42:13:CE:A9:6A:97:58:73:84:3D:78:41:29:77:04
```

Or on a computer: `apksigner verify --print-certs autko-*.apk` should show the SHA-256 digest
`63ca2391a85f2716502cccbff546c8be7a4213cea96a975873843d7841297704`.

## Building

JDK 17 and the Android SDK, then `./gradlew assembleDebug`. The app uses nothing but Android itself, no libraries.

Every push gets tried on emulated phones, Android 8 and 16, and the newer one searches for an adapter over real (well,
emulated) Bluetooth.

The list of codes comes from [OBDex](https://github.com/foerbsnavi/OBDex) (CC0-1.0), sorted by [tools/make-codes.py](tools/make-codes.py).

## License

[GPL-3.0](LICENSE)
