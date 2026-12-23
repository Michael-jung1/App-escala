package com.aistudio.escala.importacao.captura

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.Rect
import android.media.ExifInterface
import android.net.Uri
import android.util.Log
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import kotlin.math.max

/**
 * OCR Local usando ML Kit Text Recognition (bundled, funciona offline).
 *
 * Pipeline:
 * 1. Recebe Uri/Bitmap -> corrige rotação EXIF
 * 2. Reusa ImageResizer (lado máximo 2048px, JPEG 85%)
 * 3. Roda TextRecognizer (latim) no-device
 * 4. Devolve List<CaixaTexto> com boundingBox, texto e confiança heurística
 *
 * Confiança: ML Kit bundled NÃO expõe confiança por elemento.
 * Heurística: texto vazio / só símbolos / < 2 chars = BAIXA; resto = MEDIA.
 * (Se no futuro a API expor confiança, basta trocar o cálculo em calcularConfiancaHeuristica)
 */
object OcrLocal {
    private const val TAG = "OcrLocal"
    private const val MAX_DIMENSION = 2048
    private const val JPEG_QUALITY = 85

    /**
     * Resultado do OCR: lista de caixas de texto detectadas.
     */
    data class CaixaTexto(
        val texto: String,
        val boundingBox: android.graphics.Rect,
        val confianca: ConfiancaOcr = ConfiancaOcr.MEDIA
    )

    enum class ConfiancaOcr {
        ALTA,
        MEDIA,
        BAIXA
    }

    data class ResultadoOcr(
        val caixas: List<CaixaTexto>,
        val larguraImagem: Int,
        val alturaImagem: Int,
        val arquivoProcessado: File? = null
    )

    /**
     * Processa uma imagem (Uri) e retorna o resultado do OCR.
     * Executa em Dispatchers.IO.
     */
    suspend fun processarImagem(context: Context, uri: Uri): ResultadoOcr = withContext(Dispatchers.IO) {
        Log.i(TAG, "Iniciando OCR local para: $uri")

        // 1. Carrega bitmap com correção EXIF
        val bitmap = carregarBitmapComExif(context, uri)

        // 2. Redimensiona usando mesma lógica do ImageResizer (reutiliza código)
        val bitmapRedimensionado = redimensionarBitmap(bitmap)
        bitmap.recycle()

        // 3. Salva arquivo temporário (para auditoria/cache)
        val tempFile = File(context.cacheDir, "ocr_temp_${System.currentTimeMillis()}.jpg")
        FileOutputStream(tempFile).use { fos ->
            bitmapRedimensionado.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, fos)
        }

        // 4. Executa OCR
        val inputImage = InputImage.fromBitmap(bitmapRedimensionado, 0)
        val recognizer: TextRecognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

        try {
            val result = Tasks.await(recognizer.process(inputImage))
            val caixas = result.textBlocks.mapNotNull { block ->
                val texto = block.text.trim()
                if (texto.isBlank()) return@mapNotNull null

                val boundingBox = block.boundingBox ?: return@mapNotNull null
                val confianca = calcularConfiancaHeuristica(texto)

                CaixaTexto(
                    texto = texto,
                    boundingBox = boundingBox,
                    confianca = confianca
                )
            }

            ResultadoOcr(
                caixas = caixas,
                larguraImagem = bitmapRedimensionado.width,
                alturaImagem = bitmapRedimensionado.height,
                arquivoProcessado = tempFile
            )
        } finally {
            recognizer.close()
            bitmapRedimensionado.recycle()
        }
    }

    /**
     * Processa um Bitmap diretamente (útil para páginas de PDF renderizadas).
     */
    suspend fun processarBitmap(bitmap: Bitmap): ResultadoOcr = withContext(Dispatchers.IO) {
        Log.i(TAG, "Iniciando OCR local para Bitmap (${bitmap.width}x${bitmap.height})")

        val bitmapRedimensionado = redimensionarBitmap(bitmap)
        // Não recicla o original - responsabilidade do chamador

        val inputImage = InputImage.fromBitmap(bitmapRedimensionado, 0)
        val recognizer: TextRecognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

        try {
            val result = Tasks.await(recognizer.process(inputImage))
            val caixas = result.textBlocks.mapNotNull { block ->
                val texto = block.text.trim()
                if (texto.isBlank()) return@mapNotNull null

                val boundingBox = block.boundingBox ?: return@mapNotNull null
                val confianca = calcularConfiancaHeuristica(texto)

                CaixaTexto(
                    texto = texto,
                    boundingBox = boundingBox,
                    confianca = confianca
                )
            }

            ResultadoOcr(
                caixas = caixas,
                larguraImagem = bitmapRedimensionado.width,
                alturaImagem = bitmapRedimensionado.height,
                arquivoProcessado = null
            )
        } finally {
            recognizer.close()
            bitmapRedimensionado.recycle()
        }
    }

    /**
     * Carrega bitmap corrigindo orientação EXIF.
     * Lê o stream uma única vez em byte array para evitar falhas em ContentProviders
     * que não permitem reabrir o stream.
     */
    private fun carregarBitmapComExif(context: Context, uri: Uri): Bitmap {
        val inputStream: InputStream = context.contentResolver.openInputStream(uri)
            ?: throw IllegalArgumentException("Não foi possível abrir a imagem: $uri")

        // Lê todo o stream em byte array (uma única leitura)
        val byteArray = inputStream.readAllBytes()
        inputStream.close()

        // Lê EXIF do byte array
        val exif = ExifInterface(java.io.ByteArrayInputStream(byteArray))
        val orientation = exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)

        // Decodifica bitmap do byte array
        val options = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val bitmap = BitmapFactory.decodeByteArray(byteArray, 0, byteArray.size, options)
            ?: throw IllegalStateException("Falha ao decodificar a imagem.")

        // Aplica rotação baseada no EXIF
        return when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> rotacionarBitmap(bitmap, 90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> rotacionarBitmap(bitmap, 180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> rotacionarBitmap(bitmap, 270f)
            else -> bitmap
        }
    }

    private fun rotacionarBitmap(source: Bitmap, degrees: Float): Bitmap {
        val matrix = Matrix().apply { postRotate(degrees) }
        val rotated = Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
        if (rotated != source) {
            source.recycle()
        }
        return rotated
    }

    /**
     * Redimensiona bitmap para caber em MAX_DIMENSION no maior lado (mesma lógica do ImageResizer).
     */
    private fun redimensionarBitmap(bitmap: Bitmap): Bitmap {
        val currentMax = max(bitmap.width, bitmap.height)
        if (currentMax <= MAX_DIMENSION) return bitmap

        val scale = MAX_DIMENSION.toFloat() / currentMax.toFloat()
        val targetW = (bitmap.width * scale).toInt()
        val targetH = (bitmap.height * scale).toInt()
        val scaled = Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
        bitmap.recycle()
        return scaled
    }

    /**
     * Heurística de confiança já que ML Kit bundled não expõe score por elemento.
     * - BAIXA: vazio, só símbolos, < 2 caracteres alfanuméricos
     * - MEDIA: resto (padrão)
     * - ALTA: reservado para futuro uso se API expor confiança real
     */
    private fun calcularConfiancaHeuristica(texto: String): ConfiancaOcr {
        val alfanumericos = texto.count { it.isLetterOrDigit() }
        val temLetras = texto.any { it.isLetter() }
        val temDigitos = texto.any { it.isDigit() }

        // Células "vazias" ou só traços/pontos
        val apenasSimbolos = texto.all { !it.isLetterOrDigit() }

        return when {
            texto.isBlank() || apenasSimbolos || alfanumericos < 2 -> ConfiancaOcr.BAIXA
            temLetras && temDigitos && texto.length >= 3 -> ConfiancaOcr.MEDIA
            else -> ConfiancaOcr.MEDIA
        }
    }

    /**
     * Limpa arquivos temporários de OCR no cache.
     */
    fun limparTemporarios(context: Context) {
        try {
            val cacheFiles = context.cacheDir.listFiles { _, name ->
                name.startsWith("ocr_temp_") && name.endsWith(".jpg")
            }
            cacheFiles?.forEach { it.delete() }
        } catch (e: Exception) {
            Log.w(TAG, "Falha ao limpar cache OCR: ${e.message}")
        }
    }
}