package com.acesso60.execution

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import br.com.acesso60.core.model.Command
import br.com.acesso60.core.model.ExecutionResult
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OpenAppAndCallHandlerTest {

    @Test
    fun `app matcher prioritizes exact and space-insensitive matches before partial matches`() {
        val apps = listOf(
            InstalledApp("YouTube Music", "com.google.android.apps.youtube.music"),
            InstalledApp("YouTube", "com.google.android.youtube"),
            InstalledApp("TikTok", "com.zhiliaoapp.musically"),
            InstalledApp("Google Fotos", "com.google.android.apps.photos"),
        )

        assertEquals("com.google.android.youtube", AppNameMatcher.find("youtube", apps)?.packageName)
        assertEquals("com.zhiliaoapp.musically", AppNameMatcher.find("tik tok", apps)?.packageName)
        assertEquals("com.google.android.apps.photos", AppNameMatcher.find("fotos", apps)?.packageName)
        assertNull(AppNameMatcher.find("   ", apps))
    }

    @Test
    fun `open app handler falls back to installed apps when alias is not in registry`() {
        val registry = StaticAppRegistry(
            listOf(AppDefinition("WhatsApp", "com.whatsapp", setOf("whatsapp", "zap"))),
        )
        val installed = object : InstalledAppsSource {
            override fun all() = listOf(InstalledApp("TikTok", "com.zhiliaoapp.musically"))
        }
        val launched = mutableListOf<String>()
        val launcher = object : AppLauncher {
            override fun launch(packageName: String): LaunchResult {
                launched += packageName
                return LaunchResult.Started
            }
        }

        val handler = OpenAppCommandHandler(registry, launcher, installed)
        val result = handler.handle(Command.OpenApp("tik tok"))

        assertEquals(ExecutionResult.Success("Solicitei a abertura de TikTok."), result)
        assertEquals(listOf("com.zhiliaoapp.musically"), launched)
    }

    @Test
    fun `contact matcher prefers exact match over partial match and rejects ambiguous contacts`() {
        val entries = listOf(
            ContactPhoneEntry("1", "Ana", "11999990001"),
            ContactPhoneEntry("2", "Mariana", "11999990002"),
            ContactPhoneEntry("3", "Maria Silva", "11999990003"),
            ContactPhoneEntry("4", "Maria Souza", "11999990004"),
            ContactPhoneEntry("5", "João Pedro", "11999990005"),
            ContactPhoneEntry("5", "João Pedro", "11999990006"),
        )

        assertEquals("11999990001", ContactPhoneMatcher.findUniquePhone("ana", entries))
        assertNull(ContactPhoneMatcher.findUniquePhone("maria", entries))
        assertEquals("11999990005", ContactPhoneMatcher.findUniquePhone("joao", entries))
        assertNull(ContactPhoneMatcher.findUniquePhone("   ", entries))
    }

    @Test
    fun `call handler uses ACTION_CALL when permission is granted`() {
        val context = mockk<Context>(relaxed = true)
        every { context.checkSelfPermission(Manifest.permission.CALL_PHONE) } returns PackageManager.PERMISSION_GRANTED
        val calls = mutableListOf<Pair<String, String>>()

        val handler = CallCommandHandler(context, fixedResolver("11999990000")) { action, phone ->
            calls += action to phone
        }
        val result = handler.handle(Command.Call("maria"))

        assertEquals(ExecutionResult.Success("Ligando para maria."), result)
        assertEquals(listOf(Intent.ACTION_CALL to "11999990000"), calls)
    }

    @Test
    fun `call handler falls back to ACTION_DIAL when CALL_PHONE is denied`() {
        val context = mockk<Context>(relaxed = true)
        every { context.checkSelfPermission(Manifest.permission.CALL_PHONE) } returns PackageManager.PERMISSION_DENIED
        val calls = mutableListOf<Pair<String, String>>()

        val handler = CallCommandHandler(context, fixedResolver("11999990000")) { action, phone ->
            calls += action to phone
        }
        val result = handler.handle(Command.Call("maria"))

        assertEquals(
            ExecutionResult.Success("Abri o discador para maria. Toque em ligar para iniciar a chamada."),
            result,
        )
        assertEquals(listOf(Intent.ACTION_DIAL to "11999990000"), calls)
    }

    @Test
    fun `call handler returns controlled failure when contact is absent or dialer fails`() {
        val context = mockk<Context>(relaxed = true)
        every { context.checkSelfPermission(Manifest.permission.CALL_PHONE) } returns PackageManager.PERMISSION_DENIED

        val missingHandler = CallCommandHandler(context, fixedResolver(null)) { _, _ -> }
        assertTrue(missingHandler.handle(Command.Call("desconhecido")) is ExecutionResult.Failure)

        val noDialerHandler = CallCommandHandler(context, fixedResolver("11999990000")) { _, _ ->
            throw ActivityNotFoundException()
        }
        assertEquals(
            ExecutionResult.Failure("Não há aplicativo de telefone disponível."),
            noDialerHandler.handle(Command.Call("maria")),
        )

        val securityHandler = CallCommandHandler(context, fixedResolver("11999990000")) { _, _ ->
            throw SecurityException()
        }
        assertEquals(
            ExecutionResult.Failure("Permissão insuficiente para ligar."),
            securityHandler.handle(Command.Call("maria")),
        )
    }

    private fun fixedResolver(phone: String?) = object : ContactPhoneResolver {
        override fun phoneFor(name: String): String? = phone
    }
}
