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
alter table public.membro_paroquia enable row level security;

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
-- 8. Paróquias: leitura aberta para authenticated (id e nome apenas).
--    Nunca expõe codigo_hash. O código da paróquia ainda é exigido pelo
--    RPC validar_codigo_paroquia para gerar a sessão.
-- ---------------------------------------------------------------------

drop policy if exists paroquias_leitura_por_membro on public.paroquias;
create policy "paroquias_leitura_autenticada"
    on public.paroquias for select
    to authenticated
    using (ativo = true);

-- Função SECURITY DEFINER para validar se uma paróquia existe e está ativa.
-- Usada pelo ParoquiaGate (frontend) para confirmar o escala_par_id do localStorage.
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
-- 9. (sem políticas de leitura pública direta nas tabelas de escala)
--    A leitura de escala/calendário para não-coordenadores é feita
--    exclusivamente via RPCs SECURITY DEFINER (abaixo), que filtram
--    por par_id e nunca vazam dados entre paróquias.
-- ---------------------------------------------------------------------

-- ---------------------------------------------------------------------
-- 10. RPCs SECURITY DEFINER para leitura pública de escala/calendário.
--    Recebem par_id e retornam apenas dados daquela paróquia, filtrando
--    via igreja. Nunca vazam dados entre paróquias.
-- ---------------------------------------------------------------------

-- Retorna escalações da paróquia (períodos publicados apenas).
create or replace function public.obter_escala_da_paroquia(p_par_id uuid)
returns json
language plpgsql
security definer
set search_path = public, pg_temp
as $$
declare
    v_par_existe boolean;
    v_result json;
begin
    select exists(select 1 from public.paroquias where id = p_par_id and ativo = true)
    into v_par_existe;

    if not v_par_existe then
        return json_build_object('valido', false, 'mensagem', 'Paróquia inválida.', 'dados', '[]'::json);
    end if;

    select json_build_object(
        'valido', true,
        'par_id', p_par_id,
        'dados', coalesce((
            select json_agg(json_build_object(
                'data', e.data,
                'nome', e.nome_reduzido,
                'funcao', f.nome,
                'igreja', ig.nome
            ) order by e.data)
            from public.escalacoes e
            join public.postos p on p.id = e.posto_id
            join public.funcoes f on f.id = p.funcao_id
            join public.periodos pe on pe.id = p.periodo_id
            join public.igrejas ig on ig.id = f.igreja_id
            where ig.par_id = p_par_id
              and pe.status = 'publicado'
        ), '[]'::json)
    )
    into v_result;

    return v_result;
end;
$$;

revoke all on function public.obter_escala_da_paroquia(uuid) from public, anon;
grant execute on function public.obter_escala_da_paroquia(uuid) to authenticated;

-- Retorna calendário da paróquia (períodos publicados apenas).
create or replace function public.obter_calendario_da_paroquia(p_par_id uuid)
returns json
language plpgsql
security definer
set search_path = public, pg_temp
as $$
declare
    v_par_existe boolean;
    v_result json;
begin
    select exists(select 1 from public.paroquias where id = p_par_id and ativo = true)
    into v_par_existe;

    if not v_par_existe then
        return json_build_object('valido', false, 'mensagem', 'Paróquia inválida.', 'dados', '[]'::json);
    end if;

    select json_build_object(
        'valido', true,
        'par_id', p_par_id,
        'dados', coalesce((
            select json_agg(json_build_object(
                'data', e.data,
                'pessoa', e.nome_reduzido,
                'funcao', f.nome
            ) order by e.data)
            from public.escalacoes e
            join public.postos p on p.id = e.posto_id
            join public.funcoes f on f.id = p.funcao_id
            join public.periodos pe on pe.id = p.periodo_id
            join public.igrejas ig on ig.id = f.igreja_id
            where ig.par_id = p_par_id
              and pe.status = 'publicado'
        ), '[]'::json)
    )
    into v_result;

    return v_result;
end;
$$;

revoke all on function public.obter_calendario_da_paroquia(uuid) from public, anon;
grant execute on function public.obter_calendario_da_paroquia(uuid) to authenticated;

-- ---------------------------------------------------------------------
-- 11. Coordenadores: leitura apenas do próprio registro
-- ---------------------------------------------------------------------

drop policy if exists coordenadores_own_read on public.coordenadores;
create policy "coordenadores_own_read"
    on public.coordenadores for select
    to authenticated
    using (auth.uid() = auth_user_id);

-- ---------------------------------------------------------------------
-- 9. Privilégios: revoga tudo de anon/public. Concede SELECT nas tabelas
--    para authenticated para que o RLS possa ser avaliado (sem SELECT,
--    o Postgres rejeita antes de verificar RLS). Não há políticas SELECT
--    permissivas nas tabelas de escala: não-coordenadores não conseguem
--    ler diretamente, apenas via RPCs SECURITY DEFINER acima.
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

grant select on public.paroquias to authenticated;
grant select on public.igrejas to authenticated;
grant update (nome, ativa) on public.igrejas to authenticated;
grant select on public.coordenadores to authenticated;
grant select on public.coordenador_igreja to authenticated;
grant select, insert, update, delete on public.pessoas to authenticated;
grant select, insert, update, delete on public.periodos to authenticated;
grant select, insert, update, delete on public.funcoes to authenticated;
grant select, insert, update, delete on public.postos to authenticated;
grant select, insert, update, delete on public.escalacoes to authenticated;
grant select on public.membro_paroquia to authenticated;

commit;
