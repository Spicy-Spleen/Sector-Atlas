//go:build !windows

package main

import (
	"errors"
	"os"
	"os/exec"
)

func readShared(p string) ([]byte, error) { return os.ReadFile(p) }

func openWindow(url, profile string) bool { exec.Command("xdg-open", url).Start(); return false }
func pickFolder() (string, error)         { return "", errors.New("not on this system") }
