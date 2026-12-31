package main

import (
	"math"
	"regexp"
	"sort"
	"strings"
)

// What a weapon is for, and whether it stands out, for any mod and without a list of weapons.
//
// Its job comes from its damage type. Gold is for the top of its size and slot type by what its makers ask for it, but
// only if it also hits hard for the ordnance points it takes. Tested against an experienced player's grades, that kept
// every weapon he calls bad out of the gold. The numbers cannot tell a bad weapon from a good one, so there is no color
// for bad.

type arm struct {
	Name  string   `json:"n"`
	Job   string   `json:"j"` // shield, armor, all, hull or pd
	Size  string   `json:"z"`
	Kind  string   `json:"k"`
	Gold  bool     `json:"t,omitempty"`
	Flux  bool     `json:"x,omitempty"` // needs more flux than the damage it does
	Draw  float64  `json:"f,omitempty"` // flux a second
	Shots int      `json:"a,omitempty"` // fires this often, and is then empty for the rest of the battle
	Short bool     `json:"c,omitempty"`
	Shop  bool     `json:"s,omitempty"` // shops never sell it
	Also  bool     `json:"p,omitempty"` // shoots missiles too when nothing else is near
	Emp   bool     `json:"e,omitempty"`
	OP    float64  `json:"o"`
	Range float64  `json:"r"`
	DPS   float64  `json:"d,omitempty"`
	Hit   float64  `json:"h,omitempty"` // a missile: the damage of one shot
	Pics  []string `json:"i,omitempty"`
	Each  float64  `json:"u,omitempty"` // damage of one hit, or of all the missiles it fires at once
	Turn  float64  `json:"w,omitempty"` // degrees a second
	Home  string   `json:"g,omitempty"` // a missile: how well it follows its target, in its makers' words
	Does  string   `json:"m,omitempty"` // what is special about it, in its makers' words
	Among []int    `json:"q,omitempty"` // damage, range, flux for its damage, turning and one hit: how many in 100 base game weapons of its size and slot it beats, -1 unknown

	price, punch, draw float64
}

var reHint = regexp.MustCompile(`[A-Z_]+`)

func (g *gameData) armRow(r map[string]string) {
	w, ok := g.guns[r["id"]]
	op := num(r["OPs"])
	if !ok || op < 0 || slotPoints[w.size] == 0 || w.kind != "BALLISTIC" && w.kind != "ENERGY" && w.kind != "MISSILE" {
		return
	}
	a := arm{Name: r["name"], Size: strings.ToLower(w.size), Kind: strings.ToLower(w.kind), OP: op, Range: num(r["range"]), Pics: w.pics, Shop: reNoShop.MatchString(r["tags"]), Emp: num(r["emp"]) >= 100}
	pd := false
	for _, h := range reHint.FindAllString(r["hints"], -1) {
		switch h {
		case "SYSTEM":
			a.OP = 0 // welded into a ship. It counts for what that ship can do, and is never judged
		case "PD", "PD_ONLY":
			pd = true
		case "PD_ALSO":
			a.Also = true
		}
	}
	switch {
	case pd:
		a.Job = "pd"
	case r["type"] == "KINETIC":
		a.Job = "shield"
	case r["type"] == "HIGH_EXPLOSIVE":
		a.Job = "armor"
	case r["type"] == "FRAGMENTATION":
		a.Job = "hull"
	default:
		a.Job = "all"
	}
	burst := math.Max(1, num(r["burst size"]))
	cycle := math.Max(.05, num(r["chargeup"])+num(r["chargedown"])+(burst-1)*num(r["burst delay"]))
	hit := num(r["damage/second"])
	if hit > 0 { // a beam. One with a pause between its bursts does less over time
		if num(r["burst size"]) > 0 && num(r["chargedown"]) > 0 {
			hit *= burst / (burst + num(r["chargeup"]) + num(r["chargedown"]))
		}
		a.draw = num(r["energy/second"])
	} else {
		hit = num(r["damage/shot"]) * burst / cycle
	}
	if a.draw == 0 {
		a.draw = num(r["energy/shot"]) * burst / cycle
	}
	a.DPS, a.Draw, a.punch = math.Round(hit), math.Round(a.draw), hit/math.Max(1, op)
	if a.Kind == "missile" {
		a.Hit = num(r["damage/shot"])
		a.Home, a.Each = strings.TrimSpace(r["trackingStr"]), math.Round(a.Hit*burst)
	} else {
		a.Each, a.Turn = num(r["damage/shot"]), num(r["turn rate"])
	}
	a.Does = fill(r["customPrimary"], r["customPrimaryHL"])
	a.price = 1.077*math.Log(op+1) + .109*math.Log(num(r["base value"])+100)
	if n := num(r["ammo"]); n > 0 && num(r["ammo/sec"]) == 0 && n/burst <= 20 {
		a.Shots = int(math.Ceil(n / burst))
	}
	a.Short = a.Kind != "missile" && a.Job != "pd" && a.Range > 0 && a.Range <= 450
	g.Arms[r["id"]] = a
}

// fill puts the numbers into a weapon's own description. The files keep them apart, as "%s" and a list
func fill(text, parts string) string {
	text = strings.Join(strings.Fields(text), " ")
	for _, p := range strings.Split(parts, "|") {
		text = strings.Replace(text, "%s", strings.TrimSpace(p), 1)
	}
	text = strings.ReplaceAll(text, "%%", "%")
	if strings.Contains(text, "%s") {
		return ""
	}
	if len(text) > 260 { // whole sentences only
		i := strings.LastIndex(text[:260], ". ")
		if i < 40 {
			return ""
		}
		text = text[:i+1]
	}
	return text
}

// beats says how many in 100 of the sorted list are below v. Equal ones count half, so a typical one comes out in the middle
func beats(l []float64, v float64) int {
	if len(l) < 4 || v <= 0 {
		return -1
	}
	lo, hi := sort.SearchFloat64s(l, v-1e-9), sort.SearchFloat64s(l, v+1e-9)
	return int(math.Round(50 * float64(lo+hi) / float64(len(l))))
}

func (a arm) hurt() float64 {
	if a.Kind == "missile" {
		return a.Each
	}
	return a.DPS
}

// cost is the flux it takes for each point of damage
func (a arm) cost() float64 { return a.draw / math.Max(1, a.punch*math.Max(1, a.OP)) }

func (g *gameData) judgeArms(core map[string]arm) {
	type bar struct{ price, punch, draw, hurt, reach, turn, each, cost []float64 }
	by := map[string]*bar{}
	for _, a := range core {
		if a.Shop || a.OP <= 0 {
			continue // the rare finds of the late game stand out by themselves, and would set the bar out of reach
		}
		k := a.Size + a.Kind
		if by[k] == nil {
			by[k] = &bar{}
		}
		b := by[k]
		b.price, b.punch = append(b.price, a.price), append(b.punch, a.punch)
		b.hurt, b.reach = append(b.hurt, a.hurt()), append(b.reach, a.Range)
		if a.Kind != "missile" {
			b.draw, b.turn = append(b.draw, a.draw), append(b.turn, a.Turn)
			b.each = append(b.each, a.Each)
			b.cost = append(b.cost, a.cost())
		}
	}
	for _, b := range by {
		sort.Float64s(b.price)
		sort.Float64s(b.punch)
		sort.Float64s(b.draw)
		sort.Float64s(b.hurt)
		sort.Float64s(b.reach)
		sort.Float64s(b.turn)
		sort.Float64s(b.each)
		sort.Float64s(b.cost)
	}
	for id, a := range g.Arms {
		if b := by[a.Size+a.Kind]; b != nil && len(b.price) > 3 && a.OP > 0 {
			below := float64(sort.SearchFloat64s(b.price, a.price-1e-9)) / float64(len(b.price))
			// a big gun always draws more than a small one, so both: a lot for its size, and more than the damage it does
			a.Flux = a.Kind != "missile" && a.DPS >= 10 && a.draw >= 1.1*a.punch*a.OP-1e-9 && a.draw >= pct(b.draw, .5)
			a.Among = []int{beats(b.hurt, a.hurt()), beats(b.reach, a.Range), beats(b.cost, a.cost()), beats(b.turn, a.Turn), beats(b.each, a.Each)}
			a.Gold = below >= .7 && a.punch >= pct(b.punch, .5) && !a.Flux
		}
		g.Arms[id] = a
	}
}
