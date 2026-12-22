package com.example.feinelsora.ui.main

import android.Manifest
import android.content.pm.PackageManager
import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.feinelsora.R
import com.example.feinelsora.index.IndexingPhase
import com.example.feinelsora.index.IndexingViewModel
import com.example.feinelsora.index.PhotoAccess
import com.example.feinelsora.index.PhotoPermissions
import com.example.feinelsora.speech.QueryError
import com.example.feinelsora.speech.QueryUiState
import com.example.feinelsora.speech.VoiceError
import com.example.feinelsora.speech.VoiceUiState
import com.example.feinelsora.speech.VoiceViewModel
import com.example.feinelsora.ui.theme.FeinElSoraTheme

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun MainScreen(
  modifier: Modifier = Modifier,
  voiceViewModel: VoiceViewModel = viewModel(),
  indexingViewModel: IndexingViewModel = viewModel(),
) {
  var query by rememberSaveable { mutableStateOf("") }
  var previewIndex by remember { mutableStateOf<Int?>(null) }

  val voiceState by voiceViewModel.state.collectAsStateWithLifecycle()
  val queryState by voiceViewModel.queryState.collectAsStateWithLifecycle()
  val searchResults by voiceViewModel.searchResults.collectAsStateWithLifecycle()
  val searchedQuery by voiceViewModel.searchedQuery.collectAsStateWithLifecycle()
  val isSearching by voiceViewModel.searching.collectAsStateWithLifecycle()
  val searchFailed by voiceViewModel.searchFailed.collectAsStateWithLifecycle()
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
  // Pipeline statuses are only shown in the SearchStatusBox, so the dock only
  // keeps the recording hint.
  val dockHint =
    when (voiceState) {
      VoiceUiState.Recording -> stringResource(R.string.listening)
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
    voiceViewModel.parseTextQuery(trimmed)
  }

  fun clearSearch() {
    query = ""
    voiceViewModel.clearQueryState()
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
    // The automatic photo check (new photos in, deleted photos out) gates the
    // search: while the check or the work it triggered is running — or when it
    // ended in an error — the dock is disabled on screen 1 and screen 2 is
    // never shown. With no photo permission nothing is being checked, so the
    // panel simply asks for the permission.
    val indexBusy =
      when (indexingState.phase) {
        IndexingPhase.IDLE ->
          photoAccess != PhotoAccess.NONE && indexingViewModel.isAutoCheckActive()
        IndexingPhase.SCANNING,
        IndexingPhase.INDEXING,
        IndexingPhase.PAUSED,
        IndexingPhase.ERROR -> true
        IndexingPhase.COMPLETED -> false
      }
    // Screen 2 (title → results) is shown only once the search has finished,
    // whether it produced a list of matches, "no matching photos", or a failed
    // search. While the query is still being processed, screen 1 stays up and
    // also shows pipeline errors.
    val showResults = !indexBusy && !isSearching && (searchedQuery != null || searchFailed)
    // Leaving screen 2 resets everything, so screen 1 looks freshly opened.
    // (Back while the photo preview is open is consumed by the dialog.)
    BackHandler(enabled = showResults) { voiceViewModel.clearQueryState() }
    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
      if (showResults) {
        PhotoGrid(
          photos = if (searchFailed) emptyList() else searchResults,
          // Opens the preview on the tapped photo, in the results order.
          onPhotoClick = { photo -> previewIndex = searchResults.indexOf(photo) },
          modifier = Modifier.fillMaxSize(),
        ) {
          if (searchFailed) {
            item(span = { GridItemSpan(maxLineSpan) }) {
              SearchEmptyMessage(text = stringResource(R.string.search_failed))
            }
          } else if (searchResults.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
              SearchEmptyMessage(
                text =
                  if (indexingState.indexedCount <= 0) {
                    stringResource(R.string.search_no_indexed_photos)
                  } else {
                    stringResource(R.string.search_no_matches)
                  },
              )
            }
          }
        }
      } else {
        // Screen 1: the slogan, the photo index box and the reserved status
        // slot are centered as one block between the title and the dock. The
        // slot reserves the status box height even while hidden, so nothing
        // moves when a status starts or ends.
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp),
          ) {
            OfflineMessage()
            IndexingStatusPanel(
              state = indexingState,
              photoAccess = photoAccess,
              onRequestPermission = requestPhotoPermission,
              onRetry = { indexingViewModel.retryAutoCheck() },
              modifier = Modifier.fillMaxWidth(),
            )
            Box(
              modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 56.dp),
              contentAlignment = Alignment.Center,
            ) {
              SearchStatusBox(
                voiceState = voiceState,
                queryState = queryState,
                isSearching = isSearching,
                modifier = Modifier.fillMaxWidth(),
              )
            }
          }
        }
      }
    }

    SearchDock(
      query = query,
      onQueryChange = { query = it },
      enabled = !indexBusy,
      isRecording = isRecording,
      isBusy = isDockBusy,
      hint = dockHint,
      micEnabled = !isVoiceBusy,
      showClearButton = isSearching || showResults,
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

  val previewStartIndex = previewIndex
  if (previewStartIndex != null && previewStartIndex < searchResults.size) {
    PhotoPreview(
      photos = searchResults,
      initialIndex = previewStartIndex,
      onDismiss = { previewIndex = null },
    )
  }
}

@Composable
fun AppHeader(modifier: Modifier = Modifier) {
  Row(
    modifier = modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Image(
      painter = painterResource(R.mipmap.ic_launcher),
      contentDescription = null,
      modifier = Modifier.size(AppHeaderLogoSize),
    )
    Text(
      text = stringResource(R.string.app_name),
      style = MaterialTheme.typography.headlineSmall,
      color = MaterialTheme.colorScheme.onBackground,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

// The same height as the title: headlineSmall's 30sp line height.
private val AppHeaderLogoSize = 30.dp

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
fun SearchStatusBox(
  voiceState: VoiceUiState,
  queryState: QueryUiState,
  isSearching: Boolean,
  modifier: Modifier = Modifier,
) {
  // Exactly one active status at a time: a search is only kicked off after the
  // parsing step completes.
  val (content, isError) =
    when {
      voiceState is VoiceUiState.RequestingPermission ->
        stringResource(R.string.voice_requesting_permission) to false
      voiceState is VoiceUiState.PreparingModel ->
        stringResource(R.string.voice_preparing_model) to false
      voiceState is VoiceUiState.Transcribing ->
        stringResource(R.string.voice_transcribing) to false
      voiceState is VoiceUiState.ParsingQuery ->
        stringResource(R.string.query_parsing) to false
      queryState is QueryUiState.Parsing ->
        stringResource(R.string.query_parsing) to false
      isSearching -> stringResource(R.string.searching) to false
      voiceState is VoiceUiState.Error ->
        stringResource(errorMessageForStatus(voiceState.error)) to true
      queryState is QueryUiState.Error ->
        stringResource(queryErrorMessageRes(queryState.error)) to true
      else -> return
    }
  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(20.dp),
    color = if (isError) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surface,
    contentColor = if (isError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurface,
    border =
      if (isError) {
        null
      } else {
        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f))
      },
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      if (!isError) {
        CircularProgressIndicator(
          modifier = Modifier.size(18.dp),
          strokeWidth = 2.dp,
          color = MaterialTheme.colorScheme.primary,
          trackColor = MaterialTheme.colorScheme.outlineVariant,
        )
      }
      Text(
        text = content,
        style = MaterialTheme.typography.bodyMedium,
        color =
          if (isError) {
            MaterialTheme.colorScheme.onErrorContainer
          } else {
            MaterialTheme.colorScheme.onSurfaceVariant
          },
      )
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

private fun errorMessageForStatus(error: VoiceError): Int =
  when (error) {
    VoiceError.PERMISSION_DENIED -> R.string.voice_error_permission_denied
    VoiceError.RECORDING_FAILED -> R.string.voice_error_recording_failed
    VoiceError.MODEL_MISSING -> R.string.voice_error_model_missing
    VoiceError.MODEL_LOAD_FAILED -> R.string.voice_error_model_load_failed
    VoiceError.TRANSCRIPTION_FAILED -> R.string.voice_error_transcription_failed
  }

@Composable
private fun SearchEmptyMessage(text: String, modifier: Modifier = Modifier) {
  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(20.dp),
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f)),
  ) {
    Text(
      text = text,
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
    )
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
