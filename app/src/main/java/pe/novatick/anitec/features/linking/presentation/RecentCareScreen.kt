package pe.novatick.anitec.features.linking.presentation

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import pe.novatick.anitec.R
import pe.novatick.anitec.features.auth.domain.*
import pe.novatick.anitec.features.linking.domain.LinkingRepository
import pe.novatick.anitec.features.linking.domain.RecentCare
import pe.novatick.anitec.features.livestock.presentation.*
import pe.novatick.anitec.ui.theme.PrimaryGreen

internal data class RecentCareList(
 val rows: List<RecentCare> = emptyList(), val nextPage: Int = 0,
 val hasNext: Boolean = true, val loading: Boolean = false, val error: AuthFailure? = null,
)

internal class RecentCareViewModel(
 private val repo: LinkingRepository, dispatcher: CoroutineDispatcher = Dispatchers.Main.immediate,
) {
 private val scope = CoroutineScope(SupervisorJob() + dispatcher)
 private val previewState = MutableStateFlow(RecentCareList())
 private val fullState = MutableStateFlow(RecentCareList())
 private var previewAfterResume = false
 val preview = previewState.asStateFlow()
 val full = fullState.asStateFlow()
 val available get() = repo.recentCareEnabled

 fun preview() = load(previewState, 3, reset = true)
 fun resumed() {
  if (previewState.value.loading) previewAfterResume = true else preview()
 }
 fun all() {
  if (fullState.value.nextPage == 0 && fullState.value.error == null) load(fullState, 20)
 }
 fun more() = load(fullState, 20)
 fun refresh() = load(fullState, 20, reset = true)

 fun close() {
  scope.cancel()
  previewState.value = RecentCareList()
  fullState.value = RecentCareList()
 }

 private fun load(target: MutableStateFlow<RecentCareList>, size: Int, reset: Boolean = false) {
  val current = target.value
  if (!scope.isActive || !available || current.loading || (!reset && !current.hasNext)) return
  val start = if (reset) RecentCareList() else current
  target.value = current.copy(loading = true, error = null)
  scope.launch {
   try {
    val response = repo.recentCare(start.nextPage, size)
    ensureActive()
    target.value = RecentCareList(
     (start.rows + response.entries).distinctBy { it.summary.id }, start.nextPage + 1, response.hasNext,
    )
   } catch (e: CancellationException) {
    throw e
   } catch (e: Exception) {
    ensureActive()
    val failure = e as? AuthFailure ?: AuthFailure(AuthProblem.INVALID_RESPONSE)
    val retained = if (failure.status in setOf(401, 403, 404) ||
        failure.problem in setOf(AuthProblem.RELOGIN, AuthProblem.UNAUTHORIZED, AuthProblem.FORBIDDEN)) emptyList()
      else current.rows
    target.value = start.copy(rows = retained, error = failure)
   } finally {
    if (isActive && target === previewState && previewAfterResume) {
     previewAfterResume = false
     preview()
    }
   }
  }
 }
}

@Composable
internal fun RecentCareHome(vm: RecentCareViewModel, all: () -> Unit, open: (RecentCare) -> Unit) {
 val state by vm.preview.collectAsState()
 LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.resumed() }
 Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
  Row(verticalAlignment = Alignment.CenterVertically) {
   LsText(stringResource(R.string.ls_recent_indications), Modifier.weight(1f), bold = true)
   if (state.rows.isNotEmpty()) TextButton(all) {
    LsText(stringResource(R.string.care_view_all), color = PrimaryGreen, size = 11, bold = true)
   }
  }
  if (state.rows.isEmpty() || state.error != null) RecentCareStatus(state, vm::preview)
  state.rows.forEach { row -> HistoryCard(row.summary, animalName = row.animalName?.takeIf(String::isNotBlank) ?: stringResource(R.string.care_animal)) { open(row) } }
 }
}

@Composable
internal fun RecentCareScreen(vm: RecentCareViewModel, back: () -> Unit, open: (RecentCare) -> Unit) {
 val state by vm.full.collectAsState()
 LaunchedEffect(vm) { vm.all() }
 val retry = { if (state.nextPage == 0) vm.refresh() else vm.more() }
 AnimalPage(stringResource(R.string.ls_recent_indications), back, pinnedHeader = true, scrollContent = false) {
  if (state.rows.isEmpty()) {
   RecentCareStatus(state, retry)
  } else {
   LazyColumn(verticalArrangement = Arrangement.spacedBy(9.dp)) {
    items(state.rows, key = { it.summary.id }) { row ->
     HistoryCard(row.summary, animalName = row.animalName?.takeIf(String::isNotBlank) ?: stringResource(R.string.care_animal)) { open(row) }
    }
    item {
     when {
      state.error != null -> RecentCareStatus(state, retry)
      state.loading -> LsLoading(stringResource(R.string.lk_loading))
      state.hasNext -> LsAction(stringResource(R.string.clinical_more), vm::more)
     }
    }
   }
  }
 }
}

@Composable
private fun RecentCareStatus(state: RecentCareList, retry: () -> Unit) {
 val error = state.error
 when {
  state.loading || (state.nextPage == 0 && error == null) -> LsLoading(stringResource(R.string.lk_loading))
  error != null -> {
   LsNotice(animalFailureText(error), true)
   LsAction(stringResource(R.string.lk_reload), retry)
  }
  else -> LsNotice(stringResource(R.string.clinical_recent_empty))
 }
}
