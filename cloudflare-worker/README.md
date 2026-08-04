# DragonBoard backup Worker

API privada usada pelo aplicativo para armazenar backups SQLite no Cloudflare R2.

## Configuracao

- Worker: `dragonboard-backup-api`
- Binding R2: `BACKUP_BUCKET`
- Secret: `BACKUP_API_TOKEN`
- Retencao: 14 backups
- Limite por arquivo: 50 MB

O segredo nao deve ser versionado. No dashboard, ele fica em **Settings > Variables
and secrets**. Com Wrangler, use `wrangler secret put BACKUP_API_TOKEN`.

## Rotas

- `GET /health`: verificacao publica sem dados sensiveis.
- `PUT /v1/backups/{arquivo.sqlite}`: envia um backup autenticado.
- `GET /v1/backups`: lista backups autenticados.
- `GET /v1/backups/{arquivo.sqlite}`: baixa um backup autenticado.

As rotas privadas exigem `Authorization: Bearer <token>`. O upload aceita o
checksum opcional `X-Backup-SHA256` e a versao opcional `X-Database-Version`.
