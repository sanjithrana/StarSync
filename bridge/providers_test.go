package main

import (
	"context"
	"fmt"
	"github.com/rclone/rclone/fs"
	"github.com/rclone/rclone/fs/config/configmap"
	"io"
	"net"
	"net/http"
	"net/http/httptest"
	"net/url"
	"strings"
	"testing"
	"time"
)

func TestCloudLists(t *testing.T) {
	ctx, cancel := context.WithTimeout(context.Background(), 15*time.Second)
	defer cancel()
	server := httptest.NewTLSServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		w.Header().Set("Content-Type", "application/json")
		t.Log(r.URL.Path)
		switch {
		case strings.HasSuffix(r.URL.Path, "/token"):
			if r.FormValue("code") != "test-code" {
				t.Error("missing code")
			}
			fmt.Fprint(w, `{"access_token":"fixture","refresh_token":"refresh-fixture","expires_in":3600,"token_type":"bearer"}`)
		case strings.Contains(r.URL.Path, "list_folder"):
			fmt.Fprint(w, `{"entries":[{".tag":"folder","name":"Photos","path_lower":"/photos","path_display":"/Photos","id":"id:abc"}],"has_more":false,"cursor":"a"}`)
		case strings.Contains(r.URL.Path, "/children"):
			fmt.Fprint(w, `{"value":[{"name":"Photos","id":"abc","folder":{"childCount":2},"parentReference":{"driveId":"abc"}}]}`)
		case strings.HasSuffix(r.URL.Path, "/files"):
			fmt.Fprint(w, `{"files":[{"id":"abc","name":"Photos","mimeType":"application/vnd.google-apps.folder"}]}`)
		default:
			fmt.Fprint(w, `{"id":"root","name":"root","folder":{"childCount":1},"parentReference":{"driveId":"abc"}}`)
		}
	}))
	defer server.Close()
	proxy := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		if r.Method != "CONNECT" {
			http.Error(w, "unexpected request", 400)
			return
		}
		target, e := net.Dial("tcp", server.Listener.Addr().String())
		if e != nil {
			t.Error(e)
			return
		}
		conn, _, e := w.(http.Hijacker).Hijack()
		if e != nil {
			target.Close()
			t.Error(e)
			return
		}
		fmt.Fprint(conn, "HTTP/1.1 200 Connection Established\r\n\r\n")
		go func() { defer target.Close(); io.Copy(target, conn) }()
		defer conn.Close()
		io.Copy(conn, target)
	}))
	defer proxy.Close()
	ctx, ci := fs.AddConfig(ctx)
	ci.HTTPProxy = proxy.URL
	ci.InsecureSkipVerify = true // only the local httptest server
	for _, provider := range []string{"dropbox", "onedrive"} {
		t.Run("exchange-"+provider, func(t *testing.T) {
			token, err := authorize(ctx, provider, func(link string) error {
				u, e := url.Parse(link)
				if e != nil {
					return e
				}
				callback := "http://127.0.0.1:53682/?code=test-code&state=" + url.QueryEscape(u.Query().Get("state"))
				res, e := http.Get(callback)
				if e != nil {
					return e
				}
				res.Body.Close()
				return nil
			})
			if err != nil || !strings.Contains(token, "refresh-fixture") {
				t.Errorf("mock authorization failed: %v", err)
			}
		})
	}
	for _, backend := range []string{"drive", "dropbox", "onedrive"} {
		t.Run(backend, func(t *testing.T) {
			c := &settings{values: configmap.Simple{"type": backend, "token": `{"access_token":"fixture","token_type":"Bearer","expiry":"2099-01-01T00:00:00Z"}`, "drive_id": "abc", "drive_type": "personal"}}
			f, err := connect(ctx, c)
			if err != nil {
				t.Fatal(err)
			}
			var out response
			if err = run(ctx, f, request{Op: "list"}, &out); err != nil {
				t.Fatal(err)
			}
			if len(out.Items) != 1 || out.Items[0].Name != "Photos" || !out.Items[0].Folder {
				t.Fatal(out)
			}
		})
	}
}
