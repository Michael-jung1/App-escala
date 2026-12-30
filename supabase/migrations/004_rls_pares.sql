-- =====================================================================
-- Escala Litúrgica — Segurança de sessão e paróquia (Etapa 3)
--
-- Migração idempotente. Aplicar após: schema.sql -> 002 -> 003.
-- Não executar em produção sem revisão.
-- =====================================================================

begin;

-- ---------------------------------------------------------------------
-- 1. tentativas_acesso: vincula ao usuário autenticado (auth.uid())
--    Rate limit agregado por auth_user_id (device_id é complementar,
--    nunca permite bypass por aparelho novo).
-- ---------------------------------------------------------------------

alter table public.tentativas_acesso
    add column if not exists auth_user_id uuid
        references auth.users(id) on delete cascade;

-- Limpa linhas órfãs do legado (sem usuário autenticado).
delete from public.tentativas_acesso where auth_user_id is null;

-- Troca a constraint única antiga (device_id) por uma por usuário.
do $$
begin
    if exists (
        select 1 from pg_constraint
        where conname = 'tentativas_acesso_codigo_hash_device_id_key'
          and conrelid = 'public.tentativas_acesso'::regclass
    ) then
        alter table public.tentativas_acesso
            drop constraint tentativas_acesso_codigo_hash_device_id_key;
    end if;
exception when others then
    -- constraint já removida ou não existe; segue
end $$;

alter table public.tentativas_acesso
  drop constraint if exists tentativas_acesso_auth_user_id_device_id_key;


alter table public.tentativas_acesso
    add constraint tentativas_acesso_auth_user_id_device_id_key
        unique (auth_user_id, device_id);

-- ---------------------------------------------------------------------
-- 2. Privilégios: paroquias e membro_paroquia fechados para clientes
-- ---------------------------------------------------------------------

revoke all on public.paroquias from public, anon, authenticated;
revoke all on public.membro_paroquia from public, anon, authenticated;

grant select on public.membro_paroquia to authenticated;

-- ---------------------------------------------------------------------
-- 3. Membro_paroquia: reafirma RLS e política de leitura própria
-- ---------------------------------------------------------------------

alter table public.membro_paroquia enable row level security;

drop policy if exists membro_paroquia_own_read on public.membro_paroquia;
create policy "membro_paroquia_own_read"
    on public.membro_paroquia for select
    to authenticated
    using (auth.uid() = auth_user_id);

-- ---------------------------------------------------------------------
-- 4. RPCs SECURITY DEFINER atualizadas
--    search_path inclui extensions (pgcrypto) e pg_temp.
-- ---------------------------------------------------------------------

-- 4a. validar_codigo_paroquia: bloqueio por auth.uid(), grava vínculo no acerto.
create or replace function public.validar_codigo_paroquia(codigo_plano text, device_id text)
returns json
language plpgsql
security definer
set search_path = public, extensions, pg_temp
as $$
#variable_conflict use_column
declare
    v_uid uuid := auth.uid();
    v_par record;
    v_contador integer := 0;
    v_bloqueado_ate timestamptz;
    v_primeiro_falha timestamptz;
    v_agora timestamptz := now();
    v_dev text := coalesce(nullif(trim(device_id), ''), 'desconhecido');
begin
    if v_uid is null then
        return json_build_object(
            'valido', false, 'par_id', null, 'nome', null,
            'bloqueado_ate', null,
            'mensagem', 'Sessão inválida. Faça login novamente.'
        );
    end if;

    -- bloqueio agregado por usuário (ignora device_id)
    select contador, primeiro_falha, bloqueado_ate
    into v_contador, v_primeiro_falha, v_bloqueado_ate
    from public.tentativas_acesso
    where auth_user_id = v_uid
    order by bloqueado_ate desc nulls last, contador desc
    limit 1;

    if v_bloqueado_ate is not null and v_bloqueado_ate > v_agora then
        return json_build_object(
            'valido', false, 'par_id', null, 'nome', null,
            'bloqueado_ate', v_bloqueado_ate,
            'mensagem', 'Muitas tentativas erradas. Tente novamente depois de ' ||
                        to_char(timezone('America/Sao_Paulo', v_bloqueado_ate), 'HH24:MI') || '.'
        );
    end if;

    if v_bloqueado_ate is not null and v_bloqueado_ate <= v_agora then
        v_contador := 0;
        v_bloqueado_ate := null;
        v_primeiro_falha := null;
    end if;

    select id, nome, codigo_hash
    into v_par
    from public.paroquias
    where ativo = true
      and codigo_hash = extensions.crypt(codigo_plano, codigo_hash)
    limit 1;

    if not found then
        v_contador := coalesce(v_contador, 0) + 1;
        v_bloqueado_ate := case when v_contador >= 5 then v_agora + interval '30 minutes' end;

        delete from public.tentativas_acesso where auth_user_id = v_uid;
        insert into public.tentativas_acesso
            (codigo_hash, auth_user_id, device_id, contador, primeiro_falha, bloqueado_ate, atualizado_em)
        values ('falha_geral', v_uid, v_dev, v_contador,
                coalesce(v_primeiro_falha, v_agora), v_bloqueado_ate, v_agora);

        return json_build_object(
            'valido', false, 'par_id', null, 'nome', null,
            'bloqueado_ate', v_bloqueado_ate,
            'mensagem', 'Código da paróquia inválido.'
        );
    end if;

    -- acerto: grava vínculo membro ↔ paróquia e zera falhas do usuário
    insert into public.membro_paroquia (auth_user_id, par_id)
    values (v_uid, v_par.id)
    on conflict (auth_user_id, par_id) do nothing;

    delete from public.tentativas_acesso where auth_user_id = v_uid;

    return json_build_object(
        'valido', true, 'par_id', v_par.id, 'nome', v_par.nome,
        'bloqueado_ate', null, 'mensagem', null
    );

exception when others then
    return json_build_object(
        'valido', false, 'par_id', null, 'nome', null,
        'bloqueado_ate', null,
        'mensagem', 'Erro interno ao validar código.'
    );
end;
$$;

revoke all on function public.validar_codigo_paroquia(text, text) from public, anon;
grant execute on function public.validar_codigo_paroquia(text, text) to authenticated;

-- 4b. obter_escala_da_paroquia: exige vínculo membro ou coordenador da igreja da paróquia.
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

    -- Só libera se o usuário for membro da paróquia OU coordenador vinculado a igreja dela.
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

-- 4c. obter_calendario_da_paroquia: mesma regra de vínculo.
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

-- 4d. par_existe_ativa: mesma regra de vínculo (não confia no par_id do cliente).
create or replace function public.par_existe_ativa(p_id uuid)
returns json
language plpgsql
security definer
set search_path = public, extensions, pg_temp
as $$
declare
    v_existe boolean;
    v_nome text;
    v_tem_vinculo boolean;
begin
    select exists(select 1 from public.paroquias where id = p_id and ativo = true)
    into v_existe;

    if not v_existe then
        return json_build_object('existe', false, 'nome', '');
    end if;

    select nome into v_nome from public.paroquias where id = p_id;

    select (
        exists (
            select 1 from public.membro_paroquia mp
            where mp.auth_user_id = auth.uid() and mp.par_id = p_id
        )
        or
        exists (
            select 1 from public.coordenador_igreja ci
            join public.coordenadores c on c.id = ci.coordenador_id
            join public.igrejas ig on ig.id = ci.igreja_id
            where c.auth_user_id = auth.uid() and ig.par_id = p_id
        )
    ) into v_tem_vinculo;

    if not v_tem_vinculo then
        return json_build_object('existe', false, 'nome', '');
    end if;

    return json_build_object('existe', true, 'nome', coalesce(v_nome, ''));
end;
$$;

revoke all on function public.par_existe_ativa(uuid) from public, anon;
grant execute on function public.par_existe_ativa(uuid) to authenticated;

commit;
