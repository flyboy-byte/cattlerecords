# Cow Records sync server

Lets up to 10 phones share one set of records. One Python file (3.10 or newer), nothing to install.

## Set it up (Linux)

    sudo useradd --system --home-dir /var/lib/cowsync --shell /usr/sbin/nologin cowsync
    sudo install -D -m 644 cowsync.py /opt/cowsync/cowsync.py
    sudo install -d -o cowsync -g cowsync -m 700 /var/lib/cowsync
    sudo cp cowsync.service /etc/systemd/system/
    sudo systemctl enable --now cowsync

It listens on this machine only (port 5759). The app needs HTTPS, so put a web server with a certificate in
front of it: see `nginx.conf.example`.

Show the 10-digit code:

    sudo -u cowsync DATA=/var/lib/cowsync python3 -B /opt/cowsync/cowsync.py code

On each phone: **Settings → Share with other phones**, tap **Use another server**, type your address and the code.

## Looking after it

Run these the same way as `code` above.

| Command | Does |
| --- | --- |
| `devices` | Lists joined phones |
| `feedback` | Shows what people sent from the app (no code needed to send, so it is rate-limited) |
| `remove NUMBER` | Signs one phone out (frees a place) |
| `newcode` | Replaces the code; joined phones stay joined |

Records are in `/var/lib/cowsync/cows.db`, **not encrypted**. Copy that file to back it up.
Anyone with the code can join and read everything, so share it like a house key.
Five wrong codes from one address, or 30 from everywhere, stops joining for 15 minutes.
