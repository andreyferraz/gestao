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
