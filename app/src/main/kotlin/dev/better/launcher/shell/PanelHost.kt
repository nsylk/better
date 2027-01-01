package dev.better.launcher.shell

import android.content.ActivityNotFoundException
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.better.core.data.settings.IconSource
import dev.better.core.data.settings.LauncherSettings
import dev.better.core.design.component.Sheet
import dev.better.core.design.theme.BetterMotion
import dev.better.core.design.theme.BetterTheme
import dev.better.core.pip.SlotId
import dev.better.core.shell.ComponentRef
import dev.better.launcher.R
import dev.better.launcher.apps.AppMenu
import dev.better.launcher.apps.AppsActions
import dev.better.launcher.apps.AppsPanel
import dev.better.launcher.apps.IconPackScreen
import dev.better.launcher.apps.ShortcutMenu
import dev.better.launcher.apps.ShortcutMenuActions
import dev.better.launcher.apps.icons.IconFiles
import dev.better.launcher.apps.icons.ImageSource
import dev.better.launcher.apps.icons.LocalIconFiles
import dev.better.launcher.pages.sheetTouches
import dev.better.launcher.settings.SettingsPanel
import dev.better.launcher.slots.blurred
import dev.better.launcher.ui.BuildStep
import dev.better.launcher.ui.Content
import dev.better.launcher.ui.LocalAppCatalog
import dev.better.launcher.ui.Part
import dev.better.launcher.ui.rememberAssembly
import kotlinx.coroutines.launch

private const val BACKDROP_BLEED = 40f

/** Появление экрана на всю область: панели и мастера настройки. */
internal fun panelEnter() = fadeIn(tween(BetterMotion.PANEL, easing = BetterMotion.EasingIn)) +
    scaleIn(tween(BetterMotion.PANEL, easing = BetterMotion.EasingIn), initialScale = 0.98f)

internal fun panelExit() = fadeOut(tween(BetterMotion.PANEL_CLOSE, easing = BetterMotion.EasingOut)) +
    scaleOut(tween(BetterMotion.PANEL_CLOSE, easing = BetterMotion.EasingOut), targetScale = 0.98f)

/** Панель на всю рабочую область: приложения и настройки. */
@Composable
fun PanelHost(
    model: ShellModel,
    panel: Panel?,
    settings: LauncherSettings,
    under: Bitmap?,
    widthDp: Float,
    heightDp: Float,
) {
    var last by remember { mutableStateOf(panel ?: Panel.Apps()) }
    if (panel != null) last = panel
    val isDriving by model.isDriving.collectAsStateWithLifecycle()

    AnimatedVisibility(
        panel != null,
        Modifier.fillMaxSize(),
        enter = panelEnter(),
        exit = panelExit(),
    ) {
        val sigma = BetterTheme.effects.sheetBlur.value
        val backdrop = blurred(
            under.takeIf { sigma > 0f },
            widthDp + 2 * BACKDROP_BLEED,
            heightDp + 2 * BACKDROP_BLEED,
            marginDp = 0f,
            sigmaDp = sigma,
            saturation = 1.3f,
        )
        val shown = last
        Sheet(
            title = stringResource(if (shown is Panel.Apps) R.string.apps_title else R.string.settings_title),
            modifier = Modifier.sheetTouches(model),
            fill = BetterTheme.colors.panel,
            backdrop = backdrop,
            backdropBleed = BACKDROP_BLEED.dp,
            padding = if (shown is Panel.Apps) 24.dp else 20.dp,
        ) {
            // Одним кадром панель на медленном запуске собирается дольше, чем система ждёт ответа.
            val assembly = rememberAssembly(inPieces = true) { BuildStep.NOW }
            Box(Modifier.fillMaxSize().then(assembly.modifier)) {
                assembly.Content {
                    Part(hasParts = true) {
                        when (shown) {
                            is Panel.Apps -> Apps(model, shown, settings, canType = !isDriving)
                            is Panel.Settings -> SettingsPanel(model, shown, settings, canType = !isDriving)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Apps(model: ShellModel, panel: Panel.Apps, settings: LauncherSettings, canType: Boolean) {
    val iconsFor = settings.shortcuts.firstOrNull { it.id == panel.iconsFor }
    if (iconsFor != null) {
        IconPackScreen(
            iconsFor,
            canType,
            onBack = { model.navigate { back() ?: this } },
            onDone = { icon ->
                model.shortcuts.setIcon(iconsFor.id, icon)
                model.navigate { back() ?: this }
            },
        )
        return
    }

    val apps by model.backend.apps.apps.collectAsStateWithLifecycle()
    val importImage = rememberImageImport(model, panel.menu)
    val actions = remember(model) { ModelAppsActions(model) }
    Box(Modifier.fillMaxSize()) {
        val shortcuts = LocalAppCatalog.current.installed(settings.shortcuts)
        AppsPanel(panel, shortcuts, apps, canType, actions) { menu, anchor ->
            when (menu) {
                is AppsMenu.Shortcut -> {
                    val shortcut = settings.shortcuts.firstOrNull { it.id == menu.id }
                    if (shortcut != null) {
                        ShortcutMenu(shortcut, anchor, canType, canPickImage = importImage != null, remember(shortcut.id) {
                            shortcutActions(model, shortcut.id) { importImage?.invoke(shortcut.id) }
                        })
                    }
                }

                is AppsMenu.App -> AppPopup(model, menu.component, anchor)
            }
        }
    }
}

@Composable
private fun AppPopup(model: ShellModel, app: ComponentRef, anchor: Rect) {
    val config by model.backend.slots.config.collectAsStateWithLifecycle()
    val toSlot = { slot: SlotId ->
        model.backend.slots.assign(slot, app)
        model.navigate { closeSheet() }
    }
    AppMenu(
        anchor,
        onAddShortcut = {
            model.shortcuts.add(app)
            model.navigate { updateApps { it.copy(menu = null) } }
        },
        onToSmall = { toSlot(config.layout.small) },
        onToLarge = { toSlot(config.layout.small.other) },
    )
}

/**
 * Выбор своей картинки. Она копируется к себе, старая удаляется. `null`, если выбирать нечем:
 * системного выбора файлов на головном устройстве может не быть, тогда подойдёт и галерея.
 */
@Composable
private fun rememberImageImport(model: ShellModel, menu: AppsMenu?): ((String) -> Unit)? {
    val files: IconFiles? = LocalIconFiles.current
    val scope = rememberCoroutineScope()
    var target by remember { mutableStateOf<String?>(null) }
    val onPicked = { uri: Uri? ->
        val id = target
        target = null
        if (uri != null && id != null && files != null) {
            scope.launch { files.import(id, uri)?.let { model.shortcuts.setIcon(id, IconSource.LocalFile(it)) } }
        }
    }
    val documents = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument(), onPicked)
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.GetContent(), onPicked)
    val shortcuts = model.backend.settings.settings.collectAsStateWithLifecycle().value.shortcuts
    LaunchedEffect(shortcuts, files) {
        files?.keepOnly(shortcuts.mapNotNull { (it.icon as? IconSource.LocalFile)?.path }.toSet())
    }
    val environment = LocalLauncherEnvironment.current
    // Перечитывается с каждым открытием меню: приложения включают и отключают.
    val source = remember(environment, menu) { environment.imageSource } ?: return null
    return { id ->
        target = id
        try {
            when (source) {
                ImageSource.DOCUMENTS -> documents.launch(IconFiles.MIME_TYPES)
                ImageSource.GALLERY -> gallery.launch(source.type)
            }
        } catch (error: ActivityNotFoundException) {
            // Приложение отключили, пока меню было открыто.
            Log.w("BetterIcons", "Выбирать картинку нечем", error)
            target = null
        }
    }
}

private fun shortcutActions(model: ShellModel, id: String, onPickImage: () -> Unit) = object : ShortcutMenuActions {
    private fun closeMenu() = model.navigate { updateApps { it.copy(menu = null) } }

    override fun rename(label: String) {
        model.shortcuts.rename(id, label)
        closeMenu()
    }

    override fun pickImage() {
        onPickImage()
        closeMenu()
    }

    override fun openIconPacks() = model.navigate { updateApps { it.copy(menu = null, iconsFor = id) } }
    override fun setMonochrome(on: Boolean) = model.shortcuts.setMonochrome(id, on)

    override fun resetIcon() {
        model.shortcuts.setIcon(id, IconSource.SystemDefault)
        closeMenu()
    }

    override fun remove() {
        model.shortcuts.remove(id)
        closeMenu()
    }
}

private class ModelAppsActions(private val model: ShellModel) : AppsActions {
    override fun close() = model.navigate { closeSheet() }

    override fun launch(app: ComponentRef) {
        if (model.backend.apps.launch(app)) model.navigate { closeSheet() }
    }

    override fun addShortcut(app: ComponentRef) {
        model.shortcuts.add(app)
        setAdding(false)
    }

    override fun setAdding(on: Boolean) = model.navigate { updateApps { it.copy(adding = on, menu = null) } }
    override fun openMenu(menu: AppsMenu?) = model.navigate { updateApps { it.copy(menu = menu) } }
    override fun move(id: String, toPlaceOf: String) = model.shortcuts.move(id, toPlaceOf)
}
