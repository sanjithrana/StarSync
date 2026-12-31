package main

import (
	"context"
	"crypto/sha256"
	"encoding/hex"
	"encoding/json"
	"errors"
	"github.com/rclone/rclone/fs"
	"github.com/rclone/rclone/fs/config/configmap"
	"io"
	"net/http"
	"path"
	"regexp"
)

func desktopAuth(ctx context.Context, provider string, open func(string) error) (*settings, error) {
	token, e := authorize(ctx, provider, open)
	if e != nil {
		return nil, e
	}
	c := &settings{values: configmap.Simple{"type": provider, "token": token}}
	if provider == "drive" {
		c.Set("scope", "drive.file")
	}
	if provider == "onedrive" {
		var auth map[string]any
		if json.Unmarshal([]byte(token), &auth) != nil {
			return nil, errors.New("token")
		}
		access, ok := auth["access_token"].(string)
		if !ok {
			return nil, errors.New("token")
		}
		req, err := http.NewRequestWithContext(ctx, "GET", "https://graph.microsoft.com/v1.0/me/drive?$select=id,driveType", nil)
		if err != nil {
			return nil, err
		}
		req.Header.Set("Authorization", "Bearer "+access)
		resp, err := http.DefaultClient.Do(req)
		if err != nil {
			return nil, err
		}
		defer resp.Body.Close()
		var drive struct{ ID, DriveType string }
		if resp.StatusCode != 200 || json.NewDecoder(io.LimitReader(resp.Body, 1<<20)).Decode(&drive) != nil || drive.ID == "" || drive.DriveType == "" {
			return nil, errors.New("drive unavailable")
		}
		c.Set("drive_id", drive.ID)
		c.Set("drive_type", drive.DriveType)
	}
	return c, nil
}

var disposable = regexp.MustCompile("^(block-|rev-[0-9]{12}-)[a-f0-9]{64}$")

func expire(ctx context.Context, f fs.Fs, q request) error {
	if path.Base(path.Dir(q.Path)) != "StarSync-Sealed-v1" || !disposable.MatchString(path.Base(q.Path)) || len(q.Expected) != 64 {
		return errors.New("invalid retention object")
	}
	o, err := f.NewObject(ctx, q.Path)
	if err != nil {
		return err
	}
	rd, err := o.Open(ctx)
	if err != nil {
		return err
	}
	h := sha256.New()
	_, err = io.Copy(h, rd)
	rd.Close()
	if err != nil {
		return err
	}
	if hex.EncodeToString(h.Sum(nil)) != q.Expected {
		return errors.New("object changed")
	}
	return o.Remove(ctx)
}
