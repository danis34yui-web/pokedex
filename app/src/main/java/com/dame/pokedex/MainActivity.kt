@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
package com.dame.pokedex

import android.app.Application
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import kotlinx.coroutines.*

class PokeViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = Repo(app.filesDir)
    private var all by mutableStateOf(listOf<Pokemon>())
    private var typeIds by mutableStateOf<Set<Int>?>(null)
    var types by mutableStateOf(listOf<String>()); private set
    var type by mutableStateOf("todos"); private set
    var order by mutableStateOf("número")
    var query by mutableStateOf("")
    var loading by mutableStateOf(false); private set
    var message by mutableStateOf<String?>(null); private set
    var detail by mutableStateOf<Pair<Pokemon, String>?>(null)

    val visible: List<Pokemon>
        get() {
            val q = query.trim().lowercase()
            val list = all.filter {
                (typeIds?.contains(it.id) ?: true) && (q in it.name || q == it.id.toString())
            }
            return if (order == "nombre") list.sortedBy { it.name } else list
        }

    init { load(false) }

    private fun run(block: suspend () -> Unit) = viewModelScope.launch {
        loading = true
        message = null
        try {
            block()
            if (repo.offline) message = "Sin conexión: mostrando datos guardados"
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            message = "No se pudo cargar. Revisa tu conexión."
        }
        loading = false
    }

    fun load(force: Boolean) = run {
        all = withContext(Dispatchers.IO) { repo.all(force) }
        types = listOf("todos") + withContext(Dispatchers.IO) { repo.types(force) }
    }

    fun selectType(t: String) = run {
        typeIds = if (t == "todos") null else withContext(Dispatchers.IO) { repo.idsOfType(t) }
        type = t
    }

    fun open(p: Pokemon) = run { detail = p to withContext(Dispatchers.IO) { repo.detail(p.id) } }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val dark = isSystemInDarkTheme()
            val context = LocalContext.current
            val colors = when {
                Build.VERSION.SDK_INT >= 31 -> if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
                dark -> darkColorScheme()
                else -> lightColorScheme()
            }
            MaterialTheme(colorScheme = colors) { PokedexScreen() }
        }
    }
}

@Composable
fun Spinner(label: String, value: String, options: List<String>, modifier: Modifier, onSelect: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(open, { open = it }, modifier) {
        OutlinedTextField(
            value, {}, readOnly = true, label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(open) },
            modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth()
        )
        ExposedDropdownMenu(open, { open = false }) {
            options.forEach { DropdownMenuItem({ Text(it) }, { onSelect(it); open = false }) }
        }
    }
}

@Composable
fun PokedexScreen(vm: PokeViewModel = viewModel()) {
    Scaffold(topBar = {
        TopAppBar(title = { Text("PokéDex") }, actions = {
            TextButton({ vm.load(true) }, enabled = !vm.loading) { Text("Actualizar") }
        })
    }) { pad ->
        Column(Modifier.padding(pad).padding(horizontal = 12.dp)) {
            OutlinedTextField(vm.query, { vm.query = it }, Modifier.fillMaxWidth(), label = { Text("Nombre o número") }, singleLine = true)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Spinner("Tipo", vm.type, vm.types, Modifier.weight(1f)) { vm.selectType(it) }
                Spinner("Orden", vm.order, listOf("número", "nombre"), Modifier.weight(1f)) { vm.order = it }
            }
            if (vm.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            vm.message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            val list = vm.visible
            Text("${list.size} resultados", style = MaterialTheme.typography.labelMedium)
            LazyVerticalGrid(
                GridCells.Adaptive(110.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(list, key = { it.id }) { p ->
                    ElevatedCard(onClick = { vm.open(p) }) {
                        Column(Modifier.fillMaxWidth().padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            AsyncImage(p.image, p.name, Modifier.size(80.dp))
                            Text("#${p.id}", style = MaterialTheme.typography.labelSmall)
                            Text(p.name, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
    vm.detail?.let { (p, info) ->
        AlertDialog(
            onDismissRequest = { vm.detail = null },
            confirmButton = { TextButton({ vm.detail = null }) { Text("Cerrar") } },
            title = { Text(p.name) },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    AsyncImage(p.image, p.name, Modifier.size(160.dp))
                    Text(info)
                }
            }
        )
    }
}
