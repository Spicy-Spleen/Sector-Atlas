package main

import (
	"bytes"
	"io/fs"
	"os"
	"path/filepath"
	"regexp"
	"strings"
)

// The pictures and sizes of ships, from the game's own .ship and .skin files.

type skin struct{ id, base, name, pic string }

// colony items, blueprints and hullmods are worth a trip; everything else a shop calls an item is not
var rareItem = regexp.MustCompile(`GenericSpecialItem|Blueprint|ModSpec|IndustryBP`)

var (
	reHull  = regexp.MustCompile(`(?m)"?hullId"?\s*:\s*"([^"]+)"`)
	reSkin  = regexp.MustCompile(`"?skinHullId"?\s*:\s*"([^"]+)"`)
	reBase  = regexp.MustCompile(`"?baseHullId"?\s*:\s*"([^"]+)"`)
	reHName = regexp.MustCompile(`"?hullName"?\s*:\s*"([^"]+)"`)
	reHPic  = regexp.MustCompile(`"?spriteName"?\s*:\s*"([^"]+)"`)
	reHSize = regexp.MustCompile(`"?hullSize"?\s*:\s*"([^"]+)"`)
)

func sub1(re *regexp.Regexp, b []byte) string {
	if m := re.FindSubmatch(b); m != nil {
		return string(m[1])
	}
	return ""
}

func (g *gameData) tags(id, list string) {
	for _, t := range strings.Split(list, ",") {
		if t = strings.TrimSpace(t); t != "" && id != "" {
			if g.Tagged[t] == nil {
				g.Tagged[t] = map[string]bool{}
			}
			g.Tagged[t][id] = true
		}
	}
}

func (g *gameData) hullFiles(dir string) {
	filepath.WalkDir(dir, func(p string, d fs.DirEntry, err error) error {
		if err != nil || d.IsDir() {
			return nil
		}
		switch strings.ToLower(filepath.Ext(p)) {
		case ".ship":
			b, err := os.ReadFile(p)
			if err != nil {
				return nil
			}
			id := sub1(reHull, b)
			if id == "" {
				return nil
			}
			h := g.Hulls[id]
			h.Name = first(h.Name, sub1(reHName, b), pretty(id))
			h.Pic, h.Size = strings.ReplaceAll(sub1(reHPic, b), "\\", "/"), sub1(reHSize, b)
			h.Drone = bytes.Contains(b, []byte(`"automated"`))
			g.Hulls[id] = h
			g.statShip(id, h.Pic, h.Size, b)
		case ".skin":
			b, err := os.ReadFile(p)
			if err != nil {
				return nil
			}
			if id := sub1(reSkin, b); id != "" {
				g.rawSkins = append(g.rawSkins, string(reComment.ReplaceAll(b, nil)))
				g.skins = append(g.skins, skin{id, sub1(reBase, b), sub1(reHName, b), strings.ReplaceAll(sub1(reHPic, b), "\\", "/")})
			}
		}
		return nil
	})
}

// a skin is another ship in a new coat: it takes everything it does not name itself from the ship under it
func (g *gameData) applySkins() {
	for _, s := range g.skins {
		b, ok := g.Hulls[s.base]
		if !ok {
			continue
		}
		b.Name, b.Pic = first(s.name, b.Name), first(s.pic, b.Pic)
		g.Hulls[s.id] = b
	}
	g.skins = nil
}

var reKey = regexp.MustCompile(`"?([\w-]+)"?\s*:\s*$`)
var reSprite = regexp.MustCompile(`"sprite"\s*:\s*"([^"]+)"`)

// entities remembers the picture of every kind of station. The file is not quite JSON, so it only follows the brackets.
func (g *gameData) entities(path string) {
	b, err := os.ReadFile(path)
	if err != nil {
		return
	}
	b = reComment.ReplaceAll(b, nil)
	depth, from, start, key := 0, 0, 0, ""
	quoted := false
	for i, x := range b {
		switch {
		case x == '"':
			quoted = !quoted
		case quoted:
		case x == '{':
			if depth++; depth == 1 {
				from = i + 1
			} else if depth == 2 {
				key, start = sub1(reKey, b[from:i]), i
			}
		case x == '}':
			if depth--; depth == 1 {
				if p := sub1(reSprite, b[start:i]); p != "" && key != "" {
					g.EntPic[key] = p
				}
				from = i + 1
			}
		}
	}
}
