package main

import (
	"bytes"
	"context"
	"encoding/json"
	"errors"
	"fmt"
	"github.com/rclone/rclone/fs"
	"github.com/rclone/rclone/fs/hash"
	"io"
	"net/http"
	"net/url"
	"os"
	"path"
	"strconv"
	"strings"
	"time"
)

func saveState(name string, b []byte) error {
	if err := os.WriteFile(name+".new", b, 0600); err != nil {
		return err
	}
	return os.Rename(name+".new", name)
}

func resumeGet(ctx context.Context, o fs.Object, q request) error {
	typ := o.Fs().Hashes().GetOne()
	sum := ""
	if typ != hash.None {
		sum, _ = o.Hash(ctx, typ)
	}
	prev, _ := os.ReadFile(q.State)
	tag := fmt.Sprintf("%s:%d:%s:%s", q.Path, o.Size(), typ, sum)
	file, e := os.OpenFile(q.File, os.O_CREATE|os.O_RDWR, 0600)
	if e != nil {
		return e
	}
	defer file.Close()
	off, e := file.Seek(0, io.SeekEnd)
	if e != nil {
		return e
	}
	if string(prev) != tag || sum == "" || off > o.Size() {
		if e = file.Truncate(0); e != nil {
			return e
		}
		if _, e = file.Seek(0, 0); e != nil {
			return e
		}
		off = 0
		if e = saveState(q.State, []byte(tag)); e != nil {
			return e
		}
	}
	if off != o.Size() {
		var options []fs.OpenOption
		if off > 0 {
			options = append(options, &fs.RangeOption{Start: off, End: -1})
		}
		in, e := o.Open(ctx, options...)
		if e != nil {
			return e
		}
		defer in.Close()
		n, e := io.Copy(file, in)
		if e != nil {
			return e
		}
		if o.Size() >= 0 && n+off != o.Size() {
			return io.ErrUnexpectedEOF
		}
	}
	if sum != "" {
		if _, e = file.Seek(0, 0); e != nil {
			return e
		}
		hashes, e := hash.StreamTypes(file, hash.NewHashSet(typ))
		if e != nil {
			return e
		}
		if hashes[typ] != sum {
			os.Remove(q.State)
			return errors.New("remote checksum mismatch")
		}
	}
	return file.Sync()
}

type uploadState struct {
	URL    string
	Offset int64
}

const db = "https://content.dropboxapi.com/2/files/upload_session/"
const chunk int64 = 5 * 1024 * 1024

var sessionHTTP = &http.Client{Timeout: 5 * time.Minute, CheckRedirect: func(*http.Request, []*http.Request) error { return http.ErrUseLastResponse }}

func encode(v any) string { b, _ := json.Marshal(v); return string(b) }

type obj = map[string]any

func requestPart(ctx context.Context, method, endpoint, token string, body []byte, headers map[string]string) (int, http.Header, []byte, error) {
	u, e := url.Parse(endpoint)
	if e != nil || u.Scheme != "https" || u.Host == "" {
		return 0, nil, nil, errors.New("invalid session")
	}
	r, e := http.NewRequestWithContext(ctx, method, endpoint, bytes.NewReader(body))
	if e != nil {
		return 0, nil, nil, e
	}
	if token != "" {
		r.Header.Set("Authorization", "Bearer "+token)
	}
	for k, v := range headers {
		r.Header.Set(k, v)
	}
	resp, e := sessionHTTP.Do(r)
	if e != nil {
		return 0, nil, nil, e
	}
	defer resp.Body.Close()
	b, e := io.ReadAll(io.LimitReader(resp.Body, 1<<20))
	return resp.StatusCode, resp.Header, b, e
}
func parentID(ctx context.Context, f fs.Fs, folder string) (string, error) {
	parent := path.Dir(folder)
	if parent == "." {
		parent = ""
	}
	list, e := f.List(ctx, parent)
	if e != nil {
		return "", e
	}
	id := ""
	for _, v := range list {
		if d, ok := v.(fs.Directory); ok && v.Remote() == folder {
			if id != "" {
				return "", errors.New("ambiguous folder")
			}
			id = d.ID()
		}
	}
	if id == "" {
		return "", errors.New("missing folder")
	}
	return id, nil
}
func startSession(ctx context.Context, f fs.Fs, q request, provider, token string, total int64) (string, error) {
	name, folder := path.Base(q.Path), path.Dir(q.Path)
	get := func(k string) string { v, _ := q.session.Get(k); return v }
	endpoint := db + "start"
	var body []byte
	h := map[string]string{"Content-Type": "application/json"}
	switch provider {
	case "drive":
		id := get("root_folder_id")
		if id == "" {
			id = get("team_drive")
		}
		if id == "" {
			id = "root"
		}
		if folder != "." {
			var e error
			id, e = parentID(ctx, f, folder)
			if e != nil {
				return "", e
			}
		}
		endpoint = "https://www.googleapis.com/upload/drive/v3/files?uploadType=resumable&supportsAllDrives=true"
		body = []byte(encode(obj{"name": name, "parents": []string{id}}))
		h["X-Upload-Content-Length"] = fmt.Sprint(total)
		h["X-Upload-Content-Type"] = "application/octet-stream"
	case "onedrive":
		parent := "root"
		if folder != "." {
			id, e := parentID(ctx, f, folder)
			if e != nil {
				return "", e
			}
			if drive, item, ok := strings.Cut(id, "#"); ok {
				if drive != get("drive_id") {
					return "", errors.New("different drive")
				}
				id = item
			}
			parent = "items/" + url.PathEscape(id)
		}
		endpoint = "https://graph.microsoft.com/v1.0/drives/" + url.PathEscape(get("drive_id")) + "/" + parent + ":/" + name + ":/createUploadSession"
		body = []byte(encode(obj{"item": obj{"@microsoft.graph.conflictBehavior": "fail", "name": name}}))
	case "dropbox":
		h["Content-Type"] = "application/octet-stream"
		h["Dropbox-API-Arg"] = "{\"close\":false}"
	default:
		return "", errors.New("unsupported session")
	}
	code, hdr, b, e := requestPart(ctx, "POST", endpoint, token, body, h)
	if e != nil {
		return "", e
	}
	if code/100 != 2 {
		return "", fmt.Errorf("session start %d", code)
	}
	var data struct {
		UploadURL string
		ID        string `json:"session_id"`
	}
	json.Unmarshal(b, &data)
	if provider == "drive" {
		return hdr.Get("Location"), nil
	}
	if provider == "dropbox" {
		return data.ID, nil
	}
	return data.UploadURL, nil
}

func resumePut(ctx context.Context, f fs.Fs, q request, file *os.File, total int64) error {
	provider, _ := q.session.Get("type")
	// Stage names bind the destination and SHA-256. A lost final response
	// can leave a complete object. Engine verifies it again before publish.
	if o, e := f.NewObject(ctx, q.Path); e == nil {
		if o.Size() != total {
			return errors.New("staging collision")
		}
		os.Remove(q.State)
		return nil
	} else if !errors.Is(e, fs.ErrorObjectNotFound) {
		return e
	}
	raw, _ := q.session.Get("token")
	var auth map[string]string
	json.Unmarshal([]byte(raw), &auth)
	token := auth["access_token"]
	if token == "" {
		return errors.New("missing token")
	}
	return transfer(ctx, f, q, file, total, provider, token)
}

func transfer(ctx context.Context, f fs.Fs, q request, file *os.File, total int64, p, token string) error {
	var s uploadState
	b, _ := os.ReadFile(q.State)
	json.Unmarshal(b, &s)
	save := func() error { return saveState(q.State, []byte(encode(s))) }
	probe := s.URL != "" && p != "dropbox"
	if s.URL == "" {
		var e error
		s.URL, e = startSession(ctx, f, q, p, token, total)
		if e != nil {
			return e
		}
		if s.URL == "" {
			return errors.New("missing session")
		}
		s.Offset = 0
		if e = save(); e != nil {
			return e
		}
	}
	buf := make([]byte, chunk)
	corrections := 0
	for {
		if s.Offset < 0 || s.Offset > total || corrections > 3 {
			return errors.New("invalid session position")
		}
		start := s.Offset
		n := min(chunk, total-start)
		h := map[string]string{"Content-Type": "application/octet-stream"}
		endpoint, method, bearer := s.URL, "PUT", token
		if p == "dropbox" {
			method = "POST"
			endpoint = db + "append_v2"
			arg := obj{"cursor": obj{"session_id": s.URL, "offset": start}}
			if start == total {
				endpoint = db + "finish"
				arg["commit"] = obj{"path": "/" + q.Path, "mode": "add", "autorename": false, "strict_conflict": true}
			}
			h["Dropbox-API-Arg"] = asciiJSON(encode(arg))
		} else {
			if p == "onedrive" {
				bearer = ""
			}
			if probe {
				n = 0
				if p == "drive" {
					h["Content-Range"] = fmt.Sprintf("bytes */%d", total)
				} else {
					method = "GET"
				}
			} else {
				h["Content-Range"] = fmt.Sprintf("bytes %d-%d/%d", start, start+n-1, total)
			}
		}
		if n > 0 {
			if _, e := file.ReadAt(buf[:n], start); e != nil {
				return e
			}
		}
		code, hdr, data, e := requestPart(ctx, method, endpoint, bearer, buf[:n], h)
		if e != nil {
			return e
		}
		if code == 404 || code == 410 {
			os.Remove(q.State)
			return errors.New("session expired")
		}
		switch {
		case p == "drive" && code == 308:
			s.Offset = 0
			if r := hdr.Get("Range"); r != "" {
				var last int64
				if _, e = fmt.Sscanf(r, "bytes=0-%d", &last); e != nil {
					return e
				}
				s.Offset = last + 1
			}
		case p == "onedrive" && (code == 202 || probe && code == 200):
			var status struct{ NextExpectedRanges []string }
			if json.Unmarshal(data, &status) != nil || len(status.NextExpectedRanges) == 0 {
				return errors.New("missing range")
			}
			pos, _, _ := strings.Cut(status.NextExpectedRanges[0], "-")
			s.Offset, e = strconv.ParseInt(pos, 10, 64)
			if e != nil {
				return e
			}
		case p == "dropbox" && code == 409:
			var problem struct{ Error map[string]any }
			json.Unmarshal(data, &problem)
			errData := problem.Error
			if nested, ok := errData["lookup_failed"].(map[string]any); ok {
				errData = nested
			}
			if off, ok := errData["correct_offset"].(float64); ok {
				s.Offset = int64(off)
			} else {
				if errData[".tag"] == "closed" || errData[".tag"] == "not_found" {
					os.Remove(q.State)
				}
				return errors.New("session conflict")
			}
		case p == "dropbox" && code == 200 && n > 0:
			s.Offset += n
		case code == 200 || code == 201:
			os.Remove(q.State)
			return nil
		default:
			return fmt.Errorf("session request %d", code)
		}
		if !probe && s.Offset <= start {
			corrections++
		}
		probe = false
		if e = save(); e != nil {
			return e
		}
	}
}
func asciiJSON(s string) string {
	var b strings.Builder
	for _, r := range s {
		if r < 127 {
			b.WriteRune(r)
		} else if r <= 0xffff {
			fmt.Fprintf(&b, "\\u%04x", r)
		} else {
			r -= 0x10000
			fmt.Fprintf(&b, "\\u%04x\\u%04x", 0xd800+(r>>10), 0xdc00+(r&1023))
		}
	}
	return b.String()
}
