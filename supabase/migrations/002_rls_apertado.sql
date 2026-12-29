-- =====================================================================
-- Escala Litúrgica — RLS apertado (Etapa 1)
-- Migração de segurança: restringe leitura e escrita ao nível do banco.
--
-- Aplicar apenas em ambiente de teste. Não executar em produção sem revisão.
-- Idempotente: pode ser executada mais de vez sem erro.
-- =====================================================================

begin;

-- ---------------------------------------------------------------------
-- 1. Tabela de vínculo membro ↔ paróquia (criada já na Etapa 1)
--    Escrita direta pelo cliente fica bloqueada (sem política de insert).
--    Na Etapa 3, apenas o RPC `validar_codigo_paroquia` grava nela.
-- ---------------------------------------------------------------------

create table if not exists public.membro_paroquia (
    auth_user_id uuid not null references auth.users(id) on delete cascade,
    par_id uuid not null references public.paroquias(id) on delete cascade,
    criado_em timestamptz default now(),
    primary key (auth_user_id, par_id)
);

alter table public.membro_paroquia enable row level security;

drop policy if exists membro_paroquia_own_read on public.membro_paroquia;
create policy "membro_paroquia_own_read"
    on public.membro_paroquia for select
    to authenticated
    using (auth.uid() = auth_user_id);

-- ---------------------------------------------------------------------
-- 2. Remover políticas públicas permissivas (pelo nome exato)
-- ---------------------------------------------------------------------

drop policy if exists paroquias_public_read on public.paroquias;
drop policy if exists igrejas_public_read on public.igrejas;
drop policy if exists funcoes_public_read on public.funcoes;
drop policy if exists postos_public_read on public.postos;
drop policy if exists escalacoes_public_read on public.escalacoes;
drop policy if exists periodos_public_read on public.periodos;
drop policy if exists periodos_public_update on public.periodos;

-- ---------------------------------------------------------------------
-- 3. Função security definer: verifica vínculo de coordenador em uma igreja
-- ---------------------------------------------------------------------

create or replace function public.eh_coordenador_da_igreja(p_igreja_id uuid)
returns boolean
language plpgsql
security definer
set search_path = public, pg_temp
as $$
declare
    v_count integer;
begin
    select count(*)
    into v_count
    from public.coordenador_igreja ci
    join public.coordenadores c on c.id = ci.coordenador_id
    where ci.igreja_id = p_igreja_id
      and c.auth_user_id = auth.uid();

    return v_count > 0;
end;
$$;

revoke all on function public.eh_coordenador_da_igreja(uuid) from public, anon;
grant execute on function public.eh_coordenador_da_igreja(uuid) to authenticated;

-- ---------------------------------------------------------------------
-- 4. Igrejas: select e update apenas (sem insert, sem delete)
--    Mudança de par_id bloqueada via grant de coluna (nome, ativa).
-- ---------------------------------------------------------------------

drop policy if exists coordinator_managed_igrejas on public.igrejas;
drop policy if exists coordinator_managed_igrejas_select on public.igrejas;
drop policy if exists coordinator_managed_igrejas_update on public.igrejas;

create policy "coordinator_managed_igrejas_select"
    on public.igrejas for select
    to authenticated
    using (public.eh_coordenador_da_igreja(id));

create policy "coordinator_managed_igrejas_update"
    on public.igrejas for update
    to authenticated
    using (public.eh_coordenador_da_igreja(id))
    with check (public.eh_coordenador_da_igreja(id));

-- ---------------------------------------------------------------------
-- 5. Pessoas: todas as operações para coordenador vinculado à igreja
-- ---------------------------------------------------------------------

drop policy if exists coordinator_managed_pessoas on public.pessoas;
create policy "coordinator_managed_pessoas"
    on public.pessoas for all
    to authenticated
    using (public.eh_coordenador_da_igreja(igreja_id))
    with check (public.eh_coordenador_da_igreja(igreja_id));

-- ---------------------------------------------------------------------
-- 6. Períodos: todas as operações para coordenador vinculado à igreja
-- ---------------------------------------------------------------------

drop policy if exists coordinator_managed_periodos on public.periodos;
create policy "coordinator_managed_periodos"
    on public.periodos for all
    to authenticated
    using (public.eh_coordenador_da_igreja(igreja_id))
    with check (public.eh_coordenador_da_igreja(igreja_id));

-- ---------------------------------------------------------------------
-- 7. Funções: todas as operações para coordenador vinculado à igreja
-- ---------------------------------------------------------------------

drop policy if exists coordinator_managed_funcoes on public.funcoes;
create policy "coordinator_managed_funcoes"
    on public.funcoes for all
    to authenticated
    using (public.eh_coordenador_da_igreja(igreja_id))
    with check (public.eh_coordenador_da_igreja(igreja_id));

-- ---------------------------------------------------------------------
-- 8. Postos: função e período devem ser da MESMA igreja,
--    e o coordenador deve ser vinculado a essa igreja.
-- ---------------------------------------------------------------------

drop policy if exists coordinator_managed_postos on public.postos;
create policy "coordinator_managed_postos"
    on public.postos for all
    to authenticated
    using (
        exists (
            select 1
            from public.funcoes f
            join public.periodos pe on pe.id = postos.periodo_id
            where f.id = postos.funcao_id
              and f.igreja_id = pe.igreja_id
              and public.eh_coordenador_da_igreja(f.igreja_id)
        )
    )
    with check (
        exists (
            select 1
            from public.funcoes f
            join public.periodos pe on pe.id = postos.periodo_id
            where f.id = postos.funcao_id
              and f.igreja_id = pe.igreja_id
              and public.eh_coordenador_da_igreja(f.igreja_id)
        )
    );

-- ---------------------------------------------------------------------
-- 9. Escalações: igrejas da função, do período e da pessoa devem ser a MESMA,
--    e o coordenador deve ser vinculado a essa igreja.
-- ---------------------------------------------------------------------

drop policy if exists coordinator_managed_escalacoes on public.escalacoes;
create policy "coordinator_managed_escalacoes"
    on public.escalacoes for all
    to authenticated
    using (
        exists (
            select 1
            from public.postos p
            join public.funcoes f on f.id = p.funcao_id
            join public.periodos pe on pe.id = p.periodo_id
            join public.pessoas pe2 on pe2.id = escalacoes.pessoa_id
            where p.id = escalacoes.posto_id
              and f.igreja_id = pe.igreja_id
              and pe.igreja_id = pe2.igreja_id
              and public.eh_coordenador_da_igreja(f.igreja_id)
        )
    )
    with check (
        exists (
            select 1
            from public.postos p
            join public.funcoes f on f.id = p.funcao_id
            join public.periodos pe on pe.id = p.periodo_id
            join public.pessoas pe2 on pe2.id = escalacoes.pessoa_id
            where p.id = escalacoes.posto_id
              and f.igreja_id = pe.igreja_id
              and pe.igreja_id = pe2.igreja_id
              and public.eh_coordenador_da_igreja(f.igreja_id)
        )
    );

-- ---------------------------------------------------------------------
-- 10. Coordenador: leitura apenas do próprio registro (auth-gate Etapa 2)
-- ---------------------------------------------------------------------

drop policy if exists coordenadores_own_read on public.coordenadores;
create policy "coordenadores_own_read"
    on public.coordenadores for select
    to authenticated
    using (auth.uid() = auth_user_id);

-- ---------------------------------------------------------------------
-- 11. Leitura do membro: apenas períodos publicados e escalações deles,
--    apenas da própria paróquia (via membro_paroquia).
-- ---------------------------------------------------------------------

drop policy if exists membro_leitura_igrejas_par on public.igrejas;
create policy "membro_leitura_igrejas_par"
    on public.igrejas for select
    to authenticated
    using (
        exists (
            select 1 from public.membro_paroquia mp
            where mp.par_id = igrejas.par_id
              and mp.auth_user_id = auth.uid()
        )
    );

drop policy if exists membro_leitura_periodos_par on public.periodos;
create policy "membro_leitura_periodos_par"
    on public.periodos for select
    to authenticated
    using (
        status = 'publicado'
        and exists (
            select 1 from public.membro_paroquia mp
            join public.igrejas ig on ig.id = periodos.igreja_id
            where ig.par_id = mp.par_id
              and mp.auth_user_id = auth.uid()
        )
    );

drop policy if exists membro_leitura_funcoes_par on public.funcoes;
create policy "membro_leitura_funcoes_par"
    on public.funcoes for select
    to authenticated
    using (
        exists (
            select 1 from public.membro_paroquia mp
            join public.igrejas ig on ig.id = funcoes.igreja_id
            where ig.par_id = mp.par_id
              and mp.auth_user_id = auth.uid()
        )
    );

drop policy if exists membro_leitura_postos_par on public.postos;
create policy "membro_leitura_postos_par"
    on public.postos for select
    to authenticated
    using (
        exists (
            select 1 from public.membro_paroquia mp
            join public.funcoes f on f.id = postos.funcao_id
            join public.igrejas ig on ig.id = f.igreja_id
            join public.periodos pe on pe.id = postos.periodo_id
            where ig.par_id = mp.par_id
              and pe.status = 'publicado'
              and mp.auth_user_id = auth.uid()
        )
    );

drop policy if exists membro_leitura_escalacoes_par on public.escalacoes;
create policy "membro_leitura_escalacoes_par"
    on public.escalacoes for select
    to authenticated
    using (
        exists (
            select 1 from public.membro_paroquia mp
            join public.postos p on p.id = escalacoes.posto_id
            join public.funcoes f on f.id = p.funcao_id
            join public.periodos pe on pe.id = p.periodo_id
            join public.igrejas ig on ig.id = f.igreja_id
            where ig.par_id = mp.par_id
              and pe.status = 'publicado'
              and mp.auth_user_id = auth.uid()
        )
    );

-- ---------------------------------------------------------------------
-- 12. Privilégios de tabela
--     anon: revogar tudo (leitura pública eliminada).
--     authenticated: privilégios alinhados às políticas acima.
-- ---------------------------------------------------------------------

revoke all on all tables in schema public from public, anon;

revoke all on public.paroquias from authenticated;
revoke all on public.igrejas from authenticated;
revoke all on public.coordenadores from authenticated;
revoke all on public.coordenador_igreja from authenticated;
revoke all on public.pessoas from authenticated;
revoke all on public.periodos from authenticated;
revoke all on public.funcoes from authenticated;
revoke all on public.postos from authenticated;
revoke all on public.escalacoes from authenticated;
revoke all on public.tentativas_acesso from authenticated;
revoke all on public.membro_paroquia from authenticated;

grant select on public.igrejas to authenticated;
grant update (nome, ativa) on public.igrejas to authenticated;

grant select on public.coordenadores to authenticated;

grant select, insert, update, delete on public.pessoas to authenticated;
grant select, insert, update, delete on public.periodos to authenticated;
grant select, insert, update, delete on public.funcoes to authenticated;
grant select, insert, update, delete on public.postos to authenticated;
grant select, insert, update, delete on public.escalacoes to authenticated;

grant select on public.membro_paroquia to authenticated;

-- ---------------------------------------------------------------------
-- 13. RPCs
--     validar_codigo_paroquia: executável por authenticated (chamada do cliente logado).
--     registrar_falha_codigo: revogada de todos (corpo vazio, não expõe ao cliente).
-- ---------------------------------------------------------------------

revoke all on function public.validar_codigo_paroquia(text, text) from public, anon;
grant execute on function public.validar_codigo_paroquia(text, text) to authenticated;

revoke all on function public.registrar_falha_codigo(text, text) from public, anon, authenticated;

-- ---------------------------------------------------------------------
-- 14. Reafirmação: RLS ativado em todas as tabelas
-- ---------------------------------------------------------------------

alter table public.paroquias enable row level security;
alter table public.igrejas enable row level security;
alter table public.coordenadores enable row level security;
alter table public.coordenador_igreja enable row level security;
alter table public.pessoas enable row level security;
alter table public.periodos enable row level security;
alter table public.funcoes enable row level security;
alter table public.postos enable row level security;
alter table public.escalacoes enable row level security;
alter table public.tentativas_acesso enable row level security;

commit;