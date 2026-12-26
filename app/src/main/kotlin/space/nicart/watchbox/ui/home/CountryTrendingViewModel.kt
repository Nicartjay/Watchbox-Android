package space.nicart.watchbox.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import space.nicart.watchbox.data.remote.CountryResolver
import space.nicart.watchbox.data.remote.TmdbCountryOption
import space.nicart.watchbox.data.remote.TrendingWindow
import space.nicart.watchbox.data.remote.orderedTrendingCountries
import space.nicart.watchbox.domain.AnimeCard
import space.nicart.watchbox.domain.AnimeRepository

data class CountryTrendingUiState(
    val currentCountryCode: String = "US",
    /** Null shows the Top 20 flag design posters grid; non-null shows that country's contents. */
    val selectedCountryCode: String? = null,
    val countries: List<TmdbCountryOption> = orderedTrendingCountries("US"),
    val selectedWindow: TrendingWindow = TrendingWindow.WEEKLY,
    val cache: Map<Pair<String, TrendingWindow>, List<AnimeCard>> = emptyMap(),
    val isLoading: Boolean = false,
) {
    val activeItems: List<AnimeCard>
        get() {
            val code = selectedCountryCode ?: return emptyList()
            return cache[code to selectedWindow].orEmpty()
        }
}

class CountryTrendingViewModel(
    private val repository: AnimeRepository,
    private val countryResolver: CountryResolver,
    private val rentaroSourceId: Long,
    private val rentaroSourceName: String,
    private val initialCountryCode: String = "",
) : ViewModel() {

    private val seedCode = initialCountryCode.trim().uppercase().takeIf { it.length == 2 } ?: "US"
    private val _uiState = MutableStateFlow(
        CountryTrendingUiState(
            currentCountryCode = seedCode,
            selectedCountryCode = null,
            countries = orderedTrendingCountries(seedCode),
            selectedWindow = TrendingWindow.WEEKLY,
            isLoading = false,
        ),
    )
    val uiState: StateFlow<CountryTrendingUiState> = _uiState.asStateFlow()

    private var fetchJob: Job? = null

    init {
        viewModelScope.launch {
            val resolved = initialCountryCode.trim().uppercase().takeIf { it.length == 2 }
                ?: countryResolver.country()
            val countries = repository.trendingCountries(resolved)
            _uiState.value = _uiState.value.copy(
                currentCountryCode = resolved,
                countries = countries,
            )
        }
    }

    /** Opens a country from the Top 20 flag poster grid and loads its trending contents. */
    fun openCountry(code: String) {
        val clean = code.trim().uppercase()
        _uiState.value = _uiState.value.copy(
            selectedCountryCode = clean,
            selectedWindow = TrendingWindow.WEEKLY,
        )
        loadCurrent(force = false)
    }

    /** Returns from a country's contents back to the Top 20 flag posters directory. */
    fun closeCountry() {
        fetchJob?.cancel()
        _uiState.value = _uiState.value.copy(
            selectedCountryCode = null,
            isLoading = false,
        )
    }

    fun selectWindow(window: TrendingWindow) {
        if (window == _uiState.value.selectedWindow) return
        _uiState.value = _uiState.value.copy(selectedWindow = window)
        loadCurrent(force = false)
    }

    fun retry() = loadCurrent(force = true)

    private fun loadCurrent(force: Boolean) {
        val country = _uiState.value.selectedCountryCode ?: return
        val window = _uiState.value.selectedWindow
        val key = country to window

        if (!force && key in _uiState.value.cache) {
            _uiState.value = _uiState.value.copy(isLoading = false)
            return
        }

        fetchJob?.cancel()
        _uiState.value = _uiState.value.copy(isLoading = true)
        fetchJob = viewModelScope.launch {
            val items = repository.tmdbTrendingByCountry(
                rentaroSourceId = rentaroSourceId,
                rentaroSourceName = rentaroSourceName,
                countryCode = country,
                window = window,
            )
            val current = _uiState.value
            _uiState.value = current.copy(
                cache = current.cache + (key to items),
                isLoading = if (current.selectedCountryCode == country && current.selectedWindow == window) {
                    false
                } else {
                    current.isLoading
                },
            )
        }
    }

    companion object {
        fun factory(
            repository: AnimeRepository,
            countryResolver: CountryResolver,
            rentaroSourceId: Long,
            rentaroSourceName: String,
            initialCountryCode: String = "",
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                CountryTrendingViewModel(
                    repository = repository,
                    countryResolver = countryResolver,
                    rentaroSourceId = rentaroSourceId,
                    rentaroSourceName = rentaroSourceName,
                    initialCountryCode = initialCountryCode,
                ) as T
        }
    }
}
