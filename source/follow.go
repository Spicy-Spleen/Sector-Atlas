package main

import (
	"bytes"
	"fmt"
	"os"
	"path/filepath"
	"regexp"
	"strconv"
	"time"
)

// Loading a save writes nothing to disk, so the newest file is not always the game being played.
// The helper mod says who is playing and what the date is; this finds the save that belongs to it.

const gameDay = 86400000 // the game's clock counts milliseconds

type liveID struct {
	pid   string
	clock int64
	load  bool // the player just loaded a game, or started one
}

// note takes the latest word from the game and spots a load: another playthrough, or a date that jumped
func (l *liveID) note(pid string, clock int64) {
	if pid == "" {
		return
	}
	if pid != l.pid || clock < l.clock-gameDay/24 || clock > l.clock+5*gameDay {
		l.load = true
	}
	l.pid, l.clock = pid, clock
}

type owner struct {
	mod time.Time
	has map[string]bool
}

var stampRE = regexp.MustCompile(`<timestamp>(-?\d+)</timestamp>`)

// savedClock is the date in the game when the slot was saved
func savedClock(v saveInfo) (int64, bool) {
	b, err := readShared(filepath.Join(filepath.Dir(v.path), "descriptor.xml"))
	if err != nil {
		return 0, false
	}
	m := stampRE.FindSubmatch(b)
	if m == nil {
		return 0, false
	}
	n, err := strconv.ParseInt(string(m[1]), 10, 64)
	return n, err == nil
}

// slotFor finds the save slot a running game came from. Of several slots of one playthrough it is the last one
// saved before the date the game shows now.
func slotFor(all []saveInfo, pid string, clock int64, known map[string]owner) (saveInfo, bool) {
	var best, any saveInfo
	var bestT int64
	for _, v := range all {
		k, ok := known[v.path]
		if !ok || !k.mod.Equal(v.mod) {
			k = owner{v.mod, map[string]bool{}}
			known[v.path] = k
		}
		has, asked := k.has[pid]
		if !asked {
			b, err := readSave(v.path)
			if err != nil {
				continue
			}
			has = bytes.Contains(b, []byte(`"`+pid+`"`))
			k.has[pid] = has
		}
		if !has {
			continue
		}
		if any.path == "" {
			any = v
		}
		if t, ok := savedClock(v); ok && t <= clock+gameDay/24 && (best.path == "" || t > bestT) {
			best, bestT = v, t
		}
	}
	if best.path == "" {
		best = any
	}
	if os.Getenv("ATLAS_NOWINDOW") != "" {
		fmt.Fprintln(os.Stderr, "follow", pid, best.Dir)
	}
	return best, best.path != ""
}
