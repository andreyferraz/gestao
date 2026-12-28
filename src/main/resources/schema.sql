CREATE TABLE IF NOT EXISTS vendedor (
	id TEXT PRIMARY KEY,
	nome TEXT NOT NULL,
	telefone TEXT NOT NULL,
	email TEXT,
	ativo INTEGER NOT NULL DEFAULT 1 CHECK (ativo IN (0, 1))
);

CREATE TABLE IF NOT EXISTS cliente (
	id TEXT PRIMARY KEY,
	nome TEXT NOT NULL,
	contato TEXT,
	dominio_aplicacao TEXT,
	data_vencimento_dominio DATE,
	informacoes_uteis TEXT,
	valor_mensal NUMERIC NOT NULL DEFAULT 0,
	ativo INTEGER NOT NULL DEFAULT 1 CHECK (ativo IN (0, 1)),
	vendedor_id TEXT,
	created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP,
	cidade TEXT,
	FOREIGN KEY (vendedor_id) REFERENCES vendedor(id)
);

CREATE TABLE IF NOT EXISTS movimentacao (
	id TEXT PRIMARY KEY,
	tipo TEXT NOT NULL CHECK (tipo IN ('ENTRADA', 'SAIDA')),
	valor NUMERIC NOT NULL,
	data_ocorrencia DATE NOT NULL,
	descricao TEXT,
	cliente_id TEXT,
	FOREIGN KEY (cliente_id) REFERENCES cliente(id)
);

CREATE TABLE IF NOT EXISTS usuarios (
	id TEXT PRIMARY KEY,
	username TEXT NOT NULL UNIQUE,
	senha TEXT NOT NULL,
	ativo INTEGER NOT NULL DEFAULT 1 CHECK (ativo IN (0, 1)),
	role TEXT NOT NULL DEFAULT 'USER',
	totp_secret TEXT,
	totp_enabled INTEGER NOT NULL DEFAULT 0 CHECK (totp_enabled IN (0, 1)),
	last_totp_step INTEGER
);

CREATE TABLE IF NOT EXISTS usuario_recovery_code (
	id TEXT PRIMARY KEY,
	usuario_id TEXT NOT NULL,
	code_hash TEXT NOT NULL,
	used_at TEXT,
	created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP,
	FOREIGN KEY (usuario_id) REFERENCES usuarios(id)
);

CREATE TABLE IF NOT EXISTS api_token (
	id TEXT PRIMARY KEY,
	nome TEXT NOT NULL,
	escopo TEXT NOT NULL,
	token_prefix TEXT NOT NULL,
	token_hash TEXT NOT NULL UNIQUE,
	ativo INTEGER NOT NULL DEFAULT 1 CHECK (ativo IN (0, 1)),
	created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP,
	last_used_at TEXT,
	revoked_at TEXT
);

CREATE TABLE IF NOT EXISTS auditoria (
	id TEXT PRIMARY KEY,
	evento TEXT NOT NULL,
	usuario TEXT,
	alvo_tipo TEXT,
	alvo_id TEXT,
	ip_origem TEXT,
	detalhes TEXT,
	created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS lead (
	id TEXT PRIMARY KEY,
	nome TEXT NOT NULL,
	telefone TEXT NOT NULL,
	orcamento_desenvolvimento NUMERIC NOT NULL DEFAULT 0,
	orcamento_manutencao_hospedagem NUMERIC NOT NULL DEFAULT 0,
	observacoes TEXT,
	nivel_fechamento TEXT,
	created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP,
	updated_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS chamado (
	id TEXT PRIMARY KEY,
	cliente_id TEXT NOT NULL,
	descricao_problema TEXT NOT NULL,
	status TEXT NOT NULL CHECK (status IN ('ABERTO', 'RESOLVIDO')),
	created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP,
	resolved_at TEXT,
	FOREIGN KEY (cliente_id) REFERENCES cliente(id)
);

CREATE TABLE IF NOT EXISTS projeto (
	id TEXT PRIMARY KEY,
	titulo TEXT NOT NULL,
	descricao TEXT NOT NULL,
	imagem_url TEXT NOT NULL,
	link TEXT NOT NULL,
	updated_at TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS radar_uso_mensal (
	mes_ano TEXT PRIMARY KEY,
	requisicoes INTEGER NOT NULL DEFAULT 0 CHECK (requisicoes >= 0),
	updated_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS radar_decisao (
	place_id TEXT PRIMARY KEY,
	status TEXT NOT NULL CHECK (status IN ('IMPORTADO', 'DESCARTADO')),
	lead_id TEXT,
	created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP,
	updated_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP,
	FOREIGN KEY (lead_id) REFERENCES lead(id) ON DELETE SET NULL
);

CREATE INDEX IF NOT EXISTS idx_radar_decisao_status ON radar_decisao(status);
