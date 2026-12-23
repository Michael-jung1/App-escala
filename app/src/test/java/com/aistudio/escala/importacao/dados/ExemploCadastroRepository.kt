package com.aistudio.escala.importacao.dados

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Implementação de exemplo em memória do [CadastroRepository], útil para testes.
 * Para uso real em produção, utilize [SqliteCadastroRepository].
 */
class ExemploCadastroRepository(
    private val nomesMock: Set<String> = emptySet()
) : CadastroRepository {

    constructor(nomesCadastrados: Collection<String>) : this(nomesCadastrados.toSet())

    override suspend fun obterNomesCadastrados(): Set<String> = withContext(Dispatchers.Unconfined) {
        nomesMock
    }
}