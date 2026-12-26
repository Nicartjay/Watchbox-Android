package space.nicart.watchbox.ui.studio

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import space.nicart.watchbox.data.remote.TmdbPersonCredit
import space.nicart.watchbox.data.remote.TmdbStudioDetail
import space.nicart.watchbox.domain.AnimeCard
import space.nicart.watchbox.domain.AnimeRepository
import space.nicart.watchbox.ui.person.PersonCreditFilter
import space.nicart.watchbox.ui.person.creditKey

data class StudioDetailUiState(
    val name: String,
    val initialLogoUrl: String? = null,
    val detail: TmdbStudioDetail? = null,
    val isLoading: Boolean = true,
    val hasError: Boolean = false,
    val filter: PersonCreditFilter = PersonCreditFilter.ALL,
    /** Key of the title currently being resolved against installed sources, or null. */
    val resolvingCreditKey: String? = null,
) {
    val visibleCredits: List<TmdbPersonCredit>
        get() {
            val all = detail?.credits.orEmpty()
            return when (filter) {
                PersonCreditFilter.ALL -> all
                PersonCreditFilter.MOVIES -> all.filter { it.isMovie }
                PersonCreditFilter.TV -> all.filter { !it.isMovie }
            }
        }

    val hasMovies: Boolean get() = detail?.credits.orEmpty().any { it.isMovie }
    val hasTv: Boolean get() = detail?.credits.orEmpty().any { !it.isMovie }
}

class StudioDetailViewModel(
    private val repository: AnimeRepository,
    private val studioId: Int,
    private val name: String,
    private val logoUrl: String,
    private val preferredSourceId: Long,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        StudioDetailUiState(
            name = name,
            initialLogoUrl = logoUrl.takeIf { it.isNotBlank() },
            isLoading = true,
        ),
    )
    val uiState: StateFlow<StudioDetailUiState> = _uiState.asStateFlow()

    private var resolveJob: Job? = null

    init {
        load()
    }

    fun retry() = load()

    fun selectFilter(filter: PersonCreditFilter) {
        _uiState.value = _uiState.value.copy(filter = filter)
    }

    private fun load() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, hasError = false)
            val result = repository.studioDetails(
                studioId = studioId,
                name = name,
                fallbackLogoUrl = logoUrl.takeIf { it.isNotBlank() },
            )
            _uiState.value = _uiState.value.copy(
                detail = result,
                isLoading = false,
                hasError = result == null,
            )
        }
    }

    fun openCredit(
        credit: TmdbPersonCredit,
        onOpenAnime: (AnimeCard) -> Unit,
        onFallbackSearch: (String) -> Unit,
    ) {
        val key = credit.creditKey()
        if (_uiState.value.resolvingCreditKey == key) return
        resolveJob?.cancel()
        _uiState.value = _uiState.value.copy(resolvingCreditKey = key)

        resolveJob = viewModelScope.launch {
            val matched = repository.resolvePersonCredit(
                credit = credit,
                preferredSourceId = preferredSourceId,
            )
            _uiState.value = _uiState.value.copy(resolvingCreditKey = null)
            if (matched != null) {
                onOpenAnime(matched)
            } else {
                onFallbackSearch(credit.title)
            }
        }
    }

    companion object {
        fun factory(
            repository: AnimeRepository,
            studioId: Int,
            name: String,
            logoUrl: String,
            preferredSourceId: Long,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                StudioDetailViewModel(
                    repository = repository,
                    studioId = studioId,
                    name = name,
                    logoUrl = logoUrl,
                    preferredSourceId = preferredSourceId,
                ) as T
        }
    }
}
