package com.example.takatrimmobile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.takatrimmobile.ui.theme.LeftoverAmber
import com.example.takatrimmobile.ui.theme.OnPlum
import com.example.takatrimmobile.ui.theme.OnPlumFaint
import com.example.takatrimmobile.ui.theme.OnPlumMuted
import com.example.takatrimmobile.ui.theme.PinkLight
import com.example.takatrimmobile.ui.theme.Plum
import com.example.takatrimmobile.ui.theme.PlumLine
import com.example.takatrimmobile.ui.theme.ZeroGreen
import java.math.BigDecimal
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlinx.coroutines.delay

private val CardShape = RoundedCornerShape(20.dp)
private val FieldShape = RoundedCornerShape(12.dp)

private fun grouped(value: BigDecimal): String =
    DecimalFormat("#,##0.00", DecimalFormatSymbols(Locale.US)).format(value)

@Composable
fun TakaTrimScreen(store: FeeStore, initialBalance: String = "") {
    var balance by rememberSaveable { mutableStateOf(initialBalance) }
    var method by remember { mutableStateOf(store.method) }
    var bank by remember { mutableStateOf(store.bank) }
    var feesOpen by rememberSaveable { mutableStateOf(false) }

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

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding(),
            contentAlignment = Alignment.TopCenter,
        ) {
            val wide = maxWidth >= 640.dp
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .widthIn(max = if (wide) 920.dp else 520.dp)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "TakaTrim",
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    TextButton(onClick = { feesOpen = true }) {
                        Text("Fee settings", fontWeight = FontWeight.SemiBold)
                    }
                }

                val inputs: @Composable (Modifier) -> Unit = { modifier ->
                    InputCard(
                        balance = balance,
                        onBalanceChange = { balance = it },
                        error = error,
                        method = method,
                        onMethodChange = {
                            method = it
                            store.method = it
                        },
                        bank = bank,
                        onBankChange = {
                            bank = it
                            store.bank = it
                        },
                        profile = profile,
                        modifier = modifier,
                    )
                }
                val output: @Composable (Modifier) -> Unit = { modifier ->
                    ResultCard(result = result, onFeeDiffers = { feesOpen = true }, modifier = modifier)
                }
                if (wide) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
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

@Composable
private fun InputCard(
    balance: String,
    onBalanceChange: (String) -> Unit,
    error: String?,
    method: TransferMethod,
    onMethodChange: (TransferMethod) -> Unit,
    bank: Bank,
    onBankChange: (Bank) -> Unit,
    profile: FeeProfile,
    modifier: Modifier = Modifier,
) {
    val focus = LocalFocusManager.current
    Column(
        modifier = modifier
            .clip(CardShape)
            .background(MaterialTheme.colorScheme.surface)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        OutlinedTextField(
            modifier = Modifier.fillMaxWidth(),
            value = balance,
            onValueChange = onBalanceChange,
            label = { Text("bKash balance (Tk)") },
            placeholder = { Text("0.00", fontSize = 30.sp, fontWeight = FontWeight.SemiBold) },
            isError = error != null,
            supportingText = error?.let { { Text(it) } },
            trailingIcon = if (balance.isEmpty()) {
                null
            } else {
                { TextButton(onClick = { onBalanceChange("") }) { Text("Clear") } }
            },
            singleLine = true,
            textStyle = TextStyle(fontSize = 30.sp, fontWeight = FontWeight.SemiBold),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
            shape = FieldShape,
            colors = fieldColors(),
        )

        MethodSwitch(selected = method, onSelected = onMethodChange)

        if (method == TransferMethod.BANK) {
            Dropdown(
                label = "Your bank",
                selected = bank,
                options = Bank.entries,
                optionLabel = { it.label },
                onSelected = onBankChange,
            )
        }

        val hasMinimum = (profile.minFee.toBigDecimalOrNull()?.signum() ?: 0) > 0
        Text(
            text = when {
                method == TransferMethod.NPSB -> "Fee: ${profile.rate} Tk per 1,000 Tk"
                hasMinimum -> "Fee: ${profile.rate}%, at least ${profile.minFee} Tk"
                else -> "Fee: ${profile.rate}%"
            },
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun MethodSwitch(selected: TransferMethod, onSelected: (TransferMethod) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(FieldShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .padding(4.dp)
            .selectableGroup(),
    ) {
        TransferMethod.entries.forEach { option ->
            val isSelected = option == selected
            Row(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (isSelected) MaterialTheme.colorScheme.surface else Color.Transparent)
                    .selectable(selected = isSelected, role = Role.RadioButton) { onSelected(option) }
                    .padding(horizontal = 6.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = option.label,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
        }
    }
}

@Composable
private fun ResultCard(result: CalculationResult?, onFeeDiffers: () -> Unit, modifier: Modifier = Modifier) {
    val clipboard = LocalClipboardManager.current
    val plainAmount = result?.transfer?.toPlainString()
    var copyLabel by remember(plainAmount) { mutableStateOf<String?>(null) }
    var copyCount by remember { mutableStateOf(0) }
    LaunchedEffect(copyCount) {
        if (copyCount > 0) {
            delay(1500)
            copyLabel = null
        }
    }

    Column(
        modifier = modifier
            .clip(CardShape)
            .background(Plum)
            .padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val amount = result?.let { grouped(it.transfer) } ?: "0.00"
        Text("Send this amount", color = OnPlumMuted, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Text(
            text = amount,
            color = if (result != null) OnPlum else OnPlumFaint,
            fontSize = if (amount.length <= 9) 46.sp else 34.sp,
            lineHeight = 52.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        Button(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp),
            enabled = plainAmount != null,
            shape = FieldShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = Color.White,
                contentColor = PinkLight,
                disabledContainerColor = PlumLine.copy(alpha = 0.6f),
                disabledContentColor = OnPlumFaint,
            ),
            onClick = {
                plainAmount?.let {
                    clipboard.setText(AnnotatedString(it))
                    copyLabel = if (clipboard.getText()?.text == it) "Copied $it" else "Copy failed, try again"
                    copyCount += 1
                }
            },
        ) {
            Text(copyLabel ?: "Copy amount", fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }

        Spacer(Modifier.height(4.dp))
        ResultRow("bKash fee", result?.fee)
        ResultRow("Total taken", result?.total)
        HorizontalDivider(color = PlumLine)
        ResultRow(
            label = "Left in bKash",
            value = result?.remaining,
            valueColor = if (result?.exact == false) LeftoverAmber else ZeroGreen,
            large = true,
        )
        Text(
            text = when {
                result == null -> "Type your balance to see the amount."
                result.exact -> "Your balance goes to zero."
                else -> "No amount reaches exactly zero here. This is the closest."
            },
            color = OnPlumMuted,
            fontSize = 13.sp,
        )
        TextButton(
            onClick = onFeeDiffers,
            contentPadding = PaddingValues(0.dp),
        ) {
            Text("bKash shows a different fee?", color = OnPlum, textDecoration = TextDecoration.Underline)
        }
    }
}

@Composable
private fun ResultRow(label: String, value: BigDecimal?, valueColor: Color = OnPlum, large: Boolean = false) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = OnPlumMuted, fontSize = 14.sp)
        Text(
            text = value?.let { "${grouped(it)} Tk" } ?: "–",
            color = if (value == null) OnPlumFaint else valueColor,
            fontSize = if (large) 18.sp else 15.sp,
            fontWeight = if (large) FontWeight.Bold else FontWeight.SemiBold,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FeeSheet(
    bank: Bank?,
    profile: FeeProfile,
    amount: String,
    onSave: (FeeProfile) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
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
        Text(
            "Copy the amount and the fee from the bKash confirm screen, and TakaTrim works out the rate.",
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            NumberField("Amount to send", sentAmount, { sentAmount = it }, Modifier.weight(1f))
            NumberField("Fee bKash shows", shownFee, { shownFee = it }, Modifier.weight(1f))
        }
        FilledTonalButton(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
            shape = FieldShape,
            colors = ButtonDefaults.filledTonalButtonColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                contentColor = MaterialTheme.colorScheme.onSurface,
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

        HorizontalDivider()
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
