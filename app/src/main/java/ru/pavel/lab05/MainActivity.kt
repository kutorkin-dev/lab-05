package ru.pavel.lab05

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class CatalogItem(val id: Int, val title: String, val category: String)
data class ListUiState(val items: List<CatalogItem>, val query: String, val category: String, val loading: Boolean, val hasMore: Boolean)

@OptIn(FlowPreview::class)
class CatalogViewModel : ViewModel() {
    private val pageSize = 20
    private val maxItems = 180
    private var currentPage = 5 // стартовые 100 элементов = 5 страниц
    private val allItems = MutableStateFlow((1..100).map(::createItem))
    private val query = MutableStateFlow("")
    private val debouncedQuery = query.debounce(300)
    private val category = MutableStateFlow("Все")
    private val loading = MutableStateFlow(false)

    val uiState = combine(allItems, query, debouncedQuery, category, loading) { items, currentQuery, filterQuery, cat, isLoading ->
        val filtered = items.filter { (cat == "Все" || it.category == cat) && it.title.contains(filterQuery, ignoreCase = true) }
        ListUiState(filtered, currentQuery, cat, isLoading, items.size < maxItems)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ListUiState((1..100).map(::createItem), "", "Все", false, true))

    fun setQuery(value: String) { query.value = value }
    fun setCategory(value: String) { category.value = value }
    fun loadMore() {
        if (loading.value || allItems.value.size >= maxItems) return
        viewModelScope.launch {
            loading.value = true
            delay(700) // имитация сетевого ответа
            val start = currentPage * pageSize + 1
            val end = minOf(start + pageSize - 1, maxItems)
            allItems.value = allItems.value + (start..end).map(::createItem)
            currentPage++
            loading.value = false
        }
    }

    private fun createItem(id: Int) = CatalogItem(id, "Элемент №$id", listOf("Документы", "Услуги", "Заявления")[id % 3])
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { Surface(Modifier.fillMaxSize()) { CatalogScreen() } } }
    }
}

@Composable
fun CatalogScreen(vm: CatalogViewModel = viewModel()) {
    val state by vm.uiState.collectAsState()
    val listState = rememberLazyListState() // сохраняет текущую позицию при догрузке/фильтрации
    val categories = listOf("Все", "Документы", "Услуги", "Заявления")
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Text("Список элементов", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(top = 16.dp, bottom = 12.dp))
        OutlinedTextField(value = state.query, onValueChange = vm::setQuery, label = { Text("Поиск") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            categories.forEach { item ->
                FilterChip(selected = state.category == item, onClick = { vm.setCategory(item) }, label = { Text(item) })
            }
        }
        LazyColumn(state = listState, modifier = Modifier.weight(1f)) {
            item(key = "count") { Text("Показано: ${state.items.size}", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(vertical = 8.dp)) }
            items(state.items, key = { it.id }) { item ->
                Column(Modifier.fillMaxWidth().animateItem().padding(vertical = 12.dp)) {
                    Text(item.title, style = MaterialTheme.typography.bodyLarge)
                    Text(item.category, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                HorizontalDivider()
            }
            item(key = "load-more") {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AnimatedVisibility(visible = state.loading) { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                    when {
                        state.loading -> Text("Загружаем элементы…", modifier = Modifier.padding(top = 4.dp))
                        state.hasMore -> Button(onClick = vm::loadMore, modifier = Modifier.fillMaxWidth()) { Text("Загрузить ещё 20") }
                        else -> Text("Больше нет данных", modifier = Modifier.fillMaxWidth().padding(8.dp))
                    }
                }
            }
        }
    }
}
