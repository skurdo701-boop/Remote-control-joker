package com.remote.universal

import android.content.Context
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.os.LocaleListCompat
import com.remote.universal.ir.*
import com.remote.universal.ui.theme.UniversalRemoteTheme
import kotlinx.coroutines.launch
import java.util.UUID

data class AppLanguage(val tag: String, val nativeName: String)

private val SUPPORTED_LANGUAGES = listOf(
    AppLanguage("ar", "العربية"),
    AppLanguage("ckb", "کوردی (سۆرانی)"),
    AppLanguage("en", "English"),
    AppLanguage("fr", "Français"),
    AppLanguage("de", "Deutsch")
)

sealed interface Screen {
    data object Home : Screen
    data class Brands(val category: DeviceCategory) : Screen
    data object AcAutoMatch : Screen
    data object OnlineSearch : Screen
    data class OnlineRemote(val entry: OnlineIrEntry) : Screen
    data class AcRemote(val title: String, val protocol: AcProtocol) : Screen
    data class NecRemote(val title: String, val category: DeviceCategory, val address: Int) : Screen
}

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            UniversalRemoteTheme {
                UniversalRemoteApp()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UniversalRemoteApp() {
    val context = LocalContext.current
    val ir = remember { IrTransmitter(context) }
    val hasIr = remember { ir.hasIrEmitter() }
    var currentScreen by remember { mutableStateOf<Screen>(Screen.Home) }
    var savedDevices by remember { mutableStateOf(loadSavedDevices(context)) }
    var showLanguageMenu by remember { mutableStateOf(false) }

    val title = when (val s = currentScreen) {
        is Screen.Home -> stringResource(R.string.app_name)
        is Screen.Brands -> categoryLabel(s.category)
        is Screen.AcAutoMatch -> stringResource(R.string.auto_match_title)
        is Screen.OnlineSearch -> stringResource(R.string.online_search_btn)
        is Screen.OnlineRemote -> s.entry.displayName
        is Screen.AcRemote -> s.title
        is Screen.NecRemote -> s.title
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    if (currentScreen != Screen.Home) {
                        IconButton(onClick = {
                            currentScreen = when (val s = currentScreen) {
                                is Screen.AcRemote -> Screen.Brands(DeviceCategory.AC)
                                is Screen.NecRemote -> Screen.Brands(s.category)
                                is Screen.AcAutoMatch -> Screen.Brands(DeviceCategory.AC)
                                is Screen.OnlineRemote -> Screen.OnlineSearch
                                else -> Screen.Home
                            }
                        }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                        }
                    }
                },
                actions = {
                    Box {
                        IconButton(onClick = { showLanguageMenu = true }) {
                            Icon(Icons.Default.Language, contentDescription = stringResource(R.string.language_menu))
                        }
                        DropdownMenu(
                            expanded = showLanguageMenu,
                            onDismissRequest = { showLanguageMenu = false }
                        ) {
                            SUPPORTED_LANGUAGES.forEach { lang ->
                                DropdownMenuItem(
                                    text = { Text(lang.nativeName) },
                                    onClick = {
                                        showLanguageMenu = false
                                        AppCompatDelegate.setApplicationLocales(
                                            LocaleListCompat.forLanguageTags(lang.tag)
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            )
        }
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            when (val s = currentScreen) {
                is Screen.Home -> HomeScreen(
                    hasIr = hasIr,
                    savedDevices = savedDevices,
                    onOnlineSearchClick = { currentScreen = Screen.OnlineSearch },
                    onCategoryClick = { currentScreen = Screen.Brands(it) },
                    onSavedClick = { dev ->
                        currentScreen = if (dev.category == DeviceCategory.AC && dev.acProtocol != null) {
                            Screen.AcRemote(dev.customName, dev.acProtocol)
                        } else {
                            Screen.NecRemote(dev.customName, dev.category, dev.necAddress)
                        }
                    },
                    onDeleteSaved = { dev ->
                        savedDevices = savedDevices.filterNot { it.id == dev.id }
                        persistSavedDevices(context, savedDevices)
                    }
                )
                is Screen.OnlineSearch -> OnlineSearchScreen(
                    onSelectEntry = { currentScreen = Screen.OnlineRemote(it) }
                )
                is Screen.OnlineRemote -> OnlineRemoteScreen(
                    ir = ir,
                    entry = s.entry
                )
                is Screen.Brands -> BrandsScreen(
                    category = s.category,
                    onAutoMatchClick = { currentScreen = Screen.AcAutoMatch },
                    onBrandSelected = { brand ->
                        currentScreen = if (brand.category == DeviceCategory.AC && brand.acProtocol != null) {
                            Screen.AcRemote(brand.name, brand.acProtocol)
                        } else {
                            Screen.NecRemote(brand.name, brand.category, brand.necAddress)
                        }
                    }
                )
                is Screen.AcAutoMatch -> AcAutoMatchScreen(
                    ir = ir,
                    onSaveProtocol = { name, protocol ->
                        val newDev = SavedDevice(
                            id = UUID.randomUUID().toString(),
                            customName = name,
                            category = DeviceCategory.AC,
                            acProtocol = protocol,
                            necAddress = 0
                        )
                        savedDevices = listOf(newDev) + savedDevices
                        persistSavedDevices(context, savedDevices)
                        currentScreen = Screen.AcRemote(name, protocol)
                    }
                )
                is Screen.AcRemote -> AcRemoteScreen(ir = ir, protocol = s.protocol)
                is Screen.NecRemote -> NecRemoteScreen(ir = ir, address = s.address)
            }
        }
    }
}

@Composable
private fun HomeScreen(
    hasIr: Boolean,
    savedDevices: List<SavedDevice>,
    onOnlineSearchClick: () -> Unit,
    onCategoryClick: (DeviceCategory) -> Unit,
    onSavedClick: (SavedDevice) -> Unit,
    onDeleteSaved: (SavedDevice) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        AssistChip(
            onClick = {},
            label = {
                Text(if (hasIr) stringResource(R.string.ir_ready) else stringResource(R.string.ir_missing))
            },
            leadingIcon = {
                Icon(
                    imageVector = if (hasIr) Icons.Default.CheckCircle else Icons.Default.Warning,
                    contentDescription = null,
                    tint = if (hasIr) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                )
            }
        )

        Spacer(modifier = Modifier.height(12.dp))
        Card(
            modifier = Modifier.fillMaxWidth().clickable { onOnlineSearchClick() },
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary)
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary)
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.online_search_btn),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Text(
                        text = stringResource(R.string.online_search_sub),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                    )
                }
                Icon(Icons.Default.Public, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary)
            }
        }

        if (savedDevices.isNotEmpty()) {
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.saved_devices),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(savedDevices, key = { it.id }) { dev ->
                    ElevatedCard(modifier = Modifier.clickable { onSavedClick(dev) }) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(categoryIcon(dev.category), contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(dev.customName, fontWeight = FontWeight.Medium)
                            Spacer(modifier = Modifier.width(4.dp))
                            IconButton(
                                onClick = { onDeleteSaved(dev) },
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(Icons.Default.Close, contentDescription = stringResource(R.string.delete_device), modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))
        Text(
            text = stringResource(R.string.categories),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(12.dp))

        val categories = listOf(DeviceCategory.AC, DeviceCategory.TV, DeviceCategory.RECEIVER, DeviceCategory.FAN)
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(categories) { cat ->
                Card(
                    modifier = Modifier.fillMaxWidth().height(125.dp).clickable { onCategoryClick(cat) },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(16.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = categoryIcon(cat),
                            contentDescription = null,
                            modifier = Modifier.size(38.dp),
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = categoryLabel(cat),
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OnlineSearchScreen(
    onSelectEntry: (OnlineIrEntry) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var results by remember { mutableStateOf<List<OnlineIrEntry>>(emptyList()) }
    var searchedOnce by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val errorText = stringResource(R.string.online_error)

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(stringResource(R.string.online_search_hint)) },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            Button(
                onClick = {
                    if (query.isBlank()) return@Button
                    scope.launch {
                        isLoading = true
                        errorMsg = null
                        searchedOnce = true
                        try {
                            results = OnlineIrRepository.searchIrFiles(query)
                        } catch (_: Exception) {
                            errorMsg = errorText
                        } finally {
                            isLoading = false
                        }
                    }
                },
                enabled = !isLoading
            ) {
                Text(stringResource(R.string.search))
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        when {
            isLoading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator()
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(stringResource(R.string.searching_online))
                    }
                }
            }
            errorMsg != null -> {
                Text(errorMsg ?: "", color = MaterialTheme.colorScheme.error)
            }
            searchedOnce && results.isEmpty() -> {
                Text(
                    text = stringResource(R.string.no_online_results),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            else -> {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(results, key = { it.path }) { item ->
                        ElevatedCard(
                            modifier = Modifier.fillMaxWidth().clickable { onSelectEntry(item) }
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.SettingsRemote, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(item.displayName, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        text = item.categoryHint,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Icon(Icons.Default.ChevronRight, contentDescription = null)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OnlineRemoteScreen(ir: IrTransmitter, entry: OnlineIrEntry) {
    var buttons by remember { mutableStateOf<List<OnlineIrButton>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val errorText = stringResource(R.string.online_error)

    LaunchedEffect(entry.path) {
        isLoading = true
        errorMsg = null
        try {
            buttons = OnlineIrRepository.fetchRemoteButtons(entry.path)
        } catch (_: Exception) {
            errorMsg = errorText
        } finally {
            isLoading = false
        }
    }

    when {
        isLoading -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator()
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(stringResource(R.string.loading_remote))
                }
            }
        }
        errorMsg != null -> {
            Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Text(errorMsg ?: "", color = MaterialTheme.colorScheme.error)
            }
        }
        else -> {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(buttons) { btn ->
                    FilledTonalButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            val ok = ir.sendRawPattern(btn.frequency, btn.pattern)
                            if (!ok) {
                                Toast.makeText(context, R.string.ir_missing, Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(56.dp)
                    ) {
                        Text(btn.name, textAlign = TextAlign.Center)
                    }
                }
            }
        }
    }
}

@Composable
private fun BrandsScreen(
    category: DeviceCategory,
    onAutoMatchClick: () -> Unit,
    onBrandSelected: (BrandProfile) -> Unit
) {
    val brands = when (category) {
        DeviceCategory.AC -> RemoteCatalog.acBrands
        DeviceCategory.TV -> RemoteCatalog.tvBrands
        DeviceCategory.RECEIVER -> RemoteCatalog.receiverBrands
        DeviceCategory.FAN -> RemoteCatalog.fanBrands
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (category == DeviceCategory.AC) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth().clickable { onAutoMatchClick() },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary)
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.AutoFixHigh, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = stringResource(R.string.auto_match_title),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Text(
                                text = stringResource(R.string.auto_match_sub),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                            )
                        }
                    }
                }
            }
        }

        items(brands, key = { it.id }) { brand ->
            ElevatedCard(
                modifier = Modifier.fillMaxWidth().clickable { onBrandSelected(brand) }
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(categoryIcon(category), contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(brand.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    Icon(Icons.Default.ChevronRight, contentDescription = null)
                }
            }
        }
    }
}

@Composable
private fun AcAutoMatchScreen(
    ir: IrTransmitter,
    onSaveProtocol: (String, AcProtocol) -> Unit
) {
    val protocols = AcProtocol.entries
    var index by remember { mutableIntStateOf(0) }
    var showSaveDialog by remember { mutableStateOf(false) }
    var customName by remember { mutableStateOf("") }
    val current = protocols[index]
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current

    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = stringResource(R.string.profile_label, index + 1, protocols.size, current.displayName),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(24.dp))
        Button(
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                val ok = ir.sendAcState(current, powerOn = true, tempC = 22, mode = AcMode.COOL, fanSpeed = 2, swing = true)
                Toast.makeText(
                    context,
                    if (ok) context.getString(R.string.signal_sent) else context.getString(R.string.ir_missing),
                    Toast.LENGTH_SHORT
                ).show()
            },
            modifier = Modifier.fillMaxWidth().height(56.dp)
        ) {
            Icon(Icons.Default.PowerSettingsNew, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(R.string.test_power))
        }
        Spacer(modifier = Modifier.height(32.dp))
        Text(stringResource(R.string.did_it_work), style = MaterialTheme.typography.bodyLarge)
        Spacer(modifier = Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(
                onClick = { index = (index + 1) % protocols.size },
                modifier = Modifier.weight(1f)
            ) {
                Text(stringResource(R.string.no_next))
            }
            Button(
                onClick = { showSaveDialog = true },
                modifier = Modifier.weight(1f)
            ) {
                Text(stringResource(R.string.yes_save))
            }
        }
    }

    if (showSaveDialog) {
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            title = { Text(stringResource(R.string.yes_save)) },
            text = {
                OutlinedTextField(
                    value = customName,
                    onValueChange = { customName = it },
                    placeholder = { Text(stringResource(R.string.device_name_hint)) },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    val finalName = customName.ifBlank { current.name }
                    showSaveDialog = false
                    onSaveProtocol(finalName, current)
                }) {
                    Text(stringResource(R.string.save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showSaveDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

@Composable
private fun AcRemoteScreen(ir: IrTransmitter, protocol: AcProtocol) {
    var powerOn by remember { mutableStateOf(true) }
    var tempC by remember { mutableIntStateOf(22) }
    var mode by remember { mutableStateOf(AcMode.COOL) }
    var fanSpeed by remember { mutableIntStateOf(1) }
    var swing by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current
    val context = LocalContext.current

    fun transmit() {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        val ok = ir.sendAcState(protocol, powerOn, tempC, mode, fanSpeed, swing)
        if (!ok) {
            Toast.makeText(context, R.string.ir_missing, Toast.LENGTH_SHORT).show()
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = if (powerOn) "${tempC}°C" else "OFF",
                    fontSize = 48.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "${modeLabel(mode)} • ${stringResource(R.string.fan)}: ${fanSpeed + 1}",
                    style = MaterialTheme.typography.bodyLarge
                )
            }
        }

        Button(
            onClick = {
                powerOn = !powerOn
                transmit()
            },
            colors = ButtonDefaults.buttonColors(
                containerColor = if (powerOn) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
            ),
            modifier = Modifier.fillMaxWidth().height(56.dp)
        ) {
            Icon(Icons.Default.PowerSettingsNew, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(R.string.power))
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilledTonalButton(
                onClick = {
                    if (tempC > 16) tempC--
                    powerOn = true
                    transmit()
                },
                modifier = Modifier.weight(1f).height(64.dp)
            ) {
                Icon(Icons.Default.Remove, contentDescription = "-")
            }
            FilledTonalButton(
                onClick = {
                    if (tempC < 30) tempC++
                    powerOn = true
                    transmit()
                },
                modifier = Modifier.weight(1f).height(64.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = "+")
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedButton(
                onClick = {
                    val entries = AcMode.entries
                    mode = entries[(entries.indexOf(mode) + 1) % entries.size]
                    powerOn = true
                    transmit()
                },
                modifier = Modifier.weight(1f).height(52.dp)
            ) {
                Text(stringResource(R.string.mode))
            }
            OutlinedButton(
                onClick = {
                    fanSpeed = (fanSpeed + 1) % 4
                    powerOn = true
                    transmit()
                },
                modifier = Modifier.weight(1f).height(52.dp)
            ) {
                Text(stringResource(R.string.fan))
            }
            OutlinedButton(
                onClick = {
                    swing = !swing
                    powerOn = true
                    transmit()
                },
                modifier = Modifier.weight(1f).height(52.dp)
            ) {
                Text(stringResource(R.string.swing))
            }
        }
    }
}

@Composable
private fun NecRemoteScreen(ir: IrTransmitter, address: Int) {
    val haptic = LocalHapticFeedback.current
    val context = LocalContext.current

    fun send(cmd: Int) {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        if (!ir.sendNecCommand(address, cmd)) {
            Toast.makeText(context, R.string.ir_missing, Toast.LENGTH_SHORT).show()
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Button(
                onClick = { send(0x40) },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
            ) {
                Icon(Icons.Default.PowerSettingsNew, contentDescription = stringResource(R.string.power))
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.power))
            }
            OutlinedButton(onClick = { send(0x0F) }) {
                Icon(Icons.AutoMirrored.Filled.VolumeOff, contentDescription = stringResource(R.string.mute))
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.mute))
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Card(modifier = Modifier.weight(1f)) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    IconButton(onClick = { send(0x02) }) { Icon(Icons.Default.KeyboardArrowUp, contentDescription = "+") }
                    Text(stringResource(R.string.vol), fontWeight = FontWeight.Bold)
                    IconButton(onClick = { send(0x03) }) { Icon(Icons.Default.KeyboardArrowDown, contentDescription = "-") }
                }
            }
            Card(modifier = Modifier.weight(1f)) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    IconButton(onClick = { send(0x12) }) { Icon(Icons.Default.KeyboardArrowUp, contentDescription = "+") }
                    Text(stringResource(R.string.ch), fontWeight = FontWeight.Bold)
                    IconButton(onClick = { send(0x10) }) { Icon(Icons.Default.KeyboardArrowDown, contentDescription = "-") }
                }
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalIconButton(onClick = { send(0x60) }, modifier = Modifier.size(56.dp)) {
                Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Up")
            }
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                FilledTonalIconButton(onClick = { send(0x65) }, modifier = Modifier.size(56.dp)) {
                    Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = "Left")
                }
                Button(onClick = { send(0x68) }, modifier = Modifier.size(64.dp)) {
                    Text("OK", fontWeight = FontWeight.Bold)
                }
                FilledTonalIconButton(onClick = { send(0x62) }, modifier = Modifier.size(56.dp)) {
                    Icon(Icons.Default.ChevronRight, contentDescription = "Right")
                }
            }
            FilledTonalIconButton(onClick = { send(0x61) }, modifier = Modifier.size(56.dp)) {
                Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Down")
            }
        }
    }
}

@Composable
private fun categoryLabel(category: DeviceCategory): String = when (category) {
    DeviceCategory.AC -> stringResource(R.string.cat_ac)
    DeviceCategory.TV -> stringResource(R.string.cat_tv)
    DeviceCategory.RECEIVER -> stringResource(R.string.cat_receiver)
    DeviceCategory.FAN -> stringResource(R.string.cat_fan)
}

private fun categoryIcon(category: DeviceCategory): ImageVector = when (category) {
    DeviceCategory.AC -> Icons.Default.AcUnit
    DeviceCategory.TV -> Icons.Default.Tv
    DeviceCategory.RECEIVER -> Icons.Default.SettingsInputAntenna
    DeviceCategory.FAN -> Icons.Default.Air
}

@Composable
private fun modeLabel(mode: AcMode): String = when (mode) {
    AcMode.COOL -> stringResource(R.string.cool)
    AcMode.HEAT -> stringResource(R.string.heat)
    AcMode.DRY -> stringResource(R.string.dry)
    AcMode.AUTO -> stringResource(R.string.auto)
    AcMode.FAN -> stringResource(R.string.fan)
}

private fun loadSavedDevices(context: Context): List<SavedDevice> {
    val prefs = context.getSharedPreferences("remote_prefs", Context.MODE_PRIVATE)
    val raw = prefs.getString("saved_devices", "") ?: ""
    if (raw.isBlank()) return emptyList()
    return raw.split(";").mapNotNull { entry ->
        val parts = entry.split("|")
        if (parts.size < 5) return@mapNotNull null
        val cat = runCatching { DeviceCategory.valueOf(parts[2]) }.getOrNull() ?: return@mapNotNull null
        val proto = parts[3].takeIf { it.isNotBlank() }?.let { runCatching { AcProtocol.valueOf(it) }.getOrNull() }
        SavedDevice(parts[0], parts[1], cat, proto, parts[4].toIntOrNull() ?: 0)
    }
}

private fun persistSavedDevices(context: Context, list: List<SavedDevice>) {
    val prefs = context.getSharedPreferences("remote_prefs", Context.MODE_PRIVATE)
    val raw = list.joinToString(";") {
        val safeName = it.customName.replace("|", " ").replace(";", " ")
        "${it.id}|$safeName|${it.category.name}|${it.acProtocol?.name ?: ""}|${it.necAddress}"
    }
    prefs.edit().putString("saved_devices", raw).apply()
}
