# Deploy automatico para producao

## Chave de criptografia do serviço

O perfil `prod` exige uma chave de 32 bytes em Base64. Ela protege as informações
úteis dos clientes e os segredos de 2FA. O workflow atual envia o JAR e chama
`/usr/local/sbin/deploy-gestao` na VPS. A chave pode ficar no servidor entre
deploys, fora do Git e do GitHub Actions.

**Antes de gerar.** Identifique a unidade que o helper de deploy reinicia.
Na VPS, `systemctl list-unit-files --type=service | grep -i gestao` ajuda a
localizá-la. Confirme que é a primeira configuração da chave. Se já houver
chave ou registros `enc:v1:` em produção, preserve a chave original e use
essa mesma chave no backup e na configuração. Uma chave nova não abre esses
registros. Se a original estiver indisponível, interrompa o procedimento.

**1. No Mac, gere a primeira chave diretamente em uma mídia externa criptografada.**
Substitua o caminho pelo volume montado e desbloqueado. Confira a identidade
do volume com `diskutil info` antes de gravar. Guarde a senha da mídia em
outro local seguro.

```sh
VOLUME='/Volumes/NOME_DA_MIDIA'
CHAVE="$VOLUME/gestao-producao.key"
diskutil info "$VOLUME"
```

```sh
(umask 077; set -C; openssl rand -base64 32 > "$CHAVE")
```

O comando recusa sobrescrever um arquivo existente. Confira a leitura da
cópia antes de instalar. O resultado esperado é `32`.

```sh
openssl base64 -d -in "$CHAVE" | wc -c
```

**2. No Mac, envie a chave por SSH e compare as cópias.** Use o destino SSH
administrativo conhecido da VPS. Estes comandos usam `sudo -n` no servidor
e dispensam uma cópia intermediária na conta de deploy. Avance somente se
aparecer `Cópias idênticas`.

```sh
VPS='usuario@host'
PORTA=22
ssh -T -p "$PORTA" "$VPS" 'sudo -n install -d -m 0700 -o root -g root /etc/gestao-credenciais' &&
ssh -T -p "$PORTA" "$VPS" "sudo -n sh -ec 'umask 077; set -C; cat > /etc/gestao-credenciais/APP_ENCRYPTION_KEY'" < "$CHAVE" &&
ssh -T -p "$PORTA" "$VPS" 'sudo -n cmp -s /etc/gestao-credenciais/APP_ENCRYPTION_KEY -' < "$CHAVE" &&
echo 'Cópias idênticas'
```

Se o arquivo no servidor já existir, execute apenas a comparação. Investigue
qualquer divergência antes de reiniciar. Após confirmar a igualdade, ejete
a mídia com `diskutil eject "$VOLUME"` e guarde-a desconectada.

**3. Na VPS, vincule a chave à unidade real.** Em um sistema com
`LoadCredential=`, execute os comandos abaixo, ajustando o nome do serviço.
Mantenha as demais configurações da unidade.

```sh
UNIDADE='gestao.service'
sudo systemctl edit "$UNIDADE"
```

Acrescente estas linhas ao drop-in. Se já houver um `SPRING_CONFIG_IMPORT`,
acrescente `configtree:%d/` à lista existente, separado por vírgula.
O systemd entrega o arquivo à unidade e o Spring usa o nome do arquivo para
resolver `APP_ENCRYPTION_KEY`. [Credenciais do systemd](https://systemd.io/CREDENTIALS/) · [Configuração externa do Spring Boot](https://docs.spring.io/spring-boot/4.0/reference/features/external-config.html#features.external-config.files.configtree)

```ini
[Service]
LoadCredential=APP_ENCRYPTION_KEY:/etc/gestao-credenciais/APP_ENCRYPTION_KEY
Environment="SPRING_CONFIG_IMPORT=configtree:%d/"
```

```sh
sudo systemctl daemon-reload &&
sudo systemctl restart "$UNIDADE" &&
systemctl is-active "$UNIDADE"
```

Confirme `active` e abra `/gestao/login` no endereço de produção. Se já
existirem dados cifrados, confirme a leitura de um campo conhecido no painel.
Para restaurar a VPS, use a cópia offline correspondente ao banco e repita
a instalação e a comparação a partir do passo 2.

## Chave da Google Places API (Aba Radar)

A aba **Radar** (`/painel/radar`) usa a **Google Places API (New)** e lê a chave
via variável de ambiente/credencial (nunca versionada no Git nem no GitHub Actions):

- `APP_GOOGLE_PLACES_API_KEY`: chave da Google Places API (New) com faturamento e cota configurados no GCP. Sem ela, a aba abre normalmente em modo informativo com o botão de busca desabilitado.
- `APP_GOOGLE_PLACES_MONTHLY_LIMIT` *(opcional, padrão `900`)*: teto mensal de requisições antes do bloqueio automático (HTTP `429`).
- `APP_GOOGLE_PLACES_WARNING_THRESHOLD_PERCENT` *(opcional, padrão `80`)*: percentual para alerta visual de consumo.
- `APP_GOOGLE_PLACES_SOCIAL_DOMAINS` *(opcional)*: lista separada por vírgula de domínios tratados como "apenas rede social/agregador".
- `APP_GOOGLE_PLACES_BASE_URL` *(opcional, padrão `https://places.googleapis.com`)*: não altere em produção.

### 1. Configurar projeto e chave no Google Cloud Console

1. Crie ou selecione o projeto no GCP com conta de faturamento (*Billing*) ativa.
2. Ative **Places API (New)** (`places.googleapis.com`) — não use a *Places API* legada.
3. No painel da VPS (ou via SSH), confirme o IP público de saída (IPv4 e, se ativo, IPv6):
   ```sh
   curl -4sS https://ifconfig.me; echo
   curl -6sS https://ifconfig.me 2>/dev/null || echo 'sem-ipv6'
   ```
4. Crie uma **chave de API dedicada ao backend** com duas restrições obrigatórias:
   - **Restrição de aplicativo:** **Endereços IP** → informe o IPv4 (e o IPv6, se houver) da VPS. *Não* use "Referenciadores HTTP", pois as requisições saem do servidor Spring Boot.
   - **Restrição de API:** **Restringir chave** → selecione apenas **Places API (New)**.
5. Defina proteções de custo no GCP:
   - Em *Google Maps Platform → Quotas → Places API (New)*, configure uma cota diária conservadora (ex.: 30–60 req/dia).
   - Em *Billing → Budgets & alerts*, crie um alerta de orçamento (ex.: 50%, 90% e 100%).

> **SKU e cota gratuita:** os campos enviados em `X-Goog-FieldMask` (`places.id`, `displayName`, `primaryTypeDisplayName`, `formattedAddress`, `nationalPhoneNumber`, `internationalPhoneNumber`, `websiteUri`, `googleMapsUri`, `rating`, `userRatingCount`, `businessStatus`, `nextPageToken`) acionam o SKU **Text Search Enterprise** (sem `reviews`, `photos` ou `*`), que possui faixa gratuita mensal de **1.000 requisições**. O limite padrão do app (`900`) deixa margem de segurança. Cada página extra via `nextPageToken` conta como 1 nova requisição cobrável.

### 2. Instalar a chave na VPS (sem gravar no histórico do shell)

No Mac, execute com entrada oculta (`stty -echo`) e comparação byte a byte (`cmp -s`). O comando usa `set -C` para recusar sobrescrever um arquivo existente:

```sh
VPS='usuario@host'
PORTA=22
printf 'Cole a APP_GOOGLE_PLACES_API_KEY: '
stty -echo
IFS= read -r GOOGLE_KEY
stty echo
printf '\n'
if [ -z "$GOOGLE_KEY" ]; then
  echo 'Chave vazia; abortando.'
else
  printf '%s\n' "$GOOGLE_KEY" | ssh -T -p "$PORTA" "$VPS" "sudo -n install -d -m 0700 -o root -g root /etc/gestao-credenciais && sudo -n sh -ec 'umask 077; set -C; cat > /etc/gestao-credenciais/APP_GOOGLE_PLACES_API_KEY'" &&
  printf '%s\n' "$GOOGLE_KEY" | ssh -T -p "$PORTA" "$VPS" 'sudo -n cmp -s /etc/gestao-credenciais/APP_GOOGLE_PLACES_API_KEY -' &&
  echo 'Cópias idênticas'
  unset GOOGLE_KEY
fi
```

### 3. Vincular a credencial no systemd (preservando `APP_ENCRYPTION_KEY`)

```sh
UNIDADE='gestao.service'
sudo systemctl edit "$UNIDADE"
```

Mantenha `APP_ENCRYPTION_KEY` e `SPRING_CONFIG_IMPORT=configtree:%d/` e acrescente `LoadCredential=APP_GOOGLE_PLACES_API_KEY:...` no bloco `[Service]`:

```ini
[Service]
LoadCredential=APP_ENCRYPTION_KEY:/etc/gestao-credenciais/APP_ENCRYPTION_KEY
LoadCredential=APP_GOOGLE_PLACES_API_KEY:/etc/gestao-credenciais/APP_GOOGLE_PLACES_API_KEY
Environment="SPRING_CONFIG_IMPORT=configtree:%d/"
```

O Spring Boot `configtree:` remove automaticamente a quebra de linha final dos arquivos de credencial. Se quiser sobrescrever o limite mensal sem recompilar, acrescente `Environment="APP_GOOGLE_PLACES_MONTHLY_LIMIT=900"` (ajustado ao valor desejado).

Recarregue e reinicie o serviço:

```sh
sudo systemctl daemon-reload &&
sudo systemctl restart "$UNIDADE" &&
systemctl is-active "$UNIDADE" &&
systemctl show "$UNIDADE" -p LoadCredential
```

(`systemctl show -p LoadCredential` mostra apenas nomes e caminhos, nunca o segredo.)

### 4. Validação pós-deploy e diagnóstico

1. Acesse `/gestao/painel/radar` como `ADMIN` e confirme que o aviso *"API do Google Places não configurada"* não aparece.
2. Confirme em `GET /gestao/radar/status` (autenticado) que retorna HTTP `200` com `"apiConfigurada": true`.
3. Execute **1 busca real** (consome 1 req) e confirme os resultados e o incremento do contador (`1 / 900`).
4. Se ocorrer falha, consulte apenas os códigos seguros registrados no log:
   ```sh
   sudo journalctl -u "$UNIDADE" -n 50 --no-pager | grep -i 'Google Places'
   ```
   - `HTTP 403` + `API_KEY_IP_ADDRESS_BLOCKED`: inclua o IPv4/IPv6 real de saída da VPS na restrição de IP da chave.
   - `HTTP 403` + `API_KEY_SERVICE_BLOCKED`: ative **Places API (New)** e libere-a na restrição de API da chave.
   - `HTTP 403` + `BILLING_DISABLED`: vincule/ative a conta de faturamento (*Billing*) no projeto GCP.
   - `HTTP 400` + `API_KEY_INVALID`: chave incorreta, truncada ou com caractere extra.
   - `HTTP 400` (página 2/3): `pageToken` expirado; refaça a busca a partir da página 1.
   - `HTTP 429`: teto mensal do app (`APP_GOOGLE_PLACES_MONTHLY_LIMIT`) ou cota/rate-limit do GCP atingido.

### 5. Rotação e ambiente local

- **Rotação:** gere nova chave restrita no GCP, grave em `/etc/gestao-credenciais/APP_GOOGLE_PLACES_API_KEY.new` com `chmod 0600` e `root:root`, substitua atomicamente com `mv -f`, reinicie `$UNIDADE`, valide 1 busca e só então revogue a chave antiga.
- **Local:** adicione `APP_GOOGLE_PLACES_API_KEY=...` no `.env.local` (ignorado pelo Git e carregado por `./run.sh`).

## Procedimento legado com nohup

Este projeto agora possui deploy automatico no GitHub Actions:

- Workflow: `.github/workflows/deploy-production.yml`
- Trigger: `push` na branch `master`
- Fluxo: build Maven -> upload JAR na VPS -> para processo atual -> sobe nova versao

## 1) Criar/usar branch master

Se seu repositorio ainda usa `main`, crie e publique `master`:

```bash
git checkout -b master
git push -u origin master
```

Depois, configure `master` como branch padrao no GitHub (Settings -> Branches).

## 2) Configurar secrets no GitHub

No repositorio: Settings -> Secrets and variables -> Actions -> New repository secret

Secrets obrigatorios:

- `VPS_HOST`: IP ou dominio da VPS
- `VPS_USER`: usuario SSH
- `VPS_SSH_KEY`: chave privada SSH (conteudo completo)
- `VPS_APP_DIR`: pasta da aplicacao na VPS (ex: `/opt/gestao`)

Secrets opcionais:

- `VPS_PORT`: porta SSH (padrao 22)
- `VPS_JAVA_CMD`: comando Java (padrao `java`)
- `VPS_JVM_OPTS`: opcoes JVM (ex: `-Xms256m -Xmx512m -Dspring.profiles.active=prod`)

## 3) Como fica o deploy

A cada merge na `master`:

1. O workflow compila com `./mvnw -B clean package`
2. Copia o JAR para `/tmp/gestao-deploy` na VPS
3. Executa `deploy/deploy-vps.sh` remotamente
4. O script:
   - move o JAR para `VPS_APP_DIR/gestao.jar`
   - encerra o processo anterior (PID e fallback por nome do jar)
   - inicia novo processo com `nohup`
   - grava PID em `app.pid` e logs em `app.log`

## 4) Validar primeiro deploy

Depois de um merge na `master`, confira na VPS:

```bash
cd /opt/gestao
cat app.pid
tail -n 100 app.log
ps -fp "$(cat app.pid)"
```

## 5) Rollback manual rapido (opcional)

Se quiser rollback mais seguro no futuro, podemos evoluir para estrategia com:

- versoes por timestamp em `releases/`
- symlink `current.jar`
- rollback com um comando
