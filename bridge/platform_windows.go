package main

import (
	"encoding/json"
	"errors"
	"github.com/rclone/rclone/fs/config/configmap"
	"golang.org/x/sys/windows"
	"golang.org/x/sys/windows/svc"
	"os"
	"os/exec"
	"path/filepath"
	"regexp"
	"strings"
	"syscall"
	"time"
	"unsafe"
)

type daemon struct{}

func (daemon) Execute(_ []string, in <-chan svc.ChangeRequest, out chan<- svc.Status) (bool, uint32) {
	out <- svc.Status{State: svc.StartPending}
	exe, _ := os.Executable()
	dir := filepath.Dir(exe)
	child := exec.Command(filepath.Join(filepath.Dir(dir), "runtime", "bin", "java.exe"), "-cp", filepath.Join(dir, "StarSync.jar"), "io.nexora.sync.HostDaemon", "--service")
	control, err := child.StdinPipe()
	if err != nil {
		return false, 1
	}
	child.SysProcAttr = &syscall.SysProcAttr{HideWindow: true}
	if child.Start() != nil {
		return false, 1
	}
	done := make(chan error, 1)
	go func() { done <- child.Wait() }()
	state := svc.Status{State: svc.Running, Accepts: svc.AcceptStop | svc.AcceptShutdown}
	out <- state
	for {
		select {
		case <-done:
			return false, 1
		case req := <-in:
			if req.Cmd == svc.Stop || req.Cmd == svc.Shutdown {
				out <- svc.Status{State: svc.StopPending}
				control.Close()
				select {
				case <-done:
				case <-time.After(15 * time.Second):
					child.Process.Kill()
					<-done
				}
				return false, 0
			}
			out <- state
		}
	}
}
func protect(b []byte, encrypt bool) ([]byte, error) {
	if len(b) == 0 {
		return nil, errors.New("empty")
	}
	a := windows.DataBlob{Size: uint32(len(b)), Data: &b[0]}
	var o windows.DataBlob
	var e error
	if encrypt {
		e = windows.CryptProtectData(&a, nil, nil, 0, nil, 1, &o)
	} else {
		e = windows.CryptUnprotectData(&a, nil, nil, 0, nil, 1, &o)
	}
	if e != nil {
		return nil, e
	}
	defer windows.LocalFree(windows.Handle(unsafe.Pointer(o.Data)))
	return append([]byte{}, unsafe.Slice(o.Data, o.Size)...), nil
}
func init() {
	if len(os.Args) == 2 && os.Args[1] == "--service" {
		if svc.Run("StarSyncHost", daemon{}) != nil {
			os.Exit(1)
		}
		os.Exit(0)
	}
	account = func(op, p string, c *settings) (*settings, error) {
		slot := p
		if !regexp.MustCompile("^(drive|onedrive|dropbox)(-[a-z0-9_]{1,32})?$").MatchString(slot) {
			return nil, errors.New("invalid slot")
		}
		p = strings.Split(slot, "-")[0]
		if p != "drive" && p != "dropbox" && p != "onedrive" {
			return nil, errors.New("provider")
		}
		dir := filepath.Join(os.Getenv("LOCALAPPDATA"), "StarSync", "Accounts")
		file := filepath.Join(dir, slot+".bin")
		if op == "forget" {
			return nil, os.Remove(file)
		}
		if op == "restore" {
			b, e := os.ReadFile(file)
			if e != nil {
				return nil, e
			}
			raw, e := protect(b, false)
			if e != nil {
				return nil, e
			}
			v := configmap.Simple{}
			if json.Unmarshal(raw, &v) != nil || v["type"] != p {
				return nil, errors.New("invalid")
			}
			return &settings{values: v}, nil
		}
		v := configmap.Simple{"type": p}
		for _, k := range []string{"token", "drive_id", "drive_type", "scope"} {
			if val, ok := c.Get(k); ok {
				v[k] = val
			}
		}
		raw, _ := json.Marshal(v)
		b, e := protect(raw, true)
		if e != nil {
			return nil, e
		}
		if e = os.MkdirAll(dir, 0700); e != nil {
			return nil, e
		}
		tmp, e := os.CreateTemp(dir, "account")
		if e != nil {
			return nil, e
		}
		defer os.Remove(tmp.Name())
		_, e = tmp.Write(b)
		tmp.Close()
		if e != nil {
			return nil, e
		}
		return c, os.Rename(tmp.Name(), file)
	}
}
