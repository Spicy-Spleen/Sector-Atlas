package main

import (
	_ "embed"
	"encoding/json"
	"os"
)

//go:embed guide.json
var guideJSON []byte

func loadRules(extra string) []rule {
	var out []rule
	read := func(b []byte) {
		var g struct{ Rules []rule }
		if json.Unmarshal(b, &g) == nil {
			out = append(out, g.Rules...)
		}
	}
	if extra != "" {
		if b, err := os.ReadFile(extra); err == nil {
			read(b)
		}
	}
	read(guideJSON)
	return out
}
