# Ludo server: Oracle VM deployment

Target: Oracle Always Free VM `Hermes-Micro` (public IP 130.210.110.184, 1 GB RAM, Ubuntu).
Clients connect with `wss://<your-domain>` (port 443). The Node server listens only on
127.0.0.1:8090; Caddy is the public entry point.

## 0. Domain (needed for wss://)
Domain: **`api.kptyagi.store`**.
Cloudflare DNS: an **A record** `api` -> `130.210.110.184`.

Cloudflare proxy (orange cloud) is fine and supports WebSockets on port 443. Use this order:
1. Set the record to **DNS only** (grey cloud) first, so Let's Encrypt can reach the VM directly (step 6).
2. Once Caddy shows the certificate was issued (step 7), switch the record to **Proxied** (orange).
3. In Cloudflare: SSL/TLS > Overview > set mode to **Full (strict)**. Do not use "Flexible" (it causes errors with this setup).

## 1. Open ports (two places)
1. **Oracle console:** VCN > Security List (default) > Add Ingress Rules:
   - TCP 80 from 0.0.0.0/0
   - TCP 443 from 0.0.0.0/0
2. **On the VM** (Ubuntu iptables):
   ```bash
   sudo iptables -I INPUT 6 -m state --state NEW -p tcp --dport 80 -j ACCEPT
   sudo iptables -I INPUT 6 -m state --state NEW -p tcp --dport 443 -j ACCEPT
   sudo netfilter-persistent save   # install iptables-persistent if missing
   ```

## 2. Swap (1 GB RAM safety)
```bash
sudo fallocate -l 1G /swapfile && sudo chmod 600 /swapfile
sudo mkswap /swapfile && sudo swapon /swapfile
echo '/swapfile none swap sw 0 0' | sudo tee -a /etc/fstab
```

## 3. Node.js 20 LTS
```bash
curl -fsSL https://deb.nodesource.com/setup_20.x | sudo -E bash -
sudo apt-get install -y nodejs
node -v   # should print v20.x
```

## 4. Copy the server code
From your computer (inside the repo):
```bash
scp -r server/ ubuntu@130.210.110.184:/tmp/ludo-server
```
On the VM:
```bash
sudo useradd --system --home /opt/ludo-server --shell /usr/sbin/nologin ludo
sudo rm -rf /opt/ludo-server && sudo mv /tmp/ludo-server /opt/ludo-server
cd /opt/ludo-server && sudo npm install --omit=dev --no-audit --no-fund
sudo chown -R ludo:ludo /opt/ludo-server
```

## 5. Run as a service (keeps it active, restarts on crash, starts on reboot)
```bash
sudo cp /opt/ludo-server/deploy/ludo-server.service /etc/systemd/system/
sudo systemctl daemon-reload
sudo systemctl enable --now ludo-server
systemctl status ludo-server          # should say "active (running)"
journalctl -u ludo-server -f          # live logs
```

## 6. HTTPS / WSS with Caddy
```bash
sudo apt-get install -y debian-keyring debian-archive-keyring apt-transport-https curl
curl -1sLf 'https://dl.cloudsmith.io/public/caddy/stable/gpg.key' | sudo gpg --dearmor -o /usr/share/keyrings/caddy-stable-archive-keyring.gpg
curl -1sLf 'https://dl.cloudsmith.io/public/caddy/stable/debian.deb.txt' | sudo tee /etc/apt/sources.list.d/caddy-stable.list
sudo apt-get update && sudo apt-get install -y caddy
```
The Caddyfile already uses `api.kptyagi.store`. Then:
```bash
sudo cp /opt/ludo-server/deploy/Caddyfile /etc/caddy/Caddyfile
sudo systemctl reload caddy
```

## 7. Verify
From your computer:
```bash
curl -I https://api.kptyagi.store     # should return an HTTP response, no TLS error
```
Or in the app later, connect to `wss://api.kptyagi.store`. Server replies with `{"type":"welcome",...}`.

## Operations
- Update: copy new files to `/opt/ludo-server`, run `sudo systemctl restart ludo-server`.
- Logs: `journalctl -u ludo-server -n 200`.
- Oracle reclaim risk: idle Always Free VMs can be reclaimed. Keep the service running and check the VM status in the Oracle console from time to time.

## Voice (LiveKit media server)
The game server only issues voice tokens. Audio goes to a separate LiveKit server (second Oracle VM).
Set these env vars for `ludo-server` (never commit them):
- `LIVEKIT_URL` = `wss://rtc.kptyagi.store`
- `LIVEKIT_API_KEY` and `LIVEKIT_API_SECRET` = the pair from `livekit-server generate-keys` on the media VM.
Without them, `voice_token` returns `voice_unavailable` and the game still works without voice.
