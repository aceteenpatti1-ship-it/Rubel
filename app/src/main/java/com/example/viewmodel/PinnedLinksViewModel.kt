package com.example.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.browser.UrlUtils
import com.example.data.db.AppDatabase
import com.example.data.db.BrowserRepository
import com.example.data.model.PinnedLink
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class PinnedLinksViewModel(application: Application) : AndroidViewModel(application) {

    private val db = AppDatabase.getInstance(application)
    private val repository = BrowserRepository(db.browserDao(), db.pinnedLinkDao(), db.appSettingsDao())

    private val _currentBrowserId = MutableStateFlow("")

    @OptIn(ExperimentalCoroutinesApi::class)
    val pinnedLinks: StateFlow<List<PinnedLink>> = _currentBrowserId
        .flatMapLatest { browserId ->
            if (browserId.isBlank()) flowOf(emptyList())
            else repository.getPinnedLinks(browserId)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    fun setBrowserId(browserId: String) {
        if (browserId.isBlank() || _currentBrowserId.value == browserId) return
        _currentBrowserId.value = browserId
        viewModelScope.launch(Dispatchers.IO) {
            repository.seedDefaultPinnedLinksIfEmpty(browserId)
        }
    }

    fun addLink(title: String, rawUrl: String, isDefaultOpen: Boolean) {
        val browserId = _currentBrowserId.value
        if (browserId.isBlank()) return
        val normalized = UrlUtils.normalizeInputToUrl(rawUrl)
        if (normalized.isBlank()) return
        val cleanTitle = title.trim().ifBlank { UrlUtils.extractHost(normalized).ifBlank { normalized } }

        viewModelScope.launch(Dispatchers.IO) {
            repository.addPinnedLink(browserId, cleanTitle, normalized, isDefaultOpen)
        }
    }

    fun updateLink(link: PinnedLink, newTitle: String, newRawUrl: String, isDefaultOpen: Boolean) {
        val normalized = UrlUtils.normalizeInputToUrl(newRawUrl)
        if (normalized.isBlank()) return
        val cleanTitle = newTitle.trim().ifBlank { UrlUtils.extractHost(normalized).ifBlank { normalized } }

        viewModelScope.launch(Dispatchers.IO) {
            repository.updatePinnedLink(
                link.copy(
                    title = cleanTitle,
                    url = normalized,
                    isDefaultOpen = isDefaultOpen
                )
            )
        }
    }

    fun deleteLink(linkId: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.deletePinnedLink(linkId)
        }
    }
}
