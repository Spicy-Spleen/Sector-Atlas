# Sector Atlas
![Sector Atlas](pictures/banner.jpg)

Live GPS and save inspector for Starsector. A free Windows program with two sides:
- **Navigator** sits on your second monitor and follows your game by itself.
- **Full map** reads your save and shows the whole sector: the best systems to live in, lost ships, ruins, big finds, and how good your map is. It is full spoilers, so it is up to you.

![Your game on one monitor, Sector Atlas on the other](pictures/two_monitors.jpg)

[![Watch the video](https://img.youtube.com/vi/tm1NqBkCY-A/hqdefault.jpg)](https://youtu.be/tm1NqBkCY-A)

[Watch the video (51 seconds)](https://youtu.be/tm1NqBkCY-A)

## Download
Get it from the [Releases page](https://github.com/Spicy-Spleen/Sector-Atlas/releases). Pick the zip that matches your game:
- `Sector-Atlas-1.0.0-for-Starsector-0.98.5a.zip`
- `Sector-Atlas-1.0.0-for-Starsector-0.98a.zip`

Also on [Nexus Mods](https://www.nexusmods.com/starsector/mods/180). Questions and bug reports: [forum topic](https://fractalsoftworks.com/forum/index.php?topic=37057.0).

1. Unzip the `Sector Atlas` folder into your Starsector `mods` folder.
2. Turn on Sector Atlas in the launcher and load your game.
3. Open the Sector Atlas folder in your mods folder and run `Sector Atlas.exe`.

**The app does not start by itself. You have to run `Sector Atlas.exe`.**

It needs Windows, and Microsoft Edge or Google Chrome, which it uses to draw its window. Windows may warn you the first time, because the program is new and not signed.

## FAQ
**Do I have to start it myself?**
Yes. Turning on the mod does not open the app. Go to your Starsector folder, open mods, then Sector Atlas, and run Sector Atlas.exe.

**Does the mod have to be on too?**
Yes, for the live navigator. The mod tells the app what is happening in your game. The Full map only needs your save.

**Can I move the exe somewhere else?**
Better not. It finds your game and the voice lines from where it sits. Make a shortcut instead: right-click Sector Atlas.exe, choose Send to, then Desktop.

**Do I start the game or the app first?**
Either one. It connects once a save is loaded.

**Why does Windows or my antivirus warn me?**
It is a new program and it is not signed. The full source code is on GitHub, so you can check it or build it yourself.

## Good to know
- It never changes your saves, your game or your other mods.
- It does not use the internet.
- Add it to a running game, or remove it, at any time.
- No other mod is required. With [Warden Protocol](https://github.com/Spicy-Spleen/Warden-Protocol), one of its AI cores can be your talking navigator.

| ![A strong fleet is after you](pictures/danger.jpg) | ![What a derelict ship is worth](pictures/derelict.jpg) |
|:---:|:---:|
| A strong fleet is after you | What a derelict ship is worth |

| ![The best home systems in your sector](pictures/full_map.jpg) | ![How good your map is](pictures/map_rating.jpg) |
|:---:|:---:|
| The best home systems in your sector | How good your map is |

## Source code
Everything is in the `source` folder. The program is written in Go with no outside libraries:

`GOOS=windows GOARCH=amd64 go build -ldflags "-H windowsgui -s -w" -o "Sector Atlas.exe" .`

`source/link` is the helper mod in Java. It tells the program what is happening in your game. Its source is also in each zip.

## Permissions
- Code: free to use in your own project, with credit.
- Voices: please ask first.
- Fonts: Exo 2 and Orbitron, SIL Open Font License.

Idea and design by Spicy Spleen. Most of the code was written with Claude, an AI. The voices and the alarm sound were made with ElevenLabs.

A free fan project. Not made or endorsed by Fractal Softworks. The game's own pictures and sounds are read from your copy and are not in the download.
