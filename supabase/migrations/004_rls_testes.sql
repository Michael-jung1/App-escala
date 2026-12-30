-- =====================================================================
-- Testes de RLS e segurança (003 + 004). Rodar SOMENTE em projeto de teste.
-- O script termina com ROLLBACK: não altera dados permanentes.
-- =====================================================================

begin;

create temp table r(n serial, teste text, ok boolean);
grant all on r to anon, authenticated;
grant usage on sequence r_n_seq to anon, authenticated;

create function pg_temp.negado(t text, q text) returns void language plpgsql as $f$
begin
  execute q;
  insert into r(teste,ok) values (t,false);
exception
  when insufficient_privilege then insert into r(teste,ok) values (t,true);
  when others then insert into r(teste,ok) values (t||' (erro inesperado '||sqlstate||': '||sqlerrm||')',false);
end $f$;

create function pg_temp.linhas(t text, q text, n int) returns void language plpgsql as $f$
declare c int;
begin
  execute q; get diagnostics c = row_count;
  insert into r(teste,ok) values (t||' (esperado '||n||', veio '||c||')', c=n);
exception when others then insert into r(teste,ok) values (t||' ('||sqlerrm||')', false);
end $f$;

create function pg_temp.confere(t text, v boolean) returns void language sql as
$f$ insert into r(teste,ok) values (t, coalesce(v,false)) $f$;

--usuários: 01 coordenador A, 02 membro da paróquia 1, 03 membro sem vínculo
insert into auth.users(id,email) values
 ('a0000000-0000-0000-0000-000000000001','ca@teste.invalid'),
 ('a0000000-0000-0000-0000-000000000002','m1@teste.invalid'),
 ('a0000000-0000-0000-0000-000000000003','m2@teste.invalid');

-- paróquias 1 e 2; igrejas A e A2 (paróquia 1), B (paróquia 2)
insert into public.paroquias(id,nome,codigo_hash,ativo) values
 ('b0000000-0000-0000-0000-000000000001','P1', extensions.crypt('codigo-teste-7391', extensions.gen_salt('bf')), true),
 ('b0000000-0000-0000-0000-000000000002','P2', extensions.crypt('outro-codigo-5512', extensions.gen_salt('bf')), true);
insert into public.igrejas(id,par_id,nome) values
 ('c0000000-0000-0000-0000-00000000000a','b0000000-0000-0000-0000-000000000001','A'),
 ('c0000000-0000-0000-0000-0000000000a2','b0000000-0000-0000-0000-000000000001','A2'),
 ('c0000000-0000-0000-0000-00000000000b','b0000000-0000-0000-0000-000000000002','B');
insert into public.coordenadores(id,auth_user_id,nome) values
 ('d0000000-0000-0000-0000-000000000001','a0000000-0000-0000-0000-000000000001','CA');
insert into public.coordenador_igreja values
 ('d0000000-0000-0000-0000-000000000001','c0000000-0000-0000-0000-00000000000a'),
 ('d0000000-0000-0000-0000-000000000001','c0000000-0000-0000-0000-0000000000a2');

-- ANON: não lê paroquias diretamente
set local role anon;
select pg_temp.negado('anon não lê paroquias', 'select id, nome from public.paroquias');
select pg_temp.negado('anon não chama validar_codigo', $q$select public.validar_codigo_paroquia('x','y')$q$);
reset role;

-- MEMBRO 1 da paróquia 1, sem vínculo ainda: RPCs barram
set local role authenticated;
set local request.jwt.claims = '{"sub":"a0000000-0000-0000-0000-000000000002"}';
select pg_temp.negado('membro não lê paroquias', 'select id, nome from public.paroquias');
select pg_temp.confere('membro sem vínculo não lê escala P1',
  public.obter_escala_da_paroquia('b0000000-0000-0000-0000-000000000001'::uuid)->>'valido' = 'false');
select pg_temp.confere('membro sem vínculo não lê calendário P1',
  public.obter_calendario_da_paroquia('b0000000-0000-0000-0000-000000000001'::uuid)->>'valido' = 'false');
select pg_temp.confere('membro sem vínculo não valida paróquia P1',
  public.par_existe_ativa('b0000000-0000-0000-0000-000000000001'::uuid)->>'existe' = 'false');

-- MEMBRO 1 valida código da P1: deve criar vínculo e liberar leitura
select pg_temp.confere('código certo aceita e cria vínculo',
  public.validar_codigo_paroquia('codigo-teste-7391','dispositivo-1')->>'valido' = 'true');
select pg_temp.linhas('membro 1 tem vínculo em membro_paroquia', 'select * from public.membro_paroquia', 1);

select pg_temp.confere('após vínculo lê escala P1',
  public.obter_escala_da_paroquia('b0000000-0000-0000-0000-000000000001'::uuid)->>'valido' = 'true');
select pg_temp.confere('após vínculo lê calendário P1',
  public.obter_calendario_da_paroquia('b0000000-0000-0000-0000-000000000001'::uuid)->>'valido' = 'true');
select pg_temp.confere('não lê escala de outra paróquia P2',
  public.obter_escala_da_paroquia('b0000000-0000-0000-0000-000000000002'::uuid)->>'valido' = 'false');

-- MEMBRO 1: 5 falhas com o mesmo usuário e 5 device_ids diferentes → não bypassa
set local request.jwt.claims = '{"sub":"a0000000-0000-0000-0000-000000000002"}';
select public.validar_codigo_paroquia('errado-1','disp-1');
select public.validar_codigo_paroquia('errado-2','disp-2');
select public.validar_codigo_paroquia('errado-3','disp-3');
select public.validar_codigo_paroquia('errado-4','disp-4');
select public.validar_codigo_paroquia('errado-5','disp-5');
select pg_temp.confere('bloqueia após 5 falhas mesmo usuário, device_ids diferentes',
  public.validar_codigo_paroquia('codigo-teste-7391','disp-6')->>'valido' = 'false');

-- Coordenador A (vinculado a igreja de P1) lê escala P1 sem membro_paroquia
set local request.jwt.claims = '{"sub":"a0000000-0000-0000-0000-000000000001"}';
select pg_temp.confere('coordenador vinculado lê escala P1 sem membro_paroquia',
  public.obter_escala_da_paroquia('b0000000-0000-0000-0000-000000000001'::uuid)->>'valido' = 'true');

-- INSERT direto em membro_paroquia por cliente é barrado (sem política de insert)
select pg_temp.negado('cliente não insere vínculo direto',
  $q$insert into public.membro_paroquia(auth_user_id,par_id) values ('a0000000-0000-0000-0000-000000000002','b0000000-0000-0000-0000-000000000002')$q$);

reset role;

do $$
declare resumo text;
begin
  select format('RELATORIO: %s PASSOU, %s FALHOU%s', count(*) filter (where ok), count(*) filter (where not ok),
         coalesce(E'\n' || string_agg('FALHOU: '||teste, E'\n' order by n) filter (where not ok), ''))
    into resumo from r;
  raise exception '%', resumo;
end $$;
rollback;
