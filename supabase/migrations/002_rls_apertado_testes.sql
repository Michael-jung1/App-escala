-- Testes de RLS da migração 002. Rodar SOMENTE em projeto de teste.
-- O script termina de propósito com um "ERROR: RELATORIO ...": é o resultado,
-- e o erro desfaz todos os dados de teste.
begin;

create temp table r(n serial, teste text, ok boolean);
grant all on r to anon, authenticated;
grant usage on sequence r_n_seq to anon, authenticated;

-- ok se o comando for barrado por permissão/RLS (42501)
create function pg_temp.negado(t text, q text) returns void language plpgsql as $f$
begin
  execute q;
  insert into r(teste,ok) values (t,false);
exception
  when insufficient_privilege then insert into r(teste,ok) values (t,true);
  when others then insert into r(teste,ok) values (t||' (erro inesperado '||sqlstate||': '||sqlerrm||')',false);
end $f$;

-- ok se o comando atingir/retornar exatamente n linhas
create function pg_temp.linhas(t text, q text, n int) returns void language plpgsql as $f$
declare c int;
begin
  execute q; get diagnostics c = row_count;
  insert into r(teste,ok) values (t||' (esperado '||n||', veio '||c||')', c=n);
exception when others then insert into r(teste,ok) values (t||' ('||sqlerrm||')', false);
end $f$;

create function pg_temp.confere(t text, v boolean) returns void language sql as
$f$ insert into r(teste,ok) values (t, coalesce(v,false)) $f$;

-- usuários: a0..01 coordenador A, 02 coordenador B, 03 membro da paróquia 1
insert into auth.users(id,email) values
 ('a0000000-0000-0000-0000-000000000001','ca@teste.invalid'),
 ('a0000000-0000-0000-0000-000000000002','cb@teste.invalid'),
 ('a0000000-0000-0000-0000-000000000003','m@teste.invalid');
-- paróquias 1 e 2; igrejas: A e A2 (paróquia 1), B (paróquia 2)
insert into public.paroquias(id,nome,codigo_hash) values
 ('b0000000-0000-0000-0000-000000000001','P1', extensions.crypt('teste-codigo-7391', extensions.gen_salt('bf'))),
 ('b0000000-0000-0000-0000-000000000002','P2', extensions.crypt('outro-codigo-5512', extensions.gen_salt('bf')));
insert into public.igrejas(id,par_id,nome) values
 ('c0000000-0000-0000-0000-00000000000a','b0000000-0000-0000-0000-000000000001','A'),
 ('c0000000-0000-0000-0000-0000000000a2','b0000000-0000-0000-0000-000000000001','A2'),
 ('c0000000-0000-0000-0000-00000000000b','b0000000-0000-0000-0000-000000000002','B');
insert into public.coordenadores(id,auth_user_id,nome) values
 ('d0000000-0000-0000-0000-000000000001','a0000000-0000-0000-0000-000000000001','CA'),
 ('d0000000-0000-0000-0000-000000000002','a0000000-0000-0000-0000-000000000002','CB');
insert into public.coordenador_igreja values
 ('d0000000-0000-0000-0000-000000000001','c0000000-0000-0000-0000-00000000000a'),
 ('d0000000-0000-0000-0000-000000000001','c0000000-0000-0000-0000-0000000000a2'),
 ('d0000000-0000-0000-0000-000000000002','c0000000-0000-0000-0000-00000000000b');
insert into public.membro_paroquia(auth_user_id,par_id) values
 ('a0000000-0000-0000-0000-000000000003','b0000000-0000-0000-0000-000000000001');
insert into public.pessoas(id,igreja_id,primeiro_nome) values
 ('e0000000-0000-0000-0000-00000000000a','c0000000-0000-0000-0000-00000000000a','Ana'),
 ('e0000000-0000-0000-0000-00000000000b','c0000000-0000-0000-0000-00000000000b','Bia');
insert into public.funcoes(id,igreja_id,nome) values
 ('f0000000-0000-0000-0000-00000000000a','c0000000-0000-0000-0000-00000000000a','FA'),
 ('f0000000-0000-0000-0000-0000000000a2','c0000000-0000-0000-0000-0000000000a2','FA2'),
 ('f0000000-0000-0000-0000-00000000000b','c0000000-0000-0000-0000-00000000000b','FB');
insert into public.periodos(id,igreja_id,referencia,status) values
 ('10000000-0000-0000-0000-00000000000a','c0000000-0000-0000-0000-00000000000a','2026-12','publicado'),
 ('10000000-0000-0000-0000-0000000000a9','c0000000-0000-0000-0000-00000000000a','2027-01','rascunho'),
 ('10000000-0000-0000-0000-0000000000a2','c0000000-0000-0000-0000-0000000000a2','2026-12','publicado'),
 ('10000000-0000-0000-0000-00000000000b','c0000000-0000-0000-0000-00000000000b','2026-12','publicado');
insert into public.postos(id,periodo_id,funcao_id) values
 ('20000000-0000-0000-0000-00000000000a','10000000-0000-0000-0000-00000000000a','f0000000-0000-0000-0000-00000000000a'),
 ('20000000-0000-0000-0000-0000000000a9','10000000-0000-0000-0000-0000000000a9','f0000000-0000-0000-0000-00000000000a'),
 ('20000000-0000-0000-0000-00000000000b','10000000-0000-0000-0000-00000000000b','f0000000-0000-0000-0000-00000000000b');
insert into public.escalacoes(posto_id,data,pessoa_id,nome_reduzido) values
 ('20000000-0000-0000-0000-00000000000a','2026-12-25','e0000000-0000-0000-0000-00000000000a','Ana'),
 ('20000000-0000-0000-0000-0000000000a9','2027-01-10','e0000000-0000-0000-0000-00000000000a','Ana'),
 ('20000000-0000-0000-0000-00000000000b','2026-12-25','e0000000-0000-0000-0000-00000000000b','Bia');

-- ANON
set local role anon;
select pg_temp.negado('anon não lê '||t, 'select * from public.'||t)
 from unnest(array['paroquias','igrejas','coordenadores','coordenador_igreja','pessoas','periodos','funcoes','postos','escalacoes','tentativas_acesso','membro_paroquia']) t;
select pg_temp.negado('anon não atualiza periodos', $q$update public.periodos set status='publicado'$q$);
select pg_temp.negado('anon não apaga escalacoes', 'delete from public.escalacoes');
select pg_temp.negado('anon não chama o RPC', $q$select public.validar_codigo_paroquia('x','y')$q$);

-- MEMBRO da paróquia 1
reset role; set local role authenticated;
set local request.jwt.claims = '{"sub":"a0000000-0000-0000-0000-000000000003"}';
select pg_temp.linhas('membro vê as 2 igrejas dele', 'select * from public.igrejas', 2);
select pg_temp.linhas('membro vê só períodos publicados', 'select * from public.periodos', 2);
select pg_temp.linhas('membro vê só postos publicados', 'select * from public.postos', 1);
select pg_temp.linhas('membro vê só escalações publicadas', 'select * from public.escalacoes', 1);
select pg_temp.linhas('membro não vê pessoas', 'select * from public.pessoas', 0);
select pg_temp.linhas('membro vê o próprio vínculo', 'select * from public.membro_paroquia', 1);
select pg_temp.linhas('membro não altera período', $q$update public.periodos set status='rascunho'$q$, 0);
select pg_temp.linhas('membro não apaga escalação', 'delete from public.escalacoes', 0);
select pg_temp.negado('membro não cria período', $q$insert into public.periodos(igreja_id,referencia) values ('c0000000-0000-0000-0000-00000000000a','2028-01')$q$);
select pg_temp.negado('membro não se vincula a outra paróquia', $q$insert into public.membro_paroquia(auth_user_id,par_id) values ('a0000000-0000-0000-0000-000000000003','b0000000-0000-0000-0000-000000000002')$q$);
select pg_temp.negado('membro não lê paroquias', 'select * from public.paroquias');

-- COORDENADOR A (igrejas A e A2)
set local request.jwt.claims = '{"sub":"a0000000-0000-0000-0000-000000000001"}';
select pg_temp.linhas('coord. A vê só as igrejas dele', 'select * from public.igrejas', 2);
select pg_temp.linhas('coord. A vê os rascunhos dele', 'select * from public.periodos', 3);
select pg_temp.linhas('coord. A não vê vínculo de membro', 'select * from public.membro_paroquia', 0);
select pg_temp.linhas('coord. A renomeia a igreja', $q$update public.igrejas set nome='A nova' where id='c0000000-0000-0000-0000-00000000000a'$q$, 1);
select pg_temp.negado('coord. A não muda par_id', $q$update public.igrejas set par_id='b0000000-0000-0000-0000-000000000002'$q$);
select pg_temp.negado('coord. A não apaga igreja', 'delete from public.igrejas');
select pg_temp.linhas('coord. A não altera período de B', $q$update public.periodos set status='rascunho' where igreja_id='c0000000-0000-0000-0000-00000000000b'$q$, 0);
select pg_temp.linhas('coord. A cria posto válido', $q$insert into public.postos(periodo_id,funcao_id) values ('10000000-0000-0000-0000-0000000000a2','f0000000-0000-0000-0000-0000000000a2')$q$, 1);
select pg_temp.negado('posto com função de A e período de A2', $q$insert into public.postos(periodo_id,funcao_id) values ('10000000-0000-0000-0000-0000000000a2','f0000000-0000-0000-0000-00000000000a')$q$);
select pg_temp.negado('posto com período de B', $q$insert into public.postos(periodo_id,funcao_id) values ('10000000-0000-0000-0000-00000000000b','f0000000-0000-0000-0000-00000000000a')$q$);
select pg_temp.negado('escalação com pessoa de B', $q$insert into public.escalacoes(posto_id,data,pessoa_id,nome_reduzido) values ('20000000-0000-0000-0000-00000000000a','2026-12-26','e0000000-0000-0000-0000-00000000000b','Bia')$q$);
select pg_temp.negado('coord. A não cria coordenador', $q$insert into public.coordenadores(auth_user_id,nome) values ('a0000000-0000-0000-0000-000000000003','x')$q$);
select pg_temp.negado('coord. A não se vincula à igreja B', $q$insert into public.coordenador_igreja values ('d0000000-0000-0000-0000-000000000001','c0000000-0000-0000-0000-00000000000b')$q$);

-- CÓDIGO DA PARÓQUIA e bloqueio
select pg_temp.confere('código certo é aceito', public.validar_codigo_paroquia('teste-codigo-7391','aparelho-teste')->>'valido' = 'true');
select public.validar_codigo_paroquia('errado','aparelho-teste') from generate_series(1,5);
select pg_temp.confere('bloqueia após 5 erros, mesmo com o código certo', public.validar_codigo_paroquia('teste-codigo-7391','aparelho-teste')->>'valido' = 'false');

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
