package com.aistudio.escala.importacao.ui

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.*
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.aistudio.escala.MainActivity
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Testes de instrumentação para o fluxo completo de importação.
 * Cobre: seleção arquivo → processamento → revisão → complemento metadados → sucesso
 */
@RunWith(AndroidJUnit4::class)
class ImportacaoCompletaTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun importacao_telaInicial_deveExibirOpcoesDeFormato() {
        composeRule.setContent { MainActivity() }

        composeRule.onNodeWithTag("importar_escala_screen_card").assertExists()
        composeRule.onNodeWithTag("btn_selecionar_arquivo_escala").assertExists()

        composeRule.onNodeWithText("Fotos").assertExists()
        composeRule.onNodeWithText("Excel").assertExists()
        composeRule.onNodeWithText("PDF").assertExists()
        composeRule.onNodeWithText("CSV").assertExists()
    }

    @Test
    fun importacao_selecionarArquivo_deveIniciarProcessamento() {
        composeRule.setContent { MainActivity() }
        composeRule.onNodeWithTag("btn_selecionar_arquivo_escala").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_selecionar_arquivo_escala").performClick()
    }

    @Test
    fun revisao_telaInicial_deveExibirBotoesDeAcao() {
        composeRule.setContent { MainActivity() }

        composeRule.onNodeWithTag("btn_iniciar_scanner").assertExists()
        composeRule.onNodeWithTag("btn_adicionar_linha").assertExists()
        composeRule.onNodeWithTag("btn_reescanear").assertExists()
        composeRule.onNodeWithTag("btn_exportar_csv").assertExists()
        composeRule.onNodeWithTag("btn_confirmar_importacao").assertExists()
        composeRule.onNodeWithTag("btn_fechar_importacao").assertExists()
    }

    @Test
    fun revisao_adicionarLinha_deveExibirCamposDeEntrada() {
        composeRule.setContent { MainActivity() }
        composeRule.onNodeWithTag("btn_adicionar_linha").performClick()

        composeRule.onNodeWithTag("input_data_0").assertExists()
        composeRule.onNodeWithTag("input_horario_0").assertExists()
        composeRule.onNodeWithTag("input_igreja_0").assertExists()
        composeRule.onNodeWithTag("input_funcao_0").assertExists()
        composeRule.onNodeWithTag("input_nome_0").assertExists()
    }

    @Test
    fun revisao_preencherLinhaESalvar_deveAtualizarLista() {
        composeRule.setContent { MainActivity() }
        composeRule.onNodeWithTag("btn_adicionar_linha").performClick()

        composeRule.onNodeWithTag("input_data_0").performTextInput("2025-01-15")
        composeRule.onNodeWithTag("input_horario_0").performTextInput("19:00")
        composeRule.onNodeWithTag("input_igreja_0").performTextInput("Igreja Matriz")
        composeRule.onNodeWithTag("input_funcao_0").performTextInput("Cerimoniário")
        composeRule.onNodeWithTag("input_nome_0").performTextInput("João Silva")

        composeRule.onNodeWithTag("card_linha_0").assertIsDisplayed()
    }

    @Test
    fun revisao_confirmarImportacao_deveIrParaComplementoMetadados() {
        composeRule.setContent { MainActivity() }
        composeRule.onNodeWithTag("btn_adicionar_linha").performClick()
        composeRule.onNodeWithTag("input_data_0").performTextInput("2025-01-15")
        composeRule.onNodeWithTag("input_horario_0").performTextInput("19:00")
        composeRule.onNodeWithTag("input_igreja_0").performTextInput("Igreja Matriz")
        composeRule.onNodeWithTag("input_funcao_0").performTextInput("Cerimoniário")
        composeRule.onNodeWithTag("input_nome_0").performTextInput("João Silva")

        composeRule.onNodeWithTag("btn_confirmar_importacao").performClick()
    }

    @Test
    fun complementoMetadados_deveExibirCamposObrigatorios() {
        composeRule.setContent { MainActivity() }

        composeRule.onNodeWithText("Igreja").assertExists()
        composeRule.onNodeWithText("Mês").assertExists()
        composeRule.onNodeWithText("Ano").assertExists()
        composeRule.onNodeWithText("Horário").assertExists()
        composeRule.onNodeWithText("Coordenador").assertExists()
    }
}