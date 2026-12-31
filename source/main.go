package main

import (
	"archive/zip"
	"bytes"
	"crypto/rand"
	_ "embed"
	"encoding/base64"
	"encoding/hex"
	"encoding/json"
	"errors"
	"fmt"
	"image"
	"image/png"
	"io"
	"net"
	"net/http"
	"os"
	"path/filepath"
	"regexp"
	"runtime"
	"runtime/debug"
	"sort"
	"strconv"
	"strings"
	"sync"
	"time"
)

const version = "1.0.0"

//go:embed alarm_danger.ogg
var alarmOgg []byte

//go:embed ui.html
var uiHTML string

type config struct {
	Root     string                     `json:"root"`
	Spoilers bool                       `json:"spoilers"`
	Done     map[string]map[string]bool `json:"done"`
	Trip     map[string][]string        `json:"trip"`
	Nav      json.RawMessage            `json:"nav,omitempty"`
}

type saveInfo struct {
	Dir  string `json:"dir"`
	Name string `json:"name"`
	When string `json:"when"`
	path string
	mod  time.Time
}

type server struct {
	mu      sync.Mutex
	cfg     config
	cfgPath string
	n       int
	bell    chan struct{}
	status  string
	data    *atlas
	pinned  string // a save the player picked; empty means follow the newest
	force   bool
	game    *gameData
	gameFor string
	token   string
	seen    time.Time
	live    json.RawMessage // last word from the Sector Atlas Link mod
	liveT   int64
	liveB   chan struct{}
	who     liveID
	dirs    []string // mods first, then the game: where art is looked up
}

func (s *server) saveCfg() {
	b, _ := json.MarshalIndent(s.cfg, "", " ")
	os.MkdirAll(filepath.Dir(s.cfgPath), 0o755)
	tmp := s.cfgPath + ".tmp"
	if os.WriteFile(tmp, b, 0o644) == nil {
		os.Rename(tmp, s.cfgPath)
	}
}

func (s *server) ring(status string, d *atlas) {
	s.mu.Lock()
	defer s.mu.Unlock()
	if status == s.status && d == nil {
		return
	}
	s.status = status
	if d != nil {
		s.data = d
	}
	s.n++
	close(s.bell)
	s.bell = make(chan struct{})
}

func isGame(p string) bool {
	a, e1 := os.Stat(filepath.Join(p, "saves"))
	b, e2 := os.Stat(filepath.Join(p, "starsector-core"))
	return e1 == nil && e2 == nil && a.IsDir() && b.IsDir()
}

// findGame looks beside the program first, then in the usual places.
func findGame() string {
	var try []string
	if e, err := os.Executable(); err == nil {
		d := filepath.Dir(e)
		for i := 0; i < 4; i++ {
			try = append(try, d)
			d = filepath.Dir(d)
		}
	}
	if d, err := os.Getwd(); err == nil {
		try = append(try, d)
	}
	for _, v := range []string{"ProgramFiles(x86)", "ProgramFiles"} {
		if p := os.Getenv(v); p != "" {
			try = append(try, filepath.Join(p, "Fractal Softworks", "Starsector"))
		}
	}
	if h, err := os.UserHomeDir(); err == nil {
		for _, sub := range []string{"Desktop", "Games", "Documents", ""} {
			ents, _ := os.ReadDir(filepath.Join(h, sub))
			for _, e := range ents {
				if e.IsDir() && strings.Contains(strings.ToLower(e.Name()), "starsector") {
					try = append(try, filepath.Join(h, sub, e.Name()))
				}
			}
		}
	}
	for _, p := range try {
		if isGame(p) {
			return p
		}
	}
	return ""
}

func listSaves(root string) (out []saveInfo) {
	ents, _ := os.ReadDir(filepath.Join(root, "saves"))
	for _, e := range ents {
		if !e.IsDir() || !strings.HasPrefix(e.Name(), "save_") {
			continue
		}
		for _, f := range []string{"campaign.xml", "campaign.zip"} {
			p := filepath.Join(root, "saves", e.Name(), f)
			if st, err := os.Stat(p); err == nil {
				nm := strings.TrimPrefix(e.Name(), "save_")
				if i := strings.LastIndex(nm, "_"); i > 0 {
					nm = nm[:i]
				}
				out = append(out, saveInfo{e.Name(), nm, st.ModTime().Format("Jan 2, 3:04 PM"), p, st.ModTime()})
				break
			}
		}
	}
	sort.Slice(out, func(i, j int) bool { return out[i].mod.After(out[j].mod) })
	return
}

func readSave(p string) ([]byte, error) {
	b, err := readShared(p)
	if err != nil {
		return nil, err
	}
	if bytes.HasPrefix(b, []byte("PK")) {
		z, err := zip.NewReader(bytes.NewReader(b), int64(len(b)))
		if err != nil || len(z.File) == 0 {
			return nil, errCut
		}
		f, err := z.File[0].Open()
		if err != nil {
			return nil, errCut
		}
		defer f.Close()
		return io.ReadAll(f)
	}
	if bytes.HasPrefix(b, []byte{0x28, 0xb5, 0x2f, 0xfd}) {
		return nil, errors.New("this save is packed in a way Sector Atlas cannot read yet (Zstandard, from the Prepatcher). Turn that off in its settings and save again")
	}
	return b, nil
}

func (s *server) load(sv saveInfo, root string) (err error) {
	defer func() {
		if r := recover(); r != nil {
			err = fmt.Errorf("something in this save was not what I expected (%v)", r)
		}
	}()
	b, err := readSave(sv.path)
	if err != nil {
		return err
	}
	if s.game == nil || s.gameFor != root {
		s.game, s.gameFor = loadGame(root), root
		s.mu.Lock()
		s.dirs = append(append([]string{}, s.game.Dirs[1:]...), s.game.Dirs[0])
		s.mu.Unlock()
	}
	x, err := parseXML(b)
	if err != nil {
		return err
	}
	exe, _ := os.Executable()
	a, err := build(x, s.game, loadRules(filepath.Join(filepath.Dir(exe), "guide.json")))
	if err != nil {
		return err
	}
	if a.Key == "" {
		a.Key = sv.Dir
	}
	a.Stamp = sv.mod.UnixNano() / 1e6
	s.adopt(sv.Dir, a.Key)
	a.Save, a.SavedAt, a.Mods, a.Warden = sv.Dir, sv.mod.Format("Monday 3:04 PM"), len(s.game.ModIDs), s.game.ModIDs["claude_cores"]
	s.ring("", a)
	return nil
}

// adopt moves ticks and the trip that older versions kept per save slot over to the playthrough
func (s *server) adopt(dir, key string) {
	s.mu.Lock()
	defer s.mu.Unlock()
	old, trip := s.cfg.Done[dir], s.cfg.Trip[dir]
	if dir == key || (old == nil && trip == nil) {
		return
	}
	if s.cfg.Done[key] == nil {
		s.cfg.Done[key] = map[string]bool{}
	}
	for k := range old {
		s.cfg.Done[key][k] = true
	}
	if len(s.cfg.Trip[key]) == 0 && len(trip) > 0 {
		s.cfg.Trip[key] = trip
	}
	delete(s.cfg.Done, dir)
	delete(s.cfg.Trip, dir)
	s.saveCfg()
}

func (s *server) watch() {
	var last string
	var lastMod time.Time
	var size int64
	fails := 0
	known := map[string]owner{}
	var game saveInfo       // the slot the running game was loaded from
	var gameSince time.Time // the newest save at that moment; a newer one means the game has saved since
	for ; ; time.Sleep(1500 * time.Millisecond) {
		s.mu.Lock()
		root, pin := s.cfg.Root, s.pinned
		if s.force {
			s.force, last = false, ""
		}
		who := s.who
		s.who.load = false
		s.mu.Unlock()
		if root == "" {
			s.ring("nofolder", nil)
			continue
		}
		all := listSaves(root)
		if len(all) == 0 {
			s.ring("nosaves", nil)
			continue
		}
		if who.load {
			if v, ok := slotFor(all, who.pid, who.clock, known); ok {
				game, gameSince, pin = v, all[0].mod, ""
				s.mu.Lock()
				s.pinned = ""
				s.mu.Unlock()
			}
		}
		pick := all[0]
		if game.path != "" && !all[0].mod.After(gameSince) {
			pick = game
		}
		for _, v := range all {
			if v.Dir == pin {
				pick = v
			}
		}
		if pick.path == last && pick.mod.Equal(lastMod) {
			continue
		}
		// wait until the game has finished writing
		st, err := os.Stat(pick.path)
		if err != nil {
			continue
		}
		if st.Size() != size {
			size = st.Size()
			s.ring("reading", nil)
			continue
		}
		err = s.load(pick, root)
		debug.FreeOSMemory()
		if err != nil {
			fails++
			if errors.Is(err, errCut) && fails < 8 {
				size = -1
				continue
			}
			s.ring("error: "+err.Error(), nil)
		}
		fails, last, lastMod = 0, pick.path, pick.mod
	}
}

// watchLive follows the small file the helper mod writes about once a second.
func (s *server) watchLive() {
	var last string
	wait := 300 * time.Millisecond
	for ; ; time.Sleep(wait) {
		s.mu.Lock()
		root := s.cfg.Root
		s.mu.Unlock()
		if root == "" {
			continue
		}
		b, err := readShared(filepath.Join(root, "saves", "common", "sector_atlas_live.data"))
		if err != nil || len(b) == 0 || len(b) > 4<<20 || string(b) == last {
			continue
		}
		var v struct {
			T int64     `json:"t"`
			H []float64 `json:"h"`
			P []float64 `json:"p"`

			PID   string `json:"pid"`
			Clock int64  `json:"clock"`
		}
		// caught halfway through a write: the next look will get it
		if json.Unmarshal(b, &v) != nil || len(v.H) != 2 || len(v.P) != 2 {
			continue
		}
		last = string(b)
		wait = 300 * time.Millisecond
		if strings.Contains(last, `"tab":"`) { // a screen is open in the game, so keep up with the mouse
			wait = 80 * time.Millisecond
		}
		s.mu.Lock()
		s.live, s.liveT = b, v.T
		if d := time.Now().UnixMilli() - v.T; d < 20000 { // not a leftover from yesterday
			s.who.note(v.PID, v.Clock)
		}
		close(s.liveB)
		s.liveB = make(chan struct{})
		s.mu.Unlock()
	}
}

func (s *server) handler() http.Handler {
	mux := http.NewServeMux()
	mux.HandleFunc("/", func(w http.ResponseWriter, r *http.Request) {
		if r.URL.Path != "/" || r.URL.Query().Get("t") != s.token {
			http.Error(w, "Open Sector Atlas from its own program.", 404)
			return
		}
		w.Header().Set("Content-Type", "text/html; charset=utf-8")
		w.Header().Set("Cache-Control", "no-store")
		io.WriteString(w, strings.Replace(uiHTML, "__TOKEN__", s.token, 1))
	})
	// pictures from the player's own game folder, and nothing else in it
	mux.HandleFunc("/art", func(w http.ResponseWriter, r *http.Request) {
		p := strings.ToLower(r.URL.Query().Get("p"))
		ext := filepath.Ext(p)
		if r.URL.Query().Get("t") != s.token || strings.ContainsAny(p, "\\:") || strings.Contains(p, "..") || !(strings.HasPrefix(p, "graphics/") && (ext == ".png" || ext == ".jpg" || ext == ".jpeg") || strings.HasPrefix(p, "sounds/") && ext == ".ogg") {
			http.Error(w, "no", 404)
			return
		}
		s.mu.Lock()
		dirs := s.dirs
		s.mu.Unlock()
		for _, d := range dirs {
			f := filepath.Join(d, filepath.FromSlash(r.URL.Query().Get("p")))
			if st, err := os.Stat(f); err == nil && !st.IsDir() {
				w.Header().Set("Cache-Control", "max-age=86400")
				http.ServeFile(w, r, f)
				return
			}
		}
		http.Error(w, "no such picture", 404)
	})
	// the navigator's face as the game shows it right now, and the recorded lines from the voices folder beside the program
	mux.HandleFunc("/face", func(w http.ResponseWriter, r *http.Request) {
		s.mu.Lock()
		root := s.cfg.Root
		s.mu.Unlock()
		if r.URL.Query().Get("t") != s.token || root == "" {
			http.Error(w, "no", 404)
			return
		}
		b, err := readShared(filepath.Join(root, "saves", "common", "sector_atlas_faces.data"))
		if err != nil {
			http.Error(w, "no face", 404)
			return
		}
		img := faceOf(string(b), r.URL.Query().Get("c"))
		if img == nil {
			http.Error(w, "no face", 404)
			return
		}
		w.Header().Set("Content-Type", "image/png")
		w.Header().Set("Cache-Control", "no-store")
		png.Encode(w, img)
	})
	mux.HandleFunc("/voice", func(w http.ResponseWriter, r *http.Request) {
		n := r.URL.Query().Get("n")
		if r.URL.Query().Get("t") != s.token || !voiceName.MatchString(n) {
			http.Error(w, "no", 404)
			return
		}
		if e, err := os.Executable(); err == nil {
			for _, x := range []string{".ogg", ".mp3"} {
				f := filepath.Join(filepath.Dir(e), "voices", n+x)
				if st, err := os.Stat(f); err == nil && !st.IsDir() {
					w.Header().Set("Cache-Control", "no-store")
					http.ServeFile(w, r, f)
					return
				}
			}
		}
		if n == "alarm_danger" { // the built-in one, unless you put your own in the voices folder
			w.Header().Set("Content-Type", "audio/ogg")
			http.ServeContent(w, r, "", time.Time{}, bytes.NewReader(alarmOgg))
			return
		}
		http.Error(w, "not recorded yet", 404)
	})
	api := func(path string, f func(w http.ResponseWriter, r *http.Request, in map[string]any) any) {
		mux.HandleFunc("/api/"+path, func(w http.ResponseWriter, r *http.Request) {
			if r.Header.Get("X-Atlas") != s.token {
				http.Error(w, "no", 403)
				return
			}
			s.mu.Lock()
			s.seen = time.Now()
			s.mu.Unlock()
			in := map[string]any{}
			if r.Method == "POST" {
				json.NewDecoder(io.LimitReader(r.Body, 1<<20)).Decode(&in)
			}
			w.Header().Set("Content-Type", "application/json")
			json.NewEncoder(w).Encode(f(w, r, in))
		})
	}
	str := func(in map[string]any, k string) string { v, _ := in[k].(string); return v }
	api("state", func(w http.ResponseWriter, r *http.Request, _ map[string]any) any {
		s.mu.Lock()
		if fmt.Sprint(s.n) == r.URL.Query().Get("since") {
			b := s.bell
			s.mu.Unlock()
			select {
			case <-b:
			case <-time.After(25 * time.Second):
			case <-r.Context().Done():
			}
			s.mu.Lock()
		}
		defer s.mu.Unlock()
		out := map[string]any{"n": s.n, "status": s.status, "root": s.cfg.Root, "spoilers": s.cfg.Spoilers, "nav": s.cfg.Nav, "pinned": s.pinned, "saves": listSaves(s.cfg.Root), "version": version}
		if s.data != nil {
			out["data"] = s.data
			done := []string{}
			for k := range s.cfg.Done[s.data.Key] {
				done = append(done, k)
			}
			out["done"] = done
			out["trip"] = s.cfg.Trip[s.data.Key]
		}
		return out
	})
	api("live", func(w http.ResponseWriter, r *http.Request, _ map[string]any) any {
		s.mu.Lock()
		if s.live == nil || fmt.Sprint(s.liveT) == r.URL.Query().Get("since") {
			b := s.liveB
			s.mu.Unlock()
			select {
			case <-b:
			case <-time.After(4 * time.Second):
			case <-r.Context().Done():
			}
			s.mu.Lock()
		}
		defer s.mu.Unlock()
		if s.live == nil {
			return map[string]any{}
		}
		return map[string]any{"live": s.live, "age": time.Now().UnixMilli() - s.liveT}
	})
	api("done", func(w http.ResponseWriter, r *http.Request, in map[string]any) any {
		s.mu.Lock()
		defer s.mu.Unlock()
		key, id := str(in, "key"), str(in, "id")
		if s.cfg.Done[key] == nil {
			s.cfg.Done[key] = map[string]bool{}
		}
		if on, _ := in["on"].(bool); on {
			s.cfg.Done[key][id] = true
		} else {
			delete(s.cfg.Done[key], id)
		}
		s.saveCfg()
		return true
	})
	api("trip", func(w http.ResponseWriter, r *http.Request, in map[string]any) any {
		s.mu.Lock()
		defer s.mu.Unlock()
		stops := []string{}
		if l, ok := in["stops"].([]any); ok {
			for _, v := range l {
				if t, ok := v.(string); ok && len(stops) < 60 {
					stops = append(stops, t)
				}
			}
		}
		s.cfg.Trip[str(in, "key")] = stops
		s.saveCfg()
		return true
	})
	api("set", func(w http.ResponseWriter, r *http.Request, in map[string]any) any {
		s.mu.Lock()
		if v, ok := in["spoilers"].(bool); ok {
			s.cfg.Spoilers = v
		}
		if v, ok := in["nav"].(map[string]any); ok {
			s.cfg.Nav, _ = json.Marshal(v)
		}
		if v, ok := in["save"].(string); ok {
			s.pinned, s.force = v, true
		}
		s.saveCfg()
		s.mu.Unlock()
		return true
	})
	folder := func(p string) any {
		p = strings.Trim(strings.TrimSpace(p), `"`)
		for i := 0; i < 3 && p != "" && !isGame(p); i++ {
			p = filepath.Dir(p)
		}
		if p == "" || !isGame(p) {
			return map[string]any{"error": "That folder doesn't look like Starsector. Pick the one that has the saves and starsector-core folders in it."}
		}
		s.mu.Lock()
		s.cfg.Root, s.pinned, s.force = p, "", true
		s.saveCfg()
		s.mu.Unlock()
		return map[string]any{"root": p}
	}
	// what someone needs to say when they report a problem, without anything private in it
	api("report", func(w http.ResponseWriter, r *http.Request, _ map[string]any) any {
		s.mu.Lock()
		defer s.mu.Unlock()
		var b strings.Builder
		mods := ""
		fmt.Fprintf(&b, "Sector Atlas %s on %s\nStatus: %q\n", version, runtime.GOOS, s.status)
		if s.data != nil {
			fmt.Fprintf(&b, "Save read: %d systems, %d finds\n", len(s.data.Systems), len(s.data.Places))
		}
		if s.game != nil {
			// how many, never which: people post these in public. The names go along only when they ask for that
			fmt.Fprintf(&b, "Mods: %d", len(s.game.ModIDs))
			ids := []string{}
			for id := range s.game.ModIDs {
				ids = append(ids, id)
			}
			sort.Strings(ids)
			mods = strings.Join(ids, ", ")
		}
		return map[string]any{"text": b.String(), "mods": mods}
	})
	api("folder", func(w http.ResponseWriter, r *http.Request, in map[string]any) any { return folder(str(in, "path")) })
	api("pick", func(w http.ResponseWriter, r *http.Request, in map[string]any) any {
		p, err := pickFolder()
		if err != nil {
			return map[string]any{"error": "I couldn't open the folder window. Paste the folder's path instead."}
		}
		if p == "" {
			return map[string]any{}
		}
		return folder(p)
	})
	return http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		// only this computer may talk to it
		if h, _, _ := net.SplitHostPort(r.Host); h != "127.0.0.1" {
			http.Error(w, "no", 403)
			return
		}
		mux.ServeHTTP(w, r)
	})
}

func main() {
	dir, err := os.UserConfigDir()
	if err != nil {
		dir = "."
	}
	dir = filepath.Join(dir, "SectorAtlas")
	s := &server{cfgPath: filepath.Join(dir, "settings.json"), bell: make(chan struct{}), liveB: make(chan struct{}), seen: time.Now()}
	if b, err := os.ReadFile(s.cfgPath); err == nil {
		json.Unmarshal(b, &s.cfg)
	}
	if s.cfg.Done == nil {
		s.cfg.Done = map[string]map[string]bool{}
	}
	if s.cfg.Trip == nil {
		s.cfg.Trip = map[string][]string{}
	}
	// a program sitting inside a game folder always means that game
	if p := findGame(); p != "" && (s.cfg.Root == "" || !isGame(s.cfg.Root) || besideExe(p)) {
		s.cfg.Root = p
	}
	k := make([]byte, 16)
	rand.Read(k)
	s.token = hex.EncodeToString(k)
	l, err := net.Listen("tcp", "127.0.0.1:0")
	if err != nil {
		os.Exit(1)
	}
	go s.watch()
	go s.watchLive()
	go http.Serve(l, s.handler())
	url := "http://" + l.Addr().String() + "/?t=" + s.token
	if os.Getenv("ATLAS_NOWINDOW") != "" {
		fmt.Println(url)
		select {}
	}
	if openWindow(url, filepath.Join(dir, "window")) {
		return // the app window was closed
	}
	// opened in a normal browser tab: stop a few hours after the tab goes away
	for {
		time.Sleep(20 * time.Second)
		s.mu.Lock()
		idle := time.Since(s.seen)
		s.mu.Unlock()
		if idle > 3*time.Hour {
			return
		}
	}
}

func besideExe(p string) bool {
	e, err := os.Executable()
	if err != nil {
		return false
	}
	rel, err := filepath.Rel(p, e)
	return err == nil && !strings.HasPrefix(rel, "..") && runtime.GOOS != ""
}

var voiceName = regexp.MustCompile(`^([a-z]+_nav_[a-z]+|alarm_danger)$`)

// faceOf finds one core's line: name, mark, width, height, base64 of the RGB pixels
func faceOf(text, core string) image.Image {
	for _, l := range strings.Split(text, "\n") {
		f := strings.Fields(l)
		if len(f) != 5 || f[0] != core {
			continue
		}
		w, _ := strconv.Atoi(f[2])
		h, _ := strconv.Atoi(f[3])
		p, err := base64.StdEncoding.DecodeString(f[4])
		if err != nil || w < 1 || h < 1 || w > 512 || h > 512 || len(p) != w*h*3 {
			return nil
		}
		m := image.NewRGBA(image.Rect(0, 0, w, h))
		for i := 0; i < w*h; i++ {
			copy(m.Pix[i*4:], p[i*3:i*3+3])
			m.Pix[i*4+3] = 255
		}
		return m
	}
	return nil
}
