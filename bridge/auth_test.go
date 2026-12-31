package main

import (
	"context"
	"net/url"
	"testing"
	"time"
)

func TestAuthorization(t *testing.T) {
	for _, provider := range []string{"drive", "dropbox", "onedrive"} {
		t.Run(provider, func(t *testing.T) {
			ctx, cancel := context.WithTimeout(context.Background(), 4*time.Second)
			defer cancel()
			opened := false
			token, err := authorize(ctx, provider, func(link string) error {
				u, e := url.Parse(link)
				if e != nil {
					return e
				}
				redirect := "http://localhost:53682/"
				if provider == "drive" {
					redirect = "http://127.0.0.1:53682/"
				}
				if u.Query().Get("client_id") == "" || u.Query().Get("redirect_uri") != redirect {
					t.Error("invalid browser request")
				}
				opened = true
				cancel()
				return nil
			})
			if !opened || token != "" || err == nil {
				t.Errorf("browser opened=%t, cancellation result=%v", opened, err)
			}
		})
	}
}
