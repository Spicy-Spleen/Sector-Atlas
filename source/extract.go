package main

import (
	"encoding/json"
	"fmt"
	"math"
	"regexp"
	"sort"
	"strconv"
	"strings"
	"time"
)

type rule struct {
	Entity, Mem, Tag, Hull, Cond, Cat, Title, Text, Warn string
	Risk, Omega, Worth                                   int
	Secret                                               bool
}

type place struct {
	Pic    string  `json:"pic,omitempty"`
	ID     string  `json:"id"`
	Sys    int     `json:"sys"`
	Cat    string  `json:"cat"`
	Title  string  `json:"title"`
	Text   string  `json:"text"`
	Warn   string  `json:"warn,omitempty"`
	Risk   int     `json:"risk"`
	Secret bool    `json:"secret,omitempty"`
	Omega  float64 `json:"omega,omitempty"`
	EID    string  `json:"eid,omitempty"`
	Worth  int     `json:"worth,omitempty"`
	rank   float64
	R      float64 `json:"r,omitempty"` // how good a lost ship is, for the map rating
}

// a rare trait and how much it helps a colony, from 1 to 5
type perk struct {
	name  string
	worth int
}

// what a system has going for it as a home, part by part, so the player can say what matters most
type homeParts struct {
	Live  float64 `json:"live"`
	Res   float64 `json:"res"`
	Trait float64 `json:"trait"`
	Base  float64 `json:"base"`
	Near  float64 `json:"near"`
	Risk  float64 `json:"risk"`
}

type planet struct {
	Name    string   `json:"name"`
	Type    string   `json:"type"`
	Traits  []string `json:"traits"`
	Hazard  int      `json:"hazard"`
	Role    string   `json:"role"`
	Earth   bool     `json:"earth"`
	Live    bool     `json:"live"`
	Gas     bool     `json:"gas"`
	Days    int      `json:"days,omitempty"`
	res     map[string]int
	conds   map[string]bool
	perks   []perk
	node    *Node
	settled bool
	Owner   string `json:"owner,omitempty"`
	Yours   bool   `json:"yours,omitempty"`
}

type good struct {
	Name   string  `json:"name"`
	Kind   string  `json:"kind"` // core, item, ship, weapon, goods
	N      float64 `json:"n"`
	Market string  `json:"market"` // empty: with your fleet
	Where  string  `json:"where"`
	Sys    int     `json:"sys"`
	Rare   bool    `json:"rare,omitempty"`  // worth a trip
	Known  bool    `json:"known,omitempty"` // a blueprint or hullmod you already learned
	Left   bool    `json:"left,omitempty"`  // you never docked there, so the game or a mod put it there
	Fee    bool    `json:"fee,omitempty"`   // you have to rent the storage first
	Pic    string  `json:"pic,omitempty"`
}

type gap struct {
	Res    string `json:"res"`
	Planet string `json:"planet"`
	Sys    int    `json:"sys"`
}

type town struct {
	fac  string
	id   string
	size float64
	sys  int
}

// somewhere you can fly to that will not shoot at you
type job struct {
	Name  string `json:"name"`
	Pay   int    `json:"pay"`
	Sys   int    `json:"sys"`   // where the target is
	Ports []int  `json:"ports"` // systems with a port that offers it
}

type port struct {
	Name string `json:"name"`
	Sys  int    `json:"sys"`
}

// world is what the program can say about any planet or moon
type world struct {
	Name   string   `json:"name"`
	Sys    int      `json:"sys"`
	Moon   string   `json:"moon,omitempty"` // the planet it circles
	Done   bool     `json:"done,omitempty"` // fully surveyed
	Hazard int      `json:"hazard"`
	Traits []string `json:"traits,omitempty"`
	Owner  string   `json:"owner,omitempty"`
	Size   int      `json:"size,omitempty"`
}

type colony struct {
	Name  string `json:"name"`
	Sys   int    `json:"sys"`
	Owner string `json:"owner"`
	Size  int    `json:"size"`
	Yours bool   `json:"yours,omitempty"`
}

type system struct {
	ID       int        `json:"id"`
	Name     string     `json:"name"`
	X        float64    `json:"x"`
	Y        float64    `json:"y"`
	Hidden   bool       `json:"hidden,omitempty"`
	Settled  bool       `json:"settled,omitempty"`
	Visited  bool       `json:"visited,omitempty"`
	Gate     int        `json:"gate"` // 0 none, 1 dormant, 2 scanned
	Nexus    bool       `json:"nexus,omitempty"`
	Danger   int        `json:"danger,omitempty"` // the warning beacon outside: 1 low, 2 medium, 3 high
	Hostile  int        `json:"hostile"`          // ships in hostile fleets
	Foes     []string   `json:"foes,omitempty"`
	Stable   int        `json:"stable"`
	Planets  []planet   `json:"planets,omitempty"`
	Has      []string   `json:"has,omitempty"`
	Gaps     []gap      `json:"gaps,omitempty"`
	Score    float64    `json:"score"`
	Parts    *homeParts `json:"parts,omitempty"`
	Movable  []string   `json:"movable,omitempty"`
	Shunt    *gap       `json:"shunt,omitempty"`
	CanShunt bool       `json:"canShunt,omitempty"`
	Rare     []string   `json:"rare,omitempty"`
	Top      *topWorld  `json:"top,omitempty"`
	Rocks    int        `json:"rocks,omitempty"`
	foes     map[string]int
	rough    float64
	core     bool
	breakers bool
	Star     string   `json:"star,omitempty"`
	Stars    []string `json:"stars,omitempty"`
	BG       string   `json:"bg,omitempty"`
	finds    []string
	Perks    []string `json:"perks,omitempty"`
	Breakers bool     `json:"breakers,omitempty"`
	node     *Node
}

type ship struct {
	Name   string  `json:"name"`
	Hull   string  `json:"hull"`
	Class  string  `json:"class"`
	Market string  `json:"market"`
	Where  string  `json:"where"`
	Sys    int     `json:"sys"`
	Quest  bool    `json:"quest,omitempty"`
	Pic    string  `json:"pic,omitempty"`
	Big    bool    `json:"big,omitempty"`
	Pts    float64 `json:"pts,omitempty"`
	Age    int     `json:"age"`  // days since the shop last changed its ships
	Stay   int     `json:"stay"` // days until it does again; 0 when it is due
}

type atlas struct {
	Save      string                `json:"save"`
	Char      string                `json:"char"`
	Level     int                   `json:"level"`
	Date      string                `json:"date"`
	SavedAt   string                `json:"savedAt"`
	Stamp     int64                 `json:"stamp"`
	Clock     int64                 `json:"clock"`
	Seed      string                `json:"seed"`
	Key       string                `json:"key"`
	You       map[string]any        `json:"you"`
	Credits   float64               `json:"credits"`
	SP        int                   `json:"sp"`
	Cargo     map[string]float64    `json:"cargo"`
	Fleet     []ship                `json:"fleet"`
	GatesOn   bool                  `json:"gatesOn"`
	Janus     bool                  `json:"janus"`    // carries the Janus Device, not used yet
	CanScan   bool                  `json:"canScan"`  // the story has given the player gate scanning
	OmegaMet  bool                  `json:"omegaMet"` // the player already knows Omega exists
	Terraform bool                  `json:"terraform"`
	OmegaDrop bool                  `json:"omegaDrop"`
	Mods      int                   `json:"mods"`
	Warden    bool                  `json:"warden,omitempty"`
	Systems   []*system             `json:"systems"`
	Places    []place               `json:"places"`
	Ships     []ship                `json:"ships"`
	Mine      []good                `json:"mine"`
	Sale      []good                `json:"sale"`
	FuelLY    float64               `json:"fuelLy"`
	Colonies  []colony              `json:"colonies"`
	Ports     []port                `json:"ports"`
	Jobs      []job                 `json:"jobs"`
	Worlds    map[string]string     `json:"worlds"` // planet id to type
	Looks     map[string]*look      `json:"looks"`
	Info      map[string]*world     `json:"info"`
	HyperBG   string                `json:"hyperBg"`
	Arms      map[string]arm        `json:"arms"`  // what every weapon is for
	Cuts      map[string][3]float64 `json:"cuts"`  // where the colors of a ship change, by size
	Rates     map[string][]rating   `json:"rates"` // how strong every ship is
}

type ctx struct {
	known  map[string]bool // blueprints and hullmods the player learned
	drones bool            // has the Automated Ships skill
	docked map[*Node]bool  // markets the player has been to
	by     map[string]*Node
	g      *gameData
	rules  []rule
	sysOf  map[*Node]*system
	rel    map[string]float64
	rels   map[string]float64 // every pair of factions
	towns  []town
	a      *atlas
}

func (c *ctx) res(n *Node) *Node {
	if n == nil {
		return nil
	}
	if r := n.Get("ref"); r != "" {
		return c.by[r]
	}
	return n
}

func jget(n *Node, field, key string) string {
	t := n.ChildText(field)
	if t == "" {
		return ""
	}
	var m map[string]any
	if json.Unmarshal([]byte(t), &m) != nil {
		return ""
	}
	s, _ := m[key].(string)
	return s
}

func (c *ctx) mem(n *Node) map[string]*Node {
	out := map[string]*Node{}
	m := c.res(n.Child("me"))
	if m == nil {
		m = c.res(n.Child("memory"))
	}
	if d := m.Child("d"); d != nil {
		for _, e := range d.Kids {
			if len(e.Kids) > 0 && strings.HasPrefix(e.Kids[0].Text, "$") {
				if len(e.Kids) > 1 {
					out[e.Kids[0].Text] = e.Kids[1]
				} else {
					out[e.Kids[0].Text] = e
				}
			}
		}
	}
	return out
}

func strs(n *Node) (o []string) {
	if n != nil {
		for _, k := range n.Kids {
			if k.Tag == "st" && k.Text != "" {
				o = append(o, k.Text)
			}
		}
	}
	return
}

func pt(s string) (float64, float64, bool) {
	p := strings.Split(s, "|")
	if len(p) != 2 {
		return 0, 0, false
	}
	x, e1 := strconv.ParseFloat(strings.TrimSpace(p[0]), 64)
	y, e2 := strconv.ParseFloat(strings.TrimSpace(p[1]), 64)
	return x, y, e1 == nil && e2 == nil
}

func short(s string) string { return strings.TrimSuffix(s, " Star System") }

func pretty(s string) string {
	s = strings.NewReplacer("_", " ", "-", " ").Replace(strings.TrimPrefix(s, "$"))
	s = regexp.MustCompile(`([a-z])([A-Z])`).ReplaceAllString(s, "$1 $2")
	if s == "" {
		return s
	}
	return strings.ToUpper(s[:1]) + s[1:]
}

func cut(s string, n int) string {
	if len(s) <= n {
		return s
	}
	if i := strings.LastIndex(s[:n], ". "); i > n/3 {
		return s[:i+1]
	}
	i := strings.LastIndex(s[:n], " ")
	if i < 1 {
		i = n
	}
	return strings.ToValidUTF8(s[:i], "") + "..."
}

var hazards = map[string]int{"hot": 25, "very_hot": 50, "cold": 25, "very_cold": 50, "thin_atmosphere": 25, "no_atmosphere": 50, "toxic_atmosphere": 50, "dense_atmosphere": 50,
	"extreme_weather": 25, "low_gravity": 25, "high_gravity": 50, "irradiated": 50, "tectonic_activity": 25, "extreme_tectonic_activity": 50, "meteor_impacts": 50,
	"inimical_biosphere": 25, "water_surface": 25, "poor_light": 25, "dark": 50, "pollution": 25, "habitable": -25, "mild_climate": -25}

var resLevels = map[string]int{"trace": 1, "sparse": 1, "poor": 1, "diffuse": 2, "moderate": 2, "common": 2, "adequate": 2, "abundant": 3, "rich": 4, "plentiful": 4, "ultrarich": 5, "bountiful": 5}

var skipTraits = map[string]bool{"US_unique_filter": true, "solar_array": true}

var hasDrones = regexp.MustCompile(`"automated_ships"\s*:\s*[1-9]`)

var questID = regexp.MustCompile(`[^0-9a-f]`)

func build(root *Node, g *gameData, rules []rule) (*atlas, error) {
	c := &ctx{by: make(map[string]*Node, 1<<19), g: g, rules: rules, sysOf: map[*Node]*system{}, a: &atlas{Info: map[string]*world{}, Worlds: map[string]string{}, Looks: map[string]*look{}, Cargo: map[string]float64{}, You: map[string]any{}}}
	var ents, planets, fleets, subs, bounties, rels []*Node
	var sysNodes []*Node
	var visits, me *Node
	root.Walk(func(n *Node) bool {
		z := n.Get("z")
		if z == "" {
			if n.Tag == "FMRelation" {
				rels = append(rels, n)
			}
			return true
		}
		c.by[z] = n
		if n.Get("dN") != "" {
			sysNodes = append(sysNodes, n)
		}
		cl := n.Get("cl")
		is := func(t string) bool { return n.Tag == t || cl == t }
		switch {
		case is("CCEnt") && n.Child("j0") != nil:
			ents = append(ents, n)
		case is("Plnt") && n.Child("j0") != nil:
			planets = append(planets, n)
		case is("Flt"):
			fleets = append(fleets, n)
		case is("Submarket"):
			subs = append(subs, n)
		case n.Tag == "FMRelation":
			rels = append(rels, n)
		case n.Tag == "lastVisit":
			visits = n
		case n.Child("knownShips") != nil && n.ChildText("id") == "player":
			me = n
		case strings.HasSuffix(n.Tag, "MagicBountyActiveBounty") && n.Child("fleet") != nil:
			bounties = append(bounties, n)
		}
		return true
	})
	if root.Tag != "CampaignEngine" || len(sysNodes) == 0 {
		return nil, fmt.Errorf("this does not look like a Starsector campaign save")
	}
	a := c.a
	hyper := c.res(root.Child("hyperspace"))
	a.HyperBG = hyper.Get("bTF")
	a.Rates, a.Arms, a.Cuts = c.g.Rates, c.g.Arms, c.g.Cuts
	for _, n := range sysNodes {
		if n == hyper || n.Get("dN") == "Hyperspace" {
			continue
		}
		x, y, ok := pt(c.res(n.Child("l")).textOr())
		if !ok {
			continue
		}
		s := &system{ID: len(a.Systems), Name: short(n.Get("dN")), X: x / 2000, Y: y / 2000, BG: n.Get("bTF"), Visited: n.Get("lPV") != "0" && n.Get("lPV") != "", node: n, foes: map[string]int{}}
		for _, t := range strs(n.Child("tags")) {
			if t == "theme_hidden" || t == "system_abyssal" {
				s.Hidden = true
			}
			switch t {
			case "theme_core_populated", "theme_dassault_system":
				s.core = true
			case "theme_breakers_main", "theme_breakers_homeworld":
				s.rough += 7
			case "theme_remnant_resurgent":
				s.rough += 4
			case "theme_remnant_suppressed":
				s.rough += 1.5
			}
		}
		c.sysOf[n] = s
		a.Systems = append(a.Systems, s)
	}
	where := func(n *Node) *system { return c.sysOf[c.res(n.Child("cL"))] }

	// who dislikes the player
	rel := map[string]float64{}
	c.rels = map[string]float64{}
	for _, r := range rels {
		x, y := r.ChildText("factionIdOne"), r.ChildText("factionIdTwo")
		c.rels[x+"|"+y] = num(r.ChildText("value"))
		c.rels[y+"|"+x] = c.rels[x+"|"+y]
		if x == "player" {
			rel[y] = num(r.ChildText("value"))
		} else if y == "player" {
			rel[x] = num(r.ChildText("value"))
		}
	}

	c.rel = rel
	c.player(root, hyper)
	pf := c.res(root.Child("playerFleet"))

	for _, f := range fleets {
		if f == pf {
			continue
		}
		s := where(f)
		if s == nil {
			continue
		}
		fac := c.res(f.Child("o")).ChildText("id")
		fd := c.res(f.Child("fD"))
		cnt := 0
		if m := fd.Child("m"); m != nil {
			cnt = len(m.Kids)
		}
		name := f.Get("n")
		if strings.Contains(name, "Nexus") {
			s.Nexus = true
			s.foes[name] += 0
		} else if v, ok := rel[fac]; ok && v <= -0.5 && cnt > 0 {
			s.Hostile += cnt
			if name == "" {
				name = pretty(fac)
			}
			s.foes[name] += cnt
		}
	}
	for _, s := range a.Systems {
		for k, v := range s.foes {
			if v > 0 {
				s.Foes = append(s.Foes, fmt.Sprintf("%s, %d ships", k, v))
			} else {
				s.Foes = append(s.Foes, k)
			}
		}
		sort.Strings(s.Foes)
	}

	a.Terraform = g.ModIDs["Terraforming & Station Construction"]
	a.OmegaDrop = g.ModIDs["astral_ascension_renewed"] || g.ModIDs["omega_core_everywhere"]
	for _, p := range planets {
		c.planet(p, where(p))
	}
	// warning beacons stand in hyperspace, next to the system they warn about. Mods that add their own use the same three tags
	for _, e := range ents {
		lv := 0
		for _, t := range strs(e.Child("tags")) {
			lv = max(lv, map[string]int{"beacon_low": 1, "beacon_medium": 2, "beacon_high": 3}[t])
		}
		x, y, ok := pt(c.res(e.Child("loc")).textOr())
		if lv == 0 || !ok || where(e) != nil {
			continue
		}
		var best *system
		bd := 1.0
		for _, s := range a.Systems {
			if d := math.Hypot(s.X-x/2000, s.Y-y/2000); d < bd {
				best, bd = s, d
			}
		}
		if best != nil {
			best.Danger = max(best.Danger, lv)
		}
	}
	for _, e := range ents {
		c.entity(e, where(e))
	}
	for _, b := range bounties {
		c.bounty(b, where)
	}
	c.learned(root, me)
	c.docked = map[*Node]bool{}
	if visits != nil {
		for _, e := range visits.Kids {
			if len(e.Kids) > 0 {
				c.docked[c.res(e.Kids[0])] = true
			}
		}
	}
	for _, s := range subs {
		c.market(s, where)
	}
	for _, b := range bounties {
		c.job(b, where)
	}
	for _, s := range a.Systems {
		c.home(s)
	}
	c.solo()
	for _, s := range a.Systems {
		c.gaps(s)
	}
	gm := c.memRoot(root)
	a.GatesOn = !a.Janus && gm["$playerCanUseGates"] != nil
	a.CanScan = a.GatesOn || a.Janus || gm["$canScanGates"] != nil
	a.OmegaMet = a.Cargo["omega_core"] > 0
	for _, p := range a.Mine {
		if strings.Contains(p.Name, "Omega") {
			a.OmegaMet = true
		}
	}
	sort.SliceStable(a.Places, func(i, j int) bool { return a.Places[i].rank > a.Places[j].rank })
	sort.Slice(a.Ships, func(i, j int) bool { return a.Ships[i].Name < a.Ships[j].Name })
	for _, s := range a.Systems {
		if s.Score == 0 {
			s.Planets = nil
		}
	}
	return a, nil
}

func (n *Node) textOr() string {
	if n == nil {
		return ""
	}
	return n.Text
}

func (c *ctx) memRoot(root *Node) map[string]*Node {
	return c.mem(&Node{Kids: []*Node{{Tag: "me", Attrs: []attr{{"ref", first(root.Child("memory").Get("ref"), root.Child("memory").Get("z"))}}}}})
}

func first(s ...string) string {
	for _, x := range s {
		if x != "" {
			return x
		}
	}
	return ""
}

func (c *ctx) player(root, hyper *Node) {
	a := c.a
	a.Seed = root.ChildText("seedString")
	if ts := c.res(root.Child("clock")).ChildText("timestamp"); ts != "" {
		if v, err := strconv.ParseInt(ts, 10, 64); err == nil {
			a.Clock = v
			d := time.UnixMilli(v).UTC()
			a.Date = fmt.Sprintf("%s, cycle %d", d.Format("January 2"), d.Year())
		}
	}
	cd := c.res(root.Child("characterData"))
	a.Char = cd.ChildText("name")
	a.Key = c.res(cd.Child("person")).Get("id") // one per playthrough, the same in every save slot
	st := c.res(c.res(cd.Child("person")).Child("stats"))
	st.Walk(func(n *Node) bool {
		c.drones = c.drones || hasDrones.MatchString(n.Text)
		return !c.drones
	})
	a.Level, _ = strconv.Atoi(st.Get("l"))
	a.SP, _ = strconv.Atoi(st.Get("sp"))
	pf := c.res(root.Child("playerFleet"))
	x, y, _ := pt(pf.ChildText("loc"))
	if s := c.sysOf[c.res(pf.Child("cL"))]; s != nil {
		a.You = map[string]any{"x": s.X, "y": s.Y, "where": s.Name, "sys": s.ID}
	} else {
		a.You = map[string]any{"x": x / 2000, "y": y / 2000, "where": "hyperspace", "sys": -1}
	}
	fd := c.res(pf.Child("fD"))
	if m := fd.Child("m"); m != nil {
		for _, k := range m.Kids {
			sh := c.ship(c.res(k))
			a.Fleet = append(a.Fleet, sh)
			_, h, _ := c.g.hullOf(first(c.res(c.res(k).Child("savedVariant")).Get("hId"), c.res(k).Get("sid")))
			a.FuelLY += h.Fuel
		}
	}
	cg := c.res(fd.Child("cargo"))
	a.Credits = num(cg.Path("c", "value").textOr())
	if s := cg.Child("s"); s != nil {
		for _, k := range s.Kids {
			if k.Get("t") == "RESOURCES" {
				id := k.ChildText("d")
				a.Cargo[id] += num(k.Get("s"))
			}
			if d := c.res(k.Child("d")); d != nil && k.Get("t") == "SPECIAL" && d.Get("i") == "janus" {
				a.Janus = true
			}
			if gd, ok := c.stack(k); ok && (gd.Kind == "core" || gd.Kind == "item") {
				gd.Where, gd.Sys = "with your fleet", -1
				a.Mine = append(a.Mine, gd)
			}
		}
	}
}

func (c *ctx) ship(m *Node) ship {
	v := c.res(m.Child("savedVariant"))
	id := first(v.Get("hId"), m.Get("sid"))
	_, h, ok := c.g.hullOf(id)
	if !ok {
		h.Name = pretty(id)
	}
	return ship{Name: m.Get("sN"), Hull: h.Name, Class: h.Designation, Sys: -1, Quest: questID.MatchString(m.Get("id")), Pic: h.Pic, Big: h.Size == "CAPITAL_SHIP" || h.Size == "CRUISER", Pts: h.Points}
}

func (c *ctx) market(s *Node, where func(*Node) *system) {
	mk := c.res(s.Child("m"))
	cg := c.res(s.Child("p").Child("c"))
	if cg == nil || mk == nil {
		return
	}
	var sys *system
	if e := c.res(mk.Child("primaryEntity")); e != nil {
		sys = where(e)
	}
	if s.Get("s") == "open_market" && sys != nil {
		c.towns = append(c.towns, town{mk.ChildText("factionId"), mk.ChildText("id"), num(mk.ChildText("size")), sys.ID})
	}
	if s.Get("s") == "open_market" && sys != nil && !sys.Hidden && c.rel[mk.ChildText("factionId")] > -0.5 {
		c.a.Ports = append(c.a.Ports, port{mk.ChildText("name"), sys.ID})
	}
	place := map[string]string{"open_market": "open market", "black_market": "black market", "generic_military": "military market", "storage": "storage"}[s.Get("s")]
	if place == "" {
		place = first(c.g.Shops[s.Get("s")], pretty(s.Get("s")))
	}
	fee := s.Child("p").Get("paid") == "false"
	left := mk.ChildText("factionId") != "player" && (fee || !c.docked[mk])
	age, every := num(s.Child("p").Get("msSWU")), num(s.Child("p").Get("mSWUI"))
	store := s.Get("s") == "storage"
	if st := cg.Child("s"); st != nil {
		for _, k := range st.Kids {
			gd, ok := c.stack(c.res(k))
			if !ok {
				continue
			}
			gd.Market, gd.Where, gd.Sys = mk.ChildText("name"), place, -1
			if sys != nil {
				gd.Sys = sys.ID
			}
			gd.Left, gd.Fee = left, fee
			if store {
				c.a.Mine = append(c.a.Mine, gd)
			} else if gd.Kind == "core" || gd.Kind == "item" {
				c.a.Sale = append(c.a.Sale, gd)
			}
		}
	}
	list := c.res(cg.Child("mS")).Child("m")
	if list == nil {
		return
	}
	for _, k := range list.Kids {
		n := c.res(k)
		if n == nil || n.Get("t") != "SHIP" {
			continue
		}
		x := c.ship(n)
		x.Market = mk.ChildText("name")
		x.Where = place
		if sys != nil {
			x.Sys = sys.ID
		}
		if store {
			c.a.Mine = append(c.a.Mine, good{Name: strings.TrimSpace(x.Hull + " " + x.Name), Kind: "ship", N: 1, Market: x.Market, Where: place, Sys: x.Sys, Left: left, Fee: fee, Pic: x.Pic})
			continue
		}
		x.Age, x.Stay = int(age), int(max(0, math.Ceil(every-age)))
		c.a.Ships = append(c.a.Ships, x)
	}
}

// stack turns one cargo stack into something with a readable name
func (c *ctx) stack(k *Node) (good, bool) {
	d := c.res(k.Child("d"))
	n := num(k.Get("s"))
	if d == nil || n <= 0 {
		return good{}, false
	}
	g := good{N: n, Kind: "goods"}
	switch k.Get("t") {
	case "RESOURCES":
		g.Name = first(c.g.Goods[d.Text], pretty(d.Text))
		if c.g.Cores[d.Text] {
			g.Kind, g.Rare = "core", true
		}
	case "WEAPONS":
		g.Kind, g.Name = "weapon", first(c.g.Weapons[d.Text], pretty(d.Text))
	case "FIGHTER_CHIP":
		g.Kind, g.Name = "weapon", pretty(d.Text)+" fighters"
	case "SPECIAL":
		id, extra := d.Get("i"), first(d.Get("d"), d.ChildText("d"))
		g.Kind, g.Name = "item", first(c.g.Items[id], pretty(id))
		g.Name = strings.TrimPrefix(g.Name, "Base ")
		g.Rare, g.Known = c.g.Rare[id], c.knows(id, extra)
		if extra != "" && !strings.Contains(extra, ":") {
			_, h, ok := c.g.hullOf(extra)
			nm := first(c.g.Hullmods[extra], c.g.Weapons[extra], c.g.Goods[extra], c.g.Items[extra])
			if nm == "" && ok {
				nm = h.Name
			}
			if nm == "" {
				nm = pretty(extra)
			}
			g.Name += ": " + nm
		}
	default:
		return good{}, false
	}
	return g, true
}

// learned collects the blueprints and hullmods the player already has
func (c *ctx) learned(root, me *Node) {
	c.known = map[string]bool{}
	add := func(n *Node) {
		if n = c.res(n); n != nil {
			for _, t := range strs(n) {
				c.known[t] = true
			}
		}
	}
	if me != nil {
		for _, k := range []string{"knownShips", "knownWeapons", "knownFighters", "knownIndustries", "knownHullMods"} {
			add(me.Child(k))
		}
	}
	c.res(root.Child("characterData")).Walk(func(n *Node) bool {
		if n.Tag == "hullMods" {
			add(n)
			return false
		}
		return n.Tag == "characterData" || n.Tag != "person"
	})
}

func (c *ctx) knows(id, extra string) bool {
	if extra != "" {
		return c.known[extra]
	}
	in := c.g.Tagged[c.g.Pack[id]]
	for x := range in {
		if !c.known[x] {
			return false
		}
	}
	return len(in) > 0
}

// gaps finds what a home system is short of and the nearest free planet that has it
func (c *ctx) gaps(s *system) {
	if s.Score <= 0 {
		return
	}
	names := map[string]string{"ore": "ore", "rare_ore": "rare ore", "volatiles": "volatiles", "organics": "organics", "farmland": "farmland"}
	for _, r := range []string{"ore", "rare_ore", "volatiles", "organics", "farmland"} {
		best := 0
		for _, p := range s.Planets {
			if (!p.settled || p.Yours) && p.res[r] > best {
				best = p.res[r]
			}
		}
		if best >= 3 {
			s.Has = append(s.Has, names[r])
			continue
		}
		bd, bg := math.Inf(1), gap{names[r], "", -1}
		for _, o := range c.a.Systems {
			d := math.Hypot(o.X-s.X, o.Y-s.Y)
			if o == s || o.Hidden || o.core || d >= bd {
				continue
			}
			for _, p := range o.Planets {
				if !p.settled && p.res[r] >= 3 {
					bd, bg = d, gap{names[r], p.Name, o.ID}
					break
				}
			}
		}
		if bg.Sys >= 0 {
			s.Gaps = append(s.Gaps, bg)
		}
	}
}

func (c *ctx) add(p place, n *Node) {
	p.EID = jget(n, "j0", "f4")
	if p.ID == "" {
		p.ID = first(jget(n, "j0", "f4"), n.Get("z")) + ":" + p.Cat
	}
	for _, q := range c.a.Places {
		if q.ID == p.ID {
			return
		}
	}
	c.a.Places = append(c.a.Places, p)
}

func (c *ctx) guards(m map[string]*Node, p *place) {
	if m["$defenderFleetDefeated"] != nil {
		p.Warn, p.Omega, p.Risk = "", 0, 1
		p.Text += " You already beat the guards."
		return
	}
	f := m["$defenderFleet"]
	if f == nil {
		return
	}
	f = c.res(f)
	cores := 0.0
	n := 0
	f.Walk(func(k *Node) bool {
		if k.Tag == "FMmbr" && k.Get("z") != "" {
			n++
			om := false
			k.Walk(func(q *Node) bool {
				if q.Tag == "aiCoreId" && q.Text == "omega_core" {
					om = true
				}
				return !om && (q == k || q.Tag != "fD")
			})
			if om {
				cores += c.omegaOdds(k)
			}
			return false
		}
		return true
	})
	if n > 0 && p.Warn == "" {
		p.Warn = "Guarded."
	}
	if cores > 0 {
		p.Omega = cores
	}
}

// omegaOdds uses the game's own rule: frigates 1x, destroyers 2x, cruisers 3x, capitals 4x a 33% base chance.
func (c *ctx) omegaOdds(m *Node) float64 {
	id := first(m.Child("savedVariant").Get("hId"), m.Get("sid"))
	switch {
	case strings.HasPrefix(id, "tesseract"):
		return .99
	case strings.HasPrefix(id, "facet"):
		return .66
	}
	return .33
}

func (c *ctx) match(kind, val string) *rule {
	for i := range c.rules {
		r := &c.rules[i]
		var v string
		switch kind {
		case "entity":
			if r.Mem != "" {
				continue
			}
			v = r.Entity
		case "mem":
			v = r.Mem
		case "tag":
			v = r.Tag
		case "hull":
			v = r.Hull
		case "cond":
			v = r.Cond
		}
		if v != "" && v == val {
			return r
		}
	}
	return nil
}

func (c *ctx) fromRule(r *rule, name string, s *system) place {
	p := place{Sys: s.ID, Cat: r.Cat, Title: first(r.Title, name), Text: r.Text, Warn: r.Warn, Risk: r.Risk, Secret: r.Secret, Omega: float64(r.Omega), rank: 50 + float64(r.Risk)}
	if name != "" && !strings.Contains(p.Title, name) && !strings.Contains(name, p.Title) && len(name) < 40 {
		p.Text = strings.TrimSpace(p.Text + " (" + name + ")")
	}
	return p
}

func (c *ctx) entity(e *Node, s *system) {
	if s == nil {
		return
	}
	typ, name := jget(e, "j1", "f5"), jget(e, "j0", "f0")
	m := c.mem(e)
	tags := strs(e.Child("tags"))
	for _, t := range tags {
		if t == "fading_out_and_expiring" { // used up, and about to vanish
			return
		}
	}
	switch typ {
	case "inactive_gate", "ii_ex_vis_gate":
		s.Gate = 1
		if m["$gateScanned"] != nil {
			s.Gate = 2
		}
		return
	case "stable_location", "comm_relay", "nav_buoy", "sensor_array", "comm_relay_makeshift", "nav_buoy_makeshift", "sensor_array_makeshift":
		s.Stable++
	}
	s.finds = append(s.finds, typ)
	if strings.HasPrefix(typ, "istl_bladebreaker") {
		s.breakers, s.Breakers = true, true
	}
	quest := ""
	for k := range m {
		if k == "$missionImportant" {
			if quest == "" {
				quest = "-"
			}
		} else if strings.HasPrefix(k, "$missionImportant_") && len(k) > 18 {
			quest = pretty(strings.TrimPrefix(k, "$missionImportant_"))
		}
	}
	if quest != "" {
		t := "An active mission points here."
		c.add(place{ID: first(jget(e, "j0", "f4"), e.Get("z")) + ":quest", Sys: s.ID, Cat: "quest", Title: first(name, pretty(typ)), Text: t, rank: 99}, e)
	}
	var r *rule
	for k := range m {
		if q := c.match("mem", k); q != nil {
			r = q
		}
	}
	if r == nil {
		for _, t := range tags {
			if q := c.match("tag", t); q != nil {
				r = q
			}
		}
	}
	if r == nil {
		r = c.match("entity", typ)
	}
	if typ == "wreck" {
		c.wreck(e, s, m, r)
		return
	}
	loot := c.loot(m)
	if r != nil {
		p := c.fromRule(r, name, s)
		// UAF rolls once, the first time you see the loot: 2 in 10, then 3 in 4
		if typ == "derelict_survey_ship" && c.g.ModIDs["uaf"] && m["$UAFHasKeycardEntity"] == nil {
			p.Text += " About a 15% chance of a UAF Keycard too."
		}
		if loot != "" {
			p.Text += " " + loot
			p.rank += 5
		}
		if p.Cat == "big" {
			p.Pic = c.g.EntPic[typ]
		}
		c.guards(m, &p)
		c.add(p, e)
		return
	}
	if loot != "" {
		p := place{Sys: s.ID, Cat: "lab", Title: first(name, pretty(typ)), Text: loot, Risk: 1, rank: 40}
		c.guards(m, &p)
		c.add(p, e)
		return
	}
	// something a mod placed that the guide does not know: show the mod's own words
	if d := c.g.EntText[first(jget(e, "j0", "f3"), typ)]; d != "" && m["$defenderFleet"] != nil {
		p := place{Sys: s.ID, Cat: "lab", Title: first(name, pretty(typ)), Text: cut(d, 260), Risk: 3, rank: 30}
		c.guards(m, &p)
		c.add(p, e)
	}
}

func (c *ctx) loot(m map[string]*Node) string {
	n := m["$salvageSpecialData"]
	if n == nil {
		return ""
	}
	if id := n.ChildText("itemID"); id != "" {
		t := "Holds: " + first(c.g.Items[id], pretty(id)) + "."
		if p := num(n.ChildText("explodeChance")); p > 0 {
			t += fmt.Sprintf(" Save before you take it: about a %d%% chance it blows up.", int(p*100+.5))
		}
		return t
	}
	return ""
}

func (c *ctx) wreck(e *Node, s *system, m map[string]*Node, r *rule) {
	d := m["$salvageSpecialData"]
	if d == nil || !strings.Contains(d.Tag, "ShipRecoverySpecialData") {
		return
	}
	var sh *Node
	d.Walk(func(k *Node) bool {
		if sh == nil && k.Get("vId") != "" {
			sh = k
		}
		return sh == nil
	})
	if sh == nil {
		if r != nil {
			c.add(c.fromRule(r, "", s), e)
		}
		return
	}
	id, h, ok := c.g.hullOf(sh.Get("vId"))
	if r == nil {
		for i := range c.rules {
			if q := &c.rules[i]; q.Hull != "" && (q.Hull == id || strings.HasPrefix(sh.Get("vId"), q.Hull+"_")) {
				r = q
			}
		}
	}
	cond := map[string]string{"PRISTINE": "in pristine shape", "GOOD": "in good shape", "AVERAGE": "in average shape", "BATTERED": "battered", "WRECKED": "badly wrecked"}[sh.Get("c")]
	if r != nil && r.Cat != "ship" {
		p := c.fromRule(r, "", s)
		p.rank += 10
		c.add(p, e)
		return
	}
	if !ok || (h.Points < 10 && r == nil) {
		return
	}
	t := "A ship you can recover"
	if cond != "" {
		t += ", " + cond
	}
	t += "."
	if h.Designation != "" {
		t = h.Designation + ". " + t
	}
	if r != nil {
		t += " " + r.Text
	}
	if h.Drone && !c.drones {
		t += " It flies without a crew, so you need the Automated Ships skill."
	}
	c.add(place{Sys: s.ID, Cat: "ship", Title: h.Name, Text: t, Risk: 1, rank: h.Points, R: h.Points, Pic: h.Pic}, e)
}

func (c *ctx) bounty(b *Node, where func(*Node) *system) {
	if st := b.ChildText("stage"); st != "NotAccepted" && st != "Accepted" {
		return // finished, failed or expired
	}
	f := c.res(b.Child("fleet"))
	cores := 0.0
	fd := c.res(f.Child("fD"))
	list := fd.Child("m")
	if list == nil {
		return
	}
	for _, k := range list.Kids {
		k = c.res(k)
		om := false
		k.Walk(func(q *Node) bool {
			if q.Tag == "aiCoreId" && q.Text == "omega_core" {
				om = true
			}
			return !om && q.Tag != "fD"
		})
		if om {
			cores += c.omegaOdds(k)
		}
	}
	if cores == 0 {
		return
	}
	at := c.res(b.Child("fleetSpawnLocation"))
	if at == nil {
		return
	}
	s := where(at)
	if s == nil {
		return
	}
	spec := c.res(b.Child("spec"))
	name := first(spec.ChildText("job__name"), "Omega bounty")
	t := "A bounty on a fleet with Omega cores."
	if b.ChildText("stage") == "NotAccepted" {
		who := ""
		for _, f := range strs(c.res(spec.Child("trigger__marketFaction__any"))) {
			if who != "" {
				who += " or "
			}
			who += strings.TrimSuffix(factionName(f), "s")
		}
		t += " Take the job first: open Intel, pick the Bounty Board, and accept it there."
		if who != "" {
			t += " It only shows within 10 light-years of " + article(who) + " port"
			if n := num(spec.ChildText("trigger__market__minSize")); n > 1 {
				t += fmt.Sprintf(" of size %d or more", int(n))
			}
			t += "."
		}
	}
	c.add(place{ID: "bounty:" + b.ChildText("bountyKey"), Sys: s.ID, Cat: "omega", Title: name, Text: t, Risk: 3, Omega: cores, rank: 60}, b)
}

func (c *ctx) planet(n *Node, s *system) {
	if s == nil {
		return
	}
	typ := n.ChildText("type")
	if l := c.g.Looks[typ]; l != nil {
		c.a.Worlds[jget(n, "j0", "f4")], c.a.Looks[typ] = typ, l
		if l.Star {
			s.Stars = append(s.Stars, typ)
		}
		if l.Star && s.Star == "" {
			s.Star = typ
		}
	}
	mk := c.res(n.Child("market"))
	if mk == nil {
		return
	}
	name := jget(n, "j0", "f0")
	conds := strs(mk.Child("cond"))
	real := mk.Get("cl") != "PCMarket" && mk.ChildText("isPlanetConditionMarketOnly") != "true"
	if cs := mk.Child("conditions"); cs != nil {
		for _, k := range cs.Kids {
			if i := k.Get("i"); i != "" {
				conds = append(conds, i)
			}
		}
	}
	if real {
		s.Settled = true
	}
	m := c.mem(n)
	for k := range m {
		if r := c.match("mem", k); r != nil {
			p := c.fromRule(r, name, s)
			p.ID = first(jget(n, "j0", "f4"), n.Get("z")) + ":" + k
			c.guards(m, &p)
			c.add(p, n)
		}
		if strings.HasPrefix(k, "$missionImportant_") && len(k) > 18 {
			c.add(place{ID: first(jget(n, "j0", "f4"), n.Get("z")) + ":quest", Sys: s.ID, Cat: "quest", Title: name, Text: "An active mission points here.", rank: 99}, n)
		}
	}
	p := planet{Name: name, Type: typ, Hazard: 100, conds: map[string]bool{}, res: map[string]int{}, settled: real}
	if real {
		fac := mk.ChildText("factionId")
		p.Yours = fac == "player" || mk.ChildText("playerOwned") == "true"
		p.Owner = factionName(fac)
		sz, _ := strconv.Atoi(mk.ChildText("size"))
		c.a.Colonies = append(c.a.Colonies, colony{name, s.ID, p.Owner, sz, p.Yours})
	}
	for _, x := range conds {
		p.conds[x] = true
		p.Hazard += hazards[x]
		for _, b := range []string{"rare_ore", "ore", "volatiles", "organics", "farmland"} {
			if strings.HasPrefix(x, b+"_") {
				if l := resLevels[x[len(b)+1:]]; l > 0 {
					p.res[b] = l
				}
				break
			}
		}
		if (x == "ruins_vast" || x == "ruins_extensive") && !real && c.mem(mk)["$ruinsExplored"] == nil {
			q := place{ID: first(jget(n, "j0", "f4"), n.Get("z")) + ":ruins", Sys: s.ID, Cat: "lab", Title: "Extensive ruins", Text: "On " + name + ". Survey the planet, then search the ruins for blueprints, rare items and salvage.", Risk: 1, rank: 25}
			if x == "ruins_vast" {
				q.Title, q.rank = "Vast ruins", 45
			}
			c.add(q, n)
		}
		if !skipTraits[x] && !real {
			if nm := c.g.Conds[x]; nm != "" && nm != x && !codeName(nm) {
				p.Traits = append(p.Traits, nm)
			}
			if r := c.match("cond", x); r != nil {
				q := c.fromRule(r, "", s)
				q.ID = first(jget(n, "j0", "f4"), n.Get("z")) + ":" + x
				if r.Cat == "trait" {
					q.Title = first(c.g.Conds[x], pretty(x))
					q.Text = name + ". " + r.Text
					q.rank = 20 + float64(r.Worth)*5
					q.Worth = r.Worth
					p.perks = append(p.perks, perk{q.Title, r.Worth})
				} else {
					q.Text = "On " + name + ". " + q.Text
				}
				c.add(q, n)
			}
		}
	}
	sort.Strings(p.Traits)
	c.judge(&p)
	w := &world{Name: name, Sys: s.ID, Hazard: p.Hazard, Traits: p.Traits, Owner: p.Owner, Done: real || mk.ChildText("surveyLevel") == "FULL"}
	if real {
		w.Size, _ = strconv.Atoi(mk.ChildText("size"))
	}
	if f := c.res(c.res(n.Child("orbit")).Child("f")); f != nil && f.Child("j0") != nil {
		if l := c.g.Looks[f.ChildText("type")]; f.ChildText("type") != "" && (l == nil || !l.Star) {
			w.Moon = jget(f, "j0", "f0")
		}
	}
	c.a.Info[jget(n, "j0", "f4")] = w
	p.node = n
	s.Planets = append(s.Planets, p)
}

func article(s string) string {
	if strings.ContainsAny(s[:1], "AEIOU") {
		return "an " + s
	}
	return "a " + s
}

func factionName(id string) string {
	n := map[string]string{"player": "You", "luddic_church": "Luddic Church", "luddic_path": "Luddic Path", "tritachyon": "Tri-Tachyon", "persean": "Persean League", "sindrian_diktat": "Sindrian Diktat", "uaf": "UAF", "dassault_mikoyan": "Dassault-Mikoyan", "interstellarimperium": "Interstellar Imperium", "tahlan_legioinfernalis": "Legio Infernalis", "independent": "Independents", "diableavionics": "Diable Avionics", "ironshell": "Iron Shell"}[id]
	return first(n, pretty(id))
}

func resText(r map[string]int) string {
	words := []string{"", "a little", "some", "abundant", "rich", "the richest"}
	var o []string
	for _, k := range []string{"ore", "rare_ore", "volatiles", "organics", "farmland"} {
		if v := r[k]; v >= 2 {
			o = append(o, words[v]+" "+strings.ReplaceAll(k, "_", " "))
		}
	}
	if len(o) == 0 {
		return ""
	}
	t := strings.Join(o, ", ")
	return strings.ToUpper(t[:1]) + t[1:] + "."
}

// judge follows the rules of Terraforming and Station Construction: gas giants, volcanic and dark
// worlds cannot become Earth-like, and neither can very hot or very cold ones.
func (c *ctx) judge(p *planet) {
	t := c.g.TascType[p.Type]
	if t == "" {
		switch {
		case strings.Contains(p.Type, "giant"):
			t = "gas_giant"
		case strings.Contains(p.Type, "lava"):
			t = "volcanic"
		}
	}
	p.Gas = t == "gas_giant"
	p.Live = p.conds["habitable"]
	extreme := p.conds["very_hot"] || p.conds["very_cold"] || p.conds["dark"]
	p.Earth = c.a.Terraform && t != "" && t != "gas_giant" && t != "volcanic" && t != "star" && !extreme
	if p.Earth {
		p.Days = 400
		if t == "terran" || t == "jungle" || t == "water" {
			p.Days = 0
		}
		if p.conds["no_atmosphere"] {
			p.Days += 400
		}
		for _, k := range []string{"thin_atmosphere", "dense_atmosphere", "toxic_atmosphere", "irradiated"} {
			if p.conds[k] {
				p.Days += 200
			}
		}
		if p.conds["extreme_weather"] {
			p.Days += 200
		}
	}
	switch {
	case p.Gas && p.res["volatiles"] >= 3:
		p.Role = "Fuel and volatiles"
	case p.Gas:
		p.Role = "Spare gas giant"
	case p.res["rare_ore"] >= 4 || p.res["ore"] >= 5:
		p.Role = "Main mine"
	case p.Live && p.res["farmland"] >= 3:
		p.Role = "Farm world"
	case p.Live:
		p.Role = "Main colony"
	case t == "frozen" && c.a.Terraform:
		p.Role = "Ice world: water for terraforming"
	case p.Earth:
		p.Role = "Terraform later"
	case p.res["ore"] >= 3 || p.res["rare_ore"] >= 3:
		p.Role = "Mine"
	default:
		p.Role = "Low value"
	}
}

// finds that stay where they are and help whoever lives there
var fixed = map[string]struct {
	v    float64
	name string
}{
	"rat_gravitational_dynamo": {3, "Gravitational Dynamo"}, "aotd_pluto_station": {3, "mining megastructure"}, "IndEvo_GachaStation": {1, "Automated Shipyard"},
	"aotd_nidavelir_complex": {4, "Nidavelir Complex"},
}

// codeName spots a condition whose name was never meant for players, such as FooCond
func codeName(s string) bool {
	return !strings.Contains(s, " ") && strings.HasSuffix(s, "Cond")
}

func dimin(v []float64, k float64) float64 {
	sort.Sort(sort.Reverse(sort.Float64Slice(v)))
	t, w := 0.0, 1.0
	for _, x := range v {
		t += x * w
		w *= k
	}
	return t
}

// home scores a system as a place to build in. It counts what you cannot bring with you: the planets themselves, what is
// in them and their rare traits. Danger is told, not scored, and so is a hypershunt in range. Works with or without
// terraforming mods: without one, only worlds that are livable today count as livable
func (c *ctx) home(s *system) {
	if s.core || s.Hidden {
		return
	}
	var free []*planet
	taken := 0
	for i := range s.Planets {
		if p := &s.Planets[i]; p.settled && !p.Yours {
			taken++
		} else {
			free = append(free, p)
		}
	}
	if len(free) < 2 {
		return
	}
	h := &homeParts{}
	var live []float64
	best := map[string][]float64{}
	rare := map[string]int{}
	gas, later := 0, 0
	for _, p := range free {
		hz := math.Max(-1, math.Min(2, float64(150-p.Hazard)/50))
		switch {
		case p.Live:
			live = append(live, 2.8+hz*.6)
			later++
		case p.Earth:
			live = append(live, 2.6-float64(p.Days)/2000)
			later++
		}
		if p.Gas {
			gas++
		} else if p.conds["no_atmosphere"] && !p.Earth {
			s.Rocks++
		}
		for k, v := range p.res {
			best[k] = append(best[k], float64(v))
		}
		for _, x := range p.perks {
			rare[x.name] = max(rare[x.name], x.worth)
		}
	}
	// past three living worlds, an airless one does more good left as it is
	for _, p := range free {
		if later > 3 && p.Earth && !p.Live && p.conds["no_atmosphere"] {
			s.Rocks++
			later--
		}
	}
	h.Live = dimin(live, .85) * 1.5
	for _, k := range []string{"ore", "rare_ore", "volatiles", "organics", "farmland"} {
		h.Res += dimin(best[k], .35) * .6
	}
	var worth []float64
	for k, v := range rare {
		worth = append(worth, float64(v))
		s.Rare = append(s.Rare, k)
	}
	h.Trait = dimin(worth, .75)
	sort.Slice(s.Rare, func(i, j int) bool {
		a, b := s.Rare[i], s.Rare[j]
		return rare[a] > rare[b] || rare[a] == rare[b] && a < b
	})
	h.Base = math.Min(float64(len(free)), 10)*.4 + math.Min(float64(s.Rocks), 2) + math.Min(float64(s.Stable), 3)*.7 - 2*float64(taken)
	if gas > 0 {
		h.Base += 2
	}
	if s.Gate > 0 {
		h.Base += 1.5
	}
	seen := map[string]bool{}
	for _, k := range s.finds {
		if seen[k] {
			continue
		}
		seen[k] = true
		if f, ok := fixed[k]; ok {
			h.Base += f.v
			s.Perks = append(s.Perks, f.name)
		}
		if k == "derelict_cryosleeper" || k == "ark" {
			n := map[string]string{"derelict_cryosleeper": "Cryosleeper", "ark": "The Ark"}[k]
			if c.g.ModIDs["Cryo_but_better"] {
				s.Movable = append(s.Movable, n)
			} else {
				h.Base += 3
				s.Perks = append(s.Perks, n)
			}
		}
	}
	sort.Strings(s.Perks)
	h.Near = math.Max(0, 6-math.Hypot(s.X, s.Y)/8)
	h.Risk = float64(s.Danger)*2 + math.Min(float64(s.Hostile)/8, 6)
	if s.Nexus {
		h.Risk += 6
	}
	if s.breakers {
		h.Risk += 6
	}
	s.Parts = h
	s.Score = math.Max(h.Live+h.Res+h.Trait+h.Base+h.Near*.5, 0.01)
	// a hypershunt works ten light-years out. A terraforming mod can build one at a blue star, or where three stars differ
	blue, kinds := false, map[string]bool{}
	for _, t := range s.Stars {
		blue = blue || strings.Contains(t, "blue")
		kinds[t] = true
	}
	s.CanShunt = c.a.Terraform && (blue || len(s.Stars) > 2 && len(kinds) > 1)
	bd := 10.0
	for _, o := range c.a.Systems {
		for _, k := range o.finds {
			if d := math.Hypot(o.X-s.X, o.Y-s.Y); k == "coronal_tap" && d <= bd {
				bd, s.Shunt = d, &gap{"a Hypershunt", "", o.ID}
			}
		}
	}
}

// solo picks the best single planets, for one colony on its own
// topWorld is the best free planet of a system, and its place on the whole map if it is one of the top twelve
type topWorld struct {
	Name string  `json:"name"`
	Rank int     `json:"rank,omitempty"`
	Text string  `json:"text"`
	V    float64 `json:"v"`
}

func (c *ctx) solo() {
	type cand struct {
		p *planet
		s *system
		v float64
	}
	var L []cand
	for _, s := range c.a.Systems {
		if s.Hidden {
			continue
		}
		for i := range s.Planets {
			p := &s.Planets[i]
			if p.settled {
				continue
			}
			v := -math.Max(0, float64(p.Hazard-150)/25)
			if p.Live {
				v += 3 + math.Max(-1, float64(150-p.Hazard)/50)
			}
			for k, w := range map[string]float64{"farmland": .9, "rare_ore": .9, "ore": .6, "organics": .7, "volatiles": .9} {
				v += float64(p.res[k]) * w
			}
			for _, x := range p.perks {
				v += float64(x.worth)
			}
			if s.Top == nil || v > s.Top.V {
				s.Top = &topWorld{Name: p.Name, V: math.Round(v*10) / 10, Text: worldText(p)}
			}
			if v >= 7 {
				L = append(L, cand{p, s, v})
			}
		}
	}
	sort.SliceStable(L, func(i, j int) bool { return L[i].v > L[j].v })
	for i, x := range L {
		if i == 12 {
			break
		}
		t := worldText(x.p)
		if x.s.Top != nil && x.s.Top.Name == x.p.Name {
			x.s.Top.Rank = i + 1
		}
		c.add(place{ID: first(jget(x.p.node, "j0", "f4"), x.p.node.Get("z")) + ":colony", Sys: x.s.ID, Cat: "colony", Title: x.p.Name, Text: t, Risk: 1, rank: 20 + x.v}, x.p.node)
	}
}

// worldText says in a line why a planet is worth having
func worldText(p *planet) string {
	t := fmt.Sprintf("Hazard %d%%.", p.Hazard)
	if p.Live {
		t = fmt.Sprintf("Livable now, hazard %d%%.", p.Hazard)
	}
	sort.SliceStable(p.perks, func(i, j int) bool { return p.perks[i].worth > p.perks[j].worth })
	var n []string
	for _, q := range p.perks {
		n = append(n, q.name)
	}
	if k := len(n); k > 3 {
		n = append(n[:3:3], fmt.Sprintf("and %d more", k-3))
	}
	if len(n) > 0 {
		t += " Rare: " + strings.Join(n, ", ") + "."
	}
	return strings.TrimSpace(t + " " + resShort(p.res))
}

// resShort names the resources worth having, best first, with equals taken together
func resShort(r map[string]int) string {
	words := []string{"", "", "some", "abundant", "rich", "the richest"}
	var o []string
	for lv := 5; lv >= 2; lv-- {
		var k []string
		for _, x := range []string{"farmland", "organics", "volatiles", "rare_ore", "ore"} {
			if r[x] == lv {
				k = append(k, strings.ReplaceAll(x, "_", " "))
			}
		}
		if len(k) > 1 {
			k = []string{strings.Join(k[:len(k)-1], ", ") + " and " + k[len(k)-1]}
		}
		if len(k) > 0 {
			o = append(o, words[lv]+" "+k[0])
		}
	}
	if len(o) == 0 {
		return ""
	}
	t := strings.Join(o, "; ")
	return strings.ToUpper(t[:1]) + t[1:] + "."
}

// job lists an open Bounty Board job and the systems whose ports offer it
func (c *ctx) job(b *Node, where func(*Node) *system) {
	if b.ChildText("stage") != "NotAccepted" {
		return
	}
	spec := c.res(b.Child("spec"))
	j := job{Name: spec.ChildText("job__name"), Pay: int(num(spec.ChildText("job__credit__reward"))), Sys: -1}
	if j.Name == "" {
		return
	}
	if c.a.Level < int(num(spec.ChildText("trigger__player__minLevel"))) {
		return
	}
	// the board only shows a job when you stand well (or badly) enough with one of these factions
	if m := c.res(spec.Child("trigger__playerRelationship__atLeast")); m != nil && len(m.Kids) > 0 {
		ok := false
		for _, e := range m.Kids {
			if v, in := c.rels["player|"+e.ChildText("st")]; in && v >= repFloor(num(e.ChildText("fp"))) {
				ok = true
			}
		}
		if !ok {
			return
		}
	}
	if m := c.res(spec.Child("trigger__playerRelationship__atMost")); m != nil && len(m.Kids) > 0 {
		ok := false
		for _, e := range m.Kids {
			if v, in := c.rels["player|"+e.ChildText("st")]; in && repFloor(v) <= repFloor(num(e.ChildText("fp"))) {
				ok = true
			}
		}
		if !ok {
			return
		}
	}
	if s := where(c.res(b.Child("fleetSpawnLocation"))); s != nil {
		j.Sys = s.ID
	}
	ids := strs(c.res(spec.Child("trigger__market__id")))
	any, none := strs(c.res(spec.Child("trigger__marketFaction__any"))), strs(c.res(spec.Child("trigger__marketFaction__none")))
	allied := spec.ChildText("trigger__marketFaction__alliedWith") == "true"
	min := num(spec.ChildText("trigger__market__minSize"))
	seen := map[int]bool{}
	for _, t := range c.towns {
		ok := len(ids) > 0 && has(ids, t.id)
		if !ok && len(ids) == 0 && t.size >= min && !has(none, t.fac) {
			ok = len(any) == 0
			for _, f := range any {
				ok = ok || t.fac == f || allied && c.rels[t.fac+"|"+f] >= .25
			}
		}
		if ok && !seen[t.sys] {
			seen[t.sys] = true
			j.Ports = append(j.Ports, t.sys)
		}
	}
	c.a.Jobs = append(c.a.Jobs, j)
}

func has(l []string, s string) bool {
	for _, x := range l {
		if x == s {
			return true
		}
	}
	return false
}

// repFloor is where the game's named standing (Favorable, Welcoming...) that contains v begins
func repFloor(v float64) float64 {
	f := -1.0
	for _, x := range []float64{-.75, -.5, -.25, -.1, .1, .25, .5, .75} {
		if v >= x-.0001 {
			f = x
		}
	}
	return f
}
