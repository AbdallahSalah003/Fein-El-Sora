package com.example.feinelsora.ui.main

import android.Manifest
import android.content.pm.PackageManager
import android.content.res.Configuration
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.feinelsora.R
import com.example.feinelsora.data.MockPhoto
import com.example.feinelsora.data.MockPhotos
import com.example.feinelsora.index.IndexingViewModel
import com.example.feinelsora.index.PhotoPermissions
import com.example.feinelsora.speech.QueryError
import com.example.feinelsora.speech.QueryUiState
import com.example.feinelsora.speech.VoiceError
import com.example.feinelsora.speech.VoiceUiState
import com.example.feinelsora.speech.VoiceViewModel
import com.example.feinelsora.ui.theme.FeinElSoraTheme
import kotlinx.coroutines.delay

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun MainScreen(
  modifier: Modifier = Modifier,
  voiceViewModel: VoiceViewModel = viewModel(),
  indexingViewModel: IndexingViewModel = viewModel(),
) {
  var query by rememberSaveable { mutableStateOf("") }
  var submittedQuery by rememberSaveable { mutableStateOf<String?>(null) }
  var isSearching by remember { mutableStateOf(false) }
  var searchRequest by remember { mutableIntStateOf(0) }
  var previewPhoto by remember { mutableStateOf<MockPhoto?>(null) }

  val voiceState by voiceViewModel.state.collectAsStateWithLifecycle()
  val queryState by voiceViewModel.queryState.collectAsStateWithLifecycle()
  val indexingState by indexingViewModel.state.collectAsStateWithLifecycle()
  val photoAccess by indexingViewModel.photoAccess.collectAsStateWithLifecycle()
  val context = LocalContext.current
  val focusManager = LocalFocusManager.current
  val keyboardController = LocalSoftwareKeyboardController.current

  val permissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      if (granted) {
        voiceViewModel.onPermissionGranted()
      } else {
        voiceViewModel.onPermissionDenied()
      }
    }
  val photoPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
      indexingViewModel.onPermissionResult()
    }
  val requestPhotoPermission = {
    photoPermissionLauncher.launch(PhotoPermissions.permissionsToRequest())
  }

  val isRecording = voiceState is VoiceUiState.Recording
  val isVoiceBusy =
    voiceState is VoiceUiState.RequestingPermission ||
      voiceState is VoiceUiState.PreparingModel ||
      voiceState is VoiceUiState.Transcribing ||
      voiceState is VoiceUiState.ParsingQuery
  val isDockBusy =
    voiceState is VoiceUiState.RequestingPermission ||
      voiceState is VoiceUiState.PreparingModel
  val dockHint =
    when (voiceState) {
      VoiceUiState.Recording -> stringResource(R.string.listening)
      VoiceUiState.RequestingPermission -> stringResource(R.string.voice_requesting_permission)
      VoiceUiState.PreparingModel -> stringResource(R.string.voice_preparing_model)
      VoiceUiState.Transcribing,
      VoiceUiState.ParsingQuery -> ""
      else -> stringResource(R.string.voice_hint)
    }

  fun submitSearch() {
    val trimmed = query.trim()
    if (trimmed.isEmpty() || isSearching) return
    focusManager.clearFocus()
    keyboardController?.hide()
    query = ""
    submittedQuery = trimmed
    isSearching = true
    searchRequest += 1
    voiceViewModel.parseTextQuery(trimmed)
  }

  fun clearSearch() {
    query = ""
    submittedQuery = null
    isSearching = false
    searchRequest = 0
    voiceViewModel.clearQueryState()
  }

  LaunchedEffect(searchRequest) {
    if (searchRequest > 0) {
      delay(900)
      isSearching = false
    }
  }

  LaunchedEffect(queryState) {
    val parsed = queryState as? QueryUiState.Parsed ?: return@LaunchedEffect
    if (submittedQuery != parsed.input) {
      submittedQuery = parsed.input
      isSearching = true
      searchRequest += 1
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
          if (voiceState !is VoiceUiState.Idle && voiceState !is VoiceUiState.Recording) {
            item(span = { GridItemSpan(maxLineSpan) }) {
              VoiceStatusPanel(state = voiceState, modifier = Modifier.fillMaxWidth())
            }
          }
          if (queryState !is QueryUiState.Idle) {
            item(span = { GridItemSpan(maxLineSpan) }) {
              QueryStatusPanel(state = queryState, modifier = Modifier.fillMaxWidth())
            }
          }
          item(span = { GridItemSpan(maxLineSpan) }) {
            IndexingStatusPanel(
              state = indexingState,
              photoAccess = photoAccess,
              onRequestPermission = requestPhotoPermission,
              onStartIndexing = { indexingViewModel.startIndexing() },
              modifier = Modifier.fillMaxWidth(),
            )
          }
          item(span = { GridItemSpan(maxLineSpan) }) {
            ResultsHeader(
              title = stringResource(R.string.search_results),
              submittedQuery = submittedQuery,
              countLabel = countLabel,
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
          Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp),
          ) {
            OfflineMessage()
            IndexingStatusPanel(
              state = indexingState,
              photoAccess = photoAccess,
              onRequestPermission = requestPhotoPermission,
              onStartIndexing = { indexingViewModel.startIndexing() },
              modifier = Modifier.fillMaxWidth(),
            )
            VoiceStatusPanel(state = voiceState, modifier = Modifier.fillMaxWidth())
            QueryStatusPanel(state = queryState, modifier = Modifier.fillMaxWidth())
          }
        }
      }
    }
    SearchDock(
      query = query,
      onQueryChange = { query = it },
      isRecording = isRecording,
      isBusy = isDockBusy,
      hint = dockHint,
      micEnabled = !isVoiceBusy,
      showClearButton = submittedQuery != null,
      isSearching = isSearching,
      onMicClick = {
        when (voiceState) {
          VoiceUiState.Recording -> voiceViewModel.stopRecording()
          VoiceUiState.RequestingPermission,
          VoiceUiState.PreparingModel,
          VoiceUiState.Transcribing,
          VoiceUiState.ParsingQuery -> Unit
          else -> {
            if (
              ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
            ) {
              voiceViewModel.startRecording()
            } else {
              voiceViewModel.onPermissionRequested()
              permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
          }
        }
        focusManager.clearFocus()
        keyboardController?.hide()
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
fun VoiceStatusPanel(state: VoiceUiState, modifier: Modifier = Modifier) {
  when (state) {
    VoiceUiState.Idle,
    VoiceUiState.Recording -> Unit
    VoiceUiState.RequestingPermission ->
      VoiceLoadingPanel(
        text = stringResource(R.string.voice_requesting_permission),
        modifier = modifier,
      )
    VoiceUiState.PreparingModel ->
      VoiceLoadingPanel(
        text = stringResource(R.string.voice_preparing_model),
        modifier = modifier,
      )
    VoiceUiState.Transcribing ->
      VoiceLoadingPanel(
        text = stringResource(R.string.voice_transcribing),
        modifier = modifier,
      )
    VoiceUiState.ParsingQuery -> Unit
    is VoiceUiState.Completed -> {
      Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f)),
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 18.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Text(
            text = stringResource(R.string.voice_transcription_label),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold,
          )
          Text(
            text = state.text,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text =
              stringResource(
                R.string.voice_transcription_timing,
                state.inferenceMillis / 1000f,
                state.audioMillis / 1000f,
                state.threadCount,
              ),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          if (state.modelLoadMillis >= 100L) {
            Text(
              text =
                stringResource(
                  R.string.voice_model_load_timing,
                  state.modelLoadMillis / 1000f,
                ),
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    }
    is VoiceUiState.Error -> {
      Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
      ) {
        Text(
          text = stringResource(errorMessageRes(state.error)),
          style = MaterialTheme.typography.bodyMedium,
          modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
        )
      }
    }
  }
}

@Composable
fun QueryStatusPanel(state: QueryUiState, modifier: Modifier = Modifier) {
  when (state) {
    QueryUiState.Idle -> Unit
    is QueryUiState.Parsing ->
      VoiceLoadingPanel(
        text = stringResource(R.string.query_parsing),
        modifier = modifier,
      )
    is QueryUiState.Parsed -> {
      Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f)),
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 18.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Text(
            text = stringResource(R.string.query_parsed_label),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold,
          )
          Text(
            text = state.searchText,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text =
              stringResource(
                R.string.query_parsed_timing,
                state.parseMillis / 1000f,
                state.threadCount,
              ),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
    is QueryUiState.Error -> {
      Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
      ) {
        Text(
          text = stringResource(queryErrorMessageRes(state.error)),
          style = MaterialTheme.typography.bodyMedium,
          modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
        )
      }
    }
  }
}

private fun queryErrorMessageRes(error: QueryError): Int =
  when (error) {
    QueryError.MODEL_MISSING -> R.string.query_error_model_missing
    QueryError.MODEL_LOAD_FAILED -> R.string.query_error_model_load_failed
    QueryError.INFERENCE_FAILED -> R.string.query_error_inference_failed
    QueryError.INVALID_OUTPUT -> R.string.query_error_invalid_output
    QueryError.EMPTY_QUERY -> R.string.query_error_empty_query
  }

@Composable
private fun VoiceLoadingPanel(text: String, modifier: Modifier = Modifier) {
  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(20.dp),
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f)),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      CircularProgressIndicator(
        modifier = Modifier.size(18.dp),
        strokeWidth = 2.dp,
        color = MaterialTheme.colorScheme.primary,
        trackColor = MaterialTheme.colorScheme.outlineVariant,
      )
      Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

private fun errorMessageRes(error: VoiceError): Int =
  when (error) {
    VoiceError.PERMISSION_DENIED -> R.string.voice_error_permission_denied
    VoiceError.RECORDING_FAILED -> R.string.voice_error_recording_failed
    VoiceError.MODEL_MISSING -> R.string.voice_error_model_missing
    VoiceError.MODEL_LOAD_FAILED -> R.string.voice_error_model_load_failed
    VoiceError.TRANSCRIPTION_FAILED -> R.string.voice_error_transcription_failed
  }

@Composable
fun ResultsHeader(
  title: String,
  submittedQuery: String?,
  countLabel: String?,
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
