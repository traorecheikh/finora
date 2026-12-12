package com.finora.web.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.EventRepeat
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.finora.app.core.platform.SettingsNavigation
import com.finora.app.core.ui.ActionRow
import com.finora.app.core.ui.FinoraButton
import com.finora.app.core.ui.FinoraButtonVariant
import com.finora.app.core.ui.FinoraConfirmDialog
import com.finora.app.core.ui.FinoraTextField
import com.finora.app.core.ui.FinoraTopBar
import com.finora.app.core.ui.RadioGroup
import com.finora.app.core.ui.SectionHeading
import com.finora.app.ui.theme.FinoraSpacing
import com.finora.app.data.local.datastore.PreferenceManager
import com.finora.app.data.local.datastore.THEME_DARK
import com.finora.app.data.local.datastore.THEME_LIGHT
import com.finora.app.data.local.datastore.THEME_SYSTEM
import com.finora.web.data.WebDatabase
import com.finora.web.platform.LocalStoragePreferenceStore
import com.finora.web.platform.downloadTextFile
import com.finora.web.platform.pickTextFile
import com.finora.web.platform.reloadPage
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

/** Réglages of the web version: what makes sense in a browser, plus a backup file. */
@Composable
fun WebSettingsScreen(navigation: SettingsNavigation) {
    val prefs = koinInject<PreferenceManager>()
    val store = koinInject<LocalStoragePreferenceStore>()
    val db = koinInject<WebDatabase>()
    val scope = rememberCoroutineScope()

    val theme by prefs.themeMode.collectAsState(THEME_SYSTEM)
    val savedName by prefs.userName.collectAsState(null)
    val payday by prefs.paydayDay.collectAsState(1)
    var name by remember(savedName) { mutableStateOf(savedName.orEmpty()) }
    var message by remember { mutableStateOf<String?>(null) }
    var confirmImport by remember { mutableStateOf<String?>(null) }
    var confirmReset by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().safeDrawingPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        FinoraTopBar(title = "Réglages", onBack = navigation.onNavigateBack)
        Column(
            Modifier.widthIn(max = 640.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = FinoraSpacing.gutter),
        ) {
            SectionHeading("Profil")
            FinoraTextField(
                value = name,
                onValueChange = { name = it.take(40) },
                label = "Votre prénom",
            )
            Spacer(Modifier.height(FinoraSpacing.s))
            FinoraButton(
                onClick = { scope.launch { prefs.setUserName(name.trim()); message = "Prénom enregistré" } },
                text = "Enregistrer le prénom",
                enabled = name.trim() != savedName.orEmpty() && name.isNotBlank(),
                variant = FinoraButtonVariant.Secondary,
            )

            SectionHeading("Jour de paie")
            Text(
                "Le mois de Finora commence ce jour-là.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                Modifier.fillMaxWidth().padding(top = FinoraSpacing.s),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.s),
            ) {
                FinoraButton(
                    onClick = { scope.launch { prefs.setPaydayDay(if (payday <= 1) 31 else payday - 1) } },
                    text = "−", fullWidth = false, variant = FinoraButtonVariant.Secondary,
                )
                Text(
                    "Le $payday du mois",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                FinoraButton(
                    onClick = { scope.launch { prefs.setPaydayDay(if (payday >= 31) 1 else payday + 1) } },
                    text = "+", fullWidth = false, variant = FinoraButtonVariant.Secondary,
                )
            }

            SectionHeading("Apparence")
            RadioGroup(
                options = listOf(THEME_SYSTEM, THEME_LIGHT, THEME_DARK),
                selected = theme,
                onSelect = { scope.launch { prefs.setThemeMode(it) } },
                optionLabel = { when (it) { THEME_LIGHT -> "Clair"; THEME_DARK -> "Sombre"; else -> "Comme le téléphone" } },
            )

            SectionHeading("Organisation")
            ActionRow("Budgets", onClick = navigation.onNavigateToBudgets, leadingIcon = Icons.Outlined.PieChart, accent = 0)
            ActionRow("Opérations récurrentes", onClick = navigation.onNavigateToRecurringRules, leadingIcon = Icons.Outlined.EventRepeat, accent = 1)
            ActionRow("Catégories", onClick = navigation.onNavigateToCategories, leadingIcon = Icons.Outlined.Category, accent = 2, showDivider = false)

            SectionHeading("Vos données")
            Text(
                "Tout reste sur cet appareil, dans ce navigateur. Exportez une sauvegarde de temps en temps : " +
                    "effacer les données de Safari efface aussi Finora.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            ActionRow(
                "Exporter une sauvegarde",
                supporting = "Un fichier .json à garder dans Fichiers ou iCloud",
                onClick = {
                    downloadTextFile("finora-sauvegarde.json", db.exportJson())
                    message = "Sauvegarde exportée"
                },
                leadingIcon = Icons.Outlined.Download, accent = 0,
            )
            ActionRow(
                "Restaurer une sauvegarde",
                supporting = "Remplace les données de cet appareil",
                onClick = { pickTextFile { confirmImport = it } },
                leadingIcon = Icons.Outlined.Upload, accent = 1, showDivider = false,
            )

            message?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = FinoraSpacing.m))
            }

            Spacer(Modifier.height(FinoraSpacing.section))
            FinoraButton(
                onClick = { confirmReset = true },
                text = "Tout effacer",
                variant = FinoraButtonVariant.Secondary,
                contentColor = MaterialTheme.colorScheme.error,
            )
            Text(
                "Version web · sans assistant IA ni lecture des SMS Wave",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = FinoraSpacing.section),
            )
        }
    }

    confirmImport?.let { text ->
        FinoraConfirmDialog(
            title = "Restaurer cette sauvegarde ?",
            body = "Les données actuelles de cet appareil seront remplacées.",
            confirmLabel = "Restaurer",
            destructive = true,
            onConfirm = {
                confirmImport = null
                message = runCatching { db.importJson(text) }
                    .fold({ "Sauvegarde restaurée" }, { "Ce fichier n'est pas une sauvegarde Finora" })
            },
            onDismiss = { confirmImport = null },
        )
    }
    if (confirmReset) {
        FinoraConfirmDialog(
            title = "Tout effacer ?",
            body = "Opérations, budgets, objectifs et réglages seront supprimés de cet appareil.",
            confirmLabel = "Tout effacer",
            destructive = true,
            onConfirm = {
                confirmReset = false
                db.wipe()
                store.clear()
                reloadPage()
            },
            onDismiss = { confirmReset = false },
        )
    }
}
