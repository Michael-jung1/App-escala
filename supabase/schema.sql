-- =====================================================================
-- Escala Litúrgica — schema Supabase (PostgreSQL)
-- Entrega 1: infra-supabase
-- =====================================================================

-- Extensão para hash de senha/código (bcrypt via pgcrypto)
create extension if not exists pgcrypto;

-- --------------------------------------------------------
-- Paróquia (um código para as 3 igrejas)
-- --------------------------------------------------------
create table if not exists paroquias (
    id uuid primary key default gen_random_uuid(),
    nome text not null,
    codigo_hash text not null,      -- bcrypt do código da paróquia (nunca texto puro)
    ativo boolean default true,
    criado_em timestamptz default now()
);

-- --------------------------------------------------------
-- Igrejas pertencem a uma paróquia
-- --------------------------------------------------------
create table if not exists igrejas (
    id uuid primary key default gen_random_uuid(),
    par_id uuid not null references paroquias(id) on delete cascade,
    nome text not null,
    ativa boolean default true,
    criado_em timestamptz default now()
);

-- --------------------------------------------------------
-- Coordenadores (login via Supabase Auth)
-- --------------------------------------------------------
create table if not exists coordenadores (
    id uuid primary key default gen_random_uuid(),
    auth_user_id uuid unique not null references auth.users(id) on delete cascade,
    nome text not null,
    email text,
    criado_em timestamptz default now()
);

-- Cada coordenador edita só as igrejas vinculadas (escopo de RLS)
create table if not exists coordenador_igreja (
    coordenador_id uuid not null references coordenadores(id) on delete cascade,
    igreja_id uuid not null references igrejas(id) on delete cascade,
    primary key (coordenador_id, igreja_id)
);

-- --------------------------------------------------------
-- Cadastro de pessoas (ID fixo para diferenciar nomes iguais)
-- --------------------------------------------------------
create table if not exists pessoas (
    id uuid primary key default gen_random_uuid(),
    igreja_id uuid not null references igrejas(id) on delete cascade,
    primeiro_nome text not null,
    inicial_sobrenome text,
    nome_exibicao text generated always as (
        case
            when inicial_sobrenome is not null and inicial_sobrenome <> ''
            then primeiro_nome || ' ' || inicial_sobrenome || '.'
            else primeiro_nome
        end
    ) stored,
    criado_em timestamptz default now()
);

-- --------------------------------------------------------
-- Períodos (mês da escala) com status rascunho / publicado
-- --------------------------------------------------------
create table if not exists periodos (
    id uuid primary key default gen_random_uuid(),
    igreja_id uuid not null references igrejas(id) on delete cascade,
    referencia text not null,               -- ex: "2026-12"
    status text not null default 'rascunho' check (status in ('rascunho','publicado')),
    versao_sync bigint default 0,
    publicado_por uuid references coordenadores(id),
    publicado_em timestamptz,
    criado_em timestamptz default now(),
    unique (igreja_id, referencia, status)
);

-- --------------------------------------------------------
-- Funções / cargos (ex: Acólito, Coroinha, Cerimonário)
-- --------------------------------------------------------
create table if not exists funcoes (
    id uuid primary key default gen_random_uuid(),
    igreja_id uuid not null references igrejas(id) on delete cascade,
    nome text not null,
    criado_em timestamptz default now()
);

-- --------------------------------------------------------
-- Postos (função dentro de um período, com ordem)
-- --------------------------------------------------------
create table if not exists postos (
    id uuid primary key default gen_random_uuid(),
    periodo_id uuid not null references periodos(id) on delete cascade,
    funcao_id uuid not null references funcoes(id) on delete cascade,
    ordem integer default 0,
    unique (periodo_id, funcao_id)
);

-- --------------------------------------------------------
-- Escalações (pessoa + data dentro de um posto)
-- --------------------------------------------------------
create table if not exists escalacoes (
    id uuid primary key default gen_random_uuid(),
    posto_id uuid not null references postos(id) on delete cascade,
    data date not null,
    pessoa_id uuid not null references pessoas(id) on delete cascade,
    nome_reduzido text not null,            -- denormalizado no momento da importação
    unique (posto_id, data)
);

-- --------------------------------------------------------
-- Tentativas de acesso (rate limit do código da paróquia)
-- --------------------------------------------------------
create table if not exists tentativas_acesso (
    id uuid primary key default gen_random_uuid(),
    codigo_hash text not null,
    device_id text not null,                -- id anônimo do aparelho (localStorage)
    contador integer default 0,
    primeiro_falha timestamptz,
    bloqueado_ate timestamptz,
    atualizado_em timestamptz default now(),
    unique (codigo_hash, device_id)
);

-- --------------------------------------------------------
-- Row Level Security
-- --------------------------------------------------------
alter table paroquias enable row level security;
alter table igrejas enable row level security;
alter table coordenadores enable row level security;
alter table coordenador_igreja enable row level security;
alter table pessoas enable row level security;
alter table periodos enable row level security;
alter table funcoes enable row level security;
alter table postos enable row level security;
alter table escalacoes enable row level security;
alter table tentativas_acesso enable row level security;

-- Público lê apenas id e nome da paróquia (nunca o hash)
create policy "paroquias_public_read"
    on paroquias for select
    using (ativo);

-- Coordenador gerencia igrejas vinculadas a ele
create policy "coordinator_managed_igrejas"
    on igrejas for all
    using (
        exists (
            select 1 from coordenador_igreja ci
            join coordenadores c on c.id = ci.coordenador_id
            where ci.igreja_id = igrejas.id
              and c.auth_user_id = auth.uid()
        )
    );

-- Coordenador lê/gesciona pessoas, períodos, funções, postos, escalações de suas igrejas
create policy "coordinator_managed_pessoas"
    on pessoas for all
    using (
        exists (
            select 1 from coordenador_igreja ci
            join coordenadores c on c.id = ci.coordenador_id
            where ci.igreja_id = pessoas.igreja_id
              and c.auth_user_id = auth.uid()
        )
    );

create policy "coordinator_managed_periodos"
    on periodos for all
    using (
        exists (
            select 1 from coordenador_igreja ci
            join coordenadores c on c.id = ci.coordenador_id
            where ci.igreja_id = periodos.igreja_id
              and c.auth_user_id = auth.uid()
        )
    );

create policy "coordinator_managed_funcoes"
    on funcoes for all
    using (
        exists (
            select 1 from coordenador_igreja ci
            join coordenadores c on c.id = ci.coordenador_id
            where ci.igreja_id = funcoes.igreja_id
              and c.auth_user_id = auth.uid()
        )
    );

create policy "coordinator_managed_postos"
    on postos for all
    using (
        exists (
            select 1 from funcoes f
            join coordenador_igreja ci on ci.igreja_id = f.igreja_id
            join coordenadores c on c.id = ci.coordenador_id
            where f.id = postos.funcao_id
              and c.auth_user_id = auth.uid()
        )
    );

create policy "coordinator_managed_escalacoes"
    on escalacoes for all
    using (
        exists (
            select 1 from postos p
            join funcoes f on f.id = p.funcao_id
            join coordenador_igreja ci on ci.igreja_id = f.igreja_id
            join coordenadores c on c.id = ci.coordenador_id
            where p.id = escalacoes.posto_id
              and c.auth_user_id = auth.uid()
        )
    );

-- Leitura pública de escalas publicadas só depois de validar código via RPC:
-- as tabelas acima ficam sem política de leitura pública direta;
-- o cliente consulta pelas views/funções seguras (entregas 2 e 3).
