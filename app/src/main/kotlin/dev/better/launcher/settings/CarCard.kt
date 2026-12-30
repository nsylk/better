package dev.better.launcher.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import dev.better.core.data.settings.CarSettings
import dev.better.core.data.settings.PressureUnit
import dev.better.core.design.component.SameTextScale
import dev.better.core.design.component.Text
import dev.better.core.design.component.bottomLine
import dev.better.core.design.component.press
import dev.better.core.design.component.pressEffect
import dev.better.core.design.component.rememberInteraction
import dev.better.core.design.component.selectedBorder
import dev.better.core.design.icon.BetterIcon
import dev.better.core.design.icon.Icon
import dev.better.core.design.theme.BetterTheme
import dev.better.core.vehicle.car.CarCatalog
import dev.better.core.vehicle.car.CarField
import dev.better.core.vehicle.car.CarModel
import dev.better.core.vehicle.car.CarTrim
import dev.better.launcher.R
import dev.better.launcher.pages.pressureUnitName

/** Каталог автомобилей. Подменяется в проверках: в настоящем пока одна машина. */
val LocalCarModels = staticCompositionLocalOf { CarCatalog.models }

interface CarActions {
    /** Открыть каталог. */
    fun pick()

    fun edit(field: CarField, shown: Float)

    /** Вернуть одному полю значение комплектации. */
    fun reset(field: CarField)
}

/** Автомобиль и его характеристики: заполнены из каталога, каждую можно изменить. */
@Composable
fun CarCard(car: CarSettings, unit: PressureUnit, canType: Boolean, actions: CarActions) {
    // Открыто одно поле. Другие единицы — другое число: начатый ввод закрывается.
    var typing by remember(unit) { mutableStateOf<CarField?>(null) }
    // Поехали: на стоянке начатый ввод сам не откроется.
    LaunchedEffect(canType) { if (!canType) typing = null }
    // «Домашняя зарядка», кнопка возврата и «21,5 кВт» вместе чуть шире строки.
    RowsCard(smallestText = 0.9f) {
        CarRow(car, last = car.specs == null, enabled = canType, onClick = actions::pick)
        for (field in CarField.entries) {
            val value = car.shown(field, unit) ?: continue
            NumberRow(
                stringResource(fieldName(field)),
                value.exact(),
                stringResource(fieldUnit(field, unit)),
                NumberRules.of(field, unit),
                isEditing = typing == field,
                onEdit = { typing = field },
                onDone = { typed ->
                    typing = null
                    if (typed != null) actions.edit(field, typed.toFloat())
                },
                onReset = if (car.isEdited(field)) ({ actions.reset(field) }) else null,
                enabled = canType,
                last = field == CarField.entries.last(),
            )
        }
    }
}

private fun fieldName(field: CarField): Int = when (field) {
    CarField.CAPACITY -> R.string.battery_capacity
    CarField.FAST_CHARGE -> R.string.fast_charge
    CarField.HOME_CHARGE -> R.string.home_charge
    CarField.RATED_RANGE -> R.string.rated_range
    CarField.LOW_PRESSURE -> R.string.low_pressure
}

private fun fieldUnit(field: CarField, unit: PressureUnit): Int = when (field) {
    CarField.CAPACITY -> R.string.unit_kwh
    CarField.FAST_CHARGE, CarField.HOME_CHARGE -> R.string.unit_kw
    CarField.RATED_RANGE -> R.string.unit_km
    CarField.LOW_PRESSURE -> pressureUnitName(unit)
}

@Composable
private fun CarRow(car: CarSettings, last: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val interaction = rememberInteraction()
    Row(
        Modifier
            .alpha(if (enabled) 1f else 0.45f)
            .press(interaction, onClick, enabled)
            .pressEffect(interaction, RoundedCornerShape(12.dp))
            .fillMaxWidth()
            .height(80.dp)
            .bottomLine(BetterTheme.colors.line, !last),
        Arrangement.spacedBy(14.dp),
        Alignment.CenterVertically,
    ) {
        Icon(BetterIcon.CAR, size = 32.dp)
        CarName(car, Modifier.weight(1f))
        Icon(BetterIcon.CHEVRON_RIGHT, tint = BetterTheme.colors.mute)
    }
}

/** Модель и под ней комплектация. */
@Composable
fun CarName(car: CarSettings, modifier: Modifier = Modifier, style: TextStyle = BetterTheme.type.strong) {
    Column(modifier) {
        Text(car.model?.name ?: stringResource(R.string.car_choose), style = style)
        car.trim?.let { Text(it.name, style = BetterTheme.type.caption, color = BetterTheme.colors.mute) }
    }
}

/**
 * Каталог: модели слева, комплектации справа. Касание комплектации выбирает её, в том числе ту же самую.
 *
 * @param canChoose выключен во время движения
 */
@Composable
fun ColumnScope.CarPicker(car: CarSettings, canChoose: Boolean, onChoose: (CarTrim) -> Unit) {
    val models = LocalCarModels.current
    var model by remember { mutableStateOf(models.find { it.id == car.model?.id } ?: models.first()) }
    Row(Modifier.fillMaxWidth().weight(1f), Arrangement.spacedBy(24.dp)) {
        Column(
            Modifier.width(260.dp).fillMaxHeight().verticalScroll(rememberScrollState()),
            Arrangement.spacedBy(8.dp),
        ) {
            SameTextScale { models.forEach { ModelButton(it, it == model) { model = it } } }
        }
        Column(
            Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()),
            Arrangement.spacedBy(12.dp),
        ) {
            SameTextScale {
                model.trims.forEach { TrimButton(it, it.id == car.trimId, canChoose) { onChoose(it) } }
            }
        }
    }
}

@Composable
private fun ModelButton(model: CarModel, isSelected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        Modifier
            .selectable(isSelected, interactionSource = null, indication = null, role = Role.Tab, onClick = onClick)
            .background(if (isSelected) BetterTheme.colors.control else Color.Transparent, shape)
            .fillMaxWidth()
            .height(64.dp)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(model.name, style = if (isSelected) BetterTheme.type.strong else BetterTheme.type.body)
    }
}

@Composable
private fun TrimButton(trim: CarTrim, isSelected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val interaction = rememberInteraction()
    val shape = RoundedCornerShape(20.dp)
    Row(
        Modifier
            .alpha(if (enabled) 1f else 0.45f)
            .press(interaction, onClick, enabled)
            .pressEffect(interaction, shape)
            .background(BetterTheme.colors.card, shape)
            .selectedBorder(isSelected, 20.dp)
            .semantics { selected = isSelected }
            .fillMaxWidth()
            .height(88.dp)
            .padding(horizontal = 20.dp),
        Arrangement.spacedBy(16.dp),
        Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
            Text(trim.name, style = BetterTheme.type.strong)
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                TrimValue(trim, CarField.CAPACITY, BetterIcon.BATTERY)
                TrimValue(trim, CarField.FAST_CHARGE, BetterIcon.STATION)
                TrimValue(trim, CarField.HOME_CHARGE, BetterIcon.HOME)
            }
        }
        if (isSelected) Icon(BetterIcon.CHECK, size = 28.dp)
    }
}

@Composable
private fun TrimValue(trim: CarTrim, field: CarField, icon: BetterIcon) {
    val mute = BetterTheme.colors.mute
    // Давления здесь нет, единица ни на что не влияет.
    val unit = PressureUnit.BAR
    val number = NumberRules.of(field, unit).text(trim.specs[field].exact())
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, size = 20.dp, tint = mute)
        Text("$number\u00A0${stringResource(fieldUnit(field, unit))}", style = BetterTheme.type.caption, color = mute)
    }
}
