package main

// Reads names and descriptions from the player's own game and mod files.

import (
	"encoding/csv"
	"encoding/json"
	"maps"
	"os"
	"path/filepath"
	"regexp"
	"slices"
	"sort"
	"strconv"
	"strings"
)

type hull struct {
	Name, Designation, Maker string
	Points, Value, Fuel      float64
	Pic, Size                string
	Drone                    bool // no crew: needs the Automated Ships skill
}

type gameData struct {
	Conds, CondText, Items, Goods, EntText map[string]string
	Weapons, Hullmods                      map[string]string
	Cores                                  map[string]bool
	Hulls                                  map[string]hull
	HullIDs                                []string
	Shops                                  map[string]string          // special markets
	Rare                                   map[string]bool            // items worth a trip, not consumables and trinkets
	Pack                                   map[string]string          // blueprint package: the tag of what is in it
	Tagged                                 map[string]map[string]bool // tag: hulls, weapons and wings that carry it
	skins                                  []skin
	stats, coreStats                       map[string]stat
	rawSkins, coreSkins                    []string
	Arms                                   map[string]arm
	Cuts                                   map[string][3]float64
	guns, coreGuns                         map[string]gun
	coreMods                               map[string]string
	systems                                map[string]string // what the autopilot is told a ship system is for
	Rates                                  map[string][]rating
	EntPic                                 map[string]string // what a station or megastructure looks like
	TascType                               map[string]string
	ModIDs                                 map[string]bool
	Looks                                  map[string]*look
	Dirs                                   []string
	ModNames                               map[string]string
}

// look is how the game draws one type of planet or star
type look struct {
	Name string `json:"name,omitempty"`
	Tex  string `json:"tex,omitempty"`
	Tint []int  `json:"tint,omitempty"`
	Icon []int  `json:"icon,omitempty"`
	Air  []int  `json:"air,omitempty"`
	Star bool   `json:"star,omitempty"`
	Hole bool   `json:"hole,omitempty"`
	Cl   string `json:"cl,omitempty"` // its clouds, and their color with how thick they are
	Cc   []int  `json:"cc,omitempty"`
	Neb  bool   `json:"neb,omitempty"`
}

var reComment = regexp.MustCompile(`#[^\n]*`)
var reBlock = regexp.MustCompile(`"([\w-]+)"\s*:\s*\{([^{}]*)\}`)

func (g *gameData) planets(path string) {
	b, err := os.ReadFile(path)
	if err != nil {
		return
	}
	for _, m := range reBlock.FindAllSubmatch(reComment.ReplaceAll(b, nil), -1) {
		body := string(m[2])
		col := func(k string) (o []int) {
			q := regexp.MustCompile(`"` + k + `"\s*:\s*\[\s*(\d+)\s*,\s*(\d+)\s*,\s*(\d+)`).FindStringSubmatch(body)
			for i := 1; i < len(q); i++ {
				n, _ := strconv.Atoi(q[i])
				o = append(o, n)
			}
			return
		}
		yes := func(k string) bool { return regexp.MustCompile(`"` + k + `"\s*:\s*true`).MatchString(body) }
		l := &look{Tint: col("planetColor"), Icon: col("iconColor"), Air: col("atmosphereColor"), Star: yes("isStar"), Hole: yes("isBlackHole"), Neb: yes("isNebulaCenter")}
		if q := regexp.MustCompile(`"name"\s*:\s*"([^"]*)"`).FindStringSubmatch(body); q != nil {
			l.Name = q[1]
		}
		if q := regexp.MustCompile(`"texture"\s*:\s*"([^"]*)"`).FindStringSubmatch(body); q != nil {
			l.Tex = q[1]
		}
		if q := regexp.MustCompile(`"cloudTexture"\s*:\s*"([^"]+)"`).FindStringSubmatch(body); q != nil {
			l.Cl, l.Cc = q[1], col("cloudColor")
			if q := regexp.MustCompile(`"cloudColor"\s*:\s*\[\s*\d+\s*,\s*\d+\s*,\s*\d+\s*,\s*(\d+)`).FindStringSubmatch(body); q != nil {
				a, _ := strconv.Atoi(q[1])
				l.Cc = append(l.Cc, a)
			}
		}
		g.Looks[string(m[1])] = l
	}
}

func readCSV(path string) (rows []map[string]string) {
	b, err := os.ReadFile(path)
	if err != nil {
		return
	}
	r := csv.NewReader(strings.NewReader(strings.TrimPrefix(string(b), "\ufeff")))
	r.LazyQuotes = true
	r.FieldsPerRecord = -1
	head, err := r.Read()
	if err != nil {
		return
	}
	for i := range head {
		head[i] = strings.TrimSpace(head[i])
	}
	for {
		rec, err := r.Read()
		if err != nil {
			if _, ok := err.(*csv.ParseError); ok {
				continue
			}
			return
		}
		if len(rec) > 0 && strings.HasPrefix(strings.TrimSpace(rec[0]), "#") {
			continue // the game skips lines a modder switched off this way
		}
		m := map[string]string{}
		for i, h := range head {
			if i < len(rec) && h != "" {
				m[h] = strings.TrimSpace(rec[i])
			}
		}
		rows = append(rows, m)
	}
}

var reID = regexp.MustCompile(`"id"\s*:\s*"([^"]+)"`)
var reName = regexp.MustCompile(`"name"\s*:\s*"([^"]+)"`)
var tooltipJunk = regexp.MustCompile(`\s+`)

func clean(s string) string {
	return strings.TrimSpace(tooltipJunk.ReplaceAllString(strings.ReplaceAll(s, "%%", "%"), " "))
}

func num(s string) float64 { f, _ := strconv.ParseFloat(strings.TrimSpace(s), 64); return f }

func loadGame(root string) *gameData {
	g := &gameData{Arms: map[string]arm{}, guns: map[string]gun{}, systems: map[string]string{}, stats: map[string]stat{}, EntPic: map[string]string{}, Shops: map[string]string{}, Rare: map[string]bool{}, Pack: map[string]string{}, Tagged: map[string]map[string]bool{}, Looks: map[string]*look{}, Weapons: map[string]string{}, Hullmods: map[string]string{}, Cores: map[string]bool{}, Conds: map[string]string{}, CondText: map[string]string{}, Items: map[string]string{}, Goods: map[string]string{},
		EntText: map[string]string{}, Hulls: map[string]hull{}, TascType: map[string]string{}, ModIDs: map[string]bool{}, ModNames: map[string]string{}}
	dirs := []string{filepath.Join(root, "starsector-core")}
	enabled := map[string]bool{}
	if b, err := os.ReadFile(filepath.Join(root, "mods", "enabled_mods.json")); err == nil {
		var e struct {
			EnabledMods []string `json:"enabledMods"`
		}
		if json.Unmarshal(b, &e) == nil {
			for _, id := range e.EnabledMods {
				enabled[id] = true
			}
		}
	}
	ents, _ := os.ReadDir(filepath.Join(root, "mods"))
	for _, d := range ents {
		p := filepath.Join(root, "mods", d.Name())
		b, err := os.ReadFile(filepath.Join(p, "mod_info.json"))
		if err != nil {
			continue
		}
		m := reID.FindSubmatch(b)
		if m == nil || !enabled[string(m[1])] {
			continue
		}
		id := string(m[1])
		g.ModIDs[id] = true
		if nm := reName.FindSubmatch(b); nm != nil {
			g.ModNames[id] = string(nm[1])
		}
		dirs = append(dirs, p)
	}
	g.Dirs = dirs
	var coreArms map[string]arm
	for i, d := range dirs {
		if i == 1 { // the base game comes first, and is the yardstick
			g.coreStats, g.coreSkins, g.coreGuns, g.coreMods = maps.Clone(g.stats), slices.Clone(g.rawSkins), maps.Clone(g.guns), maps.Clone(g.Hullmods)
			coreArms = maps.Clone(g.Arms)
		}
		g.planets(filepath.Join(d, "data", "config", "planets.json"))
		g.entities(filepath.Join(d, "data", "config", "custom_entities.json"))
		for _, r := range readCSV(filepath.Join(d, "data", "campaign", "market_conditions.csv")) {
			if r["id"] != "" && r["name"] != "" {
				g.Conds[r["id"]] = r["name"]
				if r["desc"] != "" {
					g.CondText[r["id"]] = clean(strings.NewReplacer("$marketName", "This planet", "$market", "This planet").Replace(r["desc"]))
				}
			}
		}
		for _, r := range readCSV(filepath.Join(d, "data", "campaign", "special_items.csv")) {
			if r["id"] != "" && r["name"] != "" {
				g.Items[r["id"]] = r["name"]
				g.Rare[r["id"]] = rareItem.MatchString(r["plugin"])
				if strings.Contains(r["plugin"], "MultiBlueprint") {
					g.Pack[r["id"]] = strings.TrimSpace(r["plugin params"])
				}
			}
		}
		for _, r := range readCSV(filepath.Join(d, "data", "campaign", "commodities.csv")) {
			if r["id"] != "" && r["name"] != "" {
				g.Goods[r["id"]] = r["name"]
				if strings.Contains(r["tags"], "ai_core") {
					g.Cores[r["id"]] = true
				}
			}
		}
		for _, r := range readCSV(filepath.Join(d, "data", "hulls", "ship_data.csv")) {
			if r["id"] != "" && r["name"] != "" {
				g.Hulls[r["id"]] = hull{r["name"], r["designation"], r["tech/manufacturer"], num(r["fleet pts"]), num(r["base value"]), num(r["fuel/ly"]), g.Hulls[r["id"]].Pic, g.Hulls[r["id"]].Size, g.Hulls[r["id"]].Drone}
				g.tags(r["id"], r["tags"])
				g.statRow(r)
			} else if r["id"] != "" && r["designation"] != "" {
				g.statRow(r) // no name: only rated
			}
		}
		for _, r := range readCSV(filepath.Join(d, "data", "weapons", "weapon_data.csv")) {
			if r["id"] != "" && r["name"] != "" {
				g.Weapons[r["id"]] = r["name"]
				g.gunRow(r)
				g.tags(r["id"], r["tags"])
			}
		}
		for _, r := range readCSV(filepath.Join(d, "data", "hulls", "wing_data.csv")) {
			g.tags(r["id"], r["tags"])
		}
		for _, r := range readCSV(filepath.Join(d, "data", "campaign", "submarkets.csv")) {
			if r["id"] != "" && r["name"] != "" {
				g.Shops[r["id"]] = strings.Join(strings.Fields(r["name"]), " ")
			}
		}
		g.hullFiles(filepath.Join(d, "data", "hulls"))
		g.gunFiles(filepath.Join(d, "data", "weapons"))
		for _, r := range readCSV(filepath.Join(d, "data", "weapons", "weapon_data.csv")) {
			if r["id"] != "" && r["name"] != "" {
				g.armRow(r)
			}
		}
		g.systemFiles(filepath.Join(d, "data", "shipsystems"))
		for _, r := range readCSV(filepath.Join(d, "data", "hullmods", "hull_mods.csv")) {
			if r["id"] != "" && r["name"] != "" {
				g.Hullmods[r["id"]] = r["name"]
			}
		}
		for _, r := range readCSV(filepath.Join(d, "data", "strings", "descriptions.csv")) {
			if r["type"] == "CUSTOM" && r["text1"] != "" {
				g.EntText[r["id"]] = clean(r["text1"])
			}
		}
		for _, r := range readCSV(filepath.Join(d, "data", "campaign", "terraforming", "planet_type_mapping.csv")) {
			g.TascType[r["planet_type_id"]] = r["tasc_planet_type"]
		}
	}
	g.applySkins()
	if g.coreStats == nil {
		g.coreStats, g.coreSkins, g.coreGuns, g.coreMods = g.stats, g.rawSkins, g.guns, g.Hullmods
	}
	if coreArms == nil {
		coreArms = g.Arms
	}
	g.judgeArms(coreArms)
	g.Rates = g.rates()
	g.stats, g.coreStats, g.rawSkins, g.coreSkins, g.guns, g.coreGuns = nil, nil, nil, nil, nil, nil
	for id := range g.Hulls {
		g.HullIDs = append(g.HullIDs, id)
	}
	sort.Slice(g.HullIDs, func(i, j int) bool { return len(g.HullIDs[i]) > len(g.HullIDs[j]) })
	return g
}

// hullOf turns a variant id such as legion_xiv_Elite into its hull.
func (g *gameData) hullOf(id string) (string, hull, bool) {
	id = strings.TrimSuffix(id, "_Hull")
	for _, s := range []string{id, strings.TrimSuffix(id, "_default_D")} {
		if h, ok := g.Hulls[s]; ok {
			return s, h, true
		}
	}
	for _, h := range g.HullIDs {
		if strings.HasPrefix(id, h+"_") {
			return h, g.Hulls[h], true
		}
	}
	return id, hull{}, false
}
