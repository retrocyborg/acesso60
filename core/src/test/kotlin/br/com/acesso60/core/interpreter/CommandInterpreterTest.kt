package br.com.acesso60.core.interpreter

import br.com.acesso60.core.model.Command
import br.com.acesso60.core.model.InterpretationResult
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

@DisplayName("UT-01 a UT-03: Testes Unitários do CommandInterpreter")
class CommandInterpreterTest {

    private val interpreter = CommandInterpreter()

    @Test
    @DisplayName("UT-01: 'voltar' deve ser interpretado como Command.Back (com tolerância a maiúsculas e espaços)")
    fun testVoltarResultsInBackCommand() {
        val variations = listOf("voltar", "Voltar", "  VOLTAR  ")
        for (input in variations) {
            val result = interpreter.interpret(input)
            assertTrue(result is InterpretationResult.Success, "Deveria interpretar '$input' com sucesso")
            assertEquals(Command.Back, (result as InterpretationResult.Success).command)
        }
    }

    @Test
    @DisplayName("UT-02: 'início' e 'inicio' devem ser interpretados como Command.Home")
    fun testInicioResultsInHomeCommand() {
        val variations = listOf("início", "inicio", "INÍCIO", "Inicio  ")
        for (input in variations) {
            val result = interpreter.interpret(input)
            assertTrue(result is InterpretationResult.Success, "Deveria interpretar '$input' com sucesso")
            assertEquals(Command.Home, (result as InterpretationResult.Success).command)
        }
    }

    @Test
    @DisplayName("UT-03: Frase desconhecida não deve gerar comando executável (retorna InterpretationResult.Unknown)")
    fun testUnknownPhraseReturnsUnknownResult() {
        val unknownInputs = listOf(
            "tocar uma música aleatória",
            "xyz123456",
            "comando que nao existe"
        )
        for (input in unknownInputs) {
            val result = interpreter.interpret(input)
            assertTrue(result is InterpretationResult.Unknown, "Entrada desconhecida '$input' deveria retornar Unknown")
            assertEquals(input, (result as InterpretationResult.Unknown).rawText)
        }
    }

    @Test
    @DisplayName("UT-03b: Comando abrir deve preservar o nome do aplicativo")
    fun testOpenAppCommandPreservesAppName() {
        val result = interpreter.interpret("  abrir whatsapp  ")

        assertEquals(
            InterpretationResult.Success(Command.OpenApp("whatsapp")),
            result
        )
    }

    @Test
    @DisplayName("UT-03c: Variações naturais de 'abrir' preservam só o nome do app")
    fun testOpenAppNaturalVariations() {
        val cases = mapOf(
            "abrir youtube" to "youtube",
            "abre o youtube" to "youtube",
            "Abra YouTube" to "youtube",
            "iniciar youtube" to "youtube",
            "abrir aplicativo youtube" to "youtube",
            "abrir o app do WhatsApp" to "whatsapp",
            "abrir a câmera" to "camera",
            "abrir google maps por favor" to "google maps",
        )
        for ((input, expectedApp) in cases) {
            assertEquals(
                InterpretationResult.Success(Command.OpenApp(expectedApp)),
                interpreter.interpret(input),
                "'$input'",
            )
        }
    }

    @Test
    @DisplayName("UT-03d: 'abrir' sozinho ou só com artigo não vira comando")
    fun testOpenWithoutAppNameIsUnknown() {
        for (input in listOf("abrir", "abrir o", "abrir aplicativo", "abre a ")) {
            assertTrue(interpreter.interpret(input) is InterpretationResult.Unknown, "'$input'")
        }
    }

    @Test
    @DisplayName("UT-06: 'ligar para <contato>' gera Command.Call, ignorando artigos e 'por favor'")
    fun testCallCommandExtractsContactName() {
        val cases = mapOf(
            "ligar para maria" to "maria",
            "Liga pra Maria Silva" to "maria silva",
            "ligue para o joao por favor" to "joao",
        )
        for ((input, expected) in cases) {
            assertEquals(
                InterpretationResult.Success(Command.Call(expected)),
                interpreter.interpret(input),
                "Falha ao interpretar '$input'"
            )
        }
    }

    @Test
    @DisplayName("UT-06b: verbo de ligar sem contato retorna Unknown")
    fun testCallWithoutContactIsUnknown() {
        assertTrue(interpreter.interpret("ligar para") is InterpretationResult.Unknown)
    }
}
