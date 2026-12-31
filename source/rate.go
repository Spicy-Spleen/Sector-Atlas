package main

import (
	"io/fs"
	"maps"
	"math"
	"os"
	"path/filepath"
	"regexp"
	"slices"
	"sort"
	"strings"
)

// How strong a ship is, for any mod, without a list of ships.
//
// The base game's own ships show what a set of numbers usually costs in deployment points. The app learns that from
// the player's own copy of the game, then reads any other ship the same way: a ship that is worth far more points than
// it costs, or that stands far above the base game's ships of its size, is overpowered.
// Special abilities are not numbers. The cost its maker asks is the only hint of those, so a high cost counts too.

type stat struct {
	name, pic, size, shield, hints  string
	hp, armor, flux, vent, op, bays float64
	speed, arc, eff, dp, month      float64
	cargo, fuel, crew               float64
	turn                            float64
	system                          string
	slots                           map[string]slot
	skin                            bool
	guns                            map[string]string // the weapons welded into it, by slot
	perks                           []string          // the hullmods welded into it
	tags, alt                       string            // alt is the designation
	wings                           float64           // fighters that are built in and cannot be changed
	built                           float64           // what its welded guns are worth, in slot points
}

// slot is one weapon mount: its worth, and whether it can fire ahead and turn
type slot struct {
	p            float64
	ahead, turns bool
}

// gun is a weapon that can be welded into a ship
type gun struct {
	size, kind string
	dps        float64
	pd         bool
	pics       []string
}

// rating is what the page shows
type rating struct {
	Score float64  `json:"v,omitempty"`  // how good it is on autopilot, before any cut
	Tier  int      `json:"t"`            // 0 grey, 1 blue, 2 gold, 3 past anything in the base game
	Cost  float64  `json:"d"`            // deployment points
	Worth float64  `json:"w,omitempty"`  // the points its numbers are worth, when that is far more than it costs
	Power float64  `json:"p,omitempty"`  // raw strength, to rank it in the fleet
	Times float64  `json:"x,omitempty"`  // a hauler, against a typical one
	Why   []string `json:"y,omitempty"`  // what stands out
	Huge  bool     `json:"g,omitempty"`  // far bigger numbers than any base game ship of its size
	Guess bool     `json:"u,omitempty"`  // its system is unknown
	Bays  bool     `json:"b,omitempty"`  // much of it depends on the fighters
	Parts bool     `json:"m,omitempty"`  // has extra parts that are not counted
	Hauls string   `json:"h,omitempty"`  // a hauler: what it carries
	Load  float64  `json:"l,omitempty"`  // a hauler: how much of it
	Per   float64  `json:"lp,omitempty"` // what a typical base game hauler carries for each supply it uses
	Most  float64  `json:"lm,omitempty"` // what the biggest base game hauler carries
	Ship  string   `json:"ln,omitempty"` // and its name
	Wings int      `json:"a,omitempty"`  // fighters that are built in
	Shop  bool     `json:"s,omitempty"`  // shops never sell it
	Perk  string   `json:"k,omitempty"`  // a rare hullmod that is welded in, which the app cannot measure
}

var (
	reSlotID   = regexp.MustCompile(`"?id"?\s*:\s*"([^"]+)"`)
	reSlotType = regexp.MustCompile(`"?type"?\s*:\s*"([^"]+)"`)
	reSlotSize = regexp.MustCompile(`"?size"?\s*:\s*"([^"]+)"`)
	reObj      = regexp.MustCompile(`(?s)\{(.*?)\}`)
	reQuoted   = regexp.MustCompile(`"([^"]+)"`)
	reChanges  = regexp.MustCompile(`"?weaponSlotChanges"?\s*:\s*\{`)
	reChange   = regexp.MustCompile(`"([^"]+)"\s*:\s*\{([^{}]*)\}`)
	reWelded   = regexp.MustCompile(`builtInWeapons"?\s*:\s*\{([^{}]*)\}`)
	rePair     = regexp.MustCompile(`"?([^",:{}\s]+)"?\s*:\s*"?([^",:{}\s]+)`)
	reNoShop   = regexp.MustCompile(`\bno_sell\b|\brestricted\b`)
	reNotWar   = regexp.MustCompile(`CIVILIAN|STATION|UNDER_PARENT|MODULE\b`)
	reDrone    = regexp.MustCompile(`UNBOARDABLE`)
	slotPoints = map[string]float64{"SMALL": 1, "MEDIUM": 2.2, "LARGE": 4.8}
	sizes      = []string{"FRIGATE", "DESTROYER", "CRUISER", "CAPITAL_SHIP"}
)

// list gives what is between the brackets after a key. The files are not quite JSON.
func list(b, key string) string {
	m := regexp.MustCompile(`"?\b` + key + `"?\s*:\s*\[`).FindStringIndex(b)
	if m == nil {
		return ""
	}
	from := m[1] - 1
	depth := 0
	for k := from; k < len(b); k++ {
		switch b[k] {
		case '[', '{':
			depth++
		case ']', '}':
			if depth--; depth == 0 {
				return b[from+1 : k]
			}
		}
	}
	return ""
}

func field(b, key string) string {
	m := regexp.MustCompile(`"?\b` + key + `"?\s*:\s*"?([^",\n}]+)`).FindStringSubmatch(b)
	if m == nil {
		return ""
	}
	return strings.TrimSpace(m[1])
}

func (g *gameData) statRow(r map[string]string) {
	o := g.stats[r["id"]]
	s := stat{guns: o.guns, perks: o.perks, wings: o.wings, tags: r["tags"], pic: o.pic, size: o.size, slots: o.slots, name: r["name"], alt: r["designation"], shield: strings.ToUpper(r["shield type"]), hints: r["hints"],
		hp: num(r["hitpoints"]), armor: num(r["armor rating"]), flux: num(r["max flux"]), vent: num(r["flux dissipation"]), op: num(r["ordnance points"]), bays: num(r["fighter bays"]),
		speed: num(r["max speed"]), arc: num(r["shield arc"]), eff: num(r["shield efficiency"]), dp: num(r["supplies/rec"]), month: num(r["supplies/mo"]), turn: num(r["max turn rate"]), system: r["system id"],
		cargo: num(r["cargo"]), fuel: num(r["fuel"]), crew: num(r["max crew"]) - num(r["min crew"])}
	g.stats[r["id"]] = s
}

func mount(b, kind string) slot {
	arc, at := num(field(b, "arc")), num(field(b, "angle"))
	off := math.Abs(math.Mod(math.Mod(at+180, 360)+360, 360) - 180)
	return slot{slotPoints[field(b, "size")], kind != "MISSILE" && off <= arc/2+10, field(b, "mount") == "TURRET"}
}

func (g *gameData) statShip(id, pic, size string, file []byte) {
	b := string(reComment.ReplaceAll(file, nil))
	s := g.stats[id]
	s.pic, s.size, s.slots = pic, size, map[string]slot{}
	for _, o := range reObj.FindAllStringSubmatch(list(b, "weaponSlots"), -1) {
		switch t := sub1(reSlotType, []byte(o[1])); t {
		case "DECORATIVE", "LAUNCH_BAY", "SYSTEM", "STATION_MODULE", "BUILT_IN":
		default:
			s.slots[sub1(reSlotID, []byte(o[1]))] = mount(o[1], t)
		}
	}
	s.guns, s.perks, s.wings = welded(b), quoted(list(b, "builtInMods")), float64(len(quoted(list(b, "builtInWings"))))
	g.stats[id] = s
}

func quoted(b string) (out []string) {
	for _, x := range reQuoted.FindAllStringSubmatch(b, -1) {
		out = append(out, x[1])
	}
	return
}

func welded(b string) map[string]string {
	m := map[string]string{}
	if x := reWelded.FindStringSubmatch(b); x != nil {
		for _, p := range rePair.FindAllStringSubmatch(x[1], -1) {
			m[p[1]] = p[2]
		}
	}
	return m
}

// gunRow and gunFiles note how hard every weapon hits, its size and its kind
func (g *gameData) gunRow(r map[string]string) {
	w := g.guns[r["id"]]
	w.dps, w.pd = num(r["damage/second"]), false
	if w.dps <= 0 {
		n := math.Max(1, num(r["burst size"]))
		w.dps = num(r["damage/shot"]) * n / math.Max(.05, num(r["chargeup"])+num(r["chargedown"])+(n-1)*num(r["burst delay"]))
	}
	for _, h := range strings.Split(r["hints"], ",") {
		w.pd = w.pd || strings.TrimSpace(h) == "PD" || strings.TrimSpace(h) == "PD_ONLY"
	}
	g.guns[r["id"]] = w
}

func (g *gameData) gunFiles(dir string) {
	filepath.WalkDir(dir, func(p string, d fs.DirEntry, err error) error {
		if err != nil || d.IsDir() || strings.ToLower(filepath.Ext(p)) != ".wpn" {
			return nil
		}
		if b, err := os.ReadFile(p); err == nil {
			s := string(reComment.ReplaceAll(b, nil))
			id := first(field(s, "id"), strings.TrimSuffix(d.Name(), filepath.Ext(p)))
			w := g.guns[id]
			// a mod may change only a few lines of a weapon, and the game keeps the rest
			w.size, w.kind = first(field(s, "size"), w.size), first(field(s, "type"), w.kind)
			if v := field(s, "turretSprite"); v != "" {
				w.pics = []string{strings.ReplaceAll(v, "\\", "/")}
				if v := field(s, "turretGunSprite"); v != "" {
					w.pics = append(w.pics, strings.ReplaceAll(v, "\\", "/"))
				}
			}
			g.guns[id] = w
		}
		return nil
	})
}

// fit counts the welded guns. A gun that hits as hard as a usual base game gun of its size is worth its slot, and it
// costs no ordnance points. Missiles are left out, since most run dry, and point defense counts for half.
func fit(all map[string]stat, guns map[string]gun, usual map[string]float64) {
	for id, s := range all {
		s.built = 0
		for _, k := range s.guns {
			w := guns[k]
			if u := usual[w.size]; u > 0 && w.dps > 0 && (w.kind == "BALLISTIC" || w.kind == "ENERGY" || w.kind == "HYBRID") {
				v := slotPoints[w.size] * math.Min(1.5, w.dps/u)
				if w.pd {
					v /= 2
				}
				s.built += v
			}
		}
		all[id] = s
	}
}

func usualGuns(guns map[string]gun) map[string]float64 {
	v, out := map[string][]float64{}, map[string]float64{}
	for _, w := range guns {
		if w.dps > 0 && !w.pd && (w.kind == "BALLISTIC" || w.kind == "ENERGY") {
			v[w.size] = append(v[w.size], w.dps)
		}
	}
	for z, l := range v {
		sort.Float64s(l)
		out[z] = pct(l, .5)
	}
	return out
}

// withSkins gives every ship, the ones in a new coat included
func withSkins(in map[string]stat, skins []string) map[string]stat {
	out := make(map[string]stat, len(in)+len(skins))
	for k, v := range in {
		out[k] = v
	}
	for _, b := range skins {
		s, ok := in[field(b, "baseHullId")]
		if !ok {
			continue
		}
		s.skin = true
		s.name, s.pic = first(field(b, "hullName"), s.name), first(strings.ReplaceAll(field(b, "spriteName"), "\\", "/"), s.pic)
		for k, p := range map[string]*float64{"ordnancePoints": &s.op, "suppliesToRecover": &s.dp, "suppliesPerMonth": &s.month, "fighterBays": &s.bays} {
			if v := field(b, k); v != "" {
				*p = num(v)
			}
		}
		if gone := reQuoted.FindAllStringSubmatch(list(b, "removeWeaponSlots"), -1); gone != nil {
			m := map[string]slot{}
			for k, v := range s.slots {
				m[k] = v
			}
			for _, x := range gone {
				delete(m, x[1])
			}
			s.slots = m
		}
		gone, add := quoted(list(b, "removeBuiltInWeapons")), welded(b)
		if len(gone)+len(add) > 0 {
			m := map[string]string{}
			for k, v := range s.guns {
				if !slices.Contains(gone, k) {
					m[k] = v
				}
			}
			maps.Copy(m, add)
			s.guns = m
		}
		drop := quoted(list(b, "removeBuiltInMods"))
		s.perks = slices.DeleteFunc(append(slices.Clone(s.perks), quoted(list(b, "builtInMods"))...), func(k string) bool { return slices.Contains(drop, k) })
		s.wings = math.Max(0, s.wings+float64(len(quoted(list(b, "builtInWings")))-len(quoted(list(b, "removeBuiltInWings")))))
		if v := list(b, "tags"); v != "" {
			s.tags = v
		}
		if v := field(b, "systemId"); v != "" {
			s.system = v
		}
		if m := reChanges.FindStringIndex(b); m != nil {
			n := map[string]slot{}
			for k, v := range s.slots {
				n[k] = v
			}
			for _, x := range reChange.FindAllStringSubmatch(b[m[1]:], -1) {
				o, ok := n[x[1]]
				if !ok {
					continue
				}
				if v := field(x[2], "size"); v != "" {
					o.p = slotPoints[v]
				}
				if v := field(x[2], "mount"); v != "" {
					o.turns = v == "TURRET"
				}
				if field(x[2], "type") == "MISSILE" {
					o.ahead = false
				}
				n[x[1]] = o
			}
			s.slots = n
		}
		for _, x := range reQuoted.FindAllStringSubmatch(list(b, "removeHints"), -1) {
			s.hints = strings.ReplaceAll(s.hints, x[1], "")
		}
		for _, x := range reQuoted.FindAllStringSubmatch(list(b, "addHints"), -1) {
			s.hints += "," + x[1]
		}
		out[field(b, "skinHullId")] = s
	}
	return out
}

// lift is what its fighters are worth, in bays. Built-in ones are mostly mining drones and the like, and you cannot swap
// them for better ones, so each counts for a third of a free bay
func (s stat) lift() float64 {
	fixed := math.Min(s.wings, s.bays)
	return s.bays - fixed*2/3
}

func (s stat) sized() bool {
	return s.size == sizes[0] || s.size == sizes[1] || s.size == sizes[2] || s.size == sizes[3]
}
func (s stat) war() bool {
	return s.sized() && s.dp > 0 && s.op > 0 && len(s.slots) > 0 && !reNotWar.MatchString(s.hints)
}

const nf = 8

type scale struct {
	mid, wide [nf]float64
	w         [nf + 1]float64
	speed     map[string]float64
	power     map[string][]float64 // every base game warship of a size, weakest first
	haul      map[string]float64   // what a typical base game hauler carries for each supply it eats
	big       map[string]stat      // the base game hauler that carries the most of each kind
	value     map[string][]float64 // how good each base game warship of a size is on autopilot, worst first
	mean, dev map[string][nt]float64
	least     map[string][nt]float64
	most      map[string][nt]float64
	ai        map[string]string // what the autopilot is told a system is for
}

func (c *scale) read(s stat) (f [nf]float64) {
	slots := s.built
	for _, v := range s.slots {
		slots += v.p
	}
	tough := s.hp + s.armor*6
	phase := 0.0
	eff := s.eff
	if eff <= 0 {
		eff = 1
	}
	arc := s.arc
	if arc <= 0 {
		arc = 180
	}
	switch s.shield {
	case "PHASE":
		tough += s.flux
		phase = 1
	case "FRONT", "OMNI":
		tough += s.flux / math.Max(.2, eff) * .6 * (.6 + .4*math.Min(360, arc)/360)
	}
	return [nf]float64{math.Log(tough + 1), math.Log(s.vent + 1), math.Log(s.flux + 1), math.Log(s.op + 10), math.Log(slots + 1), math.Log1p(s.lift()), math.Log((s.speed + 20) / (c.speed[s.size] + 20)), phase}
}

// worth is the deployment points the numbers of a ship would cost in the base game
func (c *scale) worth(s stat) float64 {
	f, y := c.read(s), c.w[nf]
	for i := range f {
		y += c.w[i] * (f[i] - c.mid[i]) / c.wide[i]
	}
	return math.Exp(y)
}

// What makes a ship good on autopilot for its cost. The weights were tuned until the order of the base game's ships
// matched what experienced players say about them, and tested on ship families that were left out of the tuning.
// Hull, armor, speed and the size of its guns were tried too, and did not help on top of these.
// The twelfth, welded guns, could not be tuned: only a few base game ships have them. Its weight is a careful guess.
const nt = 12

var (
	traits = [nt]string{"shield", "tight", "pool", "arc", "turn", "turret", "bays", "phase", "dash", "guard", "cost", "welded"}
	weight = [nt]float64{.28116, .19993, .14439, .36079, .1661, .30915, .51111, .11326, -.15892, .72007, .60582, .6}
	guards = map[string]bool{"FORTRESS_SHIELD": true, "DAMPER_FIELD": true, "TEMPORAL_SHELL": true}
	dashes = map[string]bool{"BURN_DRIVE": true, "BURN_DRIVE_TOGGLE": true}
)

func (c *scale) traits(s stat) (f [nt]float64) {
	eff := s.eff
	if eff <= 0 {
		eff = 1
	}
	if s.shield == "FRONT" || s.shield == "OMNI" {
		f[0], f[1], f[2], f[3] = 1, 1/math.Max(.2, eff), math.Log((s.flux+1)/math.Max(.2, eff)/s.dp), math.Min(360, s.arc)/360
	} else {
		f[2] = math.Log((s.flux+1)/s.dp) - 1.2
	}
	f[4] = math.Log(s.turn + 5)
	ahead, turns := 0.0, 0.0
	for _, m := range s.slots {
		if m.ahead {
			ahead += m.p
			if m.turns {
				turns += m.p
			}
		}
	}
	f[5] = turns / math.Max(1, ahead)
	f[6] = s.lift() / math.Sqrt(s.dp)
	if s.shield == "PHASE" {
		f[7] = 1
	}
	if dashes[c.ai[s.system]] {
		f[8] = 1
	}
	if guards[c.ai[s.system]] {
		f[9] = 1
	}
	f[10] = math.Log(s.dp)
	f[11] = s.built / math.Max(1, ahead+s.built)
	return
}

// grade places a ship between the worst (0) and the best (1) base game warship of its size.
// Numbers past anything in the base game count as its limit, so one wild number cannot carry a modded ship.
func (c *scale) grade(s stat) (float64, float64, [nt]float64) {
	f, y := c.traits(s), 0.0
	for i := range f {
		if i < nt-1 { // most sizes have no base game ship with welded guns, so there is no limit to go by
			f[i] = math.Max(c.least[s.size][i], math.Min(c.most[s.size][i], f[i]))
		}
		y += weight[i] * f[i]
	}
	return share(c.value[s.size], y), y, f
}

// share is the part of a list that is worse than y
func share(v []float64, y float64) float64 {
	return float64(sort.SearchFloat64s(v, y-1e-9)) / float64(max(1, len(v)-1))
}

// why names what stands out most, good or bad
func (c *scale) why(s stat, f [nt]float64, gold bool) (out []string) {
	m, d := c.mean[s.size], c.dev[s.size]
	z := func(i int) float64 { return (f[i] - m[i]) / math.Max(.05, d[i]) }
	var good, bad []string
	if f[11] >= .25 {
		good = append(good, "welded")
	}
	if f[9] > 0 {
		good = append(good, "guard")
	}
	switch {
	case f[7] > 0:
		good = append(good, "phase")
	case f[0] == 0:
		bad = append(bad, "bare")
	default:
		k := (weight[1]*(f[1]-m[1]) + weight[2]*(f[2]-m[2])) / math.Max(.05, weight[1]*d[1]+weight[2]*d[2])
		if k > .5 {
			good = append(good, "shield")
		} else if k < -.5 {
			bad = append(bad, "thin")
		}
		if f[3] >= .95 {
			good = append(good, "round")
		}
	}
	if f[5] < .35 {
		bad = append(bad, "fixed")
	} else if z(5) > .8 {
		good = append(good, "turrets")
	}
	if f[8] > 0 {
		bad = append(bad, "dash")
	}
	if z(4) < -1 {
		bad = append(bad, "slow")
	}
	if gold {
		out = append(good, bad...)
	} else {
		out = append(bad, good...)
	}
	return out[:min(2, len(out))]
}

// a high cost for modest numbers means its strength is in something the numbers do not show
func (c *scale) strength(s stat) float64 {
	w := c.worth(s)
	if w < s.dp {
		return math.Sqrt(w * s.dp)
	}
	return w
}

func pct(v []float64, p float64) float64 {
	if len(v) == 0 {
		return 0
	}
	x := p * float64(len(v)-1)
	i := int(x)
	if i+1 >= len(v) {
		return v[len(v)-1]
	}
	return v[i] + (v[i+1]-v[i])*(x-float64(i))
}

func (s stat) load(kind string) float64 {
	switch kind {
	case "cargo":
		return s.cargo
	case "fuel":
		return s.fuel
	}
	return s.crew
}

func (s stat) hauls() (string, float64) {
	if s.month <= 0 {
		return "", 0
	}
	c, f, p := s.cargo/300, s.fuel/300, s.crew/300
	switch {
	case c >= f && c >= p:
		return "cargo", s.cargo / s.month
	case f >= p:
		return "fuel", s.fuel / s.month
	}
	return "crew", s.crew / s.month
}

// learn reads the base game's ships. Its files come from the player's own copy, so it follows every game version.
func learn(core map[string]stat, ai map[string]string) *scale {
	c := &scale{ai: ai, big: map[string]stat{}, value: map[string][]float64{}, mean: map[string][nt]float64{}, dev: map[string][nt]float64{}, least: map[string][nt]float64{}, most: map[string][nt]float64{}, speed: map[string]float64{}, power: map[string][]float64{}, haul: map[string]float64{}}
	ids := make([]string, 0, len(core))
	for id := range core {
		ids = append(ids, id)
	}
	sort.Strings(ids)
	var war []stat
	seen := map[[nf + 1]float64]bool{}
	carry := map[string][]float64{}
	for _, id := range ids {
		s := core[id]
		if s.name == "" {
			continue // the Omega ships and the like stand outside the usual range, and must not set it
		}
		if s.war() && !reDrone.MatchString(s.hints) {
			var k [nf + 1]float64
			f := (&scale{speed: map[string]float64{}}).read(s)
			copy(k[:], f[:])
			k[nf] = s.dp
			if !seen[k] { // the same ship in another coat of paint counts once
				seen[k] = true
				war = append(war, s)
			}
		} else if s.sized() && !s.skin && strings.Contains(s.hints, "CIVILIAN") {
			if h, v := s.hauls(); v > 0 {
				carry[h] = append(carry[h], v)
				if s.load(h) > c.big[h].load(h) {
					c.big[h] = s
				}
			}
		}
	}
	if len(war) < 30 {
		return nil
	}
	for h, v := range carry {
		sort.Float64s(v)
		c.haul[h] = pct(v, .5)
	}
	for _, z := range sizes {
		var v []float64
		for _, s := range war {
			if s.size == z {
				v = append(v, s.speed)
			}
		}
		sort.Float64s(v)
		c.speed[z] = pct(v, .5)
	}
	n := float64(len(war))
	X := make([][nf + 1]float64, len(war))
	for i, s := range war {
		f := c.read(s)
		copy(X[i][:], f[:])
		X[i][nf] = 1
	}
	for j := 0; j < nf; j++ {
		for i := range X {
			c.mid[j] += X[i][j] / n
		}
		for i := range X {
			c.wide[j] += (X[i][j] - c.mid[j]) * (X[i][j] - c.mid[j]) / n
		}
		c.wide[j] = math.Max(1e-6, math.Sqrt(c.wide[j]))
		for i := range X {
			X[i][j] = (X[i][j] - c.mid[j]) / c.wide[j]
		}
	}
	// least squares, where a better number can never make a ship worth less
	var A [nf + 1][nf + 1]float64
	var b [nf + 1]float64
	for i := range X {
		y := math.Log(war[i].dp)
		for j := range b {
			b[j] += X[i][j] * y / n
			for k := range b {
				A[j][k] += X[i][j] * X[i][k] / n
			}
		}
	}
	for j := 0; j < nf; j++ {
		A[j][j] += .002
	}
	for t := 0; t < 300; t++ {
		for j := range b {
			r := b[j]
			for k := range b {
				r -= A[j][k] * c.w[k]
			}
			c.w[j] += r / A[j][j]
			if j < nf {
				c.w[j] = math.Max(0, c.w[j])
			}
		}
	}
	for _, z := range sizes {
		var m, d, lo, hi [nt]float64
		k := 0.0
		for i := range lo {
			lo[i], hi[i] = math.Inf(1), math.Inf(-1)
		}
		for _, s := range war {
			if s.size == z {
				k++
				for i, v := range c.traits(s) {
					m[i], lo[i], hi[i] = m[i]+v, math.Min(lo[i], v), math.Max(hi[i], v)
				}
			}
		}
		for i := range m {
			m[i] /= math.Max(1, k)
		}
		for _, s := range war {
			if s.size == z {
				y := 0.0
				for i, v := range c.traits(s) {
					d[i] += (v - m[i]) * (v - m[i]) / k
					y += weight[i] * v
				}
				c.value[z] = append(c.value[z], y)
			}
		}
		for i := range d {
			d[i] = math.Sqrt(d[i])
		}
		c.mean[z], c.dev[z], c.least[z], c.most[z] = m, d, lo, hi
		sort.Float64s(c.value[z])
	}
	for _, s := range war {
		c.power[s.size] = append(c.power[s.size], c.strength(s))
	}
	for _, v := range c.power {
		sort.Float64s(v)
	}
	return c
}

func step(v float64, at ...float64) int {
	n := 0
	for _, a := range at {
		if v >= a {
			n++
		}
	}
	return n
}

func r1(v float64) float64 { return math.Round(v*10) / 10 }

func (c *scale) rate(s stat) (r rating, ok bool) {
	r = rating{Cost: s.dp, Parts: strings.Contains(s.hints, "SHIP_WITH_MODULES")}
	if s.war() {
		v := c.power[s.size]
		if len(v) == 0 {
			return r, false
		}
		w, p := c.worth(s), c.strength(s)
		q, y, f := c.grade(s)
		r.Tier, r.Power, r.Bays, r.Score = 1, r1(p), s.bays-math.Min(s.wings, s.bays) >= 2, math.Round(y*1000)/1000
		r.Wings = int(math.Min(s.wings, s.bays))
		// one yardstick for every ship, mods or not: the base game's own ships of that size
		top := c.value[s.size]
		if q < .2 {
			r.Tier = 0
		} else if y > top[len(top)-1]+1e-9 {
			r.Tier = 3
		} else if q >= .72 {
			r.Tier = 2
		}
		what := c.ai[s.system]
		r.Guess = s.system != "" && (what == "" || what == "CUSTOM" || what == "NONE")
		// the two ways a mod goes past the base game: far too cheap for its numbers, or numbers no ship of its size has
		if w/s.dp >= 1.5 {
			r.Tier, r.Worth = 3, math.Round(w)
		} else if w > v[len(v)-1]*1.15 {
			r.Tier, r.Huge = 3, true
		}
		if r.Tier == 0 && (r.Guess || r.Parts || f[7] > 0) {
			r.Tier = 1 // never talk a ship down over something the app cannot see: an unknown system, extra parts, or how well a cloak is used
		}
		r.Why = c.why(s, f, r.Tier >= 2)
		return r, true
	}
	if h, v := s.hauls(); s.sized() && v > 0 && strings.Contains(s.hints, "CIVILIAN") && !strings.Contains(s.hints, "UNDER_PARENT") && c.haul[h] > 0 {
		x := v / c.haul[h]
		r.Hauls, r.Times, r.Tier = h, r1(x), step(x, .7, 1.4)
		b := c.big[h]
		r.Load, r.Per, r.Most, r.Ship = s.load(h), math.Round(c.haul[h]*10)/10, b.load(h), b.name
		if r.Load >= 1.5*r.Most && x >= .7 { // no base game hauler comes close, and it does not eat you alive for it
			r.Tier = 3
		}
		return r, true
	}
	return r, false
}

// systemFiles notes what each ship system tells the autopilot it is for. That is the maker's own word on what it does.
func (g *gameData) systemFiles(dir string) {
	filepath.WalkDir(dir, func(p string, d fs.DirEntry, err error) error {
		if err != nil || d.IsDir() || strings.ToLower(filepath.Ext(p)) != ".system" {
			return nil
		}
		if b, err := os.ReadFile(p); err == nil {
			s := string(reComment.ReplaceAll(b, nil))
			id := first(field(s, "id"), strings.TrimSuffix(d.Name(), filepath.Ext(p)))
			g.systems[id] = first(field(s, "aiType"), g.systems[id])
		}
		return nil
	})
}

// rates gives every ship of the game and its mods, by picture and name, which is how the page knows a ship
func (g *gameData) rates() map[string][]rating {
	usual := usualGuns(g.coreGuns)
	core, all := withSkins(g.coreStats, g.coreSkins), withSkins(g.stats, g.rawSkins)
	fit(core, g.guns, usual)
	fit(all, g.guns, usual)
	c := learn(core, g.systems)
	out := map[string][]rating{}
	if c == nil {
		return out
	}
	// where the colors change, by size, so the page can see how far your upgrades lift a ship
	g.Cuts = map[string][3]float64{}
	for i, z := range sizes {
		v := c.value[z]
		at := func(p float64) float64 { return v[max(0, int(math.Ceil(p*float64(len(v)-1)))-1)] }
		g.Cuts[string(rune('1'+i))] = [3]float64{at(.2), at(.72), v[len(v)-1]}
	}
	ids, on := make([]string, 0, len(all)), map[string]map[string]bool{}
	for id, s := range all {
		ids = append(ids, id)
		for _, k := range s.perks {
			if on[k] == nil {
				on[k] = map[string]bool{}
			}
			on[k][s.name] = true
		}
	}
	sort.Strings(ids)
next:
	for _, id := range ids {
		s := all[id]
		s.name = first(s.name, s.alt) // the game shows a ship without a name by its designation, as with the Omega ships
		r, ok := c.rate(s)
		if !ok || s.name == "" {
			continue
		}
		r.Shop = reNoShop.MatchString(s.tags)
		// a perk that only a few ships of a mod are born with. One that sits on a whole fleet is nothing special
		for _, k := range s.perks {
			if n := g.Hullmods[k]; n != "" && g.coreMods[k] == "" && len(on[k]) <= 3 {
				r.Perk = n
				break
			}
		}
		k := s.pic + "|" + s.name
		for _, o := range out[k] {
			if o.Cost == r.Cost && o.Tier == r.Tier {
				continue next
			}
		}
		out[k] = append(out[k], r)
	}
	return out
}
