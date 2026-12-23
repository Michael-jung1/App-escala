package com.aistudio.escala.importacao.dados

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Repositório para gerenciar horários de missa padrão por igreja.
 * Permite configurar múltiplos horários por dia da semana (ex.: Domingo 08:00, 19:30).
 */
interface HorarioMissaRepository {

    /**
     * Lista todos os horários de missa cadastrados para uma igreja, agrupados por dia da semana.
     * Retorna mapa: dia_semana (1=Segunda ... 7=Domingo) -> lista de horários "HH:mm" ordenados.
     */
    suspend fun listarPorIgreja(igrejaId: Long): Map<Int, List<String>>

    /**
     * Retorna apenas os horários de missa para um dia da semana específico.
     */
    suspend fun listarPorDia(igrejaId: Long, diaSemana: Int): List<String>

    /**
     * Insere ou atualiza um horário de missa para uma igreja.
     */
    suspend fun salvar(igrejaId: Long, diaSemana: Int, horario: String): Boolean

    /**
     * Remove um horário de missa específico.
     */
    suspend fun remover(igrejaId: Long, diaSemana: Int, horario: String): Boolean

    /**
     * Remove todos os horários de uma igreja.
     */
    suspend fun limparIgreja(igrejaId: Long): Boolean

    /**
     * Insere horários padrão de exemplo para uma igreja (usado na primeira configuração).
     */
    suspend fun inserirPadroesExemplo(igrejaId: Long): Boolean
}

/**
 * Implementação SQLite do HorarioMissaRepository.
 */
class SqliteHorarioMissaRepository(
    private val dbHelper: com.aistudio.escala.data.DatabaseHelper
) : HorarioMissaRepository {

    constructor(context: Context) : this(com.aistudio.escala.data.DatabaseHelper.getInstance(context.applicationContext))

    override suspend fun listarPorIgreja(igrejaId: Long): Map<Int, List<String>> = withContext(Dispatchers.IO) {
        dbHelper.listarHorariosMissaPorIgreja(igrejaId)
    }

    override suspend fun listarPorDia(igrejaId: Long, diaSemana: Int): List<String> = withContext(Dispatchers.IO) {
        dbHelper.listarHorariosMissa(igrejaId, diaSemana)
    }

    override suspend fun salvar(igrejaId: Long, diaSemana: Int, horario: String): Boolean = withContext(Dispatchers.IO) {
        dbHelper.salvarHorarioMissa(igrejaId, diaSemana, horario)
    }

    override suspend fun remover(igrejaId: Long, diaSemana: Int, horario: String): Boolean = withContext(Dispatchers.IO) {
        dbHelper.removerHorarioMissa(igrejaId, diaSemana, horario)
    }

    override suspend fun limparIgreja(igrejaId: Long): Boolean = withContext(Dispatchers.IO) {
        dbHelper.limparHorariosMissaIgreja(igrejaId)
    }

    override suspend fun inserirPadroesExemplo(igrejaId: Long): Boolean = withContext(Dispatchers.IO) {
        dbHelper.inserirHorariosPadraoExemplo(igrejaId)
    }
}

/**
     * Implementação mock em memória do HorarioMissaRepository, usada em testes/previews.
     */
class MockHorarioMissaRepository : HorarioMissaRepository {

    private val store = mutableMapOf<Long, MutableMap<Int, MutableList<String>>>()

    override suspend fun listarPorIgreja(igrejaId: Long): Map<Int, List<String>> = withContext(Dispatchers.Unconfined) {
        store[igrejaId]?.mapValues { it.value.toList() } ?: emptyMap()
    }

    override suspend fun listarPorDia(igrejaId: Long, diaSemana: Int): List<String> = withContext(Dispatchers.Unconfined) {
        store[igrejaId]?.getOrPut(diaSemana) { mutableListOf() }?.toList() ?: emptyList()
    }

    override suspend fun salvar(igrejaId: Long, diaSemana: Int, horario: String): Boolean = withContext(Dispatchers.Unconfined) {
        val horarioLimpo = horario.trim()
        if (horarioLimpo.isBlank() || diaSemana !in 1..7) return@withContext false
        store.getOrPut(igrejaId) { mutableMapOf() }.getOrPut(diaSemana) { mutableListOf() }.apply {
            if (horarioLimpo !in this) add(horarioLimpo)
            sort()
        }
        true
    }

    override suspend fun remover(igrejaId: Long, diaSemana: Int, horario: String): Boolean = withContext(Dispatchers.Unconfined) {
        store[igrejaId]?.get(diaSemana)?.remove(horario.trim()) == true
    }

    override suspend fun limparIgreja(igrejaId: Long): Boolean = withContext(Dispatchers.Unconfined) {
        store.remove(igrejaId) != null
    }

    override suspend fun inserirPadroesExemplo(igrejaId: Long): Boolean = withContext(Dispatchers.Unconfined) {
        // Mock: usa horários genéricos para testes (não tem acesso ao nome da igreja).
        // Na implementação real (SqliteHorarioMissaRepository), os horários são específicos por igreja:
        // - São José: Domingo 09:00
        // - Perpétuo Socorro: Domingo 07:30, Quarta 19:30
        // - Sagrado: Sábado 19:00, Domingo 19:00
        // - Outras: Sábado 19:00, Domingo 08:00 e 19:30, Quarta 19:00
        val padroes = mapOf(
            6 to listOf("19:00"),      // Sábado
            7 to listOf("08:00", "19:30"), // Domingo
            4 to listOf("19:00")       // Quarta
        )
        for ((diaSemana, horarios) in padroes) {
            for (horario in horarios) {
                salvar(igrejaId, diaSemana, horario)
            }
        }
        true
    }
}