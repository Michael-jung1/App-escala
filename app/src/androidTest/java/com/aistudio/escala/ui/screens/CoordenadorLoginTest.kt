package com.aistudio.escala.ui.screens

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.*
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.aistudio.escala.MainActivity
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Testes de instrumentação para o fluxo de login do Coordenador.
 * Cobre: primeiro acesso, tela de bloqueio, rate limiting.
 */
@RunWith(AndroidJUnit4::class)
class CoordenadorLoginTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun loginPrimeiroAcesso_fluxoCompleto_deveExibirTelaDeCadastro() {
        // Arrange: Inicia a MainActivity
        composeRule.setContent { MainActivity() }

        // Act/Assert: Verifica se a tela de primeiro acesso aparece quando não há coordenador cadastrado
        composeRule.onNodeWithTag("primeiro_acesso_nome_input").assertExists()
        composeRule.onNodeWithTag("primeiro_acesso_chave_display").assertExists()
        composeRule.onNodeWithTag("primeiro_acesso_gerar_chave_button").assertExists()
        composeRule.onNodeWithTag("primeiro_acesso_copiar_chave_button").assertExists()
        composeRule.onNodeWithTag("primeiro_acesso_confirmar_button").assertExists()
    }

    @Test
    fun loginPrimeiroAcesso_gerarChave_deveExibirChaveGerada() {
        composeRule.setContent { MainActivity() }
        composeRule.onNodeWithTag("primeiro_acesso_gerar_chave_button").performClick()
        composeRule.onNodeWithTag("primeiro_acesso_chave_display").assertIsDisplayed()
    }

    @Test
    fun loginPrimeiroAcesso_preencherNomeEGerarChave_confirmar_deveAvancar() {
        composeRule.setContent { MainActivity() }
        composeRule.onNodeWithTag("primeiro_acesso_nome_input").performTextInput("Teste Coordenador")
        composeRule.onNodeWithTag("primeiro_acesso_gerar_chave_button").performClick()
        composeRule.onNodeWithTag("primeiro_acesso_confirmar_button").performClick()

        // Após confirmar, deve ir para a tela de bloqueio (lock screen)
        composeRule.onNodeWithTag("lock_screen_container").assertExists()
        composeRule.onNodeWithTag("lock_password_input").assertExists()
        composeRule.onNodeWithTag("lock_login_button").assertExists()
    }

    @Test
    fun lockScreen_senhaIncorreta_deveMostrarErro() {
        composeRule.setContent { MainActivity() }
        // Navega direto para lock screen se já houver coordenador
        composeRule.onNodeWithTag("lock_password_input").performTextInput("senha_errada")
        composeRule.onNodeWithTag("lock_login_button").performClick()

        // Deve mostrar erro (snackbar ou mensagem de erro)
        composeRule.onNodeWithText("inválid").assertExists() // "inválida" ou "inválido"
    }

    @Test
    fun lockScreen_rateLimiting_apos5Tentativas_deveBloquearPor30Segundos() {
        composeRule.setContent { MainActivity() }
        // Teste de rate limiting: 5 tentativas erradas → bloqueio 30s
        repeat(5) {
            composeRule.onNodeWithTag("lock_password_input").performTextInput("errada$it")
            composeRule.onNodeWithTag("lock_login_button").performClick()
            composeRule.onNodeWithTag("lock_password_input").performTextInput("") // limpa
        }

        // 6ª tentativa deve mostrar mensagem de bloqueio
        composeRule.onNodeWithText("bloquead").assertExists() // "bloqueado"
    }
}