package com.aistudio.escala.importacao.dados

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Implementação de exemplo em memória do [ScheduleRepository], útil para testes.
 * Para uso real em produção, utilize [SqliteScheduleRepository].
 */
class ExemploScheduleRepository : ScheduleRepository {

    override suspend fun verificarConflitosExistentes(linhas: List<LinhaEscala>): List<ConflitoEscala> = withContext(Dispatchers.Unconfined) {
        emptyList()
    }

    override suspend fun salvarEscala(linhas: List<LinhaEscala>): Result<ResumoGravacao> = withContext(Dispatchers.Unconfined) {
        Result.success(
            ResumoGravacao(
                inseridos = linhas.size,
                atualizados = 0,
                substituidos = 0
            )
        )
    }
}