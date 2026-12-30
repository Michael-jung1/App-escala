-- =====================================================================
-- Escala Litúrgica — Endurecimento de RLS (Etapa de segurança)
--
-- Migração idempotente: reafirma o isolamento por igreja específica.
-- Não altera migrations anteriores (001, 002).
-- =====================================================================

begin;

-- ---------------------------------------------------------------------
-- 1. Reafirma RLS em todas as tabelas de negócio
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

-- ---------------------------------------------------------------------
-- 2. Função de vínculo: coordenador autenticado está ligado à igreja?
--    (recria idempotente, sem alterar a versão do 002)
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
-- 3. Coordenador_igreja: leitura apenas dos próprios vínculos
-- ---------------------------------------------------------------------

drop policy if exists coordenador_igreja_own_links on public.coordenador_igreja;
create policy "coordenador_igreja_own_links"
    on public.coordenador_igreja for select
    to authenticated
    using (
        coordenador_id in (
            select c.id from public.coordenadores c
            where c.auth_user_id = auth.uid()
        )
    );

-- ---------------------------------------------------------------------
-- 4. Igrejas: select/update apenas se vinculado à igreja específica.
--    Nenhuma política pública (anon) de leitura direta.
-- ---------------------------------------------------------------------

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
-- 5. Pessoas / Períodos / Funções: todas as operações só na igreja vinculada
-- ---------------------------------------------------------------------

drop policy if exists coordinator_managed_pessoas on public.pessoas;
create policy "coordinator_managed_pessoas"
    on public.pessoas for all
    to authenticated
    using (public.eh_coordenador_da_igreja(igreja_id))
    with check (public.eh_coordenador_da_igreja(igreja_id));

drop policy if exists coordinator_managed_periodos on public.periodos;
create policy "coordinator_managed_periodos"
    on public.periodos for all
    to authenticated
    using (public.eh_coordenador_da_igreja(igreja_id))
    with check (public.eh_coordenador_da_igreja(igreja_id));

drop policy if exists coordinator_managed_funcoes on public.funcoes;
create policy "coordinator_managed_funcoes"
    on public.funcoes for all
    to authenticated
    using (public.eh_coordenador_da_igreja(igreja_id))
    with check (public.eh_coordenador_da_igreja(igreja_id));

-- ---------------------------------------------------------------------
-- 6. Postos: função e período devem ser da MESMA igreja, e o coordenador
--    deve estar vinculado a essa igreja (USING + WITH CHECK).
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
-- 7. Escalações: posto, função, período e pessoa devem ser da MESMA igreja,
--    e o coordenador deve estar vinculado a essa igreja (USING + WITH CHECK).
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
-- 8. Paróquias: sem leitura direta para authenticated (id nem hash expostos).
--    O código da paróquia é exigido apenas pelo RPC validar_codigo_paroquia.
--    A política é recriada idempotentemente (drop if exists antes do create).
-- ---------------------------------------------------------------------

drop policy if exists paroquias_leitura_autenticada on public.paroquias;

-- ---------------------------------------------------------------------
-- 9. Função SECURITY DEFINER para validar se uma paróquia existe e está ativa.
--    Usada pelo ParoquiaGate (frontend) para confirmar o escala_par_id do localStorage.
-- ---------------------------------------------------------------------

create or replace function public.par_existe_ativa(p_id uuid)
returns json
language plpgsql
security definer
set search_path = public, pg_temp
as $$
declare
    v_existe boolean;
    v_nome text;
begin
    select exists(select 1 from public.paroquias where id = p_id and ativo = true)
    into v_existe;

    if v_existe then
        select nome into v_nome from public.paroquias where id = p_id;
    end if;

    return json_build_object('existe', v_existe, 'nome', coalesce(v_nome, ''));
end;
$$;

revoke all on function public.par_existe_ativa(uuid) from public, anon;
grant execute on function public.par_existe_ativa(uuid) to authenticated;

-- ---------------------------------------------------------------------
-- 10. (sem políticas de leitura pública direta nas tabelas de escala)
--     A leitura de escala/calendário para não-coordenadores é feita
--     exclusivamente via RPCs SECURITY DEFINER (entregues na 004), que filtram
--     por par_id e nunca vazam dados entre paróquias.
-- ---------------------------------------------------------------------

-- ---------------------------------------------------------------------
-- 11. Coordenadores: leitura apenas do próprio registro
-- ---------------------------------------------------------------------

drop policy if exists coordenadores_own_read on public.coordenadores;
create policy "coordenadores_own_read"
    on public.coordenadores for select
    to authenticated
    using (auth.uid() = auth_user_id);

-- ---------------------------------------------------------------------
-- 12. Privilégios: revoga tudo de anon/public. Não concede SELECT direto
--     em paroquias para authenticated (sem SELECT, o Postgres rejeita antes
--     de verificar RLS; as políticas de membro já restringem as demais tabelas).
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

grant select on public.igrejas to authenticated;
grant update (nome, ativa) on public.igrejas to authenticated;
grant select on public.coordenadores to authenticated;
grant select on public.coordenador_igreja to authenticated;
grant select, insert, update, delete on public.pessoas to authenticated;
grant select, insert, update, delete on public.periodos to authenticated;
grant select, insert, update, delete on public.funcoes to authenticated;
grant select, insert, update, delete on public.postos to authenticated;
grant select, insert, update, delete on public.escalacoes to authenticated;

commit;
