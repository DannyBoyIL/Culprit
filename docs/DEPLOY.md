# Deploying the demo

The public demo runs on the AWS EC2 instance that already runs Tally and Crosscheck, as its own
compose project with its own Postgres. HTTPS is the server's front door, a separate project:
[server-edge](https://github.com/DannyBoyIL/server-edge) in `~/edge`.

```
visitor ──HTTPS──▶ Caddy :443 (server-edge, ~/edge)
                     └─ CULPRIT_DOMAIN ──▶ culprit:8080 (this project, ~/culprit) ──▶ db (private)
                         Docker network "edge"
```

## Demo behaviour

- The four examples show recorded answers: free, for anyone.
- An upload goes to Gemini live, only with a personal access code from `CULPRIT_DEMO_ACCESS_CODES`
  (`name:code` pairs): at most 10 a day per code and 20 in total. A typical build costs about half a
  cent. The prompt size is limited, so the largest costs about 7 cents.
- The same build sent again returns the stored answer and does not count.
- 20 uploads a minute per visitor address, wrong codes included.
- A triage is stored until it is deleted, and whoever has its link can read it. The page says so.
- The counts live in memory, so a restart starts a fresh day. The hard ceiling is the Gemini balance
  (prepaid, auto-reload off).

## One-time setup

1. **The front door:** `CULPRIT_DOMAIN` in server-edge. Until Culprit runs, its site answers 502.
2. **A Gemini key for the demo:** a new key `culprit-demo` in the `culprit` project.
3. **The server's `.env`**, from [deploy/.env.example](../deploy/.env.example):

   ```bash
   ssh -i <key.pem> ubuntu@<elastic-ip>
   mkdir -p culprit && nano culprit/.env && chmod 600 culprit/.env
   ```

4. **Automatic deploys:** in this repository's Settings → Secrets and variables → Actions, the same
   three values as Crosscheck's:

   | Kind | Name | Value |
   |---|---|---|
   | Variable | `DEPLOY_HOST` | the Elastic IP |
   | Secret | `DEPLOY_SSH_KEY` | the deploy-only private key |
   | Secret | `DEPLOY_KNOWN_HOSTS` | output of `ssh-keyscan -t ed25519 <elastic-ip>` |

   The next push to `main` builds the image, pushes it to `ghcr.io`, copies `deploy/compose.yml` to
   `~/culprit` and starts it. The package must be public for the server to pull it.

## Operating it

On the server, in `~/culprit`:

```bash
docker compose ps
docker compose logs culprit | grep live-triage   # who asked live, and when
TAG=<commit sha> docker compose up -d            # roll back to an earlier release
docker stats --no-stream                         # memory: about 190 MB, and 65 MB for the database
```

To grant or revoke access, edit `CULPRIT_DEMO_ACCESS_CODES` in `.env` and run `docker compose up -d`.
To delete a stored triage:

```bash
docker compose exec db psql -U culprit -c "delete from triage where id = '<id from the link>'"
```
