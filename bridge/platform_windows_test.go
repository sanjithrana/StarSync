package main

import (
	"bytes"
	"github.com/rclone/rclone/fs/config/configmap"
	"os"
	"path/filepath"
	"testing"
)

func TestWindowsAccount(t *testing.T) {
	dir := t.TempDir()
	t.Setenv("LOCALAPPDATA", dir)
	c := &settings{values: configmap.Simple{"token": "test-dummy-credential", "drive_id": "fixture"}}
	if _, e := account("save", "onedrive", c); e != nil {
		t.Fatal(e)
	}
	b, e := os.ReadFile(filepath.Join(dir, "StarSync", "Accounts", "onedrive.bin"))
	if e != nil || bytes.Contains(b, []byte("test-dummy-credential")) {
		t.Fatal("unexpected storage")
	}
	other, e := account("restore", "onedrive", nil)
	if e != nil {
		t.Fatal(e)
	}
	if s, _ := other.Get("token"); s != "test-dummy-credential" {
		t.Fatal("token")
	}
	if _, err := account("save", "onedrive-work", c); err != nil {
		t.Fatal(err)
	}
	if _, err := account("restore", "onedrive-../bad", nil); err == nil {
		t.Fatal("path accepted")
	}
	if _, e = account("forget", "onedrive", nil); e != nil {
		t.Fatal(e)
	}
	if _, e = account("restore", "onedrive", nil); e == nil {
		t.Fatal("not forgotten")
	}
	if _, err := account("restore", "onedrive-work", nil); err != nil {
		t.Fatal(err)
	}
}
