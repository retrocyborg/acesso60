package com.acesso60.ui

import br.com.acesso60.core.interpreter.CommandInterpreter
import br.com.acesso60.core.messaging.MessageFlowStep
import br.com.acesso60.core.messaging.VoiceMessageCoordinator
import br.com.acesso60.core.model.Command
import br.com.acesso60.core.model.ExecutionResult
import br.com.acesso60.core.model.InterpretationResult
import br.com.acesso60.core.model.RiskAssessment
import br.com.acesso60.core.model.ValidationResult
import br.com.acesso60.core.policy.RiskPolicy
import br.com.acesso60.core.router.CommandRouter
import br.com.acesso60.core.scripting.ScriptDefinition
import br.com.acesso60.core.scripting.ScriptEngine
import br.com.acesso60.core.scripting.ScriptRegistry
import br.com.acesso60.core.scripting.ScriptRiskEvaluator
import br.com.acesso60.core.validator.CommandValidator
import com.acesso60.ui.state.AssistantEvent
import com.acesso60.ui.state.FailureReason
import com.acesso60.execution.MutableAppDefinitionProvider
import com.acesso60.voice.SpeechFailure
import com.acesso60.voice.SpeechToTextEngine
import com.acesso60.voice.TextSpeaker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch

/** Controlador real da primeira fatia: voz, núcleo compartilhado, rotinas e executor Android. */
class RealAssistantController(
    private val scope: CoroutineScope,
    private val speechToText: SpeechToTextEngine,
    private val interpreter: CommandInterpreter,
    private val validator: CommandValidator,
    private val riskPolicy: RiskPolicy,
    private val router: CommandRouter,
    private val appDefinitionProvider: MutableAppDefinitionProvider? = null,
    private val scriptRegistry: ScriptRegistry? = null,
    private val scriptEngine: ScriptEngine? = null,
    private val scriptRiskEvaluator: ScriptRiskEvaluator = ScriptRiskEvaluator(riskPolicy),
    private val messageCoordinator: VoiceMessageCoordinator? = null,
    private val speaker: TextSpeaker? = null,
) : AssistantController {
    private val _events = MutableSharedFlow<AssistantEvent>(extraBufferCapacity = 32)
    override val events: Flow<AssistantEvent> = _events.asSharedFlow()

    private var sessionId = 0L
    private var pending: PendingAction? = null
    private var scriptJob: Job? = null
    private var messageStep: MessageFlowStep = MessageFlowStep.Idle

    init {
        appDefinitionProvider?.aliasPersistenceEvents?.let { events ->
            scope.launch {
                events.collect { event -> emit(AssistantEvent.AliasPersistenceChanged(event.alias, event.status)) }
            }
        }
    }

    override fun retryAliasPersistence(alias: String): Boolean =
        appDefinitionProvider?.retryAliasPersistence(alias) ?: false

    override fun startListening() {
        scriptJob?.cancel()
        scriptJob = null
        val currentSession = ++sessionId
        pending = null
        messageStep = MessageFlowStep.Idle
        speaker?.stop()
        speechToText.cancel()
        emit(AssistantEvent.ListeningStarted)
        recognize(currentSession)
    }

    private fun recognize(currentSession: Long) {
        speechToText.startListening(object : SpeechToTextEngine.Listener {
            override fun onPartialResult(text: String) {
                if (isCurrent(currentSession)) emit(AssistantEvent.TranscriptUpdated(text))
            }

            override fun onFinalResult(text: String) {
                if (isCurrent(currentSession)) handleTranscript(currentSession, text)
            }

            override fun onError(reason: SpeechFailure) {
                if (isCurrent(currentSession)) emit(AssistantEvent.Failed(reason.toFailureReason()))
            }
        })
    }

    override fun cancelListening() {
        scriptJob?.cancel()
        scriptJob = null
        ++sessionId
        pending = null
        resetMessageFlow()
        speechToText.cancel()
    }

    override fun confirmPending() {
        val candidate = pending ?: return
        if (!isCurrent(candidate.sessionId)) return
        pending = null
        emit(AssistantEvent.Processing)
        when (candidate) {
            is PendingAction.SingleCommand -> emitExecution(
                candidate.command,
                router.route(candidate.command, isConfirmed = true),
            )
            is PendingAction.Script -> {
                val engine = scriptEngine
                if (engine != null) {
                    scriptJob = scope.launch {
                        val result = engine.run(candidate.script, isConfirmed = true)
                        if (isCurrent(candidate.sessionId)) emitScriptExecution(result)
                    }
                } else {
                    emit(AssistantEvent.Failed(FailureReason.EXECUTION_ERROR))
                }
            }
        }
    }

    override fun cancelPending() {
        scriptJob?.cancel()
        scriptJob = null
        pending = null
        resetMessageFlow()
        speechToText.cancel()
        emit(AssistantEvent.Cancelled)
    }

    override fun dispose() {
        scriptJob?.cancel()
        scriptJob = null
        ++sessionId
        pending = null
        resetMessageFlow()
        speechToText.cancel()
        speechToText.destroy()
        speaker?.shutdown()
    }

    private fun handleTranscript(currentSession: Long, text: String) {
        emit(AssistantEvent.TranscriptUpdated(text))
        emit(AssistantEvent.Processing)

        val coordinator = messageCoordinator
        if (coordinator != null &&
            (messageStep !is MessageFlowStep.Idle || coordinator.isInitialCommand(text))
        ) {
            handleMessageTurn(currentSession, coordinator, text)
            return
        }

        // 1. Verifica se corresponde a uma rotina/script declarativo registrado
        val matchedScript = scriptRegistry?.findByAlias(text)
        if (matchedScript != null && scriptEngine != null) {
            handleScript(currentSession, matchedScript, scriptEngine)
            return
        }

        // 2. Se não for script, prossegue para interpretação de comando padrão
        when (val interpretation = interpreter.interpret(text)) {
            is InterpretationResult.Unknown -> emit(AssistantEvent.Failed(FailureReason.COMMAND_UNKNOWN))
            is InterpretationResult.Success -> handleCommand(currentSession, interpretation.command)
        }
    }

    private fun handleMessageTurn(currentSession: Long, coordinator: VoiceMessageCoordinator, text: String) {
        val turn = coordinator.handleUtterance(messageStep, text)
        val next = turn.nextStep
        if (turn.dispatchReady && next is MessageFlowStep.ReadyToDispatch) {
            messageStep = MessageFlowStep.Idle
            speak(turn.promptToSpeak)
            handleCommand(currentSession, next.toCommand())
            return
        }
        messageStep = next
        if (next is MessageFlowStep.Idle) {
            speak(turn.promptToSpeak)
            emit(AssistantEvent.Cancelled)
            return
        }
        emit(AssistantEvent.Prompt(turn.promptToSpeak))
        val resume = {
            scope.launch { if (isCurrent(currentSession)) recognize(currentSession) }
            Unit
        }
        val voice = speaker
        if (voice != null) voice.speak(turn.promptToSpeak, resume) else resume()
    }

    private fun speak(text: String) { speaker?.speak(text) }

    private fun resetMessageFlow() {
        messageStep = MessageFlowStep.Idle
        speaker?.stop()
    }

    private fun handleScript(currentSession: Long, script: ScriptDefinition, engine: ScriptEngine) {
        when (val risk = scriptRiskEvaluator.evaluate(script)) {
            RiskAssessment.LowRisk -> {
                scriptJob?.cancel()
                scriptJob = scope.launch {
                    val result = engine.run(script)
                    if (isCurrent(currentSession)) emitScriptExecution(result)
                }
            }
            is RiskAssessment.RequiresConfirmation -> {
                pending = PendingAction.Script(currentSession, script)
                emit(AssistantEvent.ConfirmationRequired(risk.message, simulated = false))
            }
        }
    }

    private fun handleCommand(currentSession: Long, command: Command) {
        when (val validation = validator.validate(command)) {
            is ValidationResult.Invalid -> emit(AssistantEvent.Failed(FailureReason.INVALID_COMMAND))
            is ValidationResult.Valid -> when (val risk = riskPolicy.evaluate(validation.command)) {
                RiskAssessment.LowRisk -> emitExecution(validation.command, router.route(validation.command))
                is RiskAssessment.RequiresConfirmation -> {
                    pending = PendingAction.SingleCommand(currentSession, validation.command)
                    emit(AssistantEvent.ConfirmationRequired(risk.message, simulated = false))
                }
            }
        }
    }

    private fun emitExecution(command: Command, result: ExecutionResult) = emitResult(
        result = result,
        deniedReason = if (command == Command.ReadScreen) FailureReason.PRIVACY_BLOCKED else FailureReason.INVALID_COMMAND,
        successVerified = command !is Command.OpenApp && command !is Command.AddAlias && command !is Command.Call && command !is Command.SendMessage,
        unavailableReason = if (command is Command.OpenApp || command is Command.SendMessage) {
            FailureReason.APPLICATION_UNAVAILABLE
        } else {
            FailureReason.SERVICE_DISABLED
        },
    )

    private fun emitScriptExecution(result: ExecutionResult) = emitResult(
        result = result,
        successVerified = false,
        unavailableReason = FailureReason.EXECUTION_ERROR,
    )

    private fun emitResult(
        result: ExecutionResult,
        deniedReason: FailureReason = FailureReason.INVALID_COMMAND,
        successVerified: Boolean,
        unavailableReason: FailureReason,
    ) = when (result) {
        is ExecutionResult.Success -> emit(AssistantEvent.Completed(result.message, verified = successVerified))
        ExecutionResult.Denied -> emit(AssistantEvent.Failed(deniedReason))
        ExecutionResult.Unavailable -> emit(AssistantEvent.Failed(unavailableReason))
        is ExecutionResult.Failure -> emit(AssistantEvent.Failed(FailureReason.EXECUTION_ERROR))
    }

    private fun isCurrent(candidate: Long): Boolean = candidate == sessionId

    private fun emit(event: AssistantEvent) {
        scope.launch { _events.emit(event) }
    }

    private sealed interface PendingAction {
        val sessionId: Long
        data class SingleCommand(override val sessionId: Long, val command: Command) : PendingAction
        data class Script(override val sessionId: Long, val script: ScriptDefinition) : PendingAction
    }

    private fun SpeechFailure.toFailureReason(): FailureReason = when (this) {
        SpeechFailure.NO_SPEECH_DETECTED -> FailureReason.NO_SPEECH_DETECTED
        SpeechFailure.RECOGNIZER_UNAVAILABLE -> FailureReason.RECOGNIZER_UNAVAILABLE
        SpeechFailure.LANGUAGE_UNAVAILABLE -> FailureReason.LANGUAGE_UNAVAILABLE
        SpeechFailure.NETWORK_UNAVAILABLE -> FailureReason.NETWORK_UNAVAILABLE
        SpeechFailure.RECOGNIZER_BUSY -> FailureReason.RECOGNIZER_BUSY
        SpeechFailure.AUDIO_UNAVAILABLE,
        SpeechFailure.PERMISSION_DENIED,
        SpeechFailure.UNKNOWN -> FailureReason.MICROPHONE_UNAVAILABLE
    }
}
