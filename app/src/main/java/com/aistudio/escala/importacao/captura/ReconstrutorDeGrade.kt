package com.aistudio.escala.importacao.captura

import android.graphics.Rect
import com.aistudio.escala.importacao.captura.OcrLocal.CaixaTexto
import com.aistudio.escala.importacao.captura.OcrLocal.ConfiancaOcr
import kotlin.math.abs

/**
 * Reconstrói uma grade (tabela) a partir das caixas de texto do OCR.
 *
 * Algoritmo:
 * 1. Agrupa caixas por linhas (clustering vertical por Y center)
 * 2. Ordena caixas dentro de cada linha por X (colunas)
 * 3. Detecta colunas consistentes (clustering horizontal por X center)
 * 4. Monta grade retangular List<List<String>> preenchendo células vazias
 * 5. Marca células com confiança BAIXA em GradeEscala.celulasIncertas
 *
 * Entrada: List<CaixaTexto> do OcrLocal
 * Saída: GradeEscala (grade + mapa de células incertas)
 */
object ReconstrutorDeGrade {

    private const val TAG = "ReconstrutorDeGrade"

    // Tolerância para agrupar caixas na mesma linha (pixels normalizados 0-1)
    private const val TOLERANCIA_LINHA = 0.025f // ~2.5% da altura da imagem
    // Tolerância para agrupar caixas na mesma coluna
    private const val TOLERANCIA_COLUNA = 0.03f // ~3% da largura da imagem

    /**
     * Reconstrói a grade a partir das caixas do OCR.
     */
    fun reconstruir(
        caixas: List<CaixaTexto>,
        larguraImagem: Int,
        alturaImagem: Int
    ): GradeEscala {
        if (caixas.isEmpty()) {
            return GradeEscala(emptyList(), emptySet())
        }

        // 1. Normaliza coordenadas (0.0 a 1.0) para ser independente de resolução
        val caixasNorm = caixas.map { caixa ->
            CaixaNormalizada(
                texto = caixa.texto,
                confianca = caixa.confianca,
                cx = (caixa.boundingBox.centerX()) / larguraImagem.toFloat(),
                cy = (caixa.boundingBox.centerY()) / alturaImagem.toFloat(),
                width = caixa.boundingBox.width() / larguraImagem.toFloat(),
                height = caixa.boundingBox.height() / alturaImagem.toFloat(),
                originalRect = caixa.boundingBox
            )
        }

        // 2. Agrupa em linhas (clustering por cy)
        val linhas = agruparEmLinhas(caixasNorm)

        // 3. Detecta colunas (clustering por cx nas linhas)
        val colunas = detectarColunas(linhas)

        // 4. Monta grade retangular
        val grade = montarGrade(linhas, colunas)

        // 5. Coleta células incertas (confiança BAIXA)
        val celulasIncertas = caixasNorm
            .filter { it.confianca == ConfiancaOcr.BAIXA }
            .map { it.originalRect }
            .toSet()

        return GradeEscala(grade, celulasIncertas)
    }

    /**
     * Agrupa caixas normalizadas em linhas por proximidade vertical (cy).
     * Retorna lista de linhas, cada linha = lista de caixas ordenadas por cx.
     */
    private fun agruparEmLinhas(caixas: List<CaixaNormalizada>): List<List<CaixaNormalizada>> {
        val linhas = mutableListOf<MutableList<CaixaNormalizada>>()

        // Ordena por cy (top to bottom)
        val ordenadas = caixas.sortedBy { it.cy }

        for (caixa in ordenadas) {
            var linhaEncontrada = false
            for (linha in linhas) {
                val cyMedioLinha = linha.map { it.cy }.average().toFloat()
                if (abs(caixa.cy - cyMedioLinha) <= TOLERANCIA_LINHA) {
                    linha.add(caixa)
                    linhaEncontrada = true
                    break
                }
            }
            if (!linhaEncontrada) {
                linhas.add(mutableListOf(caixa))
            }
        }

        // Ordena cada linha por cx (left to right)
        return linhas.map { it.sortedBy { it.cx } }
    }

    /**
     * Detecta colunas consistentes fazendo clustering horizontal dos centros (cx)
     * em todas as linhas.
     */
    private fun detectarColunas(linhas: List<List<CaixaNormalizada>>): List<Float> {
        // Coleta todos os cx
        val todosCx = linhas.flatMap { it.map { it.cx } }
        if (todosCx.isEmpty()) return emptyList()

        // Clustering simples: ordena e agrupa por proximidade
        val cxOrdenados = todosCx.sorted()
        val clusters = mutableListOf<MutableList<Float>>()

        for (cx in cxOrdenados) {
            var clusterEncontrado = false
            for (cluster in clusters) {
                val media = cluster.average()
                if (abs(cx - media) <= TOLERANCIA_COLUNA) {
                    cluster.add(cx)
                    clusterEncontrado = true
                    break
                }
            }
            if (!clusterEncontrado) {
                clusters.add(mutableListOf(cx))
            }
        }

        // Retorna o centroide de cada cluster (posição da coluna)
        return clusters.map { it.average().toFloat() }.sorted()
    }

    /**
     * Monta grade retangular: para cada linha, cria células alinhadas às colunas detectadas.
     * Células sem caixa OCR correspondente ficam vazias ("").
     */
    private fun montarGrade(
        linhas: List<List<CaixaNormalizada>>,
        colunas: List<Float>
    ): List<List<String>> {
        if (colunas.isEmpty()) return linhas.map { it.map { it.texto } }

        return linhas.map { linha ->
            colunas.map { colCx ->
                // Busca caixa mais próxima desta coluna nesta linha
                val melhorMatch = linha.minByOrNull { abs(it.cx - colCx) }
                if (melhorMatch != null && abs(melhorMatch.cx - colCx) <= TOLERANCIA_COLUNA) {
                    melhorMatch.texto
                } else {
                    "" // Célula vazia
                }
            }
        }
    }

    /**
     * Caixa de texto com coordenadas normalizadas (0.0 a 1.0).
     */
    private data class CaixaNormalizada(
        val texto: String,
        val confianca: ConfiancaOcr,
        val cx: Float,      // centro X normalizado
        val cy: Float,      // centro Y normalizado
        val width: Float,   // largura normalizada
        val height: Float,  // altura normalizada
        val originalRect: Rect
    )
}

/**
 * Resultado da reconstrução de grade a partir do OCR.
 * - grade: List<List<String>> compatível com DetectorDeLayout/ProcessadorGradeEscala
 * - celulasIncertas: Set de Rect (coordenadas originais da imagem) das células com confiança BAIXA
 */
data class GradeEscala(
    val grade: List<List<String>>,
    val celulasIncertas: Set<android.graphics.Rect>
)