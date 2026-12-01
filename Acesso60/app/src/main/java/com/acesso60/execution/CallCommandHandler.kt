package com.acesso60.execution

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import br.com.acesso60.core.executor.CommandHandler
import br.com.acesso60.core.model.Command
import br.com.acesso60.core.model.ExecutionResult

/** Entrada de contato retornada pela agenda para resolução de telefone. */
data class ContactPhoneEntry(
    val contactId: String,
    val displayName: String,
    val number: String,
)

/** Resolve o nome falado para um número da agenda. Ambíguo ou ausente => null. */
interface ContactPhoneResolver {
    fun phoneFor(name: String): String?
}

/**
 * Regras puras de correspondência de contato:
 * 1. Igualdade exata tem prioridade sobre primeiro nome e contenção.
 * 2. Empates no mesmo nível (dois contatos distintos) retornam null para não adivinhar.
 */
object ContactPhoneMatcher {
    private val WHITESPACE = Regex("\\s+")

    fun findUniquePhone(name: String, entries: List<ContactPhoneEntry>): String? {
        val query = AppNameMatcher.normalize(name)
        if (query.isBlank()) return null

        val exactMatches = linkedMapOf<String, String>()
        val firstNameMatches = linkedMapOf<String, String>()
        val partialMatches = linkedMapOf<String, String>()

        for (entry in entries) {
            if (entry.number.isBlank()) continue
            val display = AppNameMatcher.normalize(entry.displayName)
            when {
                display == query -> exactMatches.putIfAbsent(entry.contactId, entry.number)
                display.split(WHITESPACE).firstOrNull() == query ->
                    firstNameMatches.putIfAbsent(entry.contactId, entry.number)
                display.contains(query) -> partialMatches.putIfAbsent(entry.contactId, entry.number)
            }
        }

        return when {
            exactMatches.isNotEmpty() -> exactMatches.values.singleOrNull()
            firstNameMatches.isNotEmpty() -> firstNameMatches.values.singleOrNull()
            else -> partialMatches.values.singleOrNull()
        }
    }
}

class AndroidContactPhoneResolver(private val context: Context) : ContactPhoneResolver {
    override fun phoneFor(name: String): String? {
        if (context.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            return null
        }
        val query = AppNameMatcher.normalize(name)
        if (query.isBlank()) return null

        val entries = mutableListOf<ContactPhoneEntry>()
        context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(
                ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER,
            ),
            null,
            null,
            null,
        )?.use { c ->
            while (c.moveToNext()) {
                val contactId = c.getString(0)
                val displayName = c.getString(1)
                val number = c.getString(2)?.takeIf { it.isNotBlank() }
                if (contactId != null && displayName != null && number != null) {
                    entries += ContactPhoneEntry(contactId, displayName, number)
                }
            }
        }
        return ContactPhoneMatcher.findUniquePhone(query, entries)
    }
}

class CallCommandHandler(
    private val context: Context,
    private val resolver: ContactPhoneResolver = AndroidContactPhoneResolver(context),
    private val dialer: (action: String, phone: String) -> Unit = { action, phone ->
        val intent = Intent(action, Uri.fromParts("tel", phone, null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    },
) : CommandHandler {
    override fun supports(command: Command): Boolean = command is Command.Call

    override fun handle(command: Command): ExecutionResult {
        val call = command as? Command.Call ?: return ExecutionResult.Unavailable
        val phone = resolver.phoneFor(call.contactName)
            ?: return ExecutionResult.Failure("Não encontrei um contato único chamado ${call.contactName}.")

        val canCallDirectly = context.checkSelfPermission(Manifest.permission.CALL_PHONE) ==
            PackageManager.PERMISSION_GRANTED
        val action = if (canCallDirectly) Intent.ACTION_CALL else Intent.ACTION_DIAL
        return try {
            dialer(action, phone)
            val feedback = if (canCallDirectly) {
                "Ligando para ${call.contactName}."
            } else {
                "Abri o discador para ${call.contactName}. Toque em ligar para iniciar a chamada."
            }
            ExecutionResult.Success(feedback)
        } catch (_: ActivityNotFoundException) {
            ExecutionResult.Failure("Não há aplicativo de telefone disponível.")
        } catch (_: SecurityException) {
            ExecutionResult.Failure("Permissão insuficiente para ligar.")
        }
    }
}
