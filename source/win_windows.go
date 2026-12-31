package main

import (
	"io"
	"os"
	"os/exec"
	"path/filepath"
	"strings"
	"syscall"
	"time"
)

func hidden(c *exec.Cmd) *exec.Cmd {
	c.SysProcAttr = &syscall.SysProcAttr{HideWindow: true, CreationFlags: 0x08000000}
	return c
}

// readShared reads a file without ever locking it, so the game can save, rename or delete at any moment.
func readShared(p string) ([]byte, error) {
	n, err := syscall.UTF16PtrFromString(p)
	if err != nil {
		return nil, err
	}
	h, err := syscall.CreateFile(n, syscall.GENERIC_READ, syscall.FILE_SHARE_READ|syscall.FILE_SHARE_WRITE|syscall.FILE_SHARE_DELETE, nil, syscall.OPEN_EXISTING, syscall.FILE_ATTRIBUTE_NORMAL, 0)
	if err != nil {
		return nil, err
	}
	f := os.NewFile(uintptr(h), p)
	defer f.Close()
	return io.ReadAll(f)
}

// openWindow shows the page in its own window using Edge (part of Windows) or Chrome.
// It returns true once that window is closed, or false if it opened a normal browser tab.
func openWindow(url, profile string) bool {
	for _, base := range []string{os.Getenv("ProgramFiles(x86)"), os.Getenv("ProgramFiles"), os.Getenv("LocalAppData")} {
		for _, rel := range []string{`Microsoft\Edge\Application\msedge.exe`, `Google\Chrome\Application\chrome.exe`} {
			p := filepath.Join(base, rel)
			if _, err := os.Stat(p); base == "" || err != nil {
				continue
			}
			c := exec.Command(p, "--app="+url, "--user-data-dir="+profile, "--no-first-run", "--disable-background-mode", "--disable-background-timer-throttling", "--disable-backgrounding-occluded-windows", "--disable-renderer-backgrounding", "--autoplay-policy=no-user-gesture-required", "--no-default-browser-check", "--window-size=1360,900")
			t := time.Now()
			if c.Start() != nil {
				continue
			}
			c.Wait()
			if time.Since(t) > 8*time.Second {
				return true
			}
			return false // it handed over to a running copy; keep serving
		}
	}
	hidden(exec.Command("rundll32", "url.dll,FileProtocolHandler", url)).Start()
	return false
}

func pickFolder() (string, error) {
	ps := `Add-Type -AssemblyName System.Windows.Forms; $f = New-Object System.Windows.Forms.FolderBrowserDialog; $f.Description = 'Pick your Starsector folder'; $o = New-Object System.Windows.Forms.Form -Property @{TopMost=$true}; if ($f.ShowDialog($o) -eq 'OK') { [Console]::OutputEncoding = [Text.Encoding]::UTF8; $f.SelectedPath }`
	b, err := hidden(exec.Command("powershell", "-NoProfile", "-STA", "-Command", ps)).Output()
	return strings.TrimSpace(strings.TrimPrefix(string(b), "\ufeff")), err
}
