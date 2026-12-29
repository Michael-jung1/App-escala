-- =====================================================================
-- Escala Litúrgica — Escala múltipla, horário e publicação atômica (Etapa 6)
--
-- Migração idempotente. Aplicar após: schema.sql -> 002 -> 003 -> 004_rls_pares.
-- Não executar em produção sem revisão.
-- =====================================================================

begin;

-- ---------------------------------------------------------------------
-- 1. Remover constraint que impede múltiplas pessoas na mesma função/data
-- ---------------------------------------------------------------------

do $$
begin
    if exists (
        select 1 from pg_constraint
        where conname = 'escalacoes_posto_id_data_key'
          and conrelid = 'public.escalacoes'::regclass
    ) then
        alter table public.escalacoes
            drop constraint escalacoes_posto_id_data_key;
    end if;
exception when others then
    -- constraint já removida ou não existe; segue
end $$;

do $$
begin
    if exists (
        select 1 from pg_constraint
        where conname = 'postos_periodo_id_funcao_id_key'
          and conrelid = 'public.postos'::regclass
    ) then
        alter table public.postos
            drop constraint postos_periodo_id_funcao_id_key;
    end if;
exception when others then
    -- constraint já removida ou não existe; segue
end $$;

-- ---------------------------------------------------------------------
-- 2. Horário da missa em postos (complementar, permite vários postos
--    da mesma função no mesmo período com horários diferentes)
-- ---------------------------------------------------------------------

alter table public.postos
    add column if not exists horario time;

-- ---------------------------------------------------------------------
-- 3. Travas leves contra duplicatas acidentais
-- ---------------------------------------------------------------------

create index if not exists idx_escalacoes_posto_data_nome
    on public.escalacoes (posto_id, data, nome_reduzido);

create unique index if not exists uq_postos_periodo_funcao_horario
    on public.postos (periodo_id, funcao_id, coalesce(horario, '00:00'::time));

-- ---------------------------------------------------------------------
-- 4. RPC publicar_periodo: publica um período em transação, atômica,
--    validando que auth.uid() é coordenador vinculado à igreja do período.
-- ---------------------------------------------------------------------

create or replace function public.publicar_periodo(p_periodo_id uuid)
returns json
language plpgsql
security definer
set search_path = public, extensions, pg_temp
as $$
declare
    v_coord_id uuid;
    v_igreja_id uuid;
    v_result json;
begin
    -- Coordenador vinculado à igreja do período?
    select c.id, p.igreja_id
    into v_coord_id, v_igreja_id
    from public.periodos p
    join public.coordenador_igreja ci on ci.igreja_id = p.igreja_id
    join public.coordenadores c on c.id = ci.coordenador_id
    where p.id = p_periodo_id
      and c.auth_user_id = auth.uid();

    if not found then
        return json_build_object(
            'valido', false,
            'mensagem', 'Você não tem permissão para publicar este período.'
        );
    end if;

    update public.periodos
    set status = 'publicado',
        publicado_por = v_coord_id,
        publicado_em = now(),
        versao_sync = versao_sync + 1
    where id = p_periodo_id
      and igreja_id = v_igreja_id
    returning id
    into v_result;

    if not found then
        return json_build_object(
            'valido', false,
            'mensagem', 'Período não encontrado.'
        );
    end if;

    return json_build_object(
        'valido', true,
        'periodo_id', p_periodo_id,
        'mensagem', 'Período publicado com sucesso.'
    );

exception when others then
    return json_build_object(
        'valido', false,
        'mensagem', 'Erro interno ao publicar período.'
    );
end;
$$;

revoke all on function public.publicar_periodo(uuid) from public, anon;
grant execute on function public.publicar_periodo(uuid) to authenticated;

-- ---------------------------------------------------------------------
-- 5. Atualizar RPCs de leitura mantendo checagens de vínculo/segurança,
--    adicionando horario e ordenação.
-- ---------------------------------------------------------------------

create or replace function public.obter_escala_da_paroquia(p_par_id uuid)
returns json
language plpgsql
security definer
set search_path = public, extensions, pg_temp
as $$
declare
    v_par_existe boolean;
    v_tem_vinculo boolean;
    v_result json;
begin
    select exists(select 1 from public.paroquias where id = p_par_id and ativo = true)
    into v_par_existe;

    if not v_par_existe then
        return json_build_object('valido', false, 'mensagem', 'Paróquia inválida.', 'dados', '[]'::json);
    end if;

    select (
        exists (
            select 1 from public.membro_paroquia mp
            where mp.auth_user_id = auth.uid() and mp.par_id = p_par_id
        )
        or
        exists (
            select 1 from public.coordenador_igreja ci
            join public.coordenadores c on c.id = ci.coordenador_id
            join public.igrejas ig on ig.id = ci.igreja_id
            where c.auth_user_id = auth.uid() and ig.par_id = p_par_id
        )
    ) into v_tem_vinculo;

    if not v_tem_vinculo then
        return json_build_object('valido', false, 'mensagem', 'Sem vínculo com esta paróquia.', 'dados', '[]'::json);
    end if;

    select json_build_object(
        'valido', true,
        'par_id', p_par_id,
        'dados', coalesce((
            select json_agg(json_build_object(
                'data', e.data,
                'horario', to_char(p.horario, 'HH24:MI'),
                'nome', e.nome_reduzido,
                'funcao', f.nome,
                'igreja', ig.nome
            ) order by e.data, p.horario nulls last, f.nome, e.nome_reduzido)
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

create or replace function public.obter_calendario_da_paroquia(p_par_id uuid)
returns json
language plpgsql
security definer
set search_path = public, extensions, pg_temp
as $$
declare
    v_par_existe boolean;
    v_tem_vinculo boolean;
    v_result json;
begin
    select exists(select 1 from public.paroquias where id = p_par_id and ativo = true)
    into v_par_existe;

    if not v_par_existe then
        return json_build_object('valido', false, 'mensagem', 'Paróquia inválida.', 'dados', '[]'::json);
    end if;

    select (
        exists (
            select 1 from public.membro_paroquia mp
            where mp.auth_user_id = auth.uid() and mp.par_id = p_par_id
        )
        or
        exists (
            select 1 from public.coordenador_igreja ci
            join public.coordenadores c on c.id = ci.coordenador_id
            join public.igrejas ig on ig.id = ci.igreja_id
            where c.auth_user_id = auth.uid() and ig.par_id = p_par_id
        )
    ) into v_tem_vinculo;

    if not v_tem_vinculo then
        return json_build_object('valido', false, 'mensagem', 'Sem vínculo com esta paróquia.', 'dados', '[]'::json);
    end if;

    select json_build_object(
        'valido', true,
        'par_id', p_par_id,
        'dados', coalesce((
            select json_agg(json_build_object(
                'data', e.data,
                'horario', to_char(p.horario, 'HH24:MI'),
                'pessoa', e.nome_reduzido,
                'funcao', f.nome
            ) order by e.data, p.horario nulls last, f.nome, e.nome_reduzido)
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

commit;
