package main

import (
	"context"
	"crypto/sha256"
	"encoding/hex"
	"encoding/json"
	"errors"
	"io"
	"net"
	"os"
	"path"
	"strings"
	"sync"
	"time"

	"github.com/rclone/rclone/backend/drive"
	"github.com/rclone/rclone/backend/dropbox"
	"github.com/rclone/rclone/backend/onedrive"
	"github.com/rclone/rclone/fs"
	"github.com/rclone/rclone/fs/config/configmap"
	"github.com/rclone/rclone/fs/object"
)

type request struct {
	Op, Path, To, File, State, Expected string
	session                             *settings
	Config                              configmap.Simple
	DNS                                 []string
}
type item struct {
	Name   string
	Folder bool
	Size   int64
}
type response struct {
	Error string
	Items []item
	Usage *fs.Usage
	Token string
}
type settings struct {
	mu     sync.Mutex
	values configmap.Simple
}

func (s *settings) Get(k string) (string, bool) {
	s.mu.Lock()
	defer s.mu.Unlock()
	return s.values.Get(k)
}
func (s *settings) Set(k, v string) { s.mu.Lock(); defer s.mu.Unlock(); s.values.Set(k, v) }

func defaults(c *settings) (*fs.RegInfo, error) {
	t, _ := c.Get("type")
	backend, err := fs.Find(t)
	if err != nil {
		return nil, err
	}
	for _, opt := range backend.Options {
		if _, exists := c.Get(opt.Name); !exists && opt.String() != "" {
			c.Set(opt.Name, opt.String())
		}
	}
	return backend, nil
}
func connect(ctx context.Context, c *settings) (fs.Fs, error) {
	if _, err := defaults(c); err != nil {
		return nil, err
	}
	t, _ := c.Get("type")
	switch t {
	case "drive":
		c.Set("skip_shortcuts", "true")
		c.Set("skip_gdocs", "true")
		return drive.NewFs(ctx, "starsync", "", c)
	case "dropbox":
		return dropbox.NewFs(ctx, "starsync", "", c)
	case "onedrive":
		return onedrive.NewFs(ctx, "starsync", "", c)
	}
	return nil, errors.New("unsupported provider")
}
func valid(p string) bool {
	return p == "" || (!strings.HasPrefix(p, "/") && p != "." && p != ".." && !strings.HasPrefix(p, "../") && path.Clean(p) == p)
}
func run(ctx context.Context, f fs.Fs, q request, out *response) error {
	if !valid(q.Path) || !valid(q.To) {
		return errors.New("invalid path")
	}
	switch q.Op {
	case "about":
		if fn := f.Features().About; fn != nil {
			u, e := fn(ctx)
			out.Usage = u
			return e
		}
		return nil
	case "list":
		entries, e := f.List(ctx, q.Path)
		if e != nil {
			return e
		}
		out.Items = []item{}
		for _, entry := range entries {
			_, dir := entry.(fs.Directory)
			name := path.Base(entry.Remote())
			if name == "." || name == ".." || name == "/" || path.Join(q.Path, name) != entry.Remote() {
				return errors.New("ambiguous path")
			}
			out.Items = append(out.Items, item{name, dir, entry.Size()})
		}
		return nil
	case "mkdir":
		return f.Mkdir(ctx, q.Path)
	case "get":
		o, e := f.NewObject(ctx, q.Path)
		if e != nil {
			return e
		}
		if q.State != "" {
			return resumeGet(ctx, o, q)
		}
		in, e := o.Open(ctx)
		if e != nil {
			return e
		}
		defer in.Close()
		dest, e := os.OpenFile(q.File, os.O_WRONLY|os.O_TRUNC, 0600)
		if e != nil {
			return e
		}
		n, e := io.Copy(dest, in)
		closeErr := dest.Close()
		if e != nil {
			return e
		}
		if o.Size() >= 0 && n != o.Size() {
			return io.ErrUnexpectedEOF
		}
		return closeErr
	case "put":
		if !strings.HasPrefix(path.Base(q.Path), ".starsync-") || !strings.HasSuffix(q.Path, ".part") {
			return errors.New("staging required")
		}
		file, e := os.Open(q.File)
		if e != nil {
			return e
		}
		defer file.Close()
		info, e := file.Stat()
		if e != nil {
			return e
		}
		if q.State != "" && info.Size() > 0 && q.session != nil {
			return resumePut(ctx, f, q, file, info.Size())
		}
		_, e = f.Put(ctx, file, object.NewStaticObjectInfo(q.Path, time.Now(), info.Size(), true, nil, f))
		return e
	case "expire":
		return expire(ctx, f, q)
	case "publish", "shelve":
		allowed := strings.HasPrefix(path.Base(q.Path), ".starsync-") && strings.HasSuffix(q.Path, ".part")
		if q.Op == "shelve" {
			allowed = strings.HasPrefix(path.Base(q.To), ".starsync-") && strings.HasSuffix(q.To, ".previous") && len(q.Expected) == 64
		}
		if path.Dir(q.Path) != path.Dir(q.To) || !allowed {
			return errors.New("invalid move")
		}
		if _, e := f.NewObject(ctx, q.To); !errors.Is(e, fs.ErrorObjectNotFound) {
			return errors.New("destination unavailable")
		}
		o, e := f.NewObject(ctx, q.Path)
		if e != nil {
			return e
		}
		if q.Op == "shelve" {
			reader, err := o.Open(ctx)
			if err != nil {
				return err
			}
			h := sha256.New()
			_, err = io.Copy(h, reader)
			reader.Close()
			if err != nil {
				return err
			}
			if hex.EncodeToString(h.Sum(nil)) != q.Expected {
				return errors.New("remote changed")
			}
		}
		move := f.Features().Move
		if move == nil {
			return errors.New("move unavailable")
		}
		_, e = move(ctx, o, q.To)
		return e
	}
	return errors.New("unknown operation")
}

var account func(string, string, *settings) (*settings, error)

func main() {
	var saved string
	input := json.NewDecoder(os.Stdin)
	output := json.NewEncoder(os.Stdout)
	var desktop bool
	var f fs.Fs
	var c *settings
	for {
		var q request
		if input.Decode(&q) != nil {
			return
		}
		var out response
		var err error
		ctx, cancel := context.WithTimeout(context.Background(), 4*time.Hour)
		if account != nil && q.Op == "forget" && f == nil {
			_, err = account("forget", q.Path, nil)
			cancel()
			if err != nil {
				out.Error = "No saved account or removal failed"
			}
			output.Encode(out)
			return
		}
		if (q.Op == "desktopAuth" || q.Op == "remember" || q.Op == "restore") && f == nil {
			desktop = true
			if q.Op == "restore" && account != nil {
				c, err = account("restore", q.Path, nil)
			} else {
				c, err = desktopAuth(ctx, q.Config["type"], func(link string) error { return output.Encode(map[string]string{"URL": link}) })
			}
			if err == nil {
				f, err = connect(context.Background(), c)
				if err == nil && account != nil && q.Op != "desktopAuth" {
					saved = q.Path
					_, err = account("save", saved, c)
				}
			}
			cancel()
			if err != nil {
				output.Encode(response{Error: "Connection failed. Authorize the requested storage and retry."})
				return
			}
			output.Encode(response{})
			continue
		} else if q.Op == "open" || q.Op == "authorize" {
			if len(q.DNS) > 0 {
				servers := q.DNS
				net.DefaultResolver = &net.Resolver{PreferGo: true, Dial: func(ctx context.Context, network, _ string) (net.Conn, error) {
					return (&net.Dialer{}).DialContext(ctx, network, net.JoinHostPort(servers[0], "53"))
				}}
			}
			if q.Op == "authorize" {
				token, e := authorize(ctx, q.Config["type"], func(link string) error {
					return output.Encode(map[string]string{"URL": link})
				})
				cancel()
				if e != nil {
					output.Encode(response{Error: "Authorization did not finish. Retry in your browser."})
				} else {
					output.Encode(response{Token: token})
				}
				return
			}
			c = &settings{values: q.Config}
			f, err = connect(context.Background(), c)
		} else if f != nil {
			q.session = c
			err = run(ctx, f, q, &out)
		} else {
			return
		}
		cancel()
		if err != nil {
			out.Error = "Cloud request failed. Check network, folder access and available space."
			msg := strings.ToLower(err.Error())
			if strings.Contains(msg, "token") || strings.Contains(msg, "401") || strings.Contains(msg, "invalid_grant") {
				out.Error = "Sign-in expired. Reconnect this account in Cloud accounts."
			}
		}
		if saved != "" {
			if _, e := account("save", saved, c); e != nil {
				out.Error = "Account save failed"
			}
		}
		if !desktop {
			out.Token, _ = c.Get("token")
		}
		if output.Encode(out) != nil {
			return
		}
	}
}
