-- Valida o código da paróquia; bloqueia o aparelho por 30 min após 5 erros.
create or replace function public.validar_codigo_paroquia(codigo_plano text, device_id text)
returns json
language plpgsql
security definer
set search_path = public, pg_temp
as $$
#variable_conflict use_column
declare
    v_par record;
    v_contador integer;
    v_bloqueado_ate timestamptz;
    v_primeiro_falha timestamptz;
    v_agora timestamptz := now();
begin
    -- uma única contagem por aparelho
    select contador, primeiro_falha, bloqueado_ate
    into v_contador, v_primeiro_falha, v_bloqueado_ate
    from tentativas_acesso
    where device_id = validar_codigo_paroquia.device_id
    order by bloqueado_ate desc nulls last, contador desc
    limit 1;

    -- bloqueio expirado: recomeça
    if v_bloqueado_ate <= v_agora then
        v_contador := 0;
        v_bloqueado_ate := null;
        v_primeiro_falha := null;
    end if;

    if v_bloqueado_ate > v_agora then
        return json_build_object(
            'valido', false, 'par_id', null, 'nome', null,
            'bloqueado_ate', v_bloqueado_ate,
            'mensagem', 'Muitas tentativas erradas. Tente novamente depois de ' ||
                        to_char(timezone('America/Sao_Paulo', v_bloqueado_ate), 'HH24:MI') || '.'
        );
    end if;

    select id, nome, codigo_hash
    into v_par
    from paroquias
    where ativo = true
      and codigo_hash = extensions.crypt(codigo_plano, codigo_hash)
    limit 1;

    if not found then
        v_contador := coalesce(v_contador, 0) + 1;
        v_bloqueado_ate := case when v_contador >= 5 then v_agora + interval '30 minutes' end;

        delete from tentativas_acesso where device_id = validar_codigo_paroquia.device_id;
        insert into tentativas_acesso (codigo_hash, device_id, contador, primeiro_falha, bloqueado_ate, atualizado_em)
        values ('falha_geral', validar_codigo_paroquia.device_id, v_contador,
                coalesce(v_primeiro_falha, v_agora), v_bloqueado_ate, v_agora);

        return json_build_object(
            'valido', false, 'par_id', null, 'nome', null,
            'bloqueado_ate', v_bloqueado_ate,
            'mensagem', 'Código da paróquia inválido.'
        );
    end if;

    -- acerto: zera a contagem do aparelho
    delete from tentativas_acesso where device_id = validar_codigo_paroquia.device_id;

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
