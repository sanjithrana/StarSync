package main

import (
	"bytes"
	"context"
	"errors"
	"fmt"
	"github.com/rclone/rclone/backend/memory"
	"github.com/rclone/rclone/fs"
	"github.com/rclone/rclone/fs/config/configmap"
	"github.com/rclone/rclone/fs/hash"
	"io"
	"net/http"
	"os"
	"strings"
	"testing"
)

type mockRound func(*http.Request) (*http.Response, error)

func (m mockRound) RoundTrip(r *http.Request) (*http.Response, error) { return m(r) }

func TestSessionRestart(t *testing.T) {
	for _, provider := range []string{"drive", "dropbox", "onedrive"} {
		t.Run(provider, func(t *testing.T) {
			dir := t.TempDir()
			q := request{Path: ".starsync-test.part", State: dir + "/status", session: &settings{values: configmap.Simple{"drive_id": "test"}}}
			file, e := os.Create(dir + "/source")
			if e != nil {
				t.Fatal(e)
			}
			defer file.Close()
			data := append(bytes.Repeat([]byte{42}, int(chunk)), []byte("remaining")...)
			if _, e = file.Write(data); e != nil {
				t.Fatal(e)
			}
			prior := sessionHTTP
			defer func() { sessionHTTP = prior }()
			var payload []byte
			starts, probes := 0, 0
			interrupted := false
			sessionHTTP = &http.Client{Transport: mockRound(func(r *http.Request) (*http.Response, error) {
				h := make(http.Header)
				code := 200
				reply := "{}"
				b, _ := io.ReadAll(r.Body)
				if r.Method == "POST" && !strings.HasSuffix(r.URL.Path, "append_v2") && !strings.HasSuffix(r.URL.Path, "finish") {
					starts++
					h.Set("Location", "https://fixture/session")
					reply = encode(obj{"uploadUrl": "https://fixture/session", "session_id": "fixture"})
				} else {
					if provider == "onedrive" && r.Header.Get("Authorization") != "" {
						t.Error("unexpected auth")
					}
					if r.Method == "GET" || strings.HasPrefix(r.Header.Get("Content-Range"), "bytes */") {
						probes++
					}
					if len(payload) > 0 && !interrupted {
						interrupted = true
						return nil, errors.New("offline")
					}
					if provider == "dropbox" && len(payload) > 0 && !strings.Contains(r.Header.Get("Dropbox-API-Arg"), fmt.Sprint(len(payload))) {
						t.Error("incorrect cursor")
					}
					payload = append(payload, b...)
					if len(payload) < len(data) {
						switch provider {
						case "drive":
							code = 308
							h.Set("Range", fmt.Sprintf("bytes=0-%d", len(payload)-1))
						case "onedrive":
							if r.Method != "GET" {
								code = 202
							}
							reply = encode(obj{"nextExpectedRanges": []string{fmt.Sprintf("%d-", len(payload))}})
						}
					}
				}
				return &http.Response{StatusCode: code, Header: h, Body: io.NopCloser(strings.NewReader(reply))}, nil
			})}
			run := func() error {
				return transfer(context.Background(), nil, q, file, int64(len(data)), provider, "fixture")
			}
			if run() == nil || !interrupted {
				t.Fatal("expected interruption")
			}
			if e := run(); e != nil {
				t.Fatal(e)
			}
			if starts != 1 || provider != "dropbox" && probes != 1 || !bytes.Equal(payload, data) {
				t.Fatal("restart mismatch")
			}
			if _, e = os.Stat(q.State); !os.IsNotExist(e) {
				t.Fatal("stale checkpoint")
			}
		})
	}
}

type tracked struct {
	fs.Object
	start int64
}

func (o *tracked) Open(c context.Context, opts ...fs.OpenOption) (io.ReadCloser, error) {
	for _, v := range opts {
		if r, ok := v.(*fs.RangeOption); ok {
			o.start = r.Start
		}
	}
	return o.Object.Open(c, opts...)
}
func TestRangeRestart(t *testing.T) {
	ctx := context.Background()
	f, e := memory.NewFs(ctx, "test", "bucket2", configmap.Simple{})
	if e != nil {
		t.Fatal(e)
	}
	dir := t.TempDir()
	q := request{Path: ".starsync-test.part", Op: "put", File: dir + "/file"}
	os.WriteFile(q.File, []byte("abcdefgh"), 0600)
	if e = run(ctx, f, q, &response{}); e != nil {
		t.Fatal(e)
	}
	o, e := f.NewObject(ctx, q.Path)
	if e != nil {
		t.Fatal(e)
	}
	q.State = dir + "/state"
	if e = resumeGet(ctx, o, q); e != nil {
		t.Fatal(e)
	}
	if f.Hashes().GetOne() == hash.None {
		t.Fatal("no hash")
	}
	os.Truncate(q.File, 3)
	tr := &tracked{Object: o}
	if e = resumeGet(ctx, tr, q); e != nil || tr.start != 3 {
		t.Fatal(e, tr.start)
	}
	os.WriteFile(q.File, []byte("bad"), 0600)
	if resumeGet(ctx, tr, q) == nil {
		t.Fatal("accepted damaged partial")
	}
	if e = resumeGet(ctx, tr, q); e != nil {
		t.Fatal(e)
	}
}
