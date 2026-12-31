package main

import (
	"context"
	"github.com/rclone/rclone/backend/memory"
	"github.com/rclone/rclone/fs"
	"github.com/rclone/rclone/fs/config/configmap"
	"os"
	"testing"
)

func TestBridge(t *testing.T) {
	ctx := context.Background()
	f, err := memory.NewFs(ctx, "test", "bucket", configmap.Simple{})
	if err != nil {
		t.Fatal(err)
	}
	file := t.TempDir() + "/cache"
	if err = os.WriteFile(file, []byte("hello"), 0600); err != nil {
		t.Fatal(err)
	}
	var out response
	for _, q := range []request{{Op: "mkdir", Path: "docs"}, {Op: "put", Path: "docs/.starsync-x.part", File: file}, {Op: "list", Path: "docs"}, {Op: "get", Path: "docs/.starsync-x.part", File: file}} {
		if err := run(ctx, f, q, &out); err != nil {
			t.Fatal(err)
		}
	}
	if len(out.Items) != 1 || out.Items[0].Size != 5 {
		t.Fatal(out)
	}
	if b, e := os.ReadFile(file); e != nil || string(b) != "hello" {
		t.Fatal("content mismatch")
	}
	for _, q := range []request{
		{Op: "shelve", Path: "docs/.starsync-x.part", To: "docs/.starsync-1.previous", Expected: "0000000000000000000000000000000000000000000000000000000000000000"},
		{Op: "shelve", Path: "docs/.starsync-x.part", To: "else/.starsync-1.previous"},
		{Op: "shelve", Path: "docs/.starsync-x.part", To: "docs/final"},
	} {
		if run(ctx, f, q, &out) == nil {
			t.Fatal("unsafe rollback")
		}
	}
	// Model a provider-side move with the in-memory backend.
	f.Features().Move = func(c context.Context, src fs.Object, dst string) (fs.Object, error) {
		obj, err := f.Features().Copy(c, src, dst)
		if err != nil {
			return nil, err
		}
		return obj, src.Remove(c)
	}
	if err = run(ctx, f, request{Op: "publish", Path: "docs/.starsync-x.part", To: "docs/file"}, &out); err != nil {
		t.Fatal(err)
	}
	rollback := request{Op: "shelve", Path: "docs/file", To: "docs/.starsync-1.previous", Expected: "2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824"}
	if err = run(ctx, f, rollback, &out); err != nil {
		t.Fatal(err)
	}
	if _, err = f.NewObject(ctx, rollback.Path); err != fs.ErrorObjectNotFound {
		t.Fatal("old path still visible")
	}
	if obj, err := f.NewObject(ctx, rollback.To); err != nil || obj.Size() != 5 {
		t.Fatal("missing recovered copy")
	}
	for _, p := range []string{"../x", "a/../b", "/absolute", "existing.txt"} {
		if run(ctx, f, request{Op: "put", Path: p, File: file}, &out) == nil {
			t.Fatal(p)
		}
	}
}
func TestRetention(t *testing.T) {
	ctx := context.Background()
	f, err := memory.NewFs(ctx, "test", "retention", configmap.Simple{})
	if err != nil {
		t.Fatal(err)
	}
	digest := "2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824"
	file := t.TempDir() + "/source"
	if err = os.WriteFile(file, []byte("hello"), 0600); err != nil {
		t.Fatal(err)
	}
	var out response
	dir := "StarSync-Sealed-v1/"
	stage := dir + ".starsync-sample.part"
	if err = run(ctx, f, request{Op: "put", Path: stage, File: file}, &out); err != nil {
		t.Fatal(err)
	}
	key := dir + "block-" + digest
	if _, err = f.Features().Copy(ctx, mustObject(t, f, stage), key); err != nil {
		t.Fatal(err)
	}
	for _, q := range []request{{Path: stage, Expected: digest}, {Path: key, Expected: "0" + digest[1:]}, {Path: "block-" + digest, Expected: digest}} {
		q.Op = "expire"
		if run(ctx, f, q, &out) == nil {
			t.Fatal("unexpected cleanup")
		}
	}
	if err = run(ctx, f, request{Op: "expire", Path: key, Expected: digest}, &out); err != nil {
		t.Fatal(err)
	}
	if _, err = f.NewObject(ctx, key); err != fs.ErrorObjectNotFound {
		t.Fatal("retained expired block")
	}
}
func mustObject(t *testing.T, f fs.Fs, key string) fs.Object {
	o, err := f.NewObject(context.Background(), key)
	if err != nil {
		t.Fatal(err)
	}
	return o
}
func TestProviders(t *testing.T) {
	for _, p := range []string{"drive", "dropbox", "onedrive"} {
		if _, err := fs.Find(p); err != nil {
			t.Fatal(err)
		}
	}
}
