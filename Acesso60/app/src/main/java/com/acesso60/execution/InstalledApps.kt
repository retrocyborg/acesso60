package com.acesso60.execution

import android.content.Context
import android.content.Intent
import java.text.Normalizer

/** Aplicativo instalado com ícone de lançamento: nome visível + pacote. */
data class InstalledApp(val label: String, val packageName: String)

interface InstalledAppsSource {
    fun all(): List<InstalledApp>
}

class AndroidInstalledAppsSource(private val context: Context) : InstalledAppsSource {
    override fun all(): List<InstalledApp> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(intent, 0)
            .map { InstalledApp(it.loadLabel(pm).toString(), it.activityInfo.packageName) }
            .distinctBy { it.packageName }
    }
}

object AppNameMatcher {
    fun normalize(value: String): String =
        Normalizer.normalize(value.trim().lowercase(), Normalizer.Form.NFD)
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")

    /** Igualdade exata primeiro (incluindo sem espaços); depois "começa com" e por fim contém. */
    fun find(spoken: String, apps: List<InstalledApp>): InstalledApp? {
        val q = normalize(spoken)
        if (q.isBlank()) return null
        val qCompact = q.replace(" ", "")
        val labeled = apps.map { it to normalize(it.label) }

        return labeled.firstOrNull { (_, label) -> label == q }?.first
            ?: labeled.firstOrNull { (_, label) -> label.replace(" ", "") == qCompact }?.first
            ?: labeled.filter { (_, label) -> label.startsWith(q) }
                .minByOrNull { (app, _) -> app.label.length }?.first
            ?: labeled.filter { (_, label) -> label.contains(q) }
                .minByOrNull { (app, _) -> app.label.length }?.first
            ?: labeled.filter { (_, label) -> label.replace(" ", "").contains(qCompact) }
                .minByOrNull { (app, _) -> app.label.length }?.first
    }
}
