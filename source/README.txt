Sector Atlas source (Go, no outside libraries)
Build: GOOS=windows GOARCH=amd64 go build -ldflags "-H windowsgui -s -w" -o "Sector Atlas.exe" .
guide.json  the notes for each kind of place. A copy next to the program adds to or overrides the built-in ones.
ui.src.html the window (ui.html is the same page with the Exo 2 font built in; font licence: SIL OFL, see FONT-LICENSE.txt)
extract.go  finds things in the save. xml.go reads the save. mods.go reads names from the installed mods.
The program only ever reads save files.
nav.js      the Navigator screen. Run "python3 build.py <Exo 2 latin woff2>" to rebuild ui.html after changing it or ui.src.html.
link/       source of the helper mod, Sector Atlas Link. It writes saves/common/sector_atlas_live.data once a second.
look.js     draws stars, planets and jump points using pictures from the player's own game folder (never shipped with the program).
planet.js   the rotating close-up in Navigator. orbitron.woff2 is the heading font (SIL OFL).
dock.js     the docked screen: the place's own picture, who runs it, and the bar.
Trade.java (in link/) compares prices the way the game's own tooltip does, a little per frame.
voice.js    the navigator: whose face shows, and the few moments a line plays. Recordings go in a voices folder beside the program (claude_nav_seat.mp3 and so on).
