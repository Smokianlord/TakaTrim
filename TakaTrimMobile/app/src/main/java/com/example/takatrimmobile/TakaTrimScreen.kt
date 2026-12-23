package com.example.takatrimmobile

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageBitmapConfig
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PaintingStyle
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.takatrimmobile.ui.theme.ActionBrush
import com.example.takatrimmobile.ui.theme.Gold
import com.example.takatrimmobile.ui.theme.GoldPale
import com.example.takatrimmobile.ui.theme.HeroBrush
import com.example.takatrimmobile.ui.theme.OnHeroMuted
import com.example.takatrimmobile.ui.theme.PinkLight
import java.math.BigDecimal
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private val CardShape = RoundedCornerShape(24.dp)
private val FieldShape = RoundedCornerShape(16.dp)
private val HeroOverlap = 32.dp
private val EngravingHeight = 300.dp
private val MethodHeight = 58.dp

private fun grouped(value: BigDecimal): String =
    DecimalFormat("#,##0.00", DecimalFormatSymbols(Locale.US)).format(value)

@Composable
fun TakaTrimScreen(store: FeeStore, initialBalance: String = "") {
    var balance by rememberSaveable { mutableStateOf(initialBalance) }
    var method by remember { mutableStateOf(store.method) }
    var bank by remember { mutableStateOf(store.bank) }
    var feesOpen by rememberSaveable { mutableStateOf(false) }
    var banksOpen by rememberSaveable { mutableStateOf(false) }

    // Everything below is derived, so an old amount can never stay on screen.
    val profileBank = bank.takeIf { method == TransferMethod.BANK }
    var profile by remember(profileBank) { mutableStateOf(store.profile(profileBank)) }
    var result: CalculationResult? = null
    var error: String? = null
    if (balance.isNotBlank()) {
        try {
            val found = TakaTrimCalculator.findTransferAmount(balance, method, profile.toSettings())
            if (found.transfer.signum() > 0) {
                result = found
            } else {
                error = "This balance is too small to cover the fee."
            }
        } catch (e: CalculatorException) {
            error = e.message
        }
    }

    if (feesOpen) {
        FeeSheet(
            bank = profileBank,
            profile = profile,
            amount = result?.transfer?.toPlainString().orEmpty(),
            onSave = {
                store.save(profileBank, it)
                profile = it
                feesOpen = false
            },
            onDismiss = { feesOpen = false },
        )
    }

    if (banksOpen) {
        BankSheet(
            selected = bank,
            feeOf = { feeLabel(it, store.profile(it)) },
            onSelected = {
                bank = it
                store.bank = it
                banksOpen = false
            },
            onDismiss = { banksOpen = false },
        )
    }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)),
        ) {
            val wide = maxWidth >= 640.dp
            Column(
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Hero(
                    balance = balance,
                    onBalanceChange = { balance = it },
                    error = error,
                    onOpenFees = { feesOpen = true },
                )

                val inputs: @Composable (Modifier) -> Unit = { modifier ->
                    MethodCard(
                        method = method,
                        onMethodChange = {
                            method = it
                            store.method = it
                        },
                        npsbFee = feeLabel(null, if (profileBank == null) profile else store.profile(null)),
                        bank = bank,
                        bankFee = feeLabel(bank, if (profileBank == bank) profile else store.profile(bank)),
                        onOpenBanks = { banksOpen = true },
                        modifier = modifier,
                    )
                }
                val output: @Composable (Modifier) -> Unit = { modifier ->
                    Receipt(result = result, onFeeDiffers = { feesOpen = true }, modifier = modifier)
                }
                Column(
                    modifier = Modifier
                        .overlapAbove(HeroOverlap)
                        .widthIn(max = if (wide) 920.dp else 520.dp)
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                        .padding(start = 16.dp, end = 16.dp, bottom = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (wide) {
                        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            inputs(Modifier.weight(1f))
                            output(Modifier.weight(1f))
                        }
                    } else {
                        inputs(Modifier.fillMaxWidth())
                        output(Modifier.fillMaxWidth())
                    }
                }
            }
        }
    }
}

private fun feeLabel(bank: Bank?, profile: FeeProfile): String {
    val hasMinimum = (profile.minFee.toBigDecimalOrNull()?.signum() ?: 0) > 0
    return when {
        bank == null -> "${profile.rate} Tk per 1,000"
        hasMinimum -> "${profile.rate}%, min ${profile.minFee} Tk"
        else -> "${profile.rate}% fee"
    }
}

/** Pulls the content up over the header without leaving a gap below it. */
private fun Modifier.overlapAbove(amount: Dp) = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    val shift = amount.roundToPx()
    layout(placeable.width, (placeable.height - shift).coerceAtLeast(0)) { placeable.place(0, -shift) }
}

/**
 * Fine wavy rings, like the engraving on a banknote. Stroking these curves takes the GPU longer than
 * a whole frame, so they are drawn once, off the main thread, and then reused as a picture.
 */
private fun drawEngraving(width: Int, density: Density): ImageBitmap = with(density) {
    val picture = ImageBitmap(width, EngravingHeight.roundToPx(), ImageBitmapConfig.Alpha8)
    val canvas = Canvas(picture)
    val paint = Paint().apply {
        style = PaintingStyle.Stroke
        strokeWidth = 0.8.dp.toPx()
        isAntiAlias = true
    }
    val centerX = width * 0.86f
    val centerY = 88.dp.toPx()
    for (ring in 0 until 40) {
        val path = Path()
        for (step in 0..360) {
            val angle = Math.toRadians(step.toDouble())
            val radius = (52 + ring * 13).dp.toPx() + 12.dp.toPx() * sin(12 * angle + ring * PI / 4).toFloat()
            val x = centerX + radius * cos(angle).toFloat()
            val y = centerY + radius * sin(angle).toFloat()
            if (step == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        canvas.drawPath(path, paint)
    }
    picture
}

@Composable
private fun Modifier.engraved(): Modifier {
    val density = LocalDensity.current
    var width by remember { mutableIntStateOf(0) }
    var picture by remember { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(width, density) {
        if (width > 0) picture = withContext(Dispatchers.Default) { drawEngraving(width, density) }
    }
    val tint = remember { ColorFilter.tint(Color.White) }
    return onSizeChanged { width = it.width }
        .drawBehind { picture?.let { drawImage(it, alpha = 0.13f, colorFilter = tint) } }
}

@Composable
private fun Hero(balance: String, onBalanceChange: (String) -> Unit, error: String?, onOpenFees: () -> Unit) {
    val focus = LocalFocusManager.current
    val numberStyle = TextStyle(
        color = Color.White,
        fontSize = if (balance.length <= 9) 40.sp else 30.sp,
        fontWeight = FontWeight.Bold,
        fontFeatureSettings = "tnum",
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(bottomStart = 36.dp, bottomEnd = 36.dp))
            .background(HeroBrush)
            .engraved()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top))
            .padding(start = 24.dp, end = 12.dp, top = 4.dp, bottom = HeroOverlap + 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(Modifier.widthIn(max = 888.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(
                    painter = painterResource(R.mipmap.ic_launcher_foreground),
                    contentDescription = null,
                    modifier = Modifier.size(36.dp).scale(1.75f),
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "TakaTrim",
                    color = Color.White,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onOpenFees) {
                    Box(
                        modifier = Modifier.size(40.dp).background(Color.White.copy(alpha = 0.18f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(painterResource(R.drawable.ic_tune), "Fee settings", Modifier.size(22.dp), Color.White)
                    }
                }
            }

            Spacer(Modifier.height(6.dp))
            Text("Your bKash balance", color = OnHeroMuted, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.heightIn(min = 54.dp)) {
                Text("৳", color = Gold, fontSize = 34.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(10.dp))
                BasicTextField(
                    value = balance,
                    onValueChange = onBalanceChange,
                    modifier = Modifier.weight(1f).semantics { contentDescription = "bKash balance in taka" },
                    singleLine = true,
                    textStyle = numberStyle,
                    cursorBrush = SolidColor(Gold),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
                    decorationBox = { field ->
                        Box(contentAlignment = Alignment.CenterStart) {
                            if (balance.isEmpty()) Text("0.00", style = numberStyle, color = Color.White.copy(alpha = 0.5f))
                            field()
                        }
                    },
                )
                if (balance.isNotEmpty()) {
                    IconButton(onClick = { onBalanceChange("") }) {
                        Icon(painterResource(R.drawable.ic_close), "Clear balance", tint = Color.White)
                    }
                }
            }
            if (error != null) {
                Text(
                    text = error,
                    color = GoldPale,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
        }
    }
}

@Composable
private fun MethodCard(
    method: TransferMethod,
    onMethodChange: (TransferMethod) -> Unit,
    npsbFee: String,
    bank: Bank,
    bankFee: String,
    onOpenBanks: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .shadow(10.dp, CardShape, ambientColor = PinkLight, spotColor = PinkLight)
            .background(MaterialTheme.colorScheme.surface, CardShape)
            .padding(6.dp),
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth().height(MethodHeight)) {
            val half = maxWidth / 2
            val pillX by animateDpAsState(if (method == TransferMethod.NPSB) 0.dp else half, label = "method")
            Box(
                Modifier
                    .offset { IntOffset(pillX.roundToPx(), 0) }
                    .width(half)
                    .fillMaxHeight()
                    .background(ActionBrush, RoundedCornerShape(18.dp)),
            )
            Row(Modifier.fillMaxSize().selectableGroup()) {
                TransferMethod.entries.forEach { option ->
                    val chosen = option == method
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(18.dp))
                            .selectable(selected = chosen, role = Role.RadioButton) { onMethodChange(option) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            text = option.label,
                            fontSize = 15.sp,
                            lineHeight = 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (chosen) Color.White else MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = if (option == TransferMethod.NPSB) npsbFee else bankFee,
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            maxLines = 1,
                            color = if (chosen) OnHeroMuted else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        AnimatedVisibility(visible = method == TransferMethod.BANK) {
            Row(
                modifier = Modifier
                    .padding(top = 4.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .clickable(onClickLabel = "Choose your bank", role = Role.Button, onClick = onOpenBanks)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BankBadge(bank)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Your bank", fontSize = 11.sp, lineHeight = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(bank.label, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold)
                }
                Icon(painterResource(R.drawable.ic_expand), null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

private val BadgeColors = listOf(
    Color(0xFFA80F62), Color(0xFF5B2A9D), Color(0xFF0B6B57), Color(0xFF1F55A5), Color(0xFF99480B),
)

@Composable
private fun BankBadge(bank: Bank) {
    Box(
        modifier = Modifier.size(38.dp).background(BadgeColors[bank.ordinal % BadgeColors.size], RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = if (bank == Bank.OTHER) "৳" else bank.label.take(2).uppercase(),
            color = Color.White,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.clearAndSetSemantics {},
        )
    }
}

/**
 * A bottom sheet with a fixed gap below the status bar. By default the sheet pads its content for the
 * status bar depending on where the sheet is, so a tall one changes height as it moves and never settles.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppSheet(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    val top = WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding()
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.padding(top = top),
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = { WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom) },
    ) {
        content()
    }
}

@Composable
private fun BankSheet(selected: Bank, feeOf: (Bank) -> String, onSelected: (Bank) -> Unit, onDismiss: () -> Unit) {
    AppSheet(onDismiss) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .selectableGroup()
                .padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
        ) {
            Text(
                "Choose your bank",
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 12.dp, bottom = 4.dp),
            )
            Bank.entries.forEach { bank ->
                val chosen = bank == selected
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(if (chosen) MaterialTheme.colorScheme.surfaceContainerHighest else Color.Transparent)
                        .selectable(selected = chosen, role = Role.RadioButton) { onSelected(bank) }
                        .heightIn(min = 48.dp)
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BankBadge(bank)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(bank.label, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold)
                        Text(feeOf(bank), fontSize = 12.sp, lineHeight = 16.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (chosen) {
                        Icon(painterResource(R.drawable.ic_check), null, tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}

/** The top of the receipt: rounded above, with half a punched hole at each lower corner. */
private val ReceiptTop = GenericShape { size, _ ->
    val corner = size.minDimension.coerceAtMost(72f)
    val hole = size.width * 0.03f
    moveTo(0f, corner)
    quadraticTo(0f, 0f, corner, 0f)
    lineTo(size.width - corner, 0f)
    quadraticTo(size.width, 0f, size.width, corner)
    lineTo(size.width, size.height - hole)
    arcTo(Rect(Offset(size.width, size.height), hole), 270f, -90f, false)
    lineTo(hole, size.height)
    arcTo(Rect(Offset(0f, size.height), hole), 0f, -90f, false)
    close()
}

/** The stub: the other half of the holes above, and a torn zigzag edge below. */
private val ReceiptStub = GenericShape { size, _ ->
    val hole = size.width * 0.03f
    val teeth = 26
    val step = size.width / teeth
    val depth = step * 0.55f
    moveTo(hole, 0f)
    lineTo(size.width - hole, 0f)
    arcTo(Rect(Offset(size.width, 0f), hole), 180f, -90f, false)
    lineTo(size.width, size.height - depth)
    for (tooth in teeth - 1 downTo 0) {
        lineTo((tooth + 0.5f) * step, size.height)
        lineTo(tooth * step, size.height - depth)
    }
    lineTo(0f, hole)
    arcTo(Rect(Offset(0f, 0f), hole), 90f, -90f, false)
    close()
}

@Composable
private fun Receipt(result: CalculationResult?, onFeeDiffers: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val dash = colors.outline
    Column(modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.surface, ReceiptTop)
                .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 18.dp),
        ) {
            Text("Send exactly", color = colors.onSurfaceVariant, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            RollingAmount(result?.transfer)
            Spacer(Modifier.height(8.dp))
            CopyButton(result?.transfer?.toPlainString())
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.surfaceContainerLow, ReceiptStub)
                .drawBehind {
                    val inset = size.width * 0.03f + 8.dp.toPx()
                    drawLine(
                        color = dash,
                        start = Offset(inset, 0f),
                        end = Offset(size.width - inset, 0f),
                        strokeWidth = 1.5.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx())),
                    )
                }
                .padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TrimBar(result)
            ReceiptRow("You send", result?.transfer, colors.primary)
            ReceiptRow("bKash fee", result?.fee, Gold)
            HorizontalDivider(color = colors.outline.copy(alpha = 0.6f))
            ReceiptRow("Total taken", result?.total, null)
            LeftoverNote(result)
            TextButton(onClick = onFeeDiffers, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Text("bKash shows a different fee?", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

/** The amount, with each digit rolling into place when it changes. */
@Composable
private fun RollingAmount(value: BigDecimal?) {
    val amount = value?.let(::grouped) ?: "0.00"
    val color = if (value != null) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
    }
    val size = when {
        amount.length <= 9 -> 42.sp
        amount.length <= 11 -> 36.sp
        else -> 30.sp
    }
    Row(
        modifier = Modifier
            .heightIn(min = 52.dp)
            .clearAndSetSemantics {
                contentDescription = if (value != null) "Send $amount taka" else "No amount yet"
                liveRegion = LiveRegionMode.Polite
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        amount.forEachIndexed { index, character ->
            // Counting from the right keeps the decimals still while the number grows.
            key(amount.length - index) {
                RollingDigit(
                    character = character,
                    color = color,
                    style = TextStyle(fontSize = size, fontWeight = FontWeight.ExtraBold, fontFeatureSettings = "tnum"),
                )
            }
        }
        Text(
            text = "Tk",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(start = 8.dp, top = 10.dp),
        )
    }
}

/** Slides a new digit up into place. Only the drawing layer moves, so nothing is laid out again. */
@Composable
private fun RollingDigit(character: Char, color: Color, style: TextStyle) {
    val shift = remember(character) { Animatable(1f) }
    LaunchedEffect(shift) { shift.animateTo(0f, tween(180)) }
    Text(
        text = character.toString(),
        color = color,
        style = style,
        modifier = Modifier.graphicsLayer {
            translationY = shift.value * size.height / 2
            alpha = 1f - shift.value
        },
    )
}

@Composable
private fun CopyButton(plainAmount: String?) {
    val clipboard = LocalClipboardManager.current
    var copyLabel by remember(plainAmount) { mutableStateOf<String?>(null) }
    var copyCount by remember { mutableStateOf(0) }
    LaunchedEffect(copyCount) {
        if (copyCount > 0) {
            delay(1500)
            copyLabel = null
        }
    }
    val enabled = plainAmount != null
    val shape = RoundedCornerShape(18.dp)
    val fill = if (enabled) ActionBrush else SolidColor(MaterialTheme.colorScheme.surfaceContainerHighest)
    Button(
        modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).background(fill, shape),
        enabled = enabled,
        shape = shape,
        colors = ButtonDefaults.buttonColors(
            containerColor = Color.Transparent,
            contentColor = Color.White,
            disabledContainerColor = Color.Transparent,
            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ),
        onClick = {
            plainAmount?.let {
                clipboard.setText(AnnotatedString(it))
                copyLabel = if (clipboard.getText()?.text == it) "Copied $it" else "Copy failed, try again"
                copyCount += 1
            }
        },
    ) {
        val copied = copyLabel?.startsWith("Copied") == true
        Icon(painterResource(if (copied) R.drawable.ic_check else R.drawable.ic_copy), null, Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Text(copyLabel ?: "Copy amount", fontSize = 16.sp, fontWeight = FontWeight.Bold)
    }
}

/** The balance as one bar with the fee sliced off its end, like the coin in the icon. */
@Composable
private fun TrimBar(result: CalculationResult?) {
    val primary = MaterialTheme.colorScheme.primary
    val empty = MaterialTheme.colorScheme.surfaceContainerHighest
    val share = result?.let { it.fee.toFloat() / it.total.toFloat() } ?: 0f
    val feeShare by animateFloatAsState(share, label = "fee share")
    Canvas(Modifier.fillMaxWidth().height(12.dp).clip(CircleShape)) {
        if (result == null) {
            drawRect(empty)
            return@Canvas
        }
        // Real fees are about 1%, so the slice has a minimum width to stay visible.
        val slant = size.height * 0.6f
        val gap = 4.dp.toPx()
        val slice = maxOf(size.width * feeShare, 22.dp.toPx())
        val cut = size.width - slice
        drawPath(
            Path().apply {
                moveTo(0f, 0f)
                lineTo(cut - gap, 0f)
                lineTo(cut - gap - slant, size.height)
                lineTo(0f, size.height)
                close()
            },
            primary,
        )
        drawPath(
            Path().apply {
                moveTo(cut, 0f)
                lineTo(size.width, 0f)
                lineTo(size.width, size.height)
                lineTo(cut - slant, size.height)
                close()
            },
            Gold,
        )
    }
}

@Composable
private fun ReceiptRow(label: String, value: BigDecimal?, dot: Color?) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (dot != null) {
            Box(Modifier.size(10.dp).background(dot, CircleShape))
            Spacer(Modifier.width(10.dp))
        }
        Text(label, color = colors.onSurfaceVariant, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.weight(1f))
        Text(
            text = value?.let { "${grouped(it)} Tk" } ?: "–",
            color = if (value == null) colors.onSurfaceVariant else colors.onSurface,
            style = TextStyle(
                fontSize = 15.sp,
                fontWeight = if (dot == null) FontWeight.Bold else FontWeight.SemiBold,
                fontFeatureSettings = "tnum",
            ),
        )
    }
}

@Composable
private fun LeftoverNote(result: CalculationResult?) {
    if (result == null) return
    val colors = MaterialTheme.colorScheme
    val content = if (result.exact) colors.onTertiaryContainer else colors.onSecondaryContainer
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (result.exact) colors.tertiaryContainer else colors.secondaryContainer, RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (result.exact) {
            Icon(painterResource(R.drawable.ic_check), null, Modifier.size(22.dp), content)
            Spacer(Modifier.width(10.dp))
        }
        Column {
            Text(
                text = if (result.exact) "0.00 Tk left in bKash" else "${grouped(result.remaining)} Tk left in bKash",
                color = content,
                fontSize = 15.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Bold,
            )
            if (!result.exact) {
                Text("This is as close to zero as it gets.", color = content, fontSize = 12.sp, lineHeight = 16.sp)
            }
        }
    }
}

@Composable
private fun FeeSheet(
    bank: Bank?,
    profile: FeeProfile,
    amount: String,
    onSave: (FeeProfile) -> Unit,
    onDismiss: () -> Unit,
) {
    AppSheet(onDismiss) {
        FeeForm(bank = bank, profile = profile, amount = amount, onSave = onSave)
    }
}

@Composable
internal fun FeeForm(bank: Bank?, profile: FeeProfile, amount: String, onSave: (FeeProfile) -> Unit) {
    var draft by remember { mutableStateOf(profile) }
    var sentAmount by rememberSaveable { mutableStateOf(amount) }
    var shownFee by rememberSaveable { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var messageIsError by remember { mutableStateOf(false) }

    fun attempt(action: () -> Unit) {
        try {
            messageIsError = false
            action()
        } catch (e: CalculatorException) {
            messageIsError = true
            message = e.message
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Fee for ${bank?.label ?: "NPSB"}", fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Column(
            modifier = Modifier
                .background(MaterialTheme.colorScheme.surfaceContainerHighest, CardShape)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Match it to bKash", fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Text(
                "Copy the amount and the fee from the bKash confirm screen, and TakaTrim works out the rate.",
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                NumberField("Amount", sentAmount, { sentAmount = it }, Modifier.weight(1f))
                NumberField("bKash fee", shownFee, { shownFee = it }, Modifier.weight(1f))
            }
            FilledTonalButton(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
                shape = FieldShape,
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.primary,
                ),
                onClick = {
                    attempt {
                        val learned = TakaTrimCalculator.learnFeeRate(sentAmount, shownFee, draft.rounding)
                        val rate = TakaTrimCalculator.plainRate(
                            if (bank == null) learned.percent.movePointRight(1) else learned.percent,
                        )
                        // The fee bKash showed proves there is no minimum above it.
                        draft = FeeProfile(rate = rate, rounding = learned.rounding)
                        val unit = if (bank == null) " Tk per 1,000" else "%"
                        message = "The rate is $rate$unit. Save it to use it from now on."
                    }
                },
            ) {
                Text("Work out the rate", fontWeight = FontWeight.SemiBold)
            }
            message?.let {
                Text(
                    text = it,
                    fontSize = 14.sp,
                    color = if (messageIsError) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }

        }

        Text("Or set it yourself", fontSize = 15.sp, fontWeight = FontWeight.Bold)
        NumberField(
            label = if (bank == null) "Fee per 1,000 Tk" else "Fee rate (%)",
            value = draft.rate,
            onValueChange = { draft = draft.copy(rate = it) },
        )
        if (bank != null) {
            NumberField("Minimum fee in Tk (0 if none)", draft.minFee, { draft = draft.copy(minFee = it) })
        }
        Dropdown(
            label = "Fee rounding",
            selected = draft.rounding,
            options = FeeRounding.entries,
            optionLabel = { it.label },
            onSelected = { draft = draft.copy(rounding = it) },
        )
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TextButton(
                modifier = Modifier.heightIn(min = 52.dp),
                onClick = {
                    draft = FeeProfile.default(bank)
                    message = null
                },
            ) {
                Text("Reset")
            }
            Button(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 52.dp),
                shape = FieldShape,
                onClick = { attempt { onSave(TakaTrimCalculator.validated(draft)) } },
            ) {
                Text("Save fee", fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun NumberField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedTextField(
        modifier = modifier.fillMaxWidth(),
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, maxLines = 1) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        shape = FieldShape,
        colors = fieldColors(),
    )
}

@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T> Dropdown(
    label: String,
    selected: T,
    options: List<T>,
    optionLabel: (T) -> String,
    onSelected: (T) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
        OutlinedTextField(
            modifier = Modifier
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                .fillMaxWidth(),
            readOnly = true,
            value = optionLabel(selected),
            onValueChange = {},
            label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            singleLine = true,
            shape = FieldShape,
            colors = fieldColors(),
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(optionLabel(option)) },
                    onClick = {
                        onSelected(option)
                        expanded = false
                    },
                )
            }
        }
    }
}
