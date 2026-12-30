-- =====================================================================
-- Escala Litúrgica — Corrigir privilégio de leitura em coordenador_igreja
--
-- Idempotente: garante que o papel authenticated tenha SELECT direto em
-- coordenador_igreja e a política RLS de leitura dos próprios vínculos.
-- Não altera as migrações 002–005 já validadas.
-- =====================================================================

begin;

-- Privilégio direto da tabela (faltava na 002; a 003 concede, mas reafirma aqui para não depender da ordem de aplicação).
grant select on public.coordenador_igreja to authenticated;

-- Política RLS: coordenador autenticado lê apenas os próprios vínculos.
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

commit;
