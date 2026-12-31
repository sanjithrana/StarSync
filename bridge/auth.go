package main

import (
	"context"
	"errors"
	"github.com/rclone/rclone/fs"
	"github.com/rclone/rclone/fs/config/configmap"
	"github.com/rclone/rclone/lib/oauthutil"
	"net/http"
	"net/url"
	"time"
)

// Each sign-in runs in its own short-lived bridge process. Rclone owns the
// callback listener, state checks and code exchange. Only the HTTPS provider
// URL is passed to the phone browser.
func authorize(parent context.Context, provider string, launch func(string) error) (string, error) {
	expected := map[string]string{"drive": "accounts.google.com", "dropbox": "www.dropbox.com", "onedrive": "login.microsoftonline.com"}[provider]
	if expected == "" {
		return "", errors.New("unsupported provider")
	}
	c := &settings{values: configmap.Simple{"type": provider}}
	if provider == "drive" {
		c.Set("scope", "drive.file")
	}
	backend, err := defaults(c)
	if err != nil {
		return "", err
	}
	ctx, cancel := context.WithTimeout(parent, 5*time.Minute)
	defer cancel()
	old := oauthutil.OpenURL
	defer func() { oauthutil.OpenURL = old }()
	oauthutil.OpenURL = func(local string) (err error) {
		defer func() {
			if err != nil {
				cancel()
			}
		}()
		u, e := url.Parse(local)
		if e != nil || u.Scheme != "http" || u.Host != "127.0.0.1:53682" || u.Path != "/auth" {
			return errors.New("unexpected callback")
		}
		client := http.Client{Timeout: 5 * time.Second, Transport: &http.Transport{}, CheckRedirect: func(*http.Request, []*http.Request) error { return http.ErrUseLastResponse }}
		resp, e := client.Get(local)
		if e != nil {
			return e
		}
		defer resp.Body.Close()
		dest, e := resp.Location()
		if e != nil || dest.Scheme != "https" || dest.Host != expected || dest.User != nil || dest.Query().Get("state") == "" {
			return errors.New("unexpected provider URL")
		}
		return launch(dest.String())
	}
	out, err := fs.BackendConfig(fs.ConfigOAuthOnly(ctx), "starsync", c, backend, configmap.Simple{"config_is_local": "true"}, fs.ConfigIn{})
	if err != nil {
		return "", err
	}
	if provider == "drive" && err == nil && out != nil && out.State == "client_id_warning" {
		out, err = fs.BackendConfig(fs.ConfigOAuthOnly(ctx), "starsync", c, backend, configmap.Simple{"config_is_local": "true"}, fs.ConfigIn{State: out.State, Result: "true"})
	}
	token, _ := c.Get("token")
	if token == "" || out != nil && (out.Error != "" || out.Option != nil) {
		return "", errors.New("incomplete authorization")
	}
	return token, nil
}
