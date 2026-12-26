package space.nicart.watchbox.ui.person

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import space.nicart.watchbox.data.remote.TmdbPersonCredit
import space.nicart.watchbox.data.remote.TmdbPersonDetail
import space.nicart.watchbox.domain.AnimeCard
import space.nicart.watchbox.domain.AnimeRepository

enum class PersonCreditFilter {
    ALL,
    MOVIES,
    TV,
}

data class PersonDetailUiState(
    val name: String,
    val initialRole: String = "",
    val initialProfileUrl: String? = null,
    val detail: TmdbPersonDetail? = null,
    val isLoading: Boolean = true,
    val hasError: Boolean = false,
    val filter: PersonCreditFilter = PersonCreditFilter.ALL,
    /** Key of the credit currently being matched against installed extensions, or null. */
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

internal fun TmdbPersonCredit.creditKey(): String = "${if (isMovie) "m" else "tv"}:$tmdbId"

class PersonDetailViewModel(
    private val repository: AnimeRepository,
    private val personId: Int,
    private val name: String,
    private val role: String,
    private val profileUrl: String,
    private val preferredSourceId: Long,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        PersonDetailUiState(
            name = name,
            initialRole = role,
            initialProfileUrl = profileUrl.takeIf { it.isNotBlank() },
            isLoading = true,
        ),
    )
    val uiState: StateFlow<PersonDetailUiState> = _uiState.asStateFlow()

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
            val result = repository.personDetails(
                personId = personId,
                name = name,
                fallbackRole = role,
                fallbackProfileUrl = profileUrl.takeIf { it.isNotBlank() },
            )
            _uiState.value = _uiState.value.copy(
                detail = result,
                isLoading = false,
                hasError = result == null,
            )
        }
    }

    /**
     * Resolves a clicked TMDB filmography card on the user's installed extensions.
     *
     * Opens the matched [AnimeCard] directly when found, or hands off to Search pre-filled
     * with the title when no installed source had an automatic match.
     */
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
            personId: Int,
            name: String,
            role: String,
            profileUrl: String,
            preferredSourceId: Long,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                PersonDetailViewModel(
                    repository = repository,
                    personId = personId,
                    name = name,
                    role = role,
                    profileUrl = profileUrl,
                    preferredSourceId = preferredSourceId,
                ) as T
        }
    }
}
