package com.example.feinelsora.ui.main

import android.content.res.Configuration
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.feinelsora.R
import com.example.feinelsora.data.MockPhoto
import com.example.feinelsora.data.MockPhotos
import com.example.feinelsora.data.SearchFilter
import com.example.feinelsora.ui.theme.FeinElSoraTheme
import kotlinx.coroutines.delay

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun MainScreen(modifier: Modifier = Modifier) {
  var query by rememberSaveable { mutableStateOf("") }
  var submittedQuery by rememberSaveable { mutableStateOf<String?>(null) }
  var isRecording by remember { mutableStateOf(false) }
  var isSearching by remember { mutableStateOf(false) }
  var searchRequest by remember { mutableIntStateOf(0) }
  var filters by remember {
    mutableStateOf(if (submittedQuery != null) MockPhotos.defaultFilters else emptyList())
  }
  var previewPhoto by remember { mutableStateOf<MockPhoto?>(null) }

  val focusManager = LocalFocusManager.current
  val keyboardController = LocalSoftwareKeyboardController.current

  fun submitSearch() {
    val trimmed = query.trim()
    if (trimmed.isEmpty() || isSearching) return
    isRecording = false
    focusManager.clearFocus()
    keyboardController?.hide()
    submittedQuery = trimmed
    filters = emptyList()
    isSearching = true
    searchRequest += 1
  }

  fun clearSearch() {
    query = ""
    submittedQuery = null
    isRecording = false
    isSearching = false
    filters = emptyList()
    searchRequest = 0
  }

  LaunchedEffect(searchRequest) {
    if (searchRequest > 0) {
      delay(900)
      isSearching = false
      filters = MockPhotos.defaultFilters
    }
  }

  val isShowingResults = submittedQuery != null
  val photos = if (isShowingResults && !isSearching) MockPhotos.searchResults else emptyList()
  val countLabel =
    if (isShowingResults && !isSearching) {
      pluralStringResource(R.plurals.match_count, photos.size, photos.size)
    } else {
      null
    }

  Column(
    modifier =
      modifier
        .fillMaxSize()
        .background(MaterialTheme.colorScheme.background)
        .windowInsetsPadding(WindowInsets.safeDrawing)
  ) {
    AppHeader(
      modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 8.dp)
    )
    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
      if (isShowingResults) {
        PhotoGrid(
          photos = photos,
          onPhotoClick = { previewPhoto = it },
          modifier = Modifier.fillMaxSize(),
        ) {
          item(span = { GridItemSpan(maxLineSpan) }) {
            ResultsHeader(
              title = stringResource(R.string.search_results),
              submittedQuery = submittedQuery,
              countLabel = countLabel,
              filters = filters,
              onRemoveFilter = { filter -> filters = filters.filterNot { it.id == filter.id } },
            )
          }
          if (isSearching) {
            item(span = { GridItemSpan(maxLineSpan) }) { SearchLoading() }
          }
        }
      } else {
        Box(
          modifier =
            Modifier.fillMaxSize()
              .verticalScroll(rememberScrollState())
              .padding(horizontal = 28.dp, vertical = 12.dp),
          contentAlignment = Alignment.Center,
        ) {
          OfflineMessage()
        }
      }
    }
    SearchDock(
      query = query,
      onQueryChange = { query = it },
      isRecording = isRecording,
      isSearching = isSearching,
      onMicClick = {
        isRecording = !isRecording
        if (isRecording) {
          focusManager.clearFocus()
          keyboardController?.hide()
        }
      },
      onClearClick = { clearSearch() },
      onSubmit = { submitSearch() },
    )
  }

  val photoToPreview = previewPhoto
  if (photoToPreview != null) {
    PhotoPreview(photo = photoToPreview, onDismiss = { previewPhoto = null })
  }
}

@Composable
fun AppHeader(modifier: Modifier = Modifier) {
  Text(
    text = stringResource(R.string.app_name),
    style = MaterialTheme.typography.headlineSmall,
    color = MaterialTheme.colorScheme.onBackground,
    maxLines = 1,
    overflow = TextOverflow.Ellipsis,
    modifier = modifier.fillMaxWidth(),
  )
}

@Composable
fun OfflineMessage(modifier: Modifier = Modifier) {
  Column(
    modifier = modifier.fillMaxWidth(),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Text(
      text = stringResource(R.string.offline_title),
      style = MaterialTheme.typography.titleLarge,
      color = MaterialTheme.colorScheme.onBackground,
      textAlign = TextAlign.Center,
    )
    Text(
      text = stringResource(R.string.offline_body),
      style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 21.sp),
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      textAlign = TextAlign.Center,
    )
  }
}

@Composable
fun ResultsHeader(
  title: String,
  submittedQuery: String?,
  countLabel: String?,
  filters: List<SearchFilter>,
  onRemoveFilter: (SearchFilter) -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Text(
        text = title,
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onBackground,
      )
      if (countLabel != null) {
        Text(
          text = countLabel,
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
    if (submittedQuery != null) {
      Text(
        text = stringResource(R.string.results_for, submittedQuery),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
    }
    if (filters.isNotEmpty()) {
      FilterChips(filters = filters, onRemove = onRemoveFilter)
    }
  }
}

@Composable
fun SearchLoading(modifier: Modifier = Modifier) {
  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(20.dp),
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f)),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 20.dp, vertical = 22.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      CircularProgressIndicator(
        modifier = Modifier.size(20.dp),
        strokeWidth = 2.5.dp,
        color = MaterialTheme.colorScheme.primary,
        trackColor = MaterialTheme.colorScheme.outlineVariant,
      )
      Text(
        text = stringResource(R.string.searching),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Preview(showBackground = true, showSystemUi = true)
@Composable
private fun MainScreenPreview() {
  FeinElSoraTheme { MainScreen() }
}

@Preview(
  showBackground = true,
  showSystemUi = true,
  uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun MainScreenDarkPreview() {
  FeinElSoraTheme(darkTheme = true) { MainScreen() }
}
